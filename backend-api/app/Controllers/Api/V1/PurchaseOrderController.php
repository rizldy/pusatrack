<?php

namespace App\Controllers\Api\V1;

use App\Controllers\BaseController;
use App\Models\ActivityHistoryModel;
use App\Models\IngredientModel;
use App\Models\PurchaseOrderDetailModel;
use App\Models\PurchaseOrderModel;
use App\Models\StockMovementModel;
use CodeIgniter\HTTP\ResponseInterface;

class PurchaseOrderController extends BaseController
{
    public function __construct()
    {
        helper('api');
    }

    private function enrichOrder(array $order): array
    {
        $orderId = (int) ($order['order_id'] ?? 0);
        $rawStatus = strtoupper(trim((string) ($order['status'] ?? 'PENDING')));
        $androidStatus = $rawStatus === 'RECEIVED' ? 'RECEIVED' : 'ORDERED';

        $orderDateStr = (string) ($order['order_date'] ?? '');
        $orderTs = $orderDateStr !== '' ? strtotime($orderDateStr) : time();
        if (! $orderTs) {
            $orderTs = time();
        }

        $receivedAtStr = (string) ($order['received_at'] ?? '');
        $receivedTs = $receivedAtStr !== '' ? strtotime($receivedAtStr) : false;

        $leadTimeSeconds = null;
        if ($androidStatus === 'RECEIVED' && $receivedTs !== false) {
            $leadTimeSeconds = max(0, (int) ($receivedTs - $orderTs));
        }

        $rawDetails = (new PurchaseOrderDetailModel())
            ->select('purchase_order_details.*, ingredients.ingredient_name, ingredients.purchase_unit, ingredients.usage_unit')
            ->join('ingredients', 'ingredients.ingredient_id = purchase_order_details.ingredient_id', 'left')
            ->where('purchase_order_details.order_id', $orderId)
            ->findAll();

        $details = array_map(static function (array $row): array {
            $pkgSize = max(1, (int) round((float) ($row['package_size_snapshot'] ?? 1)));
            $pkgPrice = max(0, (int) round((float) ($row['package_price_snapshot'] ?? 0)));
            $qty = max(0, (int) round((float) ($row['quantity'] ?? 0)));

            return [
                'ingredient_id'        => (int) ($row['ingredient_id'] ?? 0),
                'ingredient_name'      => (string) ($row['ingredient_name'] ?? 'Bahan baku'),
                'purchase_unit'        => (string) ($row['purchase_unit'] ?? 'kemasan'),
                'usage_unit'           => (string) ($row['usage_unit'] ?? 'unit'),
                'quantity'             => $qty,
                'package_size_snapshot'  => $pkgSize,
                'package_price_snapshot' => $pkgPrice,
            ];
        }, $rawDetails);

        $order['order_number']        = sprintf('PSN-%03d', $orderId);
        $order['user_name']           = (string) ($order['user_name'] ?? 'Karyawan');
        $order['order_date_millis']   = (int) ($orderTs * 1000);
        $order['order_date_label']    = date('d M Y', $orderTs);
        $order['order_time_label']    = date('H:i', $orderTs);
        $order['received_at_millis']  = $receivedTs !== false ? (int) ($receivedTs * 1000) : null;
        $order['received_date_label'] = $receivedTs !== false ? date('d M Y', $receivedTs) : null;
        $order['status']              = $androidStatus;
        $order['lead_time_seconds']   = $leadTimeSeconds;
        $order['details']             = $details;
        $order['items']               = $details;

        return $order;
    }

    public function index(): ResponseInterface
    {
        $orders = (new PurchaseOrderModel())->orderBy('order_id', 'DESC')->findAll();
        $enriched = array_map(fn (array $row): array => $this->enrichOrder($row), $orders);

        return api_success($enriched, 'Daftar purchase order');
    }

    public function show($id = null): ResponseInterface
    {
        $order = (new PurchaseOrderModel())->find((int) $id);
        if (! $order) {
            return api_error('Purchase order tidak ditemukan', null, 404);
        }

        return api_success($this->enrichOrder($order), 'Detail purchase order');
    }

    public function create(): ResponseInterface
    {
        $payload      = $this->request->getJSON(true) ?: $this->request->getPost();
        $userId       = (int) ($payload['user_id'] ?? 2);
        $supplierName = trim((string) ($payload['supplier_name'] ?? ''));
        $items        = $payload['items'] ?? [];

        if ($supplierName === '' || ! is_array($items) || $items === []) {
            return api_error('supplier_name dan items (minimal 1 bahan baku) wajib diisi', null, 422);
        }

        $db = \Config\Database::connect();
        $db->transStart();

        $poModel = new PurchaseOrderModel();
        $orderId = $poModel->insert([
            'user_id'       => $userId,
            'supplier_name' => $supplierName,
            'order_date'    => date('Y-m-d H:i:s'),
            'received_at'   => null,
            'status'        => 'PENDING',
        ], true);

        $detailModel     = new PurchaseOrderDetailModel();
        $ingredientModel = new IngredientModel();

        foreach ($items as $item) {
            $ingredientId = (int) ($item['ingredient_id'] ?? 0);
            $qty          = (float) ($item['quantity'] ?? 0);
            $ing          = $ingredientModel->find($ingredientId);

            if (! $ing || $qty <= 0) {
                $db->transRollback();

                return api_error("Item bahan baku tidak valid (ingredient_id: {$ingredientId})", null, 422);
            }

            $pkgSize  = isset($item['package_size_snapshot']) ? (float) $item['package_size_snapshot'] : (float) ($ing['package_size'] ?: 1);
            $pkgPrice = isset($item['package_price_snapshot']) ? (float) $item['package_price_snapshot'] : ((float) ($ing['unit_cost'] ?? 0) * $pkgSize);

            $detailModel->insert([
                'order_id'               => $orderId,
                'ingredient_id'          => $ingredientId,
                'quantity'               => $qty,
                'package_size_snapshot'  => $pkgSize,
                'package_price_snapshot' => $pkgPrice,
            ]);
        }

        $db->transComplete();

        if ($db->transStatus() === false) {
            return api_error('Gagal menyimpan purchase order', null, 500);
        }

        return $this->show($orderId)->setStatusCode(201);
    }

    public function receive($id = null): ResponseInterface
    {
        $payload = $this->request->getJSON(true) ?: $this->request->getPost();
        $userId  = (int) ($payload['user_id'] ?? 2);

        $poModel = new PurchaseOrderModel();
        $order   = $poModel->find((int) $id);
        if (! $order) {
            return api_error('Purchase order tidak ditemukan', null, 404);
        }

        if (strtoupper((string) $order['status']) === 'RECEIVED') {
            return api_error('Purchase order sudah diterima sebelumnya', null, 409);
        }

        $details = (new PurchaseOrderDetailModel())->where('order_id', (int) $id)->findAll();
        if ($details === []) {
            return api_error('Purchase order tidak memiliki item', null, 422);
        }

        $db = \Config\Database::connect();
        $db->transStart();

        $now             = date('Y-m-d H:i:s');
        $ingredientModel = new IngredientModel();
        $movementModel   = new StockMovementModel();
        $activityModel   = new ActivityHistoryModel();

        $activityId = $activityModel->insert([
            'user_id'       => $userId,
            'activity_type' => 'PO_RECEIVED',
            'description'   => "Penerimaan PO #{$id} dari {$order['supplier_name']}",
            'activity_date' => $now,
        ], true);

        foreach ($details as $row) {
            $ing = $ingredientModel->find((int) $row['ingredient_id']);
            if (! $ing) {
                continue;
            }

            $stockBefore = (float) ($ing['current_stock'] ?? 0);
            $addedQty    = (float) $row['quantity'] * (float) ($row['package_size_snapshot'] ?: 1);
            $stockAfter  = $stockBefore + $addedQty;

            $updateIng = ['current_stock' => $stockAfter];
            if ((float) ($row['package_size_snapshot'] ?? 0) > 0 && (float) ($row['package_price_snapshot'] ?? 0) > 0) {
                $updateIng['unit_cost'] = round((float) $row['package_price_snapshot'] / (float) $row['package_size_snapshot'], 2);
            }

            $ingredientModel->update((int) $ing['ingredient_id'], $updateIng);

            $movementModel->insert([
                'ingredient_id' => (int) $ing['ingredient_id'],
                'user_id'       => $userId,
                'activity_id'   => $activityId,
                'movement_type' => 'IN',
                'quantity'      => $addedQty,
                'stock_before'  => $stockBefore,
                'stock_after'   => $stockAfter,
                'source_type'   => 'PURCHASE_ORDER',
                'source_id'     => (int) $id,
                'description'   => "Stok masuk dari PO #{$id} ({$order['supplier_name']})",
                'reason'        => 'Penerimaan barang PO',
                'movement_date' => $now,
            ]);
        }

        $poModel->update((int) $id, [
            'status'      => 'RECEIVED',
            'received_at' => $now,
        ]);

        $db->transComplete();

        if ($db->transStatus() === false) {
            return api_error('Gagal memproses penerimaan PO', null, 500);
        }

        return $this->show((int) $id);
    }
}