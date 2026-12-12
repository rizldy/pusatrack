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
        date_default_timezone_set('Asia/Makassar');
    }

    public function index(): ResponseInterface
    {
        $rows = (new ExpenseModel())->orderBy('expense_id', 'DESC')->findAll();

        return api_success($rows, 'Daftar pengeluaran');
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

        $expenseDate   = trim((string) ($payload['expense_date'] ?? ''));
        $status        = strtoupper(trim((string) ($payload['status'] ?? 'PAID')));
        $now           = date('Y-m-d H:i:s');
        $effectiveDate = $expenseDate !== '' ? $expenseDate : $now;

        $entries = [];
        if (isset($payload['items']) && is_array($payload['items']) && count($payload['items']) > 0) {
            foreach ($payload['items'] as $row) {
                if (! is_array($row)) {
                    continue;
                }
                $name = trim((string) ($row['expense_name'] ?? ''));
                if ($name === '' && ! empty($row['description'])) {
                    $name = trim((string) $row['description']);
                }

                $amount = (float) ($row['amount'] ?? 0);
                if ($name === '' || $amount <= 0) {
                    return api_error('Setiap pengeluaran wajib memiliki expense_name dan amount (> 0)', null, 422);
                }

                $entries[] = [
                    'expense_name' => $name,
                    'amount'       => $amount,
                    'description'  => $row['description'] ?? ($payload['description'] ?? null),
                ];
            }
        } else {
            $name = trim((string) ($payload['expense_name'] ?? ''));
            if ($name === '' && ! empty($payload['description'])) {
                $name = trim((string) $payload['description']);
            }

            $amount = (float) ($payload['amount'] ?? 0);
            if ($name === '' || $amount <= 0) {
                return api_error('expense_name dan amount (> 0) wajib diisi', null, 422);
            }

            $entries[] = [
                'expense_name' => $name,
                'amount'       => $amount,
                'description'  => $payload['description'] ?? null,
            ];
        }

        if ($entries === []) {
            return api_error('Data pengeluaran tidak valid', null, 422);
        }

        $expenseModel  = new ExpenseModel();
        $activityModel = new ActivityHistoryModel();
        $createdRows   = [];

        foreach ($entries as $entry) {
            $id = $expenseModel->insert([
                'user_id'        => $userId,
                'expense_name'   => $entry['expense_name'],
                'amount'         => $entry['amount'],
                'payment_method' => $paymentMethod,
                'description'    => $entry['description'],
                'expense_date'   => $effectiveDate,
                'status'         => $status,
            ], true);

            if (! $id) {
                return api_error('Gagal menyimpan pengeluaran ke database', $expenseModel->errors(), 500);
            }

            $activityModel->insert([
                'user_id'       => $userId,
                'activity_type' => 'EXPENSE_CREATED',
                'description'   => "Pengeluaran {$entry['expense_name']} sebesar {$entry['amount']}",
                'activity_date' => $now,
            ]);

            $saved = $expenseModel->find($id);
            if ($saved) {
                $createdRows[] = $saved;
            }
        }

        $data = count($createdRows) === 1 ? $createdRows[0] : $createdRows;

        return api_success($data, 'Pengeluaran berhasil dicatat', 201);
    }
}