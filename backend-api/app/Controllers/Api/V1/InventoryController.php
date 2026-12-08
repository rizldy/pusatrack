<?php

namespace App\Controllers\Api\V1;

use App\Controllers\BaseController;
use App\Models\ActivityHistoryModel;
use App\Models\IngredientModel;
use App\Models\StockCountModel;
use App\Models\StockMovementModel;
use CodeIgniter\HTTP\ResponseInterface;

class InventoryController extends BaseController
{
    public function __construct()
    {
        helper('api');
    }

    public function movements(): ResponseInterface
    {
        $rows = (new StockMovementModel())
            ->select('stock_movements.*, ingredients.ingredient_name, ingredients.usage_unit')
            ->join('ingredients', 'ingredients.ingredient_id = stock_movements.ingredient_id', 'left')
            ->orderBy('stock_movements.movement_id', 'DESC')
            ->findAll();

        return api_success($rows, 'Riwayat pergerakan stok');
    }

    public function stockCount(): ResponseInterface
    {
        $payload = $this->request->getJSON(true) ?: $this->request->getPost();
        $userId  = (int) ($payload['user_id'] ?? 2);
        $notes   = trim((string) ($payload['notes'] ?? 'Stock opname harian'));
        $items   = $payload['items'] ?? [];

        if (! is_array($items) || $items === []) {
            return api_error('items wajib diisi untuk stock opname', null, 422);
        }

        $db = \Config\Database::connect();
        $db->transStart();

        $now        = date('Y-m-d H:i:s');
        $countModel = new StockCountModel();
        $countId    = $countModel->insert([
            'user_id'    => $userId,
            'count_date' => $now,
            'notes'      => $notes,
            'status'     => 'COMPLETED',
        ], true);

        $activityId = (new ActivityHistoryModel())->insert([
            'user_id'       => $userId,
            'activity_type' => 'STOCK_COUNT',
            'description'   => "Stock opname #{$countId}: {$notes}",
            'activity_date' => $now,
        ], true);

        $ingredientModel = new IngredientModel();
        $movementModel   = new StockMovementModel();

        foreach ($items as $item) {
            $ing = $ingredientModel->find((int) ($item['ingredient_id'] ?? 0));
            if (! $ing || ! isset($item['actual_stock'])) {
                continue;
            }

            $stockBefore = (float) ($ing['current_stock'] ?? 0);
            $stockAfter  = (float) $item['actual_stock'];
            $diff        = $stockAfter - $stockBefore;

            $ingredientModel->update((int) $ing['ingredient_id'], [
                'current_stock' => $stockAfter,
            ]);

            $movementModel->insert([
                'ingredient_id' => (int) $ing['ingredient_id'],
                'user_id'       => $userId,
                'activity_id'   => $activityId,
                'movement_type' => $diff >= 0 ? 'ADJUST_IN' : 'ADJUST_OUT',
                'quantity'      => abs($diff),
                'stock_before'  => $stockBefore,
                'stock_after'   => $stockAfter,
                'source_type'   => 'STOCK_COUNT',
                'source_id'     => $countId,
                'description'   => "Penyesuaian stok opname #{$countId}",
                'reason'        => trim((string) ($item['reason'] ?? $notes)),
                'movement_date' => $now,
            ]);
        }

        $db->transComplete();

        if ($db->transStatus() === false) {
            return api_error('Gagal menyimpan stock opname', null, 500);
        }

        return api_success($countModel->find($countId), 'Stock opname berhasil dicatat', 201);
    }
}