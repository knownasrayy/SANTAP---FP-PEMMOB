# Katalog Preset Spring & Durasi (`ibelick/motion-primitives` -> Android)

> Nilai asli diekstrak langsung dari `ibelick/motion-primitives/components/core/*.tsx` dan dikonversi ke parameter fisika Android (`dampingRatio = damping / (2 * sqrt(stiffness * mass))`, `androidStiffness = stiffness / mass`).

## 1. Tabel Preset Spring Fisika

| Komponen Upstream | Nilai Asli (`motion/react`) | Konversi Android (`dampingRatio`, `stiffness`) | Karakter Gerak & Kegunaan Android |
|---|---|---|---|
| `sliding-number.tsx` | `stiffness: 280, damping: 18, mass: 0.3` | `dampingRatio = 0.98f`, `stiffness = 933f` | Sangat cepat, hampir tanpa overshoot. Cocok untuk angka skor AI (`88%`), suhu (`31°C`), dan sudut kompas (`330°`). |
| `text-morph.tsx` | `stiffness: 280, damping: 18, mass: 0.3` | `dampingRatio = 0.98f`, `stiffness = 933f` | Transisi label status ringkas (mis. `"Siang"` <-> `"Malam"`, `"Sensor: ON"` <-> `"Manual"`). |
| `toolbar-dynamic.tsx` | `type: 'spring', bounce: 0.1, duration: 0.2` | `dampingRatio = 0.88f`, `stiffness = 700f` | Responsif untuk bar filter, pencarian peta, dan indikator tab aktif. |
| `toolbar-expandable.tsx` | `type: 'spring', bounce: 0.1, duration: 0.25` | `dampingRatio = 0.88f`, `stiffness = 500f` | Panel kontrol yang mengembang halus (mis. filter radius/harga atau info rute). |
| `morphing-popover.tsx` | `type: 'spring', bounce: 0.1, duration: 0.4` | `dampingRatio = 0.88f`, `stiffness = 320f` | Kontainer morph (kartu rekomendasi -> detail tempat, atau bottom sheet/popover). |
| `animated-group.tsx` (`zoom`, `flip`) | `stiffness: 300, damping: 20, mass: 1` | `dampingRatio = 0.58f`, `stiffness = 300f` | Sedikit membal namun terkendali. Cocok untuk ikon favorit atau badge skor muncul. |
| `animated-group.tsx` (`bounce`) | `stiffness: 400, damping: 10, mass: 1` | `dampingRatio = 0.25f`, `stiffness = 400f` | Pantulan playful. Gunakan sangat hemat (mis. feedback khusus *Shake-to-SANTAP*). |
| `animated-group.tsx` (`rotate`) | `stiffness: 200, damping: 15, mass: 1` | `dampingRatio = 0.53f`, `stiffness = 200f` | Rotasi halus ikon atau jarum kompas saat reset ke Utara. |
| `dock.tsx` | `stiffness: 150, damping: 12, mass: 0.1` | `dampingRatio = 1.55f` *(overdamped)* -> pakai `1.0f`, `stiffness = 1500f` | Ultra-responsif mengikuti sentuhan/drag tanpa pantulan. |
| `carousel.tsx` | `stiffness: 90, damping: 18, mass: 1` | `dampingRatio = 0.95f`, `stiffness = 90f` | Geser lembut kartu horizontal / pager tanpa pantulan berlebih. |
| `scroll-progress.tsx` | `stiffness: 200, damping: 50, mass: 1` | `dampingRatio = 1.0f` *(overdamped)*, `stiffness = 200f` | Progress bar baca/scroll yang halus tanpa jitter. |
| `magnetic.tsx` | `stiffness: 26.7, damping: 4.1, mass: 0.2` | `dampingRatio = 0.89f`, `stiffness = 134f` | Tarikan lembut saat elemen ditekan/digeser ringan lalu kembali ke pusat. |

## 2. Tabel Durasi, Stagger & Easing Non-Spring

| Komponen Upstream | Durasi / Stagger Asli | Padanan Android | Penggunaan |
|---|---|---|---|
| `dialog.tsx` | `duration: 0.2s`, `ease: 'easeOut'` | `200 ms`, `FastOutSlowInEasing` / `DecelerateInterpolator` | Masuk/keluar scrim dan dialog modal |
| `text-effect.tsx` | `baseDuration: 0.3s`, `staggerChildren: 0.05s` | `250-300 ms`, stagger `35-50 ms` | Kemunculan teks judul atau alasan AI |
| `text-loop.tsx` | `duration: 0.3s` | `300 ms` `AnimatedContent` (`fadeIn + slideInVertically`) | Pergantian teks status (mis. tips peta / status AI) |
| `animated-group.tsx` | `staggerChildren: 0.1s` (web) -> **`0.04s-0.06s` (mobile)** | Stagger `45 ms` per kartu (maks 5 kartu pertama) | Daftar rekomendasi kuliner agar tidak terasa lambat |
| `text-shimmer.tsx` | `duration: 2s`, `ease: 'linear'` | `1800-2000 ms`, `LinearEasing` | Efek shimmer loading saat memanggil Gemini / Open-Meteo |
| `border-trail.tsx` / `glow-effect.tsx` | `duration: 5s`, `ease: 'linear'` | `4000-5000 ms`, `LinearEasing` | Sorotan pinggir halus (wajib berhenti bila reduced motion) |

## 3. Snippet Siap Pakai (Referensi)

### Jetpack Compose (`SpringSpec` terpusat)
```kotlin
object SantapMotion {
    val SnappyControl = spring<Float>(dampingRatio = 0.88f, stiffness = 700f)   // toolbar-dynamic
    val SmoothContainer = spring<Float>(dampingRatio = 0.88f, stiffness = 350f) // morphing-popover
    val NumericTicker = spring<Float>(dampingRatio = 0.98f, stiffness = 930f)   // sliding-number
    val PlayfulFeedback = spring<Float>(dampingRatio = 0.58f, stiffness = 300f) // animated-group zoom
    const val DIALOG_MS = 200
    const val LIST_STAGGER_MS = 45
}
```

### Android XML Views (Java 11, tanpa Compose)
```java
// Cek reduced motion sebelum menjalankan animasi
float animScale = Settings.Global.getFloat(
        context.getContentResolver(),
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1.0f
);
if (animScale > 0f) {
    // Contoh SpringAnimation (memerlukan androidx.dynamicanimation:dynamicanimation)
    // atau fallback bawaan tanpa dependency tambahan:
    view.setAlpha(0f);
    view.setTranslationY(24f);
    view.animate()
        .alpha(1f)
        .translationY(0f)
        .setDuration(240L)
        .setStartDelay(Math.min(position, 5) * 45L)
        .setInterpolator(new PathInterpolator(0.22f, 1f, 0.36f, 1f))
        .start();
}
```
