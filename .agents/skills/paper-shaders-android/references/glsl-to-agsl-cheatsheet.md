# GLSL to AGSL Translation Cheatsheet & Paper Shader Recipes

> Diekstrak dari `paper-design/shaders/packages/shaders/src/` (`shader-utils.ts`, `mesh-gradient.ts`, `grain-gradient.ts`, `pulsing-border.ts`) dan dikonversi ke sintaks Skia AGSL (Android 13+ / API 33+).

## 1. Tabel Konversi Cepat GLSL 300 es -> AGSL

| GLSL 300 es (`paper-design/shaders`) | Skia AGSL (`RuntimeShader`) | Catatan |
|---|---|---|
| `#version 300 es` / `precision mediump float;` | *(hapus)* | AGSL tidak memakai direktif versi/presisi global |
| `vec2`, `vec3`, `vec4` | `float2`, `float3`, `float4` (atau `half2/3/4`) | Pakai `float` untuk koordinat/noise, `half` untuk warna |
| `mat2(a, b, c, d)` | `float2x2(a, b, c, d)` | Sama-sama column-major |
| `in vec2 v_objectUV;` | `float2 uv = fragCoord / max(u_resolution, float2(1.0));` | `fragCoord` adalah parameter `main(float2 fragCoord)` |
| `out vec4 fragColor; void main()` | `half4 main(float2 fragCoord)` | Kembalikan `half4(rgb * a, a)` (premultiplied alpha) |
| `uniform vec4 u_colors[10];` | `uniform float4 u_color0; ...` atau `uniform float4 u_colors[4];` | Uniform array float4 didukung di API 33+ via `setFloatUniform` |
| `uniform sampler2D u_noiseTexture;` | `uniform shader u_noise;` atau hash prosedural `hash21()` | Hash prosedural jauh lebih praktis untuk Compose |
| `texture(s, uv)` | `u_noise.eval(uv * texSize)` | `eval()` menerima koordinat piksel, bukan `0..1` |
| `gl_FragCoord.xy` | `fragCoord` | Koordinat asal `(0, 0)` di kiri-atas pada Android |

## 2. Utilitas Inti dari `shader-utils.ts` dalam AGSL

```glsl
const float PI = 3.14159265358979323846;
const float TWO_PI = 6.28318530718;

float2 rotate2d(float2 uv, float th) {
    float c = cos(th);
    float s = sin(th);
    return float2x2(c, s, -s, c) * uv;
}

float hash21(float2 p) {
    p = fract(p * float2(0.3183099, 0.3678794)) + 0.1;
    p += dot(p, p + 19.19);
    return fract(p.x * p.y);
}

float valueNoise(float2 st) {
    float2 i = floor(st);
    float2 f = fract(st);
    float a = hash21(i);
    float b = hash21(i + float2(1.0, 0.0));
    float c = hash21(i + float2(0.0, 1.0));
    float d = hash21(i + float2(1.0, 1.0));
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// Anti color-banding dither (dari shader-utils.ts)
float ditherBias(float2 fragCoord) {
    return (1.0 / 256.0) * (fract(sin(dot(0.014 * fragCoord, float2(12.9898, 78.233))) * 43758.5453123) - 0.5);
}
```

## 3. Resep Adaptasi: Paper `MeshGradient` (4 Warna, AGSL)

Diadaptasi dari `packages/shaders/src/shaders/mesh-gradient.ts` (parameter disederhanakan untuk 4 warna tema atmosfer):

```glsl
uniform float2 u_resolution;
uniform float u_time;
uniform float u_distortion;   // Rekomendasi: 0.4 .. 0.8
uniform float u_swirl;        // Rekomendasi: 0.1 .. 0.4
uniform float u_grainOverlay; // Rekomendasi: 0.0 .. 0.15
uniform float4 u_color0;      // RGBA 0..1
uniform float4 u_color1;
uniform float4 u_color2;
uniform float4 u_color3;

float2 rotate2d(float2 uv, float th) {
    float c = cos(th);
    float s = sin(th);
    return float2x2(c, s, -s, c) * uv;
}

float hash21(float2 p) {
    p = fract(p * float2(0.3183099, 0.3678794)) + 0.1;
    p += dot(p, p + 19.19);
    return fract(p.x * p.y);
}

float valueNoise(float2 st) {
    float2 i = floor(st);
    float2 f = fract(st);
    float a = hash21(i);
    float b = hash21(i + float2(1.0, 0.0));
    float c = hash21(i + float2(0.0, 1.0));
    float d = hash21(i + float2(1.0, 1.0));
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float2 spotPosition(int i, float t) {
    float fi = float(i);
    float a = fi * 0.37;
    float b = 0.6 + fract(fi / 3.0) * 0.9;
    float c = 0.8 + fract((fi + 1.0) / 4.0);
    return 0.5 + 0.5 * float2(sin(t * b + a), cos(t * c + a * 1.5));
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(u_resolution, float2(1.0));
    float t = 0.5 * (u_time + 41.5);

    float radius = smoothstep(0.0, 1.0, length(uv - 0.5));
    float center = 1.0 - radius;
    for (float i = 1.0; i <= 2.0; i += 1.0) {
        uv.x += u_distortion * center / i * sin(t + i * 0.4 * smoothstep(0.0, 1.0, uv.y))
              * cos(0.2 * t + i * 2.4 * smoothstep(0.0, 1.0, uv.y));
        uv.y += u_distortion * center / i * cos(t + i * 2.0 * smoothstep(0.0, 1.0, uv.x));
    }

    float2 uvRot = rotate2d(uv - 0.5, -3.0 * u_swirl * radius) + 0.5;

    float4 palette[4];
    palette[0] = u_color0;
    palette[1] = u_color1;
    palette[2] = u_color2;
    palette[3] = u_color3;

    float3 col = float3(0.0);
    float totalW = 0.0;
    for (int i = 0; i < 4; i++) {
        float dist = pow(length(uvRot - spotPosition(i, t)), 3.5);
        float w = 1.0 / (dist + 0.001);
        col += palette[i].rgb * w;
        totalW += w;
    }
    col /= max(0.0001, totalW);

    if (u_grainOverlay > 0.0) {
        float g = valueNoise(fragCoord * 0.65);
        col = mix(col, float3(step(0.5, g)), clamp(0.18 * u_grainOverlay, 0.0, 0.25));
    }
    col += (1.0 / 256.0) * (hash21(fragCoord) - 0.5);
    return half4(clamp(col, 0.0, 1.0), 1.0);
}
```

## 4. Katalog Shader Referensi Lain di `paper-design/shaders`

| Shader Upstream | Karakter Visual | Ide Penerapan Android |
|---|---|---|
| `mesh-gradient` | Spot warna organik berputar halus | Kartu Header Atmosfer (adaptif suhu/cuaca: terik hangat, hujan teduh, malam gelap) |
| `grain-gradient` | Gradien lembut + tekstur kertas/film | Latar layar Splash / Login Warm Culinary |
| `pulsing-border` | Garis tepi bercahaya berdenyut | Indikator kotak prompt saat Hybrid AI sedang memproses Gemini / Shake |
| `smoke-ring` / `warp` | Aliran fluida lembut | Latar animasi sensor atmosfer atau loading screen |
| `simplex-noise` / `paper-texture` | Tekstur organik ringan | Overlay halus permukaan kartu (opasitas rendah `< 8%`) |

## 5. Template Guard API 33+ (Jetpack Compose)

```kotlin
@Composable
fun AtmosphericShaderBox(
    modifier: Modifier = Modifier,
    fallbackBrush: Brush,
    content: @Composable BoxScope.() -> Unit
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        // Kompilasi RuntimeShader sekali dengan remember,
        // update u_time di withFrameNanos (0f bila reduced motion aktif),
        // dan gambar di Modifier.drawWithCache { onDrawBehind { drawRect(ShaderBrush(shader)) } }
        Box(modifier = modifier, content = content)
    } else {
        Box(modifier = modifier.background(fallbackBrush), content = content)
    }
}
```
