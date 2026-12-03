<#
.SYNOPSIS
    SANTAP Android Automated QA Runner (Static Audits + Java 11 Verification Suites + Optional Debug APK Build).
.DESCRIPTION
    Runs deterministic, evidence-based QA checks for the SANTAP Android project:
      1. Git & secrets hygiene audit (ensures local.properties is not tracked/staged).
      2. AndroidManifest.xml 5 Prinsip Emas hardware audit (android:required="false").
      3. SensorManager lifecycle symmetry audit (registerListener vs unregisterListener & SENSOR_DELAY_FASTEST check).
      4. Compiles and runs all 3 pure Java 11 verification suites (OfflineCore, HybridAiEngine, KaggleModelParity).
      5. Optionally builds debug APK via gradlew.bat using JDK 17 (-BuildApk).
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File ".agents/skills/android-qa-testing/scripts/run-santap-qa.ps1"
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File ".agents/skills/android-qa-testing/scripts/run-santap-qa.ps1" -BuildApk
#>
param(
    [switch]$BuildApk,
    [string]$Jdk17Home = "C:\Program Files\Microsoft\jdk-17.0.19.10-hotspot"
)

$ErrorActionPreference = "Stop"

# Resolve workspace root from script location (.agents/skills/android-qa-testing/scripts -> repo root)
$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..\..\..")).Path
Push-Location $RepoRoot

$Passed = 0
$Failed = 0
$Skipped = 0
$Results = @()

function Record-Result {
    param([string]$Check, [string]$Status, [string]$Detail)
    $script:Results += [PSCustomObject]@{ Check = $Check; Status = $Status; Detail = $Detail }
    switch ($Status) {
        "PASS" { $script:Passed++; Write-Host "[PASS] $Check -- $Detail" -ForegroundColor Green }
        "FAIL" { $script:Failed++; Write-Host "[FAIL] $Check -- $Detail" -ForegroundColor Red }
        default { $script:Skipped++; Write-Host "[$Status] $Check -- $Detail" -ForegroundColor Yellow }
    }
}

try {
    Write-Host "============================================================" -ForegroundColor Cyan
    Write-Host " SANTAP Android QA Runner" -ForegroundColor Cyan
    Write-Host " Workspace : $RepoRoot" -ForegroundColor Cyan
    $CommitSha = "unknown"
    try { $CommitSha = (git rev-parse --short HEAD 2>$null).Trim() } catch {}
    Write-Host " Commit    : $CommitSha" -ForegroundColor Cyan
    Write-Host " Timestamp : $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')" -ForegroundColor Cyan
    Write-Host "============================================================" -ForegroundColor Cyan

    # ------------------------------------------------------------
    # 1. Secrets Hygiene Check (local.properties must never be tracked)
    # ------------------------------------------------------------
    $trackedSecrets = git ls-files "local.properties" 2>$null
    if ([string]::IsNullOrWhiteSpace($trackedSecrets)) {
        Record-Result "Secrets Hygiene" "PASS" "local.properties is not tracked by git"
    } else {
        Record-Result "Secrets Hygiene" "FAIL" "local.properties is tracked in git! Remove from index immediately."
    }

    # ------------------------------------------------------------
    # 2. AndroidManifest 5 Prinsip Emas Hardware Check
    # ------------------------------------------------------------
    $manifestPath = Join-Path $RepoRoot "app\src\main\AndroidManifest.xml"
    if (Test-Path $manifestPath) {
        $manifestText = Get-Content -Raw -Path $manifestPath
        $requiredFeatures = @(
            "android.hardware.location.gps",
            "android.hardware.sensor.accelerometer",
            "android.hardware.sensor.light",
            "android.hardware.sensor.compass"
        )
        $missingOptional = @()
        foreach ($feat in $requiredFeatures) {
            $pattern = [regex]::Escape($feat) + '"\s+android:required="false"'
            if ($manifestText -notmatch $pattern) {
                $missingOptional += $feat
            }
        }
        if ($missingOptional.Count -eq 0) {
            Record-Result "Manifest Optional Sensors" "PASS" "All 4 hardware features declare android:required=`"false`""
        } else {
            Record-Result "Manifest Optional Sensors" "FAIL" ("Missing android:required=`"false`" for: " + ($missingOptional -join ", "))
        }
        if ($manifestText -match 'usesCleartextTraffic\s*=\s*"true"') {
            Record-Result "Manifest HTTPS Hygiene" "FAIL" "android:usesCleartextTraffic=`"true`" detected in AndroidManifest.xml"
        } else {
            Record-Result "Manifest HTTPS Hygiene" "PASS" "No global usesCleartextTraffic=`"true`" in AndroidManifest.xml"
        }
    } else {
        Record-Result "Manifest Optional Sensors" "FAIL" "AndroidManifest.xml not found at $manifestPath"
    }

    # ------------------------------------------------------------
    # 3. SensorManager Lifecycle, Executor Leak & Fallback Model Audit
    # ------------------------------------------------------------
    $javaFiles = Get-ChildItem -Path (Join-Path $RepoRoot "app\src\main\java") -Recurse -Filter "*.java"
    $sensorIssues = @()
    $sensorFilesChecked = 0
    $executorLeaks = @()
    foreach ($jf in $javaFiles) {
        $content = Get-Content -Raw -Path $jf.FullName
        if ($content -match "registerListener\s*\(") {
            $sensorFilesChecked++
            if ($content -notmatch "unregisterListener\s*\(") {
                $sensorIssues += "$($jf.Name): calls registerListener without unregisterListener"
            }
            if ($content -match "SENSOR_DELAY_FASTEST") {
                $sensorIssues += "$($jf.Name): uses forbidden SENSOR_DELAY_FASTEST"
            }
        }
        if ($content -match "Executors\.newFixedThreadPool\s*\(" -and $content -notmatch "shutdown(Now)?\s*\(") {
            $executorLeaks += "$($jf.Name): creates FixedThreadPool without shutdown/shutdownNow"
        }
    }
    if ($sensorIssues.Count -eq 0 -and $sensorFilesChecked -gt 0) {
        Record-Result "Sensor Lifecycle Audit" "PASS" "Checked $sensorFilesChecked sensor-using Java files; balanced unregisterListener & safe delay"
    } elseif ($sensorFilesChecked -eq 0) {
        Record-Result "Sensor Lifecycle Audit" "SKIP" "No registerListener calls detected"
    } else {
        Record-Result "Sensor Lifecycle Audit" "FAIL" ($sensorIssues -join "; ")
    }
    if ($executorLeaks.Count -eq 0) {
        Record-Result "Executor Lifecycle Audit" "PASS" "No leaked FixedThreadPool executors detected"
    } else {
        Record-Result "Executor Lifecycle Audit" "FAIL" ($executorLeaks -join "; ")
    }

    # ------------------------------------------------------------
    # 4. Required Bundled Assets Existence & Non-Empty Check
    # ------------------------------------------------------------
    $seedPath = Join-Path $RepoRoot "app\src\main\assets\seed_places_surabaya.json"
    $modelPath = Join-Path $RepoRoot "app\src\main\assets\santap_trained_model.json"
    $goldenPath = Join-Path $RepoRoot "kaggle\outputs\golden_parity_tests.json"
    $missingAssets = @()
    foreach ($p in @($seedPath, $modelPath, $goldenPath)) {
        if (-not (Test-Path $p) -or ((Get-Item $p).Length -le 0)) {
            $missingAssets += $p
        }
    }
    if ($missingAssets.Count -eq 0) {
        $modelKb = [math]::Round((Get-Item $modelPath).Length / 1KB, 1)
        Record-Result "Bundled AI/Seed Assets" "PASS" "seed_places_surabaya.json, santap_trained_model.json (${modelKb} KB), golden_parity_tests.json present"
    } else {
        Record-Result "Bundled AI/Seed Assets" "FAIL" ("Missing/empty: " + ($missingAssets -join ", "))
    }

    # ------------------------------------------------------------
    # 5. Pure Java 11 Compilation & Verification Test Suites
    # ------------------------------------------------------------
    $tempBuildDir = Join-Path $env:TEMP ("santap_qa_classes_" + [guid]::NewGuid().ToString("N").Substring(0, 8))
    New-Item -ItemType Directory -Path $tempBuildDir -Force | Out-Null
    try {
        $srcFiles = @(
            "app\src\main\java\com\santap\app\data\model\Place.java",
            "app\src\main\java\com\santap\app\data\model\MoodSessionLog.java",
            "app\src\main\java\com\santap\app\data\model\RecommendationLog.java",
            "app\src\main\java\com\santap\app\data\remote\LlmRequestResponse.java",
            "app\src\main\java\com\santap\app\data\remote\LlmApiService.java",
            "app\src\main\java\com\santap\app\ai\model\MoodAnalysisInput.java",
            "app\src\main\java\com\santap\app\ai\model\ParsedMoodIntent.java",
            "app\src\main\java\com\santap\app\ai\model\ScoredPlace.java",
            "app\src\main\java\com\santap\app\ai\logging\AiSessionLogger.java",
            "app\src\main\java\com\santap\app\ai\OfflineMoodLexicon.java",
            "app\src\main\java\com\santap\app\ai\LocalTrainedMoodModel.java",
            "app\src\main\java\com\santap\app\ai\HybridMoodAnalyzer.java",
            "app\src\main\java\com\santap\app\ai\ReasonBuilder.java",
            "app\src\main\java\com\santap\app\ai\ContextFusionScorer.java",
            "app\src\main\java\com\santap\app\ai\SantapAiEngine.java",
            "app\src\test\java\com\santap\app\ai\OfflineCoreVerificationTest.java",
            "app\src\test\java\com\santap\app\ai\HybridAiEngineVerificationTest.java",
            "app\src\test\java\com\santap\app\ai\KaggleModelParityVerificationTest.java"
        )

        $javacArgs = @("--release", "11", "-encoding", "UTF-8", "-d", $tempBuildDir) + $srcFiles
        & javac @javacArgs
        if ($LASTEXITCODE -ne 0) {
            Record-Result "Java 11 Compile" "FAIL" "javac exited with code $LASTEXITCODE"
        } else {
            Record-Result "Java 11 Compile" "PASS" "Compiled $($srcFiles.Count) pure Java 11 AI/model/test sources"

            $suites = @(
                @{ Name = "OfflineCoreVerificationTest"; Main = "com.santap.app.ai.OfflineCoreVerificationTest" },
                @{ Name = "HybridAiEngineVerificationTest"; Main = "com.santap.app.ai.HybridAiEngineVerificationTest" },
                @{ Name = "KaggleModelParityVerificationTest"; Main = "com.santap.app.ai.KaggleModelParityVerificationTest" }
            )

            foreach ($suite in $suites) {
                $sw = [System.Diagnostics.Stopwatch]::StartNew()
                $output = & java "-Dfile.encoding=UTF-8" -cp $tempBuildDir $suite.Main 2>&1
                $exitCode = $LASTEXITCODE
                $sw.Stop()
                if ($exitCode -eq 0) {
                    Record-Result $suite.Name "PASS" "Passed in $($sw.ElapsedMilliseconds) ms"
                } else {
                    Write-Host ($output -join "`n") -ForegroundColor DarkRed
                    Record-Result $suite.Name "FAIL" "Exited with code $exitCode after $($sw.ElapsedMilliseconds) ms"
                }
            }
        }
    } finally {
        if (Test-Path $tempBuildDir) {
            Remove-Item -Path $tempBuildDir -Recurse -Force -ErrorAction SilentlyContinue
        }
    }

    # ------------------------------------------------------------
    # 6. Optional Gradle Debug APK Build
    # ------------------------------------------------------------
    if ($BuildApk) {
        if (-not (Test-Path $Jdk17Home)) {
            Record-Result "Gradle assembleDebug" "FAIL" "JDK 17 not found at $Jdk17Home"
        } else {
            $sw = [System.Diagnostics.Stopwatch]::StartNew()
            & .\gradlew.bat assembleDebug --no-daemon "-Dorg.gradle.java.home=$Jdk17Home"
            $exitCode = $LASTEXITCODE
            $sw.Stop()
            $apkPath = Join-Path $RepoRoot "app\build\outputs\apk\debug\app-debug.apk"
            if ($exitCode -eq 0 -and (Test-Path $apkPath)) {
                $apkMb = [math]::Round((Get-Item $apkPath).Length / 1MB, 2)
                Record-Result "Gradle assembleDebug" "PASS" "Built app-debug.apk (${apkMb} MB) in $([math]::Round($sw.Elapsed.TotalSeconds, 1)) s"
            } else {
                Record-Result "Gradle assembleDebug" "FAIL" "gradlew assembleDebug exited with code $exitCode"
            }
        }
    } else {
        Record-Result "Gradle assembleDebug" "SKIP" "Not requested (pass -BuildApk to run full APK build)"
    }

    Write-Host "============================================================" -ForegroundColor Cyan
    Write-Host " Summary: PASS=$Passed | FAIL=$Failed | SKIP=$Skipped | Commit=$CommitSha" -ForegroundColor Cyan
    Write-Host "============================================================" -ForegroundColor Cyan

    if ($Failed -gt 0) {
        exit 1
    }
    exit 0
} finally {
    Pop-Location
}
