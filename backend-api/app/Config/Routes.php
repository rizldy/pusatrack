<?php

use CodeIgniter\Router\RouteCollection;

/** @var RouteCollection $routes */
$routes->group('api/v1', static function (RouteCollection $routes): void {
    // Route Publik (tanpa token)
    $routes->get('health', static function () {
        helper('api');

        return api_success(['service' => 'pusatrack-api'], 'API v1 aktif');
    });

    $routes->post('auth/login', 'Api\V1\AuthController::login');
    $routes->get('reports/download/(:segment)', 'Api\V1\ReportController::download/$1');

    // Route Terproteksi (wajib header Authorization: Bearer <token>)
    $routes->group('', ['filter' => 'bearer_auth'], static function (RouteCollection $routes): void {
        // Manajemen User
        $routes->get('users', 'Api\V1\UserController::index');
        $routes->post('users', 'Api\V1\UserController::create');
        $routes->put('users/(:num)', 'Api\V1\UserController::update/$1');
        $routes->patch('users/(:num)', 'Api\V1\UserController::update/$1');

        // Master Bahan Baku
        $routes->get('ingredients', 'Api\V1\IngredientController::index');
        $routes->get('ingredients/(:num)', 'Api\V1\IngredientController::show/$1');
        $routes->get('ingredients/(:num)/movements', 'Api\V1\InventoryController::movements/$1');
        $routes->post('ingredients', 'Api\V1\IngredientController::create');
        $routes->post('ingredients/(:num)', 'Api\V1\IngredientController::update/$1');
        $routes->post('ingredients/(:num)/image', 'Api\V1\IngredientController::uploadImage/$1');
        $routes->put('ingredients/(:num)', 'Api\V1\IngredientController::update/$1');
        $routes->patch('ingredients/(:num)', 'Api\V1\IngredientController::update/$1');
        $routes->delete('ingredients/(:num)', 'Api\V1\IngredientController::delete/$1');

        // Produk & Resep
        $routes->get('products', 'Api\V1\ProductController::index');
        $routes->get('products/(:num)', 'Api\V1\ProductController::show/$1');
        $routes->post('products', 'Api\V1\ProductController::create');
        $routes->post('products/(:num)', 'Api\V1\ProductController::update/$1');
        $routes->post('products/(:num)/image', 'Api\V1\ProductController::uploadImage/$1');
        $routes->put('products/(:num)', 'Api\V1\ProductController::update/$1');
        $routes->patch('products/(:num)', 'Api\V1\ProductController::update/$1');
        $routes->delete('products/(:num)', 'Api\V1\ProductController::delete/$1');
        $routes->post('products/(:num)/recipes', 'Api\V1\ProductController::addRecipe/$1');
        $routes->put('products/(:num)/recipes/(:num)', 'Api\V1\ProductController::updateRecipe/$1/$2');
        $routes->delete('products/(:num)/recipes/(:num)', 'Api\V1\ProductController::deleteRecipe/$1/$2');

        // Purchase Orders
        $routes->get('purchase-orders', 'Api\V1\PurchaseOrderController::index');
        $routes->get('purchase-orders/(:num)', 'Api\V1\PurchaseOrderController::show/$1');
        $routes->post('purchase-orders', 'Api\V1\PurchaseOrderController::create');
        $routes->post('purchase-orders/(:num)/receive', 'Api\V1\PurchaseOrderController::receive/$1');

        // Stok & Stock Opname
        $routes->get('stock-movements', 'Api\V1\InventoryController::movements');
        $routes->post('stock-counts', 'Api\V1\InventoryController::stockCount');

        // Penjualan & Pengeluaran
        $routes->get('sales', 'Api\V1\SaleController::index');
        $routes->get('sales/(:num)', 'Api\V1\SaleController::show/$1');
        $routes->post('sales', 'Api\V1\SaleController::create');
        $routes->get('expenses', 'Api\V1\ExpenseController::index');
        $routes->post('expenses', 'Api\V1\ExpenseController::create');

        // Laporan & Ekspor
        $routes->post('reports/export', 'Api\V1\ReportController::export');

        // Dashboard & Riwayat Aktivitas
        $routes->get('dashboard/summary', 'Api\V1\DashboardController::summary');
        $routes->get('activity-history', 'Api\V1\DashboardController::activities');
    });
});