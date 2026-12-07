---
name: paper-shaders-android
description: >-
  Panduan mengadaptasi logika shading GLSL dari paper-design/shaders
  (MeshGradient, GrainGradient, PulsingBorder, Simplex/Value Noise, Warp) ke
  Android AGSL RuntimeShader di Jetpack Compose maupun Android View (API 33+)
  beserta fallback aman untuk minSdk 24. Gunakan saat merancang efek latar
  atmosferik, gradien mesh, grain organik, atau glow berbasis GPU di Android.
---

# Paper Shaders for Android (GLSL -> AGSL RuntimeShader)

> Sumber referensi: `https://github.com/paper-design/shaders` (`packages/shaders/src/shader-utils.ts`, `mesh-gradient.ts`, `grain-gradient.ts`, `pulsing-border.ts`, `warp.ts`, `smoke-ring.ts`).

## 1. Kapan Menggunakan Shader & Aturan Kompatibilitas Proyek

- **Target API AGSL**: `android.graphics.RuntimeShader` hanya tersedia pada **Android 13+ (API 33 / `Build.VERSION_CODES.TIRAMISU`)**.
- **Aturan wajib untuk SANTAP (`minSdk 24`)**: setiap penggunaan `RuntimeShader` WAJIB dibungkus guard `Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU` dengan fallback statis ringan (`Brush.linearGradient` / `Brush.radialGradient` di Compose atau `GradientDrawable` di XML View) agar tidak pernah `VerifyError`/`NoClassDefFoundError` di Android 7-12.
- **Kapan tepat dipakai**: latar kartu header atmosfer (cuaca siang/hujan/malam), glow lembut pada state AI sedang menganalisis, atau tekstur grain subtil di layar auth/splash.
- **Kapan TIDAK boleh dipakai**: di dalam item `RecyclerView`/`LazyColumn` yang di-scroll cepat (puluhan instance shader aktif bersamaan akan menjatuhkan FPS dan menguras baterai).

## 2. Alur Adaptasi GLSL 300 es (`paper-design/shaders`) ke Skia AGSL

Rujuk tabel lengkap di [references/glsl-to-agsl-cheatsheet.md](./references/glsl-to-agsl-cheatsheet.md). Inti transformasi wajib:

1. **Hapus header GLSL**: buang `#version 300 es`, `precision mediump float;`, `in vec2 v_objectUV;`, `out vec4 fragColor;`.
2. **Entrypoint AGSL**: ubah `void main()` menjadi `half4 main(float2 fragCoord)` yang mengembalikan warna **premultiplied alpha** `half4(color * opacity, opacity)`.
3. **Tipe vektor & matriks**: `vec2/3/4` -> `float2/3/4`, `mat2` -> `float2x2`, `ivec2` -> `int2`.
4. **Koordinat UV**: ganti `v_objectUV` dengan `float2 uv = fragCoord / max(u_resolution, float2(1.0));` (sesuaikan rasio aspek bila perlu agar bentuk tidak gepeng: `(fragCoord - 0.5 * u_resolution) / min(u_resolution.x, u_resolution.y)`).
5. **Loop statis**: Skia AGSL melarang loop dengan batas non-konstan; gunakan konstanta batas atas (mis. `const int MAX_COLORS = 4;`) lalu `if (i >= int(u_colorsCount)) break;`.
6. **Hindari `sampler2D u_noiseTexture` jika tidak perlu**: ganti `texture(u_noiseTexture, ...)` dengan fungsi prosedural murni dari `shader-utils.ts` (`hash21`, `valueNoise`, atau `snoise`) agar shader 100% zero-asset.
7. **Warna**: kirim warna linear/sRGB lewat `uniform float4 u_color0..3;` (atau `layout(color) uniform half4`) menggunakan `shader.setFloatUniform(...)` / `shader.setColorUniform(...)`.

## 3. Integrasi di Jetpack Compose & Android View (API 33+)

### Jetpack Compose
- Buat `RuntimeShader` di dalam `remember(shaderSource) { RuntimeShader(shaderSource) }` (JANGAN kompilasi ulang string AGSL di setiap recomposition).
- Gunakan `Modifier.drawWithCache { val brush = ShaderBrush(shader); onDrawBehind { ... drawRect(brush) } }` dan update `u_resolution` serta `u_time` di fase draw agar tidak memicu recomposition tree Compose.
- Drive `u_time` memakai `LaunchedEffect` + `withFrameNanos` (berhenti otomatis saat Composable meninggalkan komposisi atau lifecycle `PAUSED`).

### Android View (Java 11 / XML)
- Simpan instance `RuntimeShader` dan `Paint` sebagai field reusable (hindari alokasi di `onDraw()`).
- Atur `shader.setFloatUniform("u_resolution", getWidth(), getHeight())` di `onSizeChanged()` dan `u_time` lewat `ValueAnimator` / `Choreographer` yang wajib dihentikan di `onDetachedFromWindow()` atau `onPause()`.

## 4. Anggaran Performa, Baterai & Aksesibilitas

- **Hormati Reduced Motion**: jika `Settings.Global.ANIMATOR_DURATION_SCALE == 0f`, bekukan `u_time = 0f` (render frame statis yang indah tanpa loop animasi).
- **Pause saat background**: hentikan pembaruan `u_time` ketika Activity/Fragment masuk `onPause()` / `ON_STOP` (sejalan dengan 5 Prinsip Emas SANTAP).
- **Jaga keterbacaan teks**: gunakan opasitas overlay atau warna latar terkendali agar rasio kontras teks di atas permukaan shader tetap `>= 4.5:1`.
- **Dithering anti-banding**: tambahkan jitter halus (`colorBandingFix` dari `shader-utils.ts`) pada gradien gelap agar tidak muncul garis patah (color banding) di layar 8-bit OLED.

## Referensi Pendalaman
- [GLSL to AGSL Translation Cheatsheet & Paper Shader Recipes](./references/glsl-to-agsl-cheatsheet.md)
