# DESIGN.md — PUSATRACK (Android UI/UX Specification — v8 "Warm Boutique Coffee")

Dokumen panduan desain dan implementasi antarmuka **PUSATRACK (Pusa Coffee Inventory & Financial Tracking System)** untuk aplikasi Android berbasis **Kotlin, Views/XML, ViewBinding, dan Fragment** (Material Design 3, Light Mode, Portrait), mencakup seluruh **39 layar operasional (`L01–L39`)** yang diselaraskan dengan `PRD.md`.

---

## 1. Prinsip Desain & Identitas Visual (v8 — Warm Boutique Coffee)

* **Platform & Acuan Kanvas:** Android (Kotlin + Views/XML + Fragment, bukan Jetpack Compose), Material 3 (`Theme.Material3.Light.NoActionBar` identik untuk Light & Night agar selalu Light Mode), acuan desain `390×800 dp`.
* **Orientasi Layar:** Dikunci pada **Portrait** (`android:screenOrientation="portrait"`).
* **Gaya Visual v8 ("Warm Boutique Coffee"):**
  * **Kanvas hangat Alabaster (`#F9F8F4`):** Latar semua layar menggunakan putih hangat lembut (bukan putih steril `#FFFFFF`), sehingga kartu putih bersih (`#FFFFFF`) otomatis memiliki pemisahan visual yang rapi, tenang, dan nyaman dibaca di kedai kopi.
  * **Deep Forest Espresso Green (`#153D2C`):** Warna brand utama untuk tombol primer, chip aktif, tombol Kasir tengah, serta *hero card* bergradien halus (`#153D2C` → `#1E4E3A`) dan header Login/Profil (`#153D2C` → `#0F2C20`).
  * **Kartu Bersih Berbingkai Halus (`1dp` `#ECE9E2` + elevasi lembut `1.5dp–2dp`):** Menggantikan shadow tebal yang berat; memberi kesan modern, editorial, dan tetap ringan di GPU Android.
  * **Permukaan Tonal Hangat (`#F2F0EB`):** Untuk kolom isian, search bar berbentuk kapsul (*full-pill*), ikon menu cepat bundar (`56dp`), dan kontrol segmen (*segmented control*).
  * **Tipografi Modern Lokal (`Plus Jakarta Sans`):** Menggunakan 4 file `.ttf` lokal di `res/font/` (`Regular`, `Medium`, `SemiBold`, `Bold`) tanpa ketergantungan sertifikat downloadable font. Angka rupiah, stok, dan kode (`TRX-xxxx`, `PSN-xxx`) tampil tegas dan rata baca (*tabular/tnum* bila didukung).
  * **Disiplin Operasional:** Bebas elemen e-commerce konsumen (tidak ada wishlist, diskon promo, poin loyalty, atau ongkir). 100% fokus pada kecepatan kerja barista/kasir dan kejelasan angka.
* **Bahasa & Format Lokalisasi:**
  * Bahasa: **Bahasa Indonesia**.
  * Zona waktu: **WITA (`Asia/Makassar`)**.
  * Format tanggal: `Rab, 18 Nov 2026`.
  * Format mata uang: `Rp 360.000` (pemisah ribuan titik, tanpa desimal untuk tampilan umum).
* **Aksesibilitas Operasional & Keamanan Layar:**
  * Target sentuh minimum **`48dp` × `48dp`** untuk tombol, stepper, chip, dan item daftar.
  * Kontras teks tinggi (`#1A1F1C` di atas `#FFFFFF` dan `#F9F8F4`).
  * Seluruh form mendukung `windowSoftInputMode="adjustResize"`, `ScrollView`/`NestedScrollView` dengan `fillViewport="true"` dan `clipToPadding="false"`, serta *window insets* yang aman terhadap gesture bar dan keyboard (IME).

---

## 2. Design Tokens v8 (`android-app/app/src/main/res/values/`)

### 2.1 Palet Warna v8 (`res/values/colors.xml`)

```xml
<resources>
    <!-- Canvas & Surface — v8 Warm Boutique Coffee -->
    <color name="bg_canvas">#F9F8F4</color>               <!-- Latar kanvas utama (Warm Alabaster) -->
    <color name="bg_white">#FFFFFF</color>                <!-- Putih murni (teks di atas hijau, permukaan tombol/bar) -->
    <color name="surface_card">#FFFFFF</color>            <!-- Permukaan kartu putih bersih -->
    <color name="card_stroke">#ECE9E2</color>             <!-- Garis tepi kartu 1dp hangat -->
    <color name="surface_tonal">#F2F0EB</color>           <!-- Input tonal, search pill, tile ikon menu cepat -->
    <color name="outline_divider">#EBE8E1</color>         <!-- Hairline divider & track progress -->
    <color name="outline_muted">#D9D5CC</color>           <!-- Garis sekunder / dot timeline belum selesai -->
    <color name="scrim_dark">#8C0F1A14</color>            <!-- Backdrop modal -->

    <!-- Soft Shadow Tints -->
    <color name="shadow_card">#161A1F1C</color>           <!-- Elevasi kartu lembut (~8% alpha) -->
    <color name="shadow_primary">#33153D2C</color>        <!-- Bayangan lembut tombol utama & hero -->

    <!-- Typography / Neutral -->
    <color name="text_ink">#1A1F1C</color>                <!-- Teks utama (Warm Charcoal Ink) -->
    <color name="text_muted">#73716C</color>              <!-- Teks sekunder / sub-label -->
    <color name="text_chip_inactive">#5A5853</color>      <!-- Teks chip tidak terpilih -->
    <color name="text_hint">#A3A09A</color>               <!-- Placeholder input -->
    <color name="nav_inactive">#8A8882</color>            <!-- Ikon & label tab bottom nav tidak aktif -->

    <!-- Brand & Primary (Deep Forest Espresso Green) -->
    <color name="primary_forest">#153D2C</color>          <!-- Hijau forest utama -->
    <color name="primary_forest_light">#1E4E3A</color>    <!-- Highlight gradien hero card -->
    <color name="primary_forest_dark">#0F2C20</color>     <!-- Aksen gelap gradien Login & header profil -->
    <color name="primary_on_container">#0E2B20</color>
    <color name="primary_container">#E5EFE8</color>       <!-- Tombol sekunder / tonal hijau -->
    <color name="primary_surface_soft">#EDF4EF</color>    <!-- Banner info & badge Aman/Aktif -->
    <color name="primary_forest_soft_text">#CFE2D5</color><!-- Sub-teks lembut di atas kartu hijau -->

    <!-- Secondary (Warm Caramel — Menipis / Peringatan / Dalam Perjalanan) -->
    <color name="secondary_caramel">#C98A2E</color>
    <color name="secondary_text">#8A5A12</color>
    <color name="secondary_container">#FDF4E3</color>
    <color name="secondary_surface_soft">#FFFBF2</color>

    <!-- Tertiary (Muted Berry — Habis / Selisih / Nonaktif / Aksi Destruktif) -->
    <color name="tertiary_berry">#A9475A</color>
    <color name="tertiary_text">#8B2F40</color>
    <color name="tertiary_container">#FAE6E9</color>
</resources>
```

### 2.2 Tipografi (`res/font/` — Plus Jakarta Sans Lokal & Angka Presisi `tnum`)

Seluruh aplikasi dikunci menggunakan 4 berkas font lokal `.ttf` (*Plus Jakarta Sans*: `plus_jakarta_sans.ttf`, `plus_jakarta_sans_medium.ttf`, `plus_jakarta_sans_semibold.ttf`, `plus_jakarta_sans_bold.ttf`) melalui `Base.Theme.PusaTrack` (termasuk pemetaan atribut `textAppearance*` Material 3 untuk dialog/chip/tombol) serta helper `TextView.applyPusaFont(...)` di `UiExtensions.kt` untuk baris dinamis Kotlin — sehingga tidak ada teks yang jatuh ke font sistem (Roboto).

| Peran Tipografi (`styles.xml`) | Ukuran / Line-Height | Tracking | Weight & Fitur | Pemakaian |
| :--- | :--- | :--- | :--- | :--- |
| `TextAppearance.PusaTrack.Display` | `28sp` / `34sp` | `-0.02` | Bold + `tnum` | Total Penjualan Hari Ini, Estimasi Laba Bersih, Rata-rata Lead Time |
| `TextAppearance.PusaTrack.Headline` | `22sp` / `28sp` | `-0.015` | Bold | Judul halaman, sapaan `full_name` di Beranda, wordmark brand |
| `TextAppearance.PusaTrack.TitleMedium` | `16sp` / `22sp` | `-0.01` | SemiBold + `tnum` | Judul kartu, nama menu Kasir, judul dialog |
| `TextAppearance.PusaTrack.TitleSmall` | `14sp` / `20sp` | `0` | SemiBold + `tnum` | Sub-judul seksi, judul baris daftar, nominal ringkasan |
| `TextAppearance.PusaTrack.BodyMedium` | `14sp` / `21sp` | `+0.005` | Regular | Teks utama, deskripsi aktivitas, isi form |
| `TextAppearance.PusaTrack.BodySmall` | `12sp` / `18sp` | `+0.01` | Regular | Keterangan, tanggal/jam WITA, konversi satuan |
| `TextAppearance.PusaTrack.LabelLarge` | `14sp` / `18sp` | `+0.01` | SemiBold | Teks tombol pill utama & sekunder |
| `TextAppearance.PusaTrack.LabelMedium` | `12sp` / `16sp` | `+0.01` | Medium | Status chip, filter chip kapsul, sub-label |
| `TextAppearance.PusaTrack.LabelSmall` | `11sp` / `14sp` | `+0.015` | Medium | Badge notifikasi, label tab navigasi bawah |
| `TextAppearance.Pusa.Currency` | Dinamis | `-0.015` | Bold + `tnum` | Seluruh nominal Rupiah (`Rp ...`), HPP, laba, kembalian |
| `TextAppearance.Pusa.Metric` | Dinamis | `-0.01` | Bold + `tnum` | Jumlah & takaran stok, stepper Kasir/Opname, lead time, statistik |
| `TextAppearance.Pusa.Code` | Dinamis | `+0.02` | SemiBold + `tnum` | Kode transaksi (`TRX-xxxx`) & kode pesanan (`PSN-xxx`) |

> **Standar Tabular Numbers (`android:fontFeatureSettings="tnum"`):** Diterapkan menyeluruh pada seluruh `TextView` nominal Rupiah, jumlah/takaran stok, angka stepper Kasir/Opname, ringkasan statistik Beranda/Keuangan/Pesanan, badge notifikasi, serta kode `TRX-` / `PSN-` (baik di XML maupun baris dinamis Kotlin) agar kolom angka sejajar vertikal dan tidak bergoyang saat nilai berubah.

### 2.3 Standar Ikonografi (*Rounded Monoline* & Tint Dinamis)

Seluruh 33 ikon standar di `res/drawable/ic_*.xml` (di luar ilustrasi dekoratif `ic_deco_coffee_branch.xml` dan logo resmi PUSA Coffee) diseragamkan ke gaya **Rounded Monoline** ala Lucide / Material Symbols Rounded:

* **Grid & Geometri:** Kanvas `24dp × 24dp` (`viewportWidth="24"`, `viewportHeight="24"`), ketebalan garis seragam `strokeWidth="1.85dp–2.0dp"` (`1.85dp` untuk outline tab navigasi, `1.9dp–2.0dp` untuk ikon aksi/UI) dengan `strokeLineCap="round"` dan `strokeLineJoin="round"`.
* **Warna Dasar Netral & Tint Dinamis (`app:tint`):** Seluruh vector standar memakai warna dasar netral `#FF000000` (tanpa warna hardcoded di dalam vector) lalu diwarnai semantik di layout/style melalui `app:tint`:
  * `#153D2C` (`@color/primary_forest`) — ikon utama, aktif, menu operasional, info & sukses.
  * `#6E736D` (`@color/icon_secondary` / `@color/nav_inactive`) — ikon sekunder, input tidak fokus, metadata & tab tidak aktif.
  * `#B85D19` (`@color/warning_amber_icon`) / `#C89B54` — ikon peringatan stok menipis & perisai konfirmasi.
  * `#A9475A` (`@color/tertiary_berry`) — ikon error, hapus baris, & keluar.
  * `#FFFFFF` / `#F9F8F4` (`@color/bg_white` / `@color/bg_canvas`) — ikon di atas permukaan hijau forest gelap.
* **Selector Aktif vs Non-Aktif Bottom Navigation (`selector_nav_*.xml`):**
  * 5 tab utama (`Beranda`, `Inventori`, `Kasir`, `Pesanan`, `Riwayat`) memakai drawable selector `selector_nav_{tab}.xml` yang otomatis berganti ke varian **Filled / Solid** (`ic_nav_*_filled.xml`) saat `state_selected="true"` dan **Outline Rounded (`1.85dp`)** (`ic_nav_*.xml`) saat tidak aktif.
* **Skala Ukuran & Target Sentuh:** `24dp` untuk navigasi bawah & header (lonceng notifikasi, panah kembali), `20dp` untuk input field/tombol/chip, `18dp` untuk metadata kecil/chevron, dan `48dp` (`alpha="0.45"`) untuk *empty state* — dengan area sentuh tombol ikon tetap dijaga minimum **`48dp × 48dp`**.

### 2.4 Spasi, Radius & Elevasi (`res/values/dimens.xml`)

```xml
<resources>
    <!-- Spacing -->
    <dimen name="spacing_xs">4dp</dimen>
    <dimen name="spacing_sm">8dp</dimen>
    <dimen name="spacing_md">12dp</dimen>
    <dimen name="spacing_lg">16dp</dimen>
    <dimen name="spacing_screen">20dp</dimen>
    <dimen name="spacing_xl">24dp</dimen>
    <dimen name="spacing_2xl">32dp</dimen>

    <!-- Corner Radii -->
    <dimen name="radius_input">16dp</dimen>
    <dimen name="radius_tile">18dp</dimen>
    <dimen name="radius_card">20dp</dimen>
    <dimen name="radius_card_lg">24dp</dimen>
    <dimen name="radius_pill">999dp</dimen>
    <dimen name="radius_sheet_top">32dp</dimen>

    <!-- Elevation & Stroke (v8 Refined Warm Stone Border + Soft Lift) -->
    <dimen name="card_elevation">2dp</dimen>
    <dimen name="card_stroke_width">1dp</dimen>
    <dimen name="input_focus_stroke_width">1.6dp</dimen>

    <!-- Interactive Targets -->
    <dimen name="touch_target_min">48dp</dimen>
    <dimen name="back_button_size">48dp</dimen>
    <dimen name="bottom_nav_height">72dp</dimen>
    <dimen name="kasir_fab_size">60dp</dimen>
</resources>
```

---

## 3. Arsitektur Navigasi & Shell Aplikasi

### 3.1 Alur Masuk & Sesi

* **Belum Login → `L01` Login** (tanpa Bottom Navigation; status bar hijau forest gelap).
* **Sudah Login → `MainActivity`** memuat `NavHostFragment` di atas kanvas `#F9F8F4` dan **Bottom Navigation 5 Tab**.

### 3.2 Bottom Navigation (5 Tab Utama — v8)

Bar navigasi berlatar **putih murni (`#FFFFFF`)** dengan garis tepi atas tipis *hairline* `1dp` (`#EBE8E1`) dan *bottom window inset* aman untuk gesture bar Android modern. Tab aktif ditandai warna `#153D2C` disertai indikator pill halus di atas/belakang ikon.

| Posisi | Label Tab | Layar Root | Catatan Visual (v8) |
| :--- | :--- | :--- | :--- |
| 1 | **Beranda** | `L02` | Tab default setelah login |
| 2 | **Inventori** | `L10` | Daftar, pencarian kapsul & filter bahan baku |
| 3 (Tengah) | **Kasir** | `L03` | **Tombol bundar hijau forest (`#153D2C`) `60dp`**, cincin putih `4dp`, shadow hijau lembut & efek tekan mikro |
| 4 | **Pesanan** | `L17` | Lacak pesanan stok dengan timeline vertikal |
| 5 | **Riwayat** | `L07` | Activity History hanya-baca |

### 3.3 Akses Fitur Sekunder (dari Beranda `L02`)

* **Top Bar Beranda (v8):** Sapaan + `full_name` di kiri; di kanan terdapat tombol **Lonceng Notifikasi** bundar ber-badge (`L09`) dan **Avatar Inisial** bundar tonal (`#E5EFE8`, teks `#153D2C`) sebagai pintasan cepat ke `L33` Manajemen Akun.
* **Grid "Menu Lainnya" di Beranda (7 Menu, ikon bundar tonal `56dp`):**
  1. **Keuangan** → `L23` Rekap Keuangan
  2. **Laporan** → `L26` Laporan dan Ekspor
  3. **Pengeluaran** → `L24` Catat Pengeluaran
  4. **Produk** → `L29` Produk dan Resep
  5. **Cek Fisik** → `L15` Pemeriksaan Fisik (Stok Opname)
  6. **Akun** → `L33` Manajemen Akun
  7. **Keluar** → Dialog konfirmasi keluar, hapus sesi lokal, kembali ke `L01`

> **Aturan Visibilitas Bottom Nav:** Bottom Navigation hanya tampil pada 5 layar root (`L02`, `L03`, `L07`, `L10`, `L17`) dan keluar/masuk secara halus (`160ms` `translationY` + `alpha`). Pada semua layar detail, form, pembayaran, manajemen akun, dan ekspor, Bottom Navigation disembunyikan dan ditampilkan **tombol kembali bundar putih berbingkai tipis `#ECE9E2`**.

---

## 4. Pustaka Komponen Reusable (Views/XML — Gaya v8)

1. **Kartu Putih v8 (`Widget.PusaTrack.Card` & `.Large`)**
   * `cardBackgroundColor="@color/surface_card"` (`#FFFFFF`), `strokeWidth="1dp"`, `strokeColor="@color/card_stroke"` (`#ECE9E2`), `cardCornerRadius="20dp"` (atau `24dp` untuk `.Large`), `cardElevation="2dp"`, tint shadow lembut `#161A1F1C`.
2. **Hero Card Gradien Forest (`bg_hero_card.xml`)**
   * Sudut `24dp`, gradien diagonal halus `#153D2C` → `#1E4E3A`, bayangan lembut `#33153D2C`. Dipakai pada Ringkasan Penjualan (`L02`), Rata-rata Lead Time (`L17`), dan Estimasi Laba Bersih (`L23`).
3. **Kolom Isian Tonal & Search Bar Kapsul (`bg_input_tonal.xml`, `bg_search_pill.xml`)**
   * Keadaan normal: latar hangat `#F2F0EB` tanpa border keras (`16dp` untuk input form, `999dp` untuk search bar).
   * Keadaan fokus/aktif: latar `#FFFFFF` dengan cincin tipis `1.6dp` hijau forest `#153D2C`.
4. **Tombol Aksi (Pill & Bundar)**
   * **Tombol Utama (`Widget.PusaTrack.Button.Primary`):** Pill (`999dp`), tinggi `52dp–54dp`, latar `#153D2C`, teks `#FFFFFF`, ripple halus.
   * **Tombol Sekunder (`Widget.PusaTrack.Button.Secondary`):** Pill, latar tonal `#E5EFE8`, teks `#153D2C`, tanpa elevasi.
   * **Tombol Destruktif / Koreksi:** Pill, latar `#A9475A`, teks `#FFFFFF` (untuk *Sesuaikan Stok* `L16` dan *Nonaktifkan Akun* `L39`).
   * **Tombol Kembali (`Widget.PusaTrack.Button.Back`):** Bundar `44dp` putih `#FFFFFF` dengan stroke `1dp` `#ECE9E2`, elevasi lembut `2dp`, dan ripple hijau lembut.
5. **Chip Filter Kapsul & Segmented Control**
   * State **terpilih:** kapsul (`999dp`) hijau forest `#153D2C`, teks putih.
   * State **tidak terpilih:** kapsul putih/tonal hangat (`#FFFFFF` + stroke `#ECE9E2` atau `#F2F0EB`), teks `#5A5853`.
6. **Ikon Menu Cepat Bundar (`bg_menu_icon_circle.xml`)**
   * Lingkaran `56dp` berlatar hangat `#F2F0EB` (atau `#FAE6E9` untuk aksi Keluar) dengan efek ripple untuk grid "Menu lainnya" di Beranda.
7. **Quantity Stepper & Status Chip**
   * Tombol `−` / `+` dengan area sentuh ≥ `48dp` pada Kasir (`L03`), Pemeriksaan Fisik (`L15`), dan Buat Pesanan (`L19`).
   * Status Chip kapsul: **Aman / Sesuai / Selesai / Aktif** (`#EDF4EF` / `#153D2C`), **Menipis / Dalam Perjalanan** (`#FDF4E3` / `#8A5A12`), **Habis / Selisih / Nonaktif** (`#FAE6E9` / `#8B2F40`).
8. **Dialog Konfirmasi ("Periksa Kembali" & Keamanan)**
   * Sudut `28dp` (`bg_dialog_rounded.xml`), animasi skala+fade ringan (`180ms`) melalui `MotionHelper.applyDialogAnimation(dialog)`:
     * `L05` Konfirmasi Transaksi (shield kuning/amber, terkunci permanen).
     * `L16` Sesuaikan Stok (peringatan berry, daftar selisih dari → menjadi, tombol berry).
     * `L20` Periksa Pesanan (rincian + total + catatan stok bertambah saat penerimaan).
     * `L25` Periksa Pengeluaran (metode, waktu, baris, total, catatan terkunci).
     * `L38` Verifikasi Password (konfirmasi password karyawan aktif sebelum aksi sensitif akun).
     * `L39` Nonaktifkan Akun (peringatan akun tidak bisa login, riwayat tetap tersimpan).
9. **State Views Wajib di Setiap Fragment**
   * **Loading:** Indikator asinkron tanpa membekukan UI.
   * **Empty State:** Kartu tonal lembut dengan pesan jelas dan saran tindakan.
   * **Error State:** Banner berry lembut dengan pesan galat dan opsi coba lagi.

---

## 5. Spesifikasi Animasi, Material 3 Motion & Rendering (v8.1 — 60–120 FPS)

Untuk menjaga performa *frame pacing* 60–120 FPS tanpa *stutter* maupun *overdraw*, PUSATRACK v8.1 memisahkan lapisan background dari konten Fragment melalui **Background Hoisting** dan memakai **Material 3 Motion** native (`com.google.android.material.transition`) yang otomatis menghormati skala animasi sistem Android.

### 5.1 Arsitektur Background Hoisting (`MainActivity` + `activity_main.xml`)

* Dua lapisan `<ImageView>` statis (`ivBgWave` → `@drawable/bg_canvas_wave`, `ivBgBotanical` → `@drawable/bg_canvas_botanical`) diangkat (*hoisted*) tepat di belakang `NavHostFragment` di `MainActivity` dengan `android:background="@color/bg_canvas"` pada root agar tidak pernah terjadi kedipan putih.
* Seluruh layout Fragment (`L02–L39`) menggunakan root transparan (`@android:color/transparent`) tanpa menduplikasi `<ImageView>` background, dan wajib memasang `android:transitionGroup="true"` agar Material Transition menggerakkan satu halaman secara utuh. (`L01 Login` tetap membawa background kopinya sendiri `@drawable/bg_login_coffee` sementara kedua layer hoisted disembunyikan.)
* `MainActivity` memantau `addOnDestinationChangedListener`:
  * **Perpindahan dalam kelompok tema yang sama** (mis. `Beranda → Kasir → Pembayaran` pada *Wave*, atau `Inventori → Detail Bahan → Tambah Stok` pada *Botanical*): background **tidak dianimasikan ulang** sehingga tetap diam mantap tanpa *overdraw*.
  * **Perpindahan lintas kelompok** (*Wave ↔ Botanical* atau *Login ↔ Beranda*): *cross-fade* halus `220ms` memakai `FastOutSlowInInterpolator`.
* `statusBarScrim` di `MainActivity` menyinkronkan warna status bar gelap (`#153D2C`) pada layar ber-header gelap (`L01 Login`, `L34 Detail Akun`) secara mulus hingga Android API 35+ (*edge-to-edge*).

### 5.2 Pemetaan Material 3 Motion (`utils/MotionHelper.kt`)

Atribut animasi XML lama di `nav_graph.xml` dan `NavOptions` perpindahan tab **sengaja dikosongkan** agar tidak terjadi *double-animation* dengan Material Transitions.

| Jenis Transisi | Helper di `MotionHelper.kt` | Durasi & Pola Gerak | Layar Penerima |
| :--- | :--- | :--- | :--- |
| **Ganti Tab & Sesi** | `Fragment.setupTabTransition()` (`MaterialFadeThrough`) | Enter/Reenter `220ms`, Exit/Return `180ms` | `Login`, `Beranda`, `Inventori`, `Kasir`, `Pesanan`, `Riwayat` |
| **Alur Bertahap & List → Detail** | `Fragment.setupAxisXTransition()` (`MaterialSharedAxis.X`) | Enter `260ms`, Return/Exit `220ms`, Reenter `240ms` | `Pembayaran`, `Transaksi Berhasil`, `Detail Transaksi`, `Notifikasi`, `Detail Bahan`, `Pesanan Dibuat`, `WhatsApp`, `Rekap Keuangan`, `Laporan`, `Produk`, `Detail Resep`, `Manajemen Akun`, `Detail Akun` |
| **Form & Layar Input** | `Fragment.setupAxisYTransition()` (`MaterialSharedAxis.Y`) | Enter `260ms`, Return/Exit `210ms`, Reenter `240ms` | `Tambah/Edit Bahan`, `Tambah Stok`, `Pemeriksaan Fisik`, `Buat Pesanan`, `Terima Pesanan`, `Catat Pengeluaran`, `Tambah/Edit Produk & Resep`, `Tambah/Edit Akun`, `Reset Password` |
| **Dialog Konfirmasi (`L05`, `L16`, `L20`, `L25`, `L38`, `L39`)** | `MotionHelper.applyDialogAnimation` (`PusaDialogAnimation`) | Enter `180ms`, Exit `150ms` (`scale 0.95 ↔ 1.0` + `alpha`) | Seluruh `DialogFragment` konfirmasi & keamanan |
| **Bottom Navigation Show/Hide** | `MainActivity.kt` (`FastOutSlowInInterpolator`) | `200ms` (`translationY` + `alpha`, `animate().cancel()` anti-flicker) | Transisi masuk/keluar 5 tab root |

### 5.3 Standar Subtle Haptics (`View.performLightHaptic()`)

* Menggunakan `HapticFeedbackConstants.CLOCK_TICK` (dengan fallback aman `VIRTUAL_KEY`) tanpa memerlukan izin sistem tambahan.
* Diterapkan secara terukur pada interaksi frekuensi tinggi dan keputusan penting: perpindahan tab Bottom Navigation, tombol stepper `+`/`−` dan kartu menu di Kasir/Opname/Pesanan, pilihan metode bayar & nominal cepat di Pembayaran, chip filter utama (Inventori, Riwayat, Keuangan, Laporan, Akun), serta tombol konfirmasi/simpan utama.
* `RecyclerView` dengan tinggi tetap terhadap parent (`rvIngredients`, `rvHistory`, `rvNotifications`, `rvProducts`, `rvAccounts`) menggunakan `setHasFixedSize(true)` untuk mengurangi *re-layout pass* saat scroll.

---

## 6. Spesifikasi 39 Layar (`L01–L39`)

### Modul M1 & M2 — Autentikasi & Beranda (`L01–L02`)

* **`L01` Login:** Latar penuh `@drawable/bg_login_coffee` (biji kopi panggang & uap hangat) + scrim gradien gelap lembut; logo bundar resmi **PUSA Coffee** (`@drawable/logo_pusa_coffee` via `ShapeableImageView` ber-stroke cream `2.5dp`); komposisi berlapis berupa sheet bawah melengkung krem alabaster (`#F9F8F4`, `32dp`) dengan kartu form melayang (`#FCFBF7`, `26dp`, elevasi `8dp`, aksen daun kopi vektor tipis), input kapsul tonal `username` & `password` (toggle lihat/sembunyi), tombol pill hijau **Masuk**, dan teks bantuan di area footer. Pesan error wajib generik.
* **`L02` Beranda:** Latar statis `@drawable/bg_canvas_wave`; header bersih dengan sapaan + `full_name`, tombol lonceng notifikasi ber-badge (`L09`), dan avatar inisial bundar pintasan ke `L33`; kartu hero gradien forest **Ringkasan Hari Ini** (total Rp besar, jumlah transaksi, rincian Tunai & QRIS, tombol pill putih **Buka Kasir**); banner peringatan stok menipis bernuansa caramel hangat + tombol **Lihat**; grid 2×2 kartu ringkasan berbingkai tipis (**Pengeluaran Hari Ini**, **Transaksi Terakhir**, **Perlu Distok**, **Pesanan Berjalan**); grid **Menu Lainnya** berikon bundar tonal `56dp` (Keuangan, Laporan, Pengeluaran, Produk, Cek Fisik, **Akun**, Keluar).

### Modul M3 — Kasir / Penjualan (`L03–L06`)

* **`L03` Kasir:** Kartu menu modern (contoh: **Kopi Susu** & **Strawberry**, `Rp 10.000`) dengan wadah ikon hangat membulat, harga hijau tegas, dan lencana jumlah bundar hijau. Tap kartu menambah qty + stepper `+/−` pada kartu keranjang **Pesanan saat ini** dengan total item, total Rp, dan tombol pill **Lanjut Bayar**.
* **`L04` Pembayaran:** Segmented control **Tunai / QRIS** (terpilih = hijau penuh). Untuk Tunai: input uang diterima, chip nominal cepat, pratinjau kembalian otomatis. Untuk QRIS: catat manual sesuai nominal. Tombol **Periksa & Konfirmasi**.
* **`L05` Dialog Konfirmasi Transaksi:** Ikon perisai amber, ringkasan item, total, metode, uang diterima, kembalian, peringatan transaksi terkunci permanen, tombol **Ya, Konfirmasi Transaksi** dan **Kembali dan periksa lagi**.
* **`L06` Transaksi Berhasil:** Ikon sukses, kode `TRX-xxxx`, total & metode, daftar **Stok bahan berkurang otomatis** (terpakai & sisa), keterangan transaksi terkunci, tombol **Transaksi Baru** dan **Lihat Detail Transaksi**.

### Modul M4 & M5 — Riwayat & Notifikasi (`L07–L09`)

* **`L07` Riwayat (Activity History):** Banner *"Hanya baca: catatan tidak bisa diubah atau dihapus"*; chip filter kapsul (**Semua**, **Penjualan**, **Stok**, **Pesanan**, **Biaya**), filter tanggal/pengguna, sorting terbaru di atas, pagination. Item penjualan bisa diketuk → `L08`. Tanpa tombol ubah/hapus.
* **`L08` Detail Transaksi:** Hanya-baca. Menampilkan kode `TRX-xxxx`, waktu WITA, karyawan, daftar pesanan, total, metode, diterima, kembalian, rincian bahan terpakai sesuai resep, catatan terkunci.
* **`L09` Notifikasi:** Daftar peringatan stok menipis (sisa & batas minimum) serta status pesanan; tombol **Tandai dibaca**; siap integrasi push notification FCM.

### Modul M6 — Inventori & Pemeriksaan Fisik (`L10–L16`)

* **`L10` Inventori:** Search bar kapsul penuh + chip filter kapsul **Semua / Aman / Menipis / Habis** dengan jumlah; kartu bahan menampilkan foto/thumbnail membulat `16dp`, nama, stok fisik, status chip, bilah progres tipis membulat (`6dp`) + penanda batas minimum; FAB **Tambah Bahan** → `L13`.
* **`L11` Detail Bahan:** Foto bahan membulat, stok saat ini, harga kemasan & per satuan, batas minimum, jenis pengadaan, riwayat pergerakan stok, tombol **Edit** (`L14`) dan **Tambah Stok** (`L12`, untuk bahan *Beli langsung*). **Tidak ada tombol Kurangi Stok di layar ini.**
* **`L12` Tambah Stok (Beli Langsung):** Tempat beli (opsional), tanggal & jam, jumlah kemasan, harga per kemasan, pratinjau pertambahan stok & stok jadi, catatan tidak dihitung sebagai pengeluaran (memperbarui harga bahan/HPP).
* **`L13` Tambah Bahan:** Picker foto (kamera/galeri), nama, satuan pembelian, satuan penggunaan, isi per kemasan, harga kemasan, **batas minimum dalam satuan pembelian** (dengan konversi `ml`/`g` di bawahnya), cara pengadaan (*Dipasok pusat* / *Beli langsung*), stok awal + pratinjau konversi.
* **`L14` Edit Bahan:** Mengubah atribut bahan tanpa mengubah stok (keterangan: gunakan *Tambah Stok* atau *Pemeriksaan Fisik*).
* **`L15` Pemeriksaan Fisik (Satu-satunya jalan mengurangi stok manual):** Per bahan tampil stok sistem, stepper hitung **kemasan utuh** + toggle **"Ada kemasan terbuka?"** (tanpa input ml/gram manual), badge **Sesuai / Selisih** otomatis, alasan (default *"Selisih pemeriksaan fisik"*) & deskripsi opsional.
* **`L16` Dialog Sesuaikan Stok:** Daftar bahan yang selisih saja (dari → menjadi, selisih), alasan, peringatan permanen, tombol pill berry **Sesuaikan Stok** + **Kembali**.

### Modul M7 — Pesanan Stok & Lead Time (`L17–L22`)

* **`L17` Lacak Pesanan Stok (Layout Timeline Vertikal):**
  * Header/notifikasi tetap di atas.
  * Kartu hero gradien forest **Rata-rata Lead Time** (Rata-rata, Tercepat, Terlama dari pesanan diterima).
  * Kartu **Sedang Dalam Perjalanan** (`PSN-xxx`) memakai **timeline vertikal** (*Dipesan → Dalam perjalanan → Diterima*) dengan titik status tegas dan ikon status di sisi kanan, lama berjalan dibanding rata-rata, dan tombol **Konfirmasi Penerimaan** (`L18`).
  * Seksi **Riwayat Terbaru** (kode, tanggal terima, lead time).
  * Tombol **Buat Pesanan** (`L19`) tetap di kanan bawah.
* **`L18` Konfirmasi Penerimaan:** Detail `PSN-xxx`, picker tanggal & jam terima (tidak boleh < tanggal pesan), durasi pengiriman otomatis, checkbox wajib kesesuaian, tombol **Konfirmasi Barang Sampai**.
* **`L19` Buat Pesanan:** Khusus bahan yang **dipasok pusat** (Bubuk Kopi, Bubuk Strawberry, Cup). Pemasok default *"Pusat Pusa Coffee"*, tanggal/jam pesan, stepper jumlah kemasan + **Tambah Bahan**, estimasi total, tombol **Periksa & Simpan**.
* **`L20` Dialog Periksa Pesanan:** Rincian item, harga kemasan, total, catatan stok bertambah setelah dikonfirmasi terima, tombol **Ya, Simpan Pesanan**.
* **`L21` Pesanan Dibuat:** Layar sukses `PSN-xxx`, tombol **Kirim ke WhatsApp** (`L22`) dan **Nanti Saja**.
* **`L22` Pesan WhatsApp:** Kartu pratinjau bergaya *chat bubble* hangat untuk teks template pesanan otomatis (**tanpa harga**), tombol **Kirim lewat WhatsApp** lewat Android Intent (fallback chooser bila WA tidak terpasang).

### Modul M8, M9 & M10 — Pengeluaran, Rekap Keuangan & Laporan (`L23–L28`)

* **`L23` Rekap Keuangan:** Segmented control **Harian / Mingguan / Bulanan**; kartu hero gradien forest **Estimasi Laba Bersih** (nominal + %); grafik batang membulat penjualan per periode (rata-rata & tertinggi); rincian Penjualan, HPP, Laba Kotor, Pengeluaran Operasional; rincian metode bayar (Tunai vs QRIS); informasi Saldo Kas Awal & perubahan kas terpisah dari laba; FAB **Pengeluaran** (`L24`).
* **`L24` Catat Pengeluaran:** Segmented metode bayar **Tunai / QRIS** (satu metode per catatan), tanggal & jam, beberapa baris sekaligus (dropdown kategori, nominal Rp, keterangan opsional) + tombol **Tambah Baris**, total otomatis, tombol **Periksa & Simpan**.
* **`L25` Dialog Konfirmasi Pengeluaran:** Metode, waktu, rincian baris, total, peringatan catatan terkunci, tombol **Ya, Simpan Pengeluaran**.
* **`L26` Laporan dan Ekspor:** Pilihan periode (**Hari ini / 7 hari / Bulan ini / Kustom**) + rentang tanggal; checklist 8 pilihan sheet (bawaan tercentang: *Penjualan produk*, *Penggunaan bahan baku*, *Lead time pengadaan*, *Rekap keuangan*); tombol **Buat Laporan (.xlsx)**.
* **`L27` Ekspor Selesai:** Bottom sheet dengan info nama file (`Laporan_PUSATRACK_...xlsx`), jumlah sheet, ukuran file, tombol **Simpan** dan **Bagikan** (`L28`).
* **`L28` Android Sharesheet:** Intent `ACTION_SEND` menggunakan `FileProvider` untuk berbagi `.xlsx` ke WhatsApp, Gmail, Drive, dll.

### Modul M11 — Produk & Resep (`L29–L32`)

* **`L29` Produk dan Resep:** Daftar kartu produk (nama, harga jual, perkiraan HPP, margin Rp & %, status aktif); FAB **Tambah Produk** (`L32`). Ketuk baris → `L30`.
  * *Data uji acuan:* **Kopi Susu** (`18 g` bubuk kopi + `150 ml` susu + `1` cup → HPP `Rp 5.676`); **Strawberry** (`15 g` bubuk strawberry + `150 ml` susu + `1` cup → HPP `Rp 6.066`).
* **`L30` Detail Resep (Hanya Baca):** Harga jual, perkiraan HPP, margin, status aktif, komposisi bahan per 1 porsi (read-only), tombol **Edit Resep** (`L31`).
* **`L31` Edit Resep:** Ubah nama, harga jual, switch **Aktif**, tambah/ubah/hapus komposisi bahan; pratinjau HPP & margin berubah real-time; tombol **Simpan Perubahan**.
* **`L32` Tambah Produk:** Form produk baru + komposisi resep (tanpa bahan = HPP `Rp 0`), tombol **Simpan Produk**.

### Modul M12 — Manajemen Akun (`L33–L39`)

> Akses dari **Beranda (`L02`) → Avatar Inisial / Menu Lainnya → Akun**. Seluruh karyawan memiliki akses setara sesuai keputusan PRD, dengan verifikasi password untuk aksi sensitif.

* **`L33` Manajemen Akun:** Search bar kapsul + filter **Semua / Aktif / Nonaktif**, daftar akun karyawan (`full_name`, `@username`, badge status **Aktif / Nonaktif**), ringkasan jumlah akun, FAB **Tambah Akun** (`L36`). Ketuk baris akun → `L34`.
* **`L34` Detail Akun (v8 Header Profil Melengkung):** Header hijau forest bergradien halus dengan lengkungan bawah, avatar inisial besar di tengah, nama lengkap & `@username` putih bersih, badge status, kartu informasi akun (`created_at`, status), serta kartu/tombol aksi **Edit Akun** (`L35`), **Reset Password** (`L37`), dan **Nonaktifkan / Aktifkan Akun** (`L39`).
* **`L35` Edit Akun:** Form ubah `full_name` dan/atau `username` dengan kolom tonal, tombol pill hijau **Simpan Perubahan**.
* **`L36` Tambah Akun:** Form akun baru (`full_name`, `username`, `password` awal + konfirmasi password dengan toggle lihat/sembunyi), tombol pill hijau **Simpan Akun**.
* **`L37` Reset Password:** Form atur ulang password baru + konfirmasi password untuk akun terpilih; memicu `L38` Dialog Verifikasi Password sebelum disimpan.
* **`L38` Dialog Verifikasi Password:** Meminta karyawan aktif memasukkan password-nya sendiri sebelum mengeksekusi aksi sensitif (reset password / nonaktifkan akun). Tombol: **Verifikasi & Lanjutkan** (hijau) dan **Batal** (tonal).
* **`L39` Dialog Nonaktifkan Akun:** Peringatan akun nonaktif tidak dapat login namun riwayat tetap tersimpan. Tombol: **Ya, Nonaktifkan** (berry) dan **Batal** (tonal).

---

## 7. Panduan Implementasi Android, Aset Branding & Integrasi Intent

* **Aset Branding Resmi (`res/drawable-nodpi/`):**
  * `logo_pusa_coffee.webp` — Logo bundar resmi PUSA Coffee pada layar `Splash` & `L01 Login` (dibingkai lingkaran `ShapeableImageView` + `MaterialCardView` ber-stroke cream `#F9F8F4`).
  * `bg_login_coffee.webp` — Latar khusus `L01 Login` (`ImageView` statis `centerCrop` + scrim gelap tipis di belakang kartu form melayang & sheet bawah melengkung).
  * `bg_canvas_wave.webp` — Latar kanvas statis untuk kelompok **Dashboard, Kasir, Riwayat, Notifikasi & Keuangan** (`L02–L09`, `L23–L28`).
  * `bg_canvas_botanical.webp` — Latar kanvas statis untuk kelompok **Inventori, Pesanan Stok, Produk & Resep, serta Manajemen Akun** (`L10–L22`, `L29–L39`).
  * Seluruh background di-**hoist** ke dua `<ImageView>` statis (`ivBgWave` & `ivBgBotanical`) di `MainActivity` (`match_parent × match_parent`, `scaleType="centerCrop"`, `importantForAccessibility="no"`), sementara root semua layar Fragment (`L02–L39`) transparan dengan `android:transitionGroup="true"` agar transisi 60–120 FPS tanpa overdraw.
* **Font Lokal & Ikon:** Gunakan 4 berkas `.ttf` *Plus Jakarta Sans* di `res/font/` dan *Vector Drawable* Material Rounded agar tajam dan ringan.
* **Kartu v8:** `MaterialCardView` dengan `style="@style/Widget.PusaTrack.Card"` (`cardBackgroundColor="@color/surface_card"`, `strokeWidth="1dp"`, `strokeColor="@color/card_stroke"`, `cardElevation="2dp"`).
* **Animasi & Utilitas:** Gunakan `MotionHelper` (`navigatePush`, `navigateFade`, `applyDialogAnimation`, `attachPressScale`) serta `<action>` di `res/navigation/nav_graph.xml` untuk konsistensi gerak di semua 39 layar.
* **Foto Bahan (`L10–L14`):** `ActivityResultContracts.TakePicture` (dengan `FileProvider`) dan `ActivityResultContracts.PickVisualMedia`; muat gambar menggunakan **Coil**.
* **WhatsApp Intent (`L22`):** `Intent.ACTION_SEND` bertarget `com.whatsapp` dengan fallback `Intent.createChooser` bila WhatsApp tidak terpasang.
* **Ekspor & Sharesheet (`L27–L28`):** Hasilkan `.xlsx` melalui `XlsxReportGenerator` ke cache aplikasi, lalu bagikan melalui `FileProvider` (`res/xml/file_paths.xml`) ke Android Sharesheet.
