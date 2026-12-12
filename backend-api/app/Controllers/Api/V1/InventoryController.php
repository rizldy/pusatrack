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

    public function movements($ingredientId = null): ResponseInterface
    {
        $queryIngredientId = $this->request->getGet('ingredient_id');
        $targetIngredientId = ($ingredientId !== null && (int) $ingredientId > 0)
            ? (int) $ingredientId
            : (($queryIngredientId !== null && $queryIngredientId !== '' && (int) $queryIngredientId > 0)
                ? (int) $queryIngredientId
                : null);

        $movementType = strtoupper(trim((string) ($this->request->getGet('movement_type') ?? '')));
        $limit        = (int) ($this->request->getGet('limit') ?? 100);
        $limit        = max(1, min($limit, 300));

        $builder = (new StockMovementModel())
            ->select('stock_movements.*, ingredients.ingredient_name, ingredients.usage_unit')
            ->join('ingredients', 'ingredients.ingredient_id = stock_movements.ingredient_id', 'left');

        if ($targetIngredientId !== null) {
            $builder->where('stock_movements.ingredient_id', $targetIngredientId);
        }

        if ($movementType !== '' && $movementType !== 'ALL') {
            $builder->where('UPPER(stock_movements.movement_type)', $movementType);
        }

        $rows = $builder
            ->orderBy('stock_movements.movement_id', 'DESC')
            ->limit($limit)
            ->findAll();

        return api_success($rows, 'Riwayat pergerakan stok');
    }

    public function stockCount(): ResponseInterface
    {
        $payload    = $this->request->getJSON(true) ?: $this->request->getPost();
        $authUserId = (int) ($this->request->authUser['user_id'] ?? 0);
        $userId     = $authUserId > 0 ? $authUserId : (int) ($payload['user_id'] ?? 2);
        $reason     = trim((string) ($payload['reason'] ?? $payload['notes'] ?? 'Stock opname'));
        $notes      = trim((string) ($payload['notes'] ?? $reason));
        $items      = $payload['items'] ?? [];

        if ($userId <= 0) {
            return api_error('user_id tidak valid', null, 422);
        }

        if ($reason === '') {
            $reason = 'Stock opname';
        }
        if ($notes === '') {
            $notes = $reason;
        }

        if (! is_array($items) || $items === []) {
            return api_error('items wajib diisi untuk stock opname', null, 422);
        }

        $ingredientModel = new IngredientModel();
        $preparedItems   = [];

        foreach ($items as $index => $item) {
            $ingId = (int) ($item['ingredient_id'] ?? 0);
            if ($ingId <= 0) {
                return api_error('Item ke-' . ($index + 1) . ' tidak memiliki ingredient_id yang valid', null, 422);
            }

            $ing = $ingredientModel->find($ingId);
            if (! $ing) {
                return api_error("Bahan baku dengan ID {$ingId} tidak ditemukan", null, 404);
            }

            $stockBefore = (float) ($ing['current_stock'] ?? 0);
            $pkgSize     = max(1.0, (float) ($ing['package_size'] ?? 1));

            if (isset($item['actual_stock']) && is_numeric($item['actual_stock'])) {
                $actualStock = (float) $item['actual_stock'];
            } else {
                $countedWhole = (int) ($item['counted_whole_packages'] ?? 0);
                $hasOpenPkg   = filter_var($item['has_open_package'] ?? false, FILTER_VALIDATE_BOOLEAN);
                $remainder    = $hasOpenPkg ? fmod($stockBefore, $pkgSize) : 0.0;
                $actualStock  = ($countedWhole * $pkgSize) + $remainder;
            }

            if ($actualStock < 0) {
                return api_error('actual_stock pada item ke-' . ($index + 1) . ' tidak boleh negatif', null, 422);
            }

            $diff       = round($actualStock - $stockBefore, 4);
            $itemReason = trim((string) ($item['reason'] ?? $reason));

            $preparedItems[] = [
                'ingredient'   => $ing,
                'stock_before' => $stockBefore,
                'stock_after'  => $actualStock,
                'diff'         => $diff,
                'reason'       => $itemReason !== '' ? $itemReason : $reason,
            ];
        }

        $db = \Config\Database::connect();
        $db->transStart();

        $now        = date('Y-m-d H:i:s');
        $countModel = new StockCountModel();
        $countId    = (int) $countModel->insert([
            'user_id'    => $userId,
            'count_date' => $now,
            'notes'      => $notes,
            'status'     => 'COMPLETED',
        ], true);

        $activityId = (int) (new ActivityHistoryModel())->insert([
            'user_id'       => $userId,
            'activity_type' => 'STOCK_COUNT',
            'description'   => "Stock opname #{$countId}: {$reason}",
            'activity_date' => $now,
        ], true);

        $movementModel = new StockMovementModel();
        $adjustments   = [];

        foreach ($preparedItems as $entry) {
            $ing         = $entry['ingredient'];
            $ingId       = (int) $ing['ingredient_id'];
            $stockBefore = $entry['stock_before'];
            $stockAfter  = $entry['stock_after'];
            $diff        = $entry['diff'];
            $itemReason  = $entry['reason'];

            $ingredientModel->update($ingId, [
                'current_stock' => $stockAfter,
            ]);

            $movementType = $diff >= 0 ? 'ADJUST_IN' : 'ADJUST_OUT';
            $movementId   = (int) $movementModel->insert([
                'ingredient_id' => $ingId,
                'user_id'       => $userId,
                'activity_id'   => $activityId,
                'movement_type' => $movementType,
                'quantity'      => abs($diff),
                'stock_before'  => $stockBefore,
                'stock_after'   => $stockAfter,
                'source_type'   => 'STOCK_COUNT',
                'source_id'     => $countId,
                'description'   => "Penyesuaian stok opname #{$countId}",
                'reason'        => $itemReason,
                'movement_date' => $now,
            ], true);

            $adjustments[] = [
                'movement_id'     => $movementId,
                'ingredient_id'   => $ingId,
                'ingredient_name' => $ing['ingredient_name'] ?? null,
                'usage_unit'      => $ing['usage_unit'] ?? null,
                'movement_type'   => $movementType,
                'quantity'        => abs($diff),
                'stock_before'    => $stockBefore,
                'stock_after'     => $stockAfter,
                'diff'            => $diff,
                'reason'          => $itemReason,
            ];
        }

        $db->transComplete();

        if ($db->transStatus() === false) {
            return api_error('Gagal menyimpan stock opname', null, 500);
        }

        $header = $countModel->find($countId);

        return api_success([
            'count_id'    => $countId,
            'activity_id' => $activityId,
            'stock_count' => $header,
            'adjustments' => $adjustments,
        ], 'Stock opname berhasil dicatat', 201);
    }
}