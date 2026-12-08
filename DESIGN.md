# DESIGN.md — PUSATRACK (Android UI/UX Specification — v8 "Warm Boutique Coffee")

Dokumen panduan desain dan implementasi antarmuka **PUSATRACK (Pusa Coffee Inventory & Financial Tracking System)** untuk aplikasi Android berbasis **Kotlin, Views/XML, ViewBinding, dan Fragment** (Material Design 3, Light Mode, Portrait), mencakup seluruh **39 layar operasional (`L01–L39`)** yang diselaraskan dengan `PRD.md`.

---

## 1. Prinsip Desain & Identitas Visual (v8 — Warm Boutique Coffee)

* **Platform & Acuan Kanvas:** Android (Kotlin + Views/XML + Fragment, bukan Jetpack Compose), Material 3 (`Theme.Material3.Light.NoActionBar` identik untuk Light & Night agar selalu Light Mode), acuan desain `390×800 dp`.
* **Orientasi Layar:** Dikunci pada **Portrait** (`android:screenOrientation="portrait"`).
* **Gaya Visual v8 ("Warm Boutique Coffee"):**
  * **Kanvas hangat Alabaster (`#F9F8F4`):** Latar semua layar menggunakan putih hangat lembut (bukan putih steril `#FFFFFF`), sehingga kartu putih bersih (`#FFFFFF`) otomatis memiliki pemisahan visual yang rapi, tenang, dan nyaman dibaca di kedai kopi.
  * **Deep Forest Espresso Green (`#153D2C`):** Warna brand utama untuk tombol primer, chip aktif, tombol Kasir tengah, serta *hero card* bergradien halus (`#153D2C` → `#1E4E3A`) dan header Login/Profil (`#153D2C` → `#0F2C20`).
  * **Kartu Bersih Berbingkai Tegas (`1.2dp` `#D5CCB9` + elevasi `3dp`):** Kartu putih 100% solid (`#FFFFFF`) dengan border Warm Sand `#D5CCB9` dan bayangan lembut bernuansa forest (`#26153D2C`), tampil tegas di atas kanvas *Wave* & *Botanical* sambil tetap ringan di GPU Android.
  * **Aksen Semantik Solid 6 Keluarga (*Rich Boutique Solid Accents*):** Pintasan menu, ikon metrik, kartu produk/kasir, inisial inventori, dan lencana status memakai 6 keluarga warna 100% solid (*Sage, Latte, Honey, Terracotta, Pine-Teal, Rose*) yang harmonis dengan nuansa kedai kopi tanpa terasa pucat atau mencolok berlebihan.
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

### 2.1 Palet Warna, 3-Layer Surface System & 6-Family Solid Accents (`res/values/colors.xml`)

Untuk menjaga keterbacaan optimal dan diferensiasi visual yang tegas di atas background hoisted *Wave* & *Botanical*, PUSATRACK v8.3 menerapkan **3-Layer Surface System** dan **6-Family Semantic Boutique Solid Accents** berbasis warna 100% solid (*opaque*):

| Lapisan Permukaan | Token Warna | Nilai Hex | Pemakaian |
| :--- | :--- | :--- | :--- |
| **Layer 0 — Canvas** | `bg_canvas` | `#F9F8F4` | Kanvas hangat Alabaster + background statis *Wave* / *Botanical* di `MainActivity` |
| **Layer 1 — Elevated Solid Surface** | `surface_card` / `bg_surface` | `#FFFFFF` (100% solid) | Seluruh kartu utama (`Widget.PusaTrack.Card` / `Widget.Pusa.Card`), border `1.2dp` `stroke_card` (`#D5CCB9` Warm Sand), elevasi `3dp`, tint bayangan hangat `shadow_card_tint` (`#26153D2C`), chip tidak aktif (`#3A423D`), dan sticky bottom bar (`surface_bottom_bar` + garis atas `1dp` `#D5CCB9`) |
| **Layer 1b — Solid Input & Search** | `surface_input` + `stroke_input` | `#FFFFFF` + `#CCC2AE` (`1dp`) | Seluruh *search bar* kapsul, kolom input form, picker tanggal, kotak foto opsional, dan tombol stepper `−` (fokus: border `1.5dp` `#153D2C`) |
| **Layer 2 — Nested Sub-Surface** | `surface_nested` / `surface_sage_tint` | `#F4F1EA` / `#EBF2EE` | Kotak bersarang di dalam kartu putih `#FFFFFF`: kotak rincian item pesanan, sub-area tonal, serta input kapsul di dalam kartu putih Login (`#F4F1EA` + `#D5CCB9`) |
| **Semantic Solid Banners** | `surface_warning` / `surface_info` | `#FFF8EB` (`#E6C27A`) / `#EEF5F0` (`#C5DACD`) | Banner peringatan stok menipis & banner info ("Hanya baca", stok otomatis) 100% solid berbingkai `1dp` |

> **Aturan Opasitas Kartu & Tombol:** Kartu aktif maupun non-aktif **tidak pernah** menggunakan `alpha < 1.0` pada root `MaterialCardView` agar motif kanvas di belakang tidak tembus (kartu Kasir terpilih tetap `#FFFFFF` dengan border `#153D2C` `1.5dp`); tombol CTA non-aktif (mis. *Lanjut Bayar* saat keranjang kosong) memakai warna solid netral `btn_disabled_bg` (`#C5CDC8`, `alpha = 1.0`).

#### 2.1b Palet 6 Keluarga Aksen Semantik Solid (*Rich Boutique Solid Accents* — v8.3)

Seluruh tombol pintasan, badge ikon, kotak inisial bahan, pill harga, dan lencana status memakai pasangan **Latar Solid (`_bg`) + Stroke (`_stroke`, `1dp–1.2dp`) + Tinta/Ikon (`_ink`)** berikut:

| Keluarga Aksen | Latar Solid (`_bg`) | Border (`_stroke`) | Ikon & Teks (`_ink`) | Pemakaian Utama di PUSATRACK |
| :--- | :--- | :--- | :--- | :--- |
| **1. Sage** *(Keuangan / Penjualan / Aman)* | `#E3F0E8` | `#BDD6C7` | `#153D2C` | Menu **Keuangan**, metrik **Transaksi Terakhir**, pill harga Kasir (`bg_price_pill_sage`), status **Aman / Selesai / Aktif / Penjualan**, pill aktif Bottom Nav (`#DCECE3`) |
| **1b. Forest-Sage** *(Akun & Karyawan)* | `#E6EFEA` | `#C0D7C9` | `#1F543D` | Menu **Akun** (`L33`), avatar profil karyawan |
| **2. Latte / Espresso** *(Produk & Menu Kopi)* | `#F5ECE0` | `#DECBB1` | `#6B4226` / `#5C3A21` | Menu **Produk**, tile ikon menu **Kasir (`L03`)** & **Produk (`L29`)**, kotak inisial **Inventori status Aman (`L10`)** |
| **3. Honey / Amber** *(Cek Fisik / Menipis)* | `#FDF2DA` | `#E6C98E` | `#9A6210` | Menu **Cek Fisik**, metrik **Perlu Distok** (ikon + angka `#9A6210`), kotak inisial & status **Menipis (`L10`)**, riwayat **Stok (`L07`)** |
| **4. Terracotta** *(Pengeluaran / Biaya)* | `#FCECE6` | `#E8C2B5` | `#A6442A` | Menu **Pengeluaran**, metrik **Pengeluaran Hari Ini**, riwayat **Biaya / Pengeluaran (`L07`)** |
| **5. Pine-Teal** *(Laporan / Pesanan)* | `#E4F0F2` | `#BCD5DA` | `#1E5460` | Menu **Laporan**, metrik **Pesanan Berjalan**, ikon pengiriman kartu **Pesanan Aktif (`L17`)**, riwayat **Pesanan (`L07`)** |
| **6. Rose** *(Keluar / Habis / Nonaktif)* | `#FCEBEB` | `#EBC2C2` | `#B33838` | Menu **Keluar**, kotak inisial & status **Habis (`L10`)**, lencana **Nonaktif** (`L29`, `L33`), status **Selisih** (`L15`) |

```xml
<resources>
    <!-- 3-Layer Surface System — v8.3 Rich Boutique Solid Accents -->
    <color name="bg_canvas">#F9F8F4</color>               <!-- Layer 0: Warm Alabaster -->
    <color name="surface_card">#FFFFFF</color>            <!-- Layer 1: Kartu 100% solid -->
    <color name="surface_bottom_bar">#FFFFFF</color>      <!-- Bottom bar solid + garis atas #D5CCB9 -->
    <color name="stroke_card">#D5CCB9</color>             <!-- Border kartu Warm Sand 1.2dp (card_stroke / border_subtle / outline_divider) -->
    <color name="surface_input">#FFFFFF</color>           <!-- Layer 1b: Input & search bar solid -->
    <color name="stroke_input">#CCC2AE</color>            <!-- Border input & search bar 1dp -->
    <color name="surface_nested">#F4F1EA</color>          <!-- Layer 2: Warm Linen sub-surface -->
    <color name="stroke_nested">#EAE5DC</color>
    <color name="surface_sage_tint">#EBF2EE</color>

    <!-- 6-Family Semantic Boutique Solid Accents (100% Opaque) -->
    <color name="accent_sage_bg">#E3F0E8</color>          <!-- Keuangan / Penjualan / Aman -->
    <color name="accent_sage_stroke">#BDD6C7</color>
    <color name="accent_sage_ink">#153D2C</color>

    <color name="accent_account_bg">#E6EFEA</color>       <!-- Manajemen Akun -->
    <color name="accent_account_stroke">#C0D7C9</color>
    <color name="accent_account_ink">#1F543D</color>

    <color name="accent_latte_bg">#F5ECE0</color>         <!-- Produk / Menu Kopi / Inventori Aman -->
    <color name="accent_latte_stroke">#DECBB1</color>
    <color name="accent_latte_ink">#6B4226</color>
    <color name="accent_latte_ink_deep">#5C3A21</color>

    <color name="accent_honey_bg">#FDF2DA</color>         <!-- Cek Fisik / Stok Menipis / Stok -->
    <color name="accent_honey_stroke">#E6C98E</color>
    <color name="accent_honey_ink">#9A6210</color>

    <color name="accent_terracotta_bg">#FCECE6</color>    <!-- Pengeluaran / Biaya -->
    <color name="accent_terracotta_stroke">#E8C2B5</color>
    <color name="accent_terracotta_ink">#A6442A</color>

    <color name="accent_teal_bg">#E4F0F2</color>          <!-- Laporan / Pesanan / Pengiriman -->
    <color name="accent_teal_stroke">#BCD5DA</color>
    <color name="accent_teal_ink">#1E5460</color>

    <color name="accent_rose_bg">#FCEBEB</color>          <!-- Keluar / Habis / Nonaktif -->
    <color name="accent_rose_stroke">#EBC2C2</color>
    <color name="accent_rose_ink">#B33838</color>

    <!-- Banners, Typography, Bottom Nav & CTA States -->
    <color name="surface_warning">#FFF8EB</color>
    <color name="stroke_warning">#E6C27A</color>
    <color name="surface_info">#EEF5F0</color>
    <color name="stroke_info">#C5DACD</color>
    <color name="shadow_card_tint">#26153D2C</color>
    <color name="shadow_primary">#33153D2C</color>

    <color name="text_ink">#1A1F1C</color>                <!-- Warm Charcoal Ink -->
    <color name="menu_label_ink">#1E2420</color>          <!-- Label menu pintasan Beranda -->
    <color name="text_muted">#73716C</color>
    <color name="text_chip_inactive">#3A423D</color>      <!-- Teks chip filter tidak aktif -->
    <color name="icon_secondary">#616B65</color>          <!-- Ikon sekunder & tab non-aktif -->
    <color name="nav_inactive">#616B65</color>
    <color name="nav_indicator_sage">#DCECE3</color>      <!-- Pill aktif Bottom Navigation -->
    <color name="btn_disabled_bg">#C5CDC8</color>         <!-- Tombol utama solid non-aktif -->

    <!-- Brand & Primary (Deep Forest Espresso Green) -->
    <color name="primary_forest">#153D2C</color>
    <color name="primary_forest_light">#1E4E3A</color>
    <color name="primary_forest_dark">#0F2C20</color>
    <color name="primary_container">#E3F0E8</color>
    <color name="primary_forest_soft_text">#CFE2D5</color>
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
  * `#616B65` (`@color/icon_secondary` / `@color/nav_inactive`) — ikon sekunder, input tidak fokus, metadata & tab tidak aktif.
  * Warna semantik 6 keluarga (`#153D2C` Sage, `#6B4226` Latte, `#9A6210` Honey, `#A6442A` Terracotta, `#1E5460` Pine-Teal, `#B33838` Rose) — ikon menu pintasan Beranda, metrik, kartu Kasir/Produk, dan lencana status.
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

    <!-- Elevation & Stroke (v8.3 Solid Card + Warm Sand Border + Soft Forest Lift) -->
    <dimen name="card_elevation">3dp</dimen>
    <dimen name="card_stroke_width">1.2dp</dimen>
    <dimen name="input_focus_stroke_width">1.5dp</dimen>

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

### 3.2 Bottom Navigation (5 Tab Utama — v8.3)

Bar navigasi berlatar **putih murni (`#FFFFFF`, elevasi `4dp`)** dengan garis tepi atas *hairline* `1dp` (`#D5CCB9` Warm Sand, elevasi `4.5dp`) dan *bottom window inset* aman untuk gesture bar Android modern. Tab aktif ditandai **pill solid Sage (`#DCECE3`)** dengan ikon Filled + label **Bold `#153D2C`**, sedangkan tab tidak aktif memakai ikon Outline + label **`#616B65`**.

| Posisi | Label Tab | Layar Root | Catatan Visual (v8.3) |
| :--- | :--- | :--- | :--- |
| 1 | **Beranda** | `L02` | Tab default setelah login |
| 2 | **Inventori** | `L10` | Daftar, pencarian kapsul & filter bahan baku |
| 3 (Tengah) | **Kasir** | `L03` | **Tombol bundar solid hijau forest (`#153D2C`) `60dp`**, cincin putih `3dp`, elevasi `6dp` (melayang bersih di atas garis bar), & efek tekan mikro |
| 4 | **Pesanan** | `L17` | Lacak pesanan stok dengan timeline vertikal |
| 5 | **Riwayat** | `L07` | Activity History hanya-baca |

### 3.3 Akses Fitur Sekunder (dari Beranda `L02`)

* **Top Bar Beranda (v8.3):** Sapaan + `full_name` di kiri; di kanan terdapat tombol **Lonceng Notifikasi** bundar ber-badge (`L09`) dan **Avatar Inisial** bundar tonal (`#E3F0E8`, teks `#153D2C`) sebagai pintasan cepat ke `L33` Manajemen Akun.
* **Grid "Menu Lainnya" di Beranda (7 Menu, lingkaran solid berbingkai `1.2dp`, ukuran `56dp`, elevasi `2dp`, label gelap `#1E2420`):**
  1. **Keuangan** *(Sage `#E3F0E8` / `#BDD6C7` / `#153D2C`)* → `L23` Rekap Keuangan
  2. **Laporan** *(Pine-Teal `#E4F0F2` / `#BCD5DA` / `#1E5460`)* → `L26` Laporan dan Ekspor
  3. **Pengeluaran** *(Terracotta `#FCECE6` / `#E8C2B5` / `#A6442A`)* → `L24` Catat Pengeluaran
  4. **Produk** *(Latte `#F5ECE0` / `#DECBB1` / `#6B4226`)* → `L29` Produk dan Resep
  5. **Cek Fisik** *(Honey `#FDF2DA` / `#E6C98E` / `#9A6210`)* → `L15` Pemeriksaan Fisik (Stok Opname)
  6. **Akun** *(Forest-Sage `#E6EFEA` / `#C0D7C9` / `#1F543D`)* → `L33` Manajemen Akun
  7. **Keluar** *(Rose `#FCEBEB` / `#EBC2C2` / `#B33838`, label `#B33838`)* → Dialog konfirmasi keluar, hapus sesi lokal, kembali ke `L01`

> **Aturan Visibilitas Bottom Nav:** Bottom Navigation hanya tampil pada 5 layar root (`L02`, `L03`, `L07`, `L10`, `L17`) dan keluar/masuk secara halus (`200ms` `translationY` + `alpha`). Pada semua layar detail, form, pembayaran, manajemen akun, dan ekspor, Bottom Navigation disembunyikan dan ditampilkan **tombol kembali bundar putih berbingkai tegas `#D5CCB9`**.

---

## 4. Pustaka Komponen Reusable (Views/XML — Gaya v8)

1. **Kartu Putih v8.3 (`Widget.PusaTrack.Card` & `.Large`)**
   * `cardBackgroundColor="@color/surface_card"` (`#FFFFFF`), `strokeWidth="1.2dp"`, `strokeColor="@color/stroke_card"` (`#D5CCB9`), `cardCornerRadius="20dp"` (atau `24dp` untuk `.Large`), `cardElevation="3dp"`, tint shadow hangat `#26153D2C`.
2. **Hero Card Gradien Forest (`bg_hero_card.xml`)**
   * Sudut `24dp`, gradien diagonal halus `#153D2C` → `#1E4E3A`, bayangan lembut `#33153D2C`. Dipakai pada Ringkasan Penjualan (`L02`), Rata-rata Lead Time (`L17`), dan Estimasi Laba Bersih (`L23`).
3. **Kolom Isian Solid & Search Bar Kapsul (`bg_input_tonal.xml`, `bg_search_pill.xml`)**
   * Keadaan normal: latar **putih solid `#FFFFFF`** dengan border `1dp` `#CCC2AE` (`16dp` untuk input form, `999dp` untuk search bar).
   * Keadaan fokus/aktif: latar `#FFFFFF` dengan cincin `1.5dp` hijau forest `#153D2C`.
4. **Tombol Aksi (Pill & Bundar)**
   * **Tombol Utama (`Widget.PusaTrack.Button.Primary`):** Pill (`999dp`), tinggi `52dp–54dp`, latar `#153D2C`, teks `#FFFFFF`, ripple halus; keadaan non-aktif memakai latar solid bersih `#C5CDC8` (`btn_disabled_bg`, `alpha = 1.0`).
   * **Tombol Sekunder (`Widget.PusaTrack.Button.Secondary`):** Pill, latar tonal Sage `#E3F0E8`, teks `#153D2C`, tanpa elevasi.
   * **Tombol Destruktif / Koreksi:** Pill, latar `#A9475A`, teks `#FFFFFF` (untuk *Sesuaikan Stok* `L16` dan *Nonaktifkan Akun* `L39`).
   * **Tombol Kembali (`Widget.PusaTrack.Button.Back`):** Bundar `48dp` putih `#FFFFFF` dengan stroke `1.2dp` `#D5CCB9`, elevasi lembut `2dp`, dan ripple hijau lembut.
5. **Chip Filter Kapsul & Segmented Control**
   * State **terpilih:** kapsul (`999dp`) hijau forest `#153D2C`, teks putih.
   * State **tidak terpilih:** kapsul putih solid (`#FFFFFF` + stroke `1dp` `#D5CCB9`), teks tegas `#3A423D` (`text_chip_inactive`).
6. **Ikon Menu Cepat Bundar Semantik (`bg_menu_circle_*.xml`)**
   * Lingkaran `56dp` 100% solid dengan border `1.2dp` serasi dan elevasi `2dp` pada grid "Menu lainnya" di Beranda (6 keluarga warna: Sage, Pine-Teal, Terracotta, Latte, Honey, Forest-Sage, dan Rose untuk Keluar).
7. **Quantity Stepper, Kartu Menu & Status Chip Berbingkai**
   * Tombol `−` / `+` dengan area sentuh ≥ `48dp` pada Kasir (`L03`), Pemeriksaan Fisik (`L15`), dan Buat Pesanan (`L19`).
   * Kartu menu Kasir (`L03`) & Produk (`L29`) memakai kotak ikon **Warm Latte** (`bg_menu_tile_latte`: `#F5ECE0` + stroke `1dp` `#DECBB1` + ikon `#6B4226`); harga Kasir dibingkai **Sage Pill** (`bg_price_pill_sage`: `#E3F0E8` + `#BDD6C7`, teks `#153D2C` bold `tnum`), dan kartu Kasir terpilih menebalkan border ke `#153D2C` (`1.5dp`) di atas permukaan putih solid.
   * Status Chip kapsul (semua 100% solid berbingkai `1dp`): **Aman / Sesuai / Selesai / Aktif / Penjualan** (`#E3F0E8` / `#BDD6C7` / `#153D2C`), **Menipis / Stok** (`#FDF2DA` / `#E6C98E` / `#9A6210`), **Pesanan / Pengiriman** (`#E4F0F2` / `#BCD5DA` / `#1E5460`), **Biaya / Pengeluaran** (`#FCECE6` / `#E8C2B5` / `#A6442A`), dan **Habis / Selisih / Nonaktif** (`#FCEBEB` / `#EBC2C2` / `#B33838`).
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

* **`L03` Kasir:** Kartu menu putih solid (contoh: **Kopi Susu** & **Strawberry**, `Rp 10.000`) dengan foto produk `ShapeableImageView` sudut `14dp` tinggi `120dp` (`centerCrop`, stroke `1dp` `#E3D3BC`, fallback wadah **Warm Latte** `#F5ECE0` + ikon cangkir `#6B4226`), **Sage Price Pill** (`#E3F0E8`, teks `#153D2C` bold `tnum`), border hijau `#153D2C` `1.5dp` saat terpilih, dan lencana jumlah bundar hijau di sudut kanan atas foto. Tap kartu menambah qty + stepper `+/−` pada kartu keranjang **Pesanan saat ini** dengan total item, total Rp, dan tombol pill **Lanjut Bayar** (`#153D2C` aktif / `#C5CDC8` solid non-aktif).
* **`L04` Pembayaran:** Segmented control **Tunai / QRIS** (terpilih = hijau penuh). Untuk Tunai: input uang diterima, chip nominal cepat, pratinjau kembalian otomatis. Untuk QRIS: catat manual sesuai nominal. Tombol **Periksa & Konfirmasi**.
* **`L05` Dialog Konfirmasi Transaksi:** Ikon perisai amber, ringkasan item, total, metode, uang diterima, kembalian, peringatan transaksi terkunci permanen, tombol **Ya, Konfirmasi Transaksi** dan **Kembali dan periksa lagi**.
* **`L06` Transaksi Berhasil:** Ikon sukses, kode `TRX-xxxx`, total & metode, daftar **Stok bahan berkurang otomatis** (terpakai & sisa), keterangan transaksi terkunci, tombol **Transaksi Baru** dan **Lihat Detail Transaksi**.

### Modul M4 & M5 — Riwayat & Notifikasi (`L07–L09`)

* **`L07` Riwayat (Activity History):** Banner *"Hanya baca: catatan tidak bisa diubah atau dihapus"*; chip filter kapsul (**Semua**, **Penjualan**, **Stok**, **Pesanan**, **Biaya**), filter tanggal/pengguna, sorting terbaru di atas, pagination. Item penjualan bisa diketuk → `L08`. Tanpa tombol ubah/hapus.
* **`L08` Detail Transaksi:** Hanya-baca. Menampilkan kode `TRX-xxxx`, waktu WITA, karyawan, daftar pesanan, total, metode, diterima, kembalian, rincian bahan terpakai sesuai resep, catatan terkunci.
* **`L09` Notifikasi:** Daftar peringatan stok menipis (sisa & batas minimum) serta status pesanan; tombol **Tandai dibaca**; siap integrasi push notification FCM.

### Modul M6 — Inventori & Pemeriksaan Fisik (`L10–L16`)

* **`L10` Inventori:** Search bar kapsul penuh + chip filter kapsul **Semua / Aman / Menipis / Habis** dengan jumlah; kartu bahan menampilkan foto bahan baku (`ShapeableImageView` `52dp × 52dp`, sudut `14dp`, `centerCrop`) berbingkai status semantik `1.5dp` (**Aman** `#DECBB1`, **Menipis** `#E6C98E`, **Habis** `#EBC2C2`) dengan fallback otomatis ke **kotak inisial dinamis 2 huruf berwarna semantik**, nama, stok fisik, status chip berbingkai, bilah progres tipis membulat (`6dp`) + penanda batas minimum; FAB **Tambah Bahan** → `L13`.
* **`L11` Detail Bahan:** Header kartu stok memuat thumbnail foto bahan (`56dp × 56dp`, sudut `14dp`, `centerCrop`, border status semantik `1.5dp` + fallback inisial), stok saat ini, harga kemasan & per satuan, batas minimum, jenis pengadaan, riwayat pergerakan stok, tombol **Edit** (`L14`) dan **Tambah Stok** (`L12`, untuk bahan *Beli langsung*). **Tidak ada tombol Kurangi Stok di layar ini.**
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

* **`L29` Produk dan Resep:** Daftar kartu produk dengan thumbnail foto `52dp × 52dp` (`ShapeableImageView` `14dp`, stroke `1dp` `#DECBB1`, fallback Warm Latte), nama, harga jual, perkiraan HPP, margin Rp & %, status aktif; FAB **Tambah Produk** (`L32`). Ketuk baris → `L30`.
  * *Data uji acuan:* **Kopi Susu** (`18 g` bubuk kopi + `150 ml` susu + `1` cup → HPP `Rp 5.676`); **Strawberry** (`15 g` bubuk strawberry + `150 ml` susu + `1` cup → HPP `Rp 6.066`).
* **`L30` Detail Resep (Hanya Baca):** Foto produk `76dp × 76dp` (`14dp`, stroke `#E3D3BC`, fallback Warm Latte) di header kartu harga jual, perkiraan HPP, margin, status aktif, komposisi bahan per 1 porsi (read-only), tombol **Edit Resep** (`L31`).
* **`L31` Edit Resep:** Picker foto produk (Kamera/Galeri/Hapus foto dengan pratinjau `72dp × 72dp`), ubah nama, harga jual, switch **Aktif**, tambah/ubah/hapus komposisi bahan; pratinjau HPP & margin berubah real-time; tombol **Simpan Perubahan**.
* **`L32` Tambah Produk:** Picker foto produk opsional + form produk baru + komposisi resep (tanpa bahan = HPP `Rp 0`), tombol **Simpan Produk**.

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
* **Kartu v8.3:** `MaterialCardView` dengan `style="@style/Widget.PusaTrack.Card"` (`cardBackgroundColor="@color/surface_card"`, `strokeWidth="1.2dp"`, `strokeColor="@color/stroke_card"` `#D5CCB9`, `cardElevation="3dp"`).
* **Animasi & Utilitas:** Gunakan `MotionHelper` (`navigatePush`, `navigateFade`, `applyDialogAnimation`, `attachPressScale`) serta `<action>` di `res/navigation/nav_graph.xml` untuk konsistensi gerak di semua 39 layar.
* **Foto Produk & Bahan Baku Bawaan (`res/drawable-nodpi/`, `.webp` `600×600 px` kualitas 85%):**
  * Produk: `img_menu_kopi_susu.webp`, `img_menu_strawberry.webp`.
  * Bahan baku: `img_ing_bubuk_strawberry.webp`, `img_ing_bubuk_kopi.webp`, `img_ing_susu_uht.webp`, `img_ing_cup_plastik.webp`.
  * Dimuat aman terhadap *view recycling* melalui `utils/ImageLoader.kt` (berbasis **Coil 2.7.0**) dengan prioritas: **(1)** foto Kamera/Galeri (`content://`, `file://`, file lokal) atau URL server (`http/https`) → **(2)** drawable lokal bawaan (`img_menu_*` / `img_ing_*`) → **(3)** fallback bersih (wadah Warm Latte + ikon cangkir untuk produk; kotak inisial 2 huruf berwarna semantik untuk bahan).
* **Foto Unggahan Kamera & Galeri (`L10–L14`, `L29–L32`):** `ActivityResultContracts.TakePicture` (dengan `FileProvider` `ingredient_photos/` & `product_photos/`) dan `ActivityResultContracts.GetContent`; pratinjau memakai `ShapeableImageView` bersudut `14dp` (`ShapeAppearance.PusaTrack.Rounded14`).
* **WhatsApp Intent (`L22`):** `Intent.ACTION_SEND` bertarget `com.whatsapp` dengan fallback `Intent.createChooser` bila WhatsApp tidak terpasang.
* **Ekspor & Sharesheet (`L27–L28`):** Hasilkan `.xlsx` melalui `XlsxReportGenerator` ke cache aplikasi, lalu bagikan melalui `FileProvider` (`res/xml/file_paths.xml`) ke Android Sharesheet.
