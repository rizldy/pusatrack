<?php

namespace App\Controllers\Api\V1;

use App\Controllers\BaseController;
use App\Models\ActivityHistoryModel;
use App\Models\ExpenseModel;
use App\Models\IngredientModel;
use App\Models\PurchaseOrderModel;
use App\Models\SaleDetailModel;
use App\Models\SaleModel;
use CodeIgniter\HTTP\ResponseInterface;

class DashboardController extends BaseController
{
    public function __construct()
    {
        helper('api');
    }

    public function summary(): ResponseInterface
    {
        $date      = trim((string) ($this->request->getGet('date') ?? ''));
        $startDate = trim((string) ($this->request->getGet('start_date') ?? ''));
        $endDate   = trim((string) ($this->request->getGet('end_date') ?? ''));

        if ($date !== '') {
            if ($startDate === '') {
                $startDate = $date;
            }
            if ($endDate === '') {
                $endDate = $date;
            }
        }

        $saleBuilder = (new SaleModel())
            ->select(
                "COUNT(*) AS total_transactions, " .
                "COALESCE(SUM(total_amount), 0) AS total_sales, " .
                "COALESCE(SUM(CASE WHEN payment_method = 'CASH' THEN total_amount ELSE 0 END), 0) AS cash_sales, " .
                "COALESCE(SUM(CASE WHEN payment_method = 'QRIS' THEN total_amount ELSE 0 END), 0) AS qris_sales"
            )
            ->where('status', 'CONFIRMED');

        $hppBuilder = (new SaleDetailModel())
            ->select('COALESCE(SUM(hpp_snapshot * quantity), 0) AS total_hpp')
            ->join('sales', 'sales.sale_id = sale_details.sale_id', 'inner')
            ->where('sales.status', 'CONFIRMED');

        $expBuilder = (new ExpenseModel())
            ->select('COALESCE(SUM(amount), 0) AS total_expenses');

        if ($startDate !== '') {
            $saleBuilder->where('sale_date >=', $startDate . ' 00:00:00');
            $hppBuilder->where('sales.sale_date >=', $startDate . ' 00:00:00');
            $expBuilder->where('expense_date >=', $startDate . ' 00:00:00');
        }
        if ($endDate !== '') {
            $saleBuilder->where('sale_date <=', $endDate . ' 23:59:59');
            $hppBuilder->where('sales.sale_date <=', $endDate . ' 23:59:59');
            $expBuilder->where('expense_date <=', $endDate . ' 23:59:59');
        }

        $salesRow = $saleBuilder->get()->getRowArray();
        $hppRow   = $hppBuilder->get()->getRowArray();
        $expRow   = $expBuilder->get()->getRowArray();

        $lowStockIngredients = (new IngredientModel())
            ->where('is_active', 1)
            ->where('current_stock <= minimum_stock', null, false)
            ->findAll();

        $pendingPoCount = (new PurchaseOrderModel())
            ->where('status', 'PENDING')
            ->countAllResults();

        $totalSales    = (float) ($salesRow['total_sales'] ?? 0);
        $cashSales     = (float) ($salesRow['cash_sales'] ?? 0);
        $qrisSales     = (float) ($salesRow['qris_sales'] ?? 0);
        $totalHpp      = (float) ($hppRow['total_hpp'] ?? 0);
        $totalExpenses = (float) ($expRow['total_expenses'] ?? 0);

        return api_success([
            'filter'                => [
                'date'       => $date !== '' ? $date : null,
                'start_date' => $startDate !== '' ? $startDate : null,
                'end_date'   => $endDate !== '' ? $endDate : null,
            ],
            'total_transactions'    => (int) ($salesRow['total_transactions'] ?? 0),
            'total_sales'           => round($totalSales, 2),
            'cash_sales'            => round($cashSales, 2),
            'qris_sales'            => round($qrisSales, 2),
            'total_hpp'             => round($totalHpp, 2),
            'gross_profit'          => round($totalSales - $totalHpp, 2),
            'total_expenses'        => round($totalExpenses, 2),
            'net_operational'       => round($totalSales - $totalHpp - $totalExpenses, 2),
            'pending_po_count'      => $pendingPoCount,
            'low_stock_count'       => count($lowStockIngredients),
            'low_stock_ingredients' => $lowStockIngredients,
        ], 'Ringkasan dashboard');
    }

    public function activities(): ResponseInterface
    {
        $limit = (int) ($this->request->getGet('limit') ?? 50);
        $limit = max(1, min($limit, 200));

        $rows = (new ActivityHistoryModel())
            ->select('activity_history.*, users.username, users.full_name')
            ->join('users', 'users.user_id = activity_history.user_id', 'left')
            ->orderBy('activity_history.activity_id', 'DESC')
            ->limit($limit)
            ->findAll();

        return api_success($rows, 'Riwayat aktivitas');
    }
}