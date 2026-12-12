<?php

namespace App\Controllers\Api\V1;

use App\Controllers\BaseController;
use App\Models\ActivityHistoryModel;
use App\Models\IngredientModel;
use App\Models\ProductModel;
use App\Models\ProductRecipeModel;
use App\Models\SaleDetailModel;
use App\Models\SaleModel;
use App\Models\StockMovementModel;
use CodeIgniter\HTTP\ResponseInterface;

class SaleController extends BaseController
{
    public function __construct()
    {
        helper('api');
    }

    private function formatSaleRow(array $sale): array
    {
        $sale['sale_id']      = (int) ($sale['sale_id'] ?? 0);
        $sale['user_id']      = (int) ($sale['user_id'] ?? 0);
        $sale['total_amount'] = (int) round((float) ($sale['total_amount'] ?? 0));

        return $sale;
    }

    public function index(): ResponseInterface
    {
        $rows  = (new SaleModel())->orderBy('sale_id', 'DESC')->findAll();
        $sales = array_map(fn(array $row) => $this->formatSaleRow($row), $rows);

        return api_success($sales, 'Daftar transaksi penjualan');
    }

    public function show($id = null): ResponseInterface
    {
        $sale = (new SaleModel())->find((int) $id);
        if (! $sale) {
            return api_error('Transaksi penjualan tidak ditemukan', null, 404);
        }

        $details = (new SaleDetailModel())
            ->select('sale_details.*, products.product_name')
            ->join('products', 'products.product_id = sale_details.product_id', 'left')
            ->where('sale_details.sale_id', (int) $id)
            ->findAll();

        foreach ($details as &$detail) {
            $detail['sale_detail_id']         = (int) ($detail['sale_detail_id'] ?? 0);
            $detail['sale_id']                = (int) ($detail['sale_id'] ?? 0);
            $detail['product_id']             = (int) ($detail['product_id'] ?? 0);
            $detail['quantity']               = (int) ($detail['quantity'] ?? 0);
            $detail['selling_price_snapshot'] = (int) round((float) ($detail['selling_price_snapshot'] ?? 0));
            $detail['hpp_snapshot']           = (float) ($detail['hpp_snapshot'] ?? 0);
            $detail['subtotal']               = (int) round((float) ($detail['subtotal'] ?? 0));
        }
        unset($detail);

        $formattedSale          = $this->formatSaleRow($sale);
        $formattedSale['items'] = $details;

        return api_success($formattedSale, 'Detail transaksi penjualan');
    }

    public function create(): ResponseInterface
    {
        $payload = $this->request->getJSON(true) ?: $this->request->getPost();

        $tokenUserId = 0;
        if (isset($this->request->authUser) && is_array($this->request->authUser)) {
            $tokenUserId = (int) ($this->request->authUser['user_id'] ?? $this->request->authUser['id'] ?? 0);
        }
        $userId = (int) ($payload['user_id'] ?? 0);
        if ($userId <= 0) {
            $userId = $tokenUserId > 0 ? $tokenUserId : 2;
        }

        $paymentMethod = strtoupper(trim((string) ($payload['payment_method'] ?? 'CASH')));
        if ($paymentMethod === '') {
            $paymentMethod = 'CASH';
        }

        $items = $payload['items'] ?? [];
        if (! is_array($items) || $items === []) {
            return api_error('items (minimal 1 produk) wajib diisi', null, 422);
        }

        $db = \Config\Database::connect();
        $db->transStart();

        $now        = date('Y-m-d H:i:s');
        $saleNumber = 'INV-' . date('YmdHis') . '-' . random_int(10, 99);

        $saleModel = new SaleModel();
        $saleId    = (int) $saleModel->insert([
            'user_id'        => $userId,
            'sale_number'    => $saleNumber,
            'sale_date'      => $now,
            'payment_method' => $paymentMethod,
            'total_amount'   => 0,
            'status'         => 'CONFIRMED',
            'confirmed_at'   => $now,
        ], true);

        $activityId = (int) (new ActivityHistoryModel())->insert([
            'user_id'       => $userId,
            'activity_type' => 'SALE_CREATED',
            'description'   => "Transaksi penjualan {$saleNumber} (#{$saleId})",
            'activity_date' => $now,
        ], true);

        $productModel    = new ProductModel();
        $recipeModel     = new ProductRecipeModel();
        $ingredientModel = new IngredientModel();
        $detailModel     = new SaleDetailModel();
        $movementModel   = new StockMovementModel();

        $totalAmount = 0.0;

        foreach ($items as $item) {
            $productId = (int) ($item['product_id'] ?? 0);
            $qtySold   = (int) ($item['quantity'] ?? 0);
            $product   = $productModel->find($productId);

            if (! $product || $qtySold <= 0) {
                $db->transRollback();

                return api_error("Item produk tidak valid (product_id: {$productId})", null, 422);
            }

            $recipes = $recipeModel
                ->select('product_recipes.*, ingredients.ingredient_name, ingredients.current_stock, ingredients.unit_cost')
                ->join('ingredients', 'ingredients.ingredient_id = product_recipes.ingredient_id', 'left')
                ->where('product_recipes.product_id', $productId)
                ->findAll();

            $hppPerUnit = 0.0;
            foreach ($recipes as $rec) {
                $hppPerUnit += (float) $rec['quantity_required'] * (float) ($rec['unit_cost'] ?? 0);
            }

            $sellingPrice = (float) ($product['selling_price'] ?? 0);
            $subtotal     = $sellingPrice * $qtySold;
            $totalAmount += $subtotal;

            $detailModel->insert([
                'sale_id'                => $saleId,
                'product_id'             => $productId,
                'quantity'               => $qtySold,
                'selling_price_snapshot' => $sellingPrice,
                'hpp_snapshot'           => round($hppPerUnit, 2),
                'subtotal'               => $subtotal,
            ]);

            foreach ($recipes as $rec) {
                $ingId = (int) $rec['ingredient_id'];
                $ing   = $ingredientModel->find($ingId);
                if (! $ing) {
                    continue;
                }

                $usedQty     = (float) $rec['quantity_required'] * $qtySold;
                $stockBefore = (float) ($ing['current_stock'] ?? 0);
                $stockAfter  = max(0.0, $stockBefore - $usedQty);

                $ingredientModel->update($ingId, [
                    'current_stock' => $stockAfter,
                ]);

                $movementModel->insert([
                    'ingredient_id' => $ingId,
                    'user_id'       => $userId,
                    'activity_id'   => $activityId,
                    'movement_type' => 'OUT',
                    'quantity'      => $usedQty,
                    'stock_before'  => $stockBefore,
                    'stock_after'   => $stockAfter,
                    'source_type'   => 'SALE',
                    'source_id'     => $saleId,
                    'description'   => "Pemakaian bahan untuk {$saleNumber} ({$product['product_name']} x{$qtySold})",
                    'reason'        => 'Penjualan produk',
                    'movement_date' => $now,
                ]);
            }
        }

        $saleModel->update($saleId, [
            'total_amount' => $totalAmount,
        ]);

        $db->transComplete();

        if ($db->transStatus() === false) {
            return api_error('Gagal memproses transaksi penjualan', null, 500);
        }

        return $this->show($saleId)->setStatusCode(201);
    }
}