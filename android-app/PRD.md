# Product Requirement Document (PRD) & Technical Handover Plan

## PUSATRACK - POS & Inventory Management System (Android Mobile & CodeIgniter 4 Backend)

---

### 1. Executive Summary & Project Overview

- **Project Name**: PUSATRACK (Pusa Coffee POS & Inventory Management System).
- **Target Users**: Staff Kasir, Manajer Kedai, & Admin Operasional Pusa Coffee.
- **Android Architecture**: Kotlin 1.9+, Single-Activity Architecture (`MainActivity` + Fragments), Navigation Component, ViewBinding, ViewModel (`StateFlow` & `LiveData`), Retrofit 2, OkHttp 4, `EncryptedSharedPreferences`.
- **Target Backend Architecture**: **CodeIgniter 4 (CI4)** PHP Framework + **MySQL Database** (`pusatrack_db.sql`) hosted on **Laragon**.
- **Current Development Status**:
  - Front-end Android App: **100% Complete** (termasuk UI, Form Validations, Formatters, & Flow UI).
  - Business Logic & Local Mock Layer: **100% Complete** (berjalan pada in-memory reactive singletons dengan data seed realistis).
  - Network API Integration Layer: **Ready** (`ApiService.kt`, `RetrofitClient.kt`, `AuthInterceptor.kt` sudah disiapkan, tinggal mengubah flag `useMockMode = false`).

---

### 2. System Architecture & Dual-Mode Repository Pattern

```
                       +---------------------------------------+
                       |           Android Mobile App          |
                       |              (PUSATRACK)              |
                       +---------------------------------------+
                                           |
                                  [ AuthRepository ]
                                           |
                     +---------------------+---------------------+
                     |                                           |
            useMockMode = true                          useMockMode = false
                     |                                           |
       +----------------------------+             +----------------------------+
       | In-Memory StateFlow Repos  |             | Retrofit 2 API Client      |
       | (Account, Inventory, Sales |             | (ApiService.kt)            |
       |  PurchaseOrders, Expenses) |             +----------------------------+
       +----------------------------+                            |
                                                      HTTP REST API (JSON)
                                                                 |
                                                  +----------------------------+
                                                  | CodeIgniter 4 (CI4) API    |
                                                  | (Hosted on Laragon Server) |
                                                  +----------------------------+
                                                                 |
                                                            MySQL Query
                                                                 |
                                                  +----------------------------+
                                                  | Database MySQL             |
                                                  | (pusatrack_db.sql)         |
                                                  +----------------------------+
```

---

### 3. Database Schema & ERD Validation (`pusatrack_db.sql`)

Skema database `pusatrack_db.sql` telah divalidasi 100% cocok dengan Diagram ERD sistem. Berikut tabel-tabel utama:

1. **`users`**: Menyimpan kredensial (`user_id`, `username` UNIQUE, `password_hash`, `full_name`, `created_at`, `is_active`).
2. **`ingredients`**: Menyimpan bahan baku (`ingredient_id`, `ingredient_name`, `purchase_unit`, `package_size`, `usage_unit`, `current_stock`, `minimum_stock`, `unit_cost`/`package_price`, `procurement_type`, `image_url`, `is_active`).
3. **`products`**: Menyimpan menu produk (`product_id`, `product_name`, `selling_price`, `is_active`).
4. **`product_recipes`**: Junction table resep produk (`recipe_id`, `product_id` FK, `ingredient_id` FK, `quantity_required`).
5. **`sales`**: Header transaksi kasir (`sale_id`, `user_id` FK, `sale_number` UNIQUE, `sale_date`, `payment_method`, `total_amount`, `amount_received`, `change_amount`, `status`, `confirmed_at`).
6. **`sale_details`**: Detail item transaksi (`sale_detail_id`, `sale_id` FK, `product_id` FK, `quantity`, `selling_price_snapshot`, `hpp_snapshot`, `subtotal`).
7. **`purchase_orders`**: Header pesanan bahan ke pusat (`order_id`, `user_id` FK, `supplier_name`, `order_date`, `received_at`, `status`).
8. **`purchase_order_details`**: Detail item PO (`order_detail_id`, `order_id` FK, `ingredient_id` FK, `quantity`, `package_size_snapshot`, `package_price_snapshot`).
9. **`expenses` & `expense_categories`**: Pengeluaran operasional (`expense_id`, `user_id` FK, `category_id` FK, `amount`, `payment_method`, `description`, `expense_date`, `status`).
10. **`stock_counts`**: Pemeriksaan stok fisik (`count_id`, `user_id` FK, `count_date`, `notes`, `status`).
11. **`stock_movements`**: Log pergerakan stok (`movement_id`, `ingredient_id` FK, `user_id` FK, `activity_id` FK, `movement_type`, `quantity`, `stock_before`, `stock_after`, `source_type`, `source_id`, `description`, `reason`, `movement_date`).
12. **`activity_history`**: Audit trail aktivitas (`activity_id`, `user_id` FK, `activity_type`, `title`, `subtitle`, `amount_or_delta`, `is_negative_delta`, `reference_sale_id`, `description`, `activity_date`).

---

### 4. Spesifikasi REST API CodeIgniter 4 (CI4)

#### A. Standard JSON Response Format (`ApiResponse<T>`)

Semua API Controller di CodeIgniter 4 harus mengembalikan format JSON konsisten sesuai spesifikasi Android `ApiResponse.kt`:

```json
{
  "isSuccess": true,
  "message": "Pesan deskripsi status",
  "data": { ... }
}
```

#### B. Daftar Endpoint REST API (`ApiService.kt`)

| Modul               | Method | Endpoint                               | CI4 Controller & Action                             | Deskripsi Function                                                                      |
| :------------------ | :----- | :------------------------------------- | :-------------------------------------------------- | :-------------------------------------------------------------------------------------- |
| **Auth**            | POST   | `/api/auth/login`                      | `App\Controllers\Api\Auth::login`                   | Verifikasi username & password_hash                                                     |
|                     | POST   | `/api/auth/logout`                     | `App\Controllers\Api\Auth::logout`                  | Invalidasi sesi token pengguna                                                          |
|                     | GET    | `/api/auth/me`                         | `App\Controllers\Api\Auth::me`                      | Ambil profil pengguna yang sedang login                                                 |
| **Dashboard**       | GET    | `/api/dashboard/summary`               | `App\Controllers\Api\Dashboard::summary`            | Ringkasan indikator bisnis utama harian                                                 |
| **Sales POS**       | POST   | `/api/sales`                           | `App\Controllers\Api\Sales::create`                 | Atomik: Catat transaksi, potong stok bahan, buat `stock_movements` & `activity_history` |
|                     | GET    | `/api/sales/{id}`                      | `App\Controllers\Api\Sales::show`                   | Detail rinci transaksi kasir                                                            |
| **Inventory**       | GET    | `/api/ingredients`                     | `App\Controllers\Api\Ingredients::index`            | Ambil daftar bahan baku & status stok                                                   |
|                     | GET    | `/api/ingredients/{id}`                | `App\Controllers\Api\Ingredients::show`             | Detail rinci bahan baku                                                                 |
|                     | POST   | `/api/ingredients`                     | `App\Controllers\Api\Ingredients::create`           | Tambah bahan baku baru                                                                  |
|                     | PUT    | `/api/ingredients/{id}`                | `App\Controllers\Api\Ingredients::update`           | Edit informasi master bahan baku                                                        |
|                     | POST   | `/api/ingredients/{id}/stock-in`       | `App\Controllers\Api\Ingredients::stockIn`          | Tambah stok beli langsung                                                               |
|                     | GET    | `/api/ingredients/{id}/movements`      | `App\Controllers\Api\Ingredients::movements`        | History pergerakan stok bahan                                                           |
| **Products**        | GET    | `/api/products`                        | `App\Controllers\Api\Products::index`               | Daftar produk & racikan resep                                                           |
|                     | GET    | `/api/products/{id}`                   | `App\Controllers\Api\Products::show`                | Detail produk & HPP kalkulasi                                                           |
|                     | POST   | `/api/products`                        | `App\Controllers\Api\Products::create`              | Tambah produk & racikan resep baru                                                      |
|                     | PUT    | `/api/products/{id}`                   | `App\Controllers\Api\Products::update`              | Edit produk & racikan resep                                                             |
| **Purchase Orders** | GET    | `/api/purchase-orders`                 | `App\Controllers\Api\PurchaseOrders::index`         | Daftar pesanan bahan ke pusat                                                           |
|                     | GET    | `/api/purchase-orders/lead-time-stats` | `App\Controllers\Api\PurchaseOrders::leadTimeStats` | Statistik rata-rata, tercepat & terlama lead time                                       |
|                     | POST   | `/api/purchase-orders`                 | `App\Controllers\Api\PurchaseOrders::create`        | Buat PO baru                                                                            |
|                     | GET    | `/api/purchase-orders/{id}`            | `App\Controllers\Api\PurchaseOrders::show`          | Detail PO                                                                               |
|                     | POST   | `/api/purchase-orders/{id}/receive`    | `App\Controllers\Api\PurchaseOrders::receive`       | Atomik: Konfirmasi terima barang, hitung lead time, tambah stok bahan, update HPP       |
| **Expenses**        | GET    | `/api/expense-categories`              | `App\Controllers\Api\Expenses::categories`          | Daftar kategori pengeluaran                                                             |
|                     | POST   | `/api/expenses`                        | `App\Controllers\Api\Expenses::create`              | Catat batch pengeluaran operasional                                                     |
| **Finance**         | GET    | `/api/finance/summary`                 | `App\Controllers\Api\Finance::summary`              | Ringkasan laba rugi (Daily, Weekly, Monthly)                                            |
|                     | GET    | `/api/cash-balances`                   | `App\Controllers\Api\Finance::getCashBalance`       | Ambil saldo kas awal                                                                    |
|                     | POST   | `/api/cash-balances`                   | `App\Controllers\Api\Finance::saveCashBalance`      | Simpan saldo kas awal                                                                   |
| **Stock Count**     | POST   | `/api/stock-counts`                    | `App\Controllers\Api\StockCounts::submit`           | Penyesuaian stok fisik (Stock Check)                                                    |
| **History**         | GET    | `/api/activity-history`                | `App\Controllers\Api\ActivityHistory::index`        | Ambil log audit aktivitas dengan filter                                                 |
| **Users**           | GET    | `/api/users`                           | `App\Controllers\Api\Users::index`                  | Daftar akun karyawan                                                                    |
|                     | POST   | `/api/users`                           | `App\Controllers\Api\Users::create`                 | Buat akun karyawan baru                                                                 |
|                     | PUT    | `/api/users/{id}`                      | `App\Controllers\Api\Users::update`                 | Edit akun karyawan                                                                      |
|                     | POST   | `/api/users/{id}/reset-password`       | `App\Controllers\Api\Users::resetPassword`          | Reset password karyawan                                                                 |
|                     | PATCH  | `/api/users/{id}/status`               | `App\Controllers\Api\Users::updateStatus`           | Nonaktifkan / aktifkan akun karyawan                                                    |

---

### 5. Panduan Instalasi & Konfigurasi CodeIgniter 4 (CI4) di Laragon

1. **Instalasi CI4 di Laragon**:
   - Buka Terminal / CMD di folder `C:\laragon\www\`.
   - Jalankan: `composer create-project codeigniter4/appstarter pusatrack-api`
2. **Konfigurasi Database `.env`**:
   - Rename file `env` menjadi `.env` di CI4.
   - Set konfigurasi berikut:

     ```env
     CI_ENVIRONMENT = development

     database.default.hostname = 127.0.0.1
     database.default.database = pusatrack_db
     database.default.username = root
     database.default.password =
     database.default.DBDriver = MySQLi
     database.default.port = 3306
     ```

3. **Konfigurasi Routes di CI4 (`app/Config/Routes.php`)**:

   ```php
   $routes->group('api', ['namespace' => 'App\Controllers\Api'], function($routes) {
       $routes->post('auth/login', 'Auth::login');
       $routes->post('auth/logout', 'Auth::logout');
       $routes->get('auth/me', 'Auth::me');

       $routes->get('ingredients', 'Ingredients::index');
       $routes->post('ingredients', 'Ingredients::create');
       $routes->put('ingredients/(:num)', 'Ingredients::update/$1');
       $routes->post('ingredients/(:num)/stock-in', 'Ingredients::stockIn/$1');

       $routes->get('products', 'Products::index');
       $routes->post('products', 'Products::create');
       $routes->put('products/(:num)', 'Products::update/$1');

       $routes->post('sales', 'Sales::create');
       $routes->get('sales/(:num)', 'Sales::show/$1');

       $routes->get('purchase-orders', 'PurchaseOrders::index');
       $routes->post('purchase-orders', 'PurchaseOrders::create');
       $routes->post('purchase-orders/(:num)/receive', 'PurchaseOrders::receive/$1');

       $routes->post('expenses', 'Expenses::create');
       $routes->get('finance/summary', 'Finance::summary');
       $routes->get('activity-history', 'ActivityHistory::index');
   });
   ```

4. **Konfigurasi `BASE_URL` di Android**:
   - Untuk **Android Emulator**:
     `http://10.0.2.2/pusatrack-api/public/index.php/api/` (atau `http://10.0.2.2:8080/api/` jika pakai `php spark serve`).
   - Untuk **HP Fisik (Wi-Fi)**:
     `http://<IP-LAPTOP-KAMU>/pusatrack-api/public/index.php/api/`.

5. **Mengaktifkan API Mode di Android**:
   - Buka `com.pusacoffee.pusatrack.data.repository.AuthRepository.kt`.
   - Ubah `const val DEFAULT_USE_MOCK = false`.

---
