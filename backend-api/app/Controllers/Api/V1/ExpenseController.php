<?php

namespace App\Controllers\Api\V1;

use App\Controllers\BaseController;
use App\Models\ActivityHistoryModel;
use App\Models\ExpenseModel;
use CodeIgniter\HTTP\ResponseInterface;

class ExpenseController extends BaseController
{
    public function __construct()
    {
        helper('api');
    }

    public function index(): ResponseInterface
    {
        $rows = (new ExpenseModel())->orderBy('expense_id', 'DESC')->findAll();

        return api_success($rows, 'Daftar pengeluaran');
    }

    public function create(): ResponseInterface
    {
        $payload     = $this->request->getJSON(true) ?: $this->request->getPost();
        $userId      = (int) ($payload['user_id'] ?? 2);
        $expenseName = trim((string) ($payload['expense_name'] ?? ''));
        $amount      = (float) ($payload['amount'] ?? 0);

        if ($expenseName === '' || $amount <= 0) {
            return api_error('expense_name dan amount (> 0) wajib diisi', null, 422);
        }

        $now          = date('Y-m-d H:i:s');
        $expenseModel = new ExpenseModel();
        $id           = $expenseModel->insert([
            'user_id'        => $userId,
            'expense_name'   => $expenseName,
            'amount'         => $amount,
            'payment_method' => strtoupper(trim((string) ($payload['payment_method'] ?? 'CASH'))),
            'description'    => $payload['description'] ?? null,
            'expense_date'   => $payload['expense_date'] ?? $now,
            'status'         => strtoupper(trim((string) ($payload['status'] ?? 'PAID'))),
        ], true);

        (new ActivityHistoryModel())->insert([
            'user_id'       => $userId,
            'activity_type' => 'EXPENSE_CREATED',
            'description'   => "Pengeluaran {$expenseName} sebesar {$amount}",
            'activity_date' => $now,
        ]);

        return api_success($expenseModel->find($id), 'Pengeluaran berhasil dicatat', 201);
    }
}