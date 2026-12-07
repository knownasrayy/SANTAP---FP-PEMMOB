---
name: motion-primitives-android
description: >-
  Referensi kurva spring, rasio redaman, dan durasi mikro-interaksi Android
  (Jetpack Compose & XML Views DynamicAnimation) yang diekstrak dari
  ibelick/motion-primitives. Gunakan saat merancang transisi layar, animasi
  chip/toolbar, morphing dialog, angka bergeser, efek shimmer, atau stagger
  daftar agar terasa responsif dan natural.
---

# Motion Primitives for Android (Compose & Views)

> Sumber referensi: `https://github.com/ibelick/motion-primitives` (`components/core/*.tsx`).

## 1. Filosofi Gerakan (Discipline Over Fireworks)

- **Gerakan berbasis fisika (spring) untuk interaksi langsung**: transisi tab, chip terpilih, ekspansi toolbar, dialog morph, dan perubahan angka terasa lebih hidup dengan `spring` daripada durasi kaku karena dapat diinterupsi mulus di tengah jalan.
- **Durasi ketat (tween) hanya untuk fade/shimmer/state cepat**: dialog fade `200 ms`, transisi teks `250-300 ms`, shimmer memuat `1500-2000 ms`.
- **Satu fokus animasi per aksi**: hindari semua elemen memantul bersamaan. Batasi stagger daftar maksimal `30-50 ms` per item dan total waktu masuk `<= 450 ms`.

## 2. Rumus Konversi Fisika (`motion/react` -> Android Compose & `SpringForce`)

`ibelick/motion-primitives` mendefinisikan pegas memakai `{ stiffness, damping, mass }` atau `{ bounce, duration }`. Konversi eksak ke Android (`dampingRatio` & `stiffness`):

1. **Dari `{ stiffness, damping, mass }`**:
   - Rasio redaman: `dampingRatio = damping / (2 * sqrt(stiffness * mass))`
   - Kekakuan efektif (Android menormalisasi `mass = 1`): `androidStiffness = stiffness / mass`
2. **Dari `{ bounce, duration }`** (mis. `toolbar-dynamic`, `morphing-popover`):
   - `bounce = 0.0` -> `Spring.DampingRatioNoBouncy` (`1.0f`)
   - `bounce = 0.1` -> `0.85f` - `0.90f` (nyaris tanpa pantulan, sangat tajam & bersih)
   - `duration = 0.20s` -> `stiffness ~= 600f-800f` (cepat/snappy)
   - `duration = 0.25s-0.40s` -> `stiffness ~= 300f-450f` (medium-halus)

Tabel konversi lengkap setiap komponen upstream tersedia di [references/spring-and-timing-presets.md](./references/spring-and-timing-presets.md).

## 3. Ringkasan Preset Cepat untuk Android

| Kebutuhan Interaksi | Referensi Upstream | Jetpack Compose | Android XML View (`SpringForce` / Animator) |
|---|---|---|---|
| **Toolbar / Chip / Tab indicator** | `toolbar-dynamic` (`bounce: 0.1, 0.2s`) | `spring(dampingRatio = 0.88f, stiffness = 700f)` | `SpringForce` (`dampingRatio = 0.88f`, `stiffness = 700f`) |
| **Ekspansi kartu / Popover / Dialog** | `morphing-popover` (`bounce: 0.1, 0.4s`) | `spring(dampingRatio = 0.88f, stiffness = 350f)` | `SpringForce` (`dampingRatio = 0.88f`, `stiffness = 350f`) |
| **Angka skor AI / Lux / Suhu berganti** | `sliding-number` / `text-morph` (`k=280, c=18, m=0.3`) | `spring(dampingRatio = 0.98f, stiffness = 930f)` | `SpringForce` (`dampingRatio = 0.98f`, `stiffness = 930f`) |
| **Daftar kartu masuk (stagger)** | `animated-group` (`slide`/`blur-slide`) | `stagger = 40-60 ms`, `tween(260, FastOutSlowInEasing)` | `ViewPropertyAnimator`, `startDelay = index * 45L`, `260 ms` |
| **Dialog backdrop / modal cepat** | `dialog` (`easeOut, 0.2s`) | `tween(200, easing = FastOutSlowInEasing)` | `ObjectAnimator` alpha `200 ms`, `DecelerateInterpolator` |
| **Feedback tekan tombol / shake** | `animated-group` (`zoom`, `k=300, c=20`) | `spring(dampingRatio = 0.58f, stiffness = 300f)` | `SpringAnimation(SCALE_X/Y)` (`dampingRatio = 0.6f`, `stiffness = 300f`) |
| **Loading shimmer / AI thinking** | `text-shimmer` (`2s, linear`) | `infiniteRepeatable(tween(1800, easing = LinearEasing))` | `ValueAnimator` `1800 ms` `LinearInterpolator` (stop di `onPause`) |

## 4. Aturan Aksesibilitas & Lifecycle Android (Wajib)

1. **Hormati Reduced Motion**: baca `Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)`. Bila `0f`, ganti transisi gerak/stagger menjadi perpindahan instan atau crossfade minimal tanpa translasi.
2. **Hanya animasikan properti GPU-friendly**: prioritaskan `translationX/Y`, `scaleX/Y`, `rotation`, dan `alpha` (`Modifier.graphicsLayer` di Compose atau `ViewPropertyAnimator` di XML). Hindari menganimasikan `width`/`height`/`padding` mentah di `RecyclerView` yang memicu relayout tiap frame.
3. **Batalkan animasi saat keluar layar**: hentikan `ValueAnimator`/`SpringAnimation` di `onPause()` atau `onDestroyView()` agar tidak memicu callback pada View yang sudah `null`.
4. **Jangan blokir input pengguna**: animasi transisi harus interruptible; mengetuk tombol baru di tengah animasi harus langsung merespons tanpa menunggu animasi selesai.

## Referensi Pendalaman
- [Katalog Preset Spring & Durasi Lengkap (`ibelick/motion-primitives`)](./references/spring-and-timing-presets.md)
