<?php

namespace App\Controllers\Api\V1;

use App\Controllers\BaseController;
use CodeIgniter\HTTP\ResponseInterface;
use PhpOffice\PhpSpreadsheet\Spreadsheet;
use PhpOffice\PhpSpreadsheet\Writer\Xlsx;

class ReportController extends BaseController
{
    private const SHEETS = [
        'daily_transactions' => 'Transaksi Harian',
        'finance_summary'    => 'Rekap Keuangan',
        'sales_products'     => 'Produk Terjual',
        'expenses'           => 'Pengeluaran',
    ];

    private const FILE_SLUGS = [
        'daily_transactions' => 'Transaksi_Harian',
        'finance_summary'    => 'Rekap_Keuangan',
        'sales_products'     => 'Produk_Terjual',
        'expenses'           => 'Pengeluaran',
    ];

    public function __construct()
    {
        helper(['api', 'filesystem']);
    }

    public function export(): ResponseInterface
    {
        try {
            $payload = json_decode($this->request->getBody(), true);
            if (! is_array($payload) || $payload === []) {
                $payload = $this->request->getJSON(true) ?: $this->request->getPost() ?: [];
            }

            $from      = trim((string) ($payload['startDate'] ?? $payload['from'] ?? date('Y-m-d')));
            $to        = trim((string) ($payload['endDate'] ?? $payload['to'] ?? date('Y-m-d')));
            $rawSheets = $payload['sheets'] ?? $payload['sections'] ?? [];

            if (! preg_match('/^\d{4}-\d{2}-\d{2}$/', $from) || ! preg_match('/^\d{4}-\d{2}-\d{2}$/', $to) || $from > $to) {
                return api_error('Rentang tanggal tidak valid', null, 422);
            }

            $selected = [];
            foreach ((array) $rawSheets as $s) {
                $k = strtolower(trim((string) $s));
                if ($k === 'sales') {
                    $k = 'daily_transactions';
                } elseif ($k === 'products_sold') {
                    $k = 'sales_products';
                } elseif ($k === 'operational_expenses') {
                    $k = 'expenses';
                }
                if (isset(self::SHEETS[$k]) && ! in_array($k, $selected, true)) {
                    $selected[] = $k;
                }
            }

            if ($selected === []) {
                $selected = ['daily_transactions', 'finance_summary', 'sales_products', 'expenses'];
            }

            $db = \Config\Database::connect();
            $stats = $this->collectStats($db, $from, $to);

            $spreadsheet = new Spreadsheet();
            $spreadsheet->removeSheetByIndex(0);

            foreach ($selected as $key) {
                $sheet = $spreadsheet->createSheet();
                $sheet->setTitle(mb_substr(self::SHEETS[$key], 0, 31));

                if ($key === 'daily_transactions') {
                    $this->writeDailyTransactions($sheet, $stats);
                } elseif ($key === 'finance_summary') {
                    $this->writeFinanceSummary($sheet, $from, $to, $stats);
                } elseif ($key === 'sales_products') {
                    $this->writeSoldProducts($sheet, $stats);
                } elseif ($key === 'expenses') {
                    $this->writeExpenses($sheet, $stats);
                }

                foreach (range('A', 'G') as $col) {
                    $sheet->getColumnDimension($col)->setAutoSize(true);
                }
            }

            $dir = WRITEPATH . 'exports';
            if (! is_dir($dir) && ! @mkdir($dir, 0775, true) && ! is_dir($dir)) {
                return api_error('Folder ekspor tidak dapat dibuat di server', null, 500);
            }

            $fileName = $this->buildFileName($selected, $from, $to);
            $fullPath = $dir . DIRECTORY_SEPARATOR . $fileName;

            $writer = new Xlsx($spreadsheet);
            $writer->save($fullPath);
            $spreadsheet->disconnectWorksheets();
            unset($spreadsheet);

            $content = is_file($fullPath) ? (string) file_get_contents($fullPath) : '';
            if ($content === '') {
                return api_error('File laporan gagal ditulis', null, 500);
            }

            return api_success([
                'file_name'    => $fileName,
                'download_url' => base_url('api/v1/reports/download/' . rawurlencode($fileName)),
                'base64_xlsx'  => base64_encode($content),
            ], 'Laporan berhasil dibuat');
        } catch (\Throwable $e) {
            log_message('error', 'Export error: ' . $e->getMessage());
            return api_error($e->getMessage(), null, 500);
        }
    }

    public function download(string $fileName = ''): ResponseInterface
    {
        $safe = basename($fileName);
        $path = WRITEPATH . 'exports' . DIRECTORY_SEPARATOR . $safe;
        if ($safe === '' || ! is_file($path)) {
            return api_error('File tidak ditemukan', null, 404);
        }
        return $this->response
            ->setHeader('Content-Type', 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet')
            ->setHeader('Content-Disposition', 'attachment; filename="' . $safe . '"')
            ->setBody((string) file_get_contents($path));
    }

    private function buildFileName(array $selected, string $from, string $to): string
    {
        $dateLabel = ($from === $to) ? $from : "{$from}_sd_{$to}";
        if (count($selected) === 1) {
            $slug = self::FILE_SLUGS[$selected[0]] ?? 'Laporan';
            return "{$slug}_{$dateLabel}.xlsx";
        }
        return "Laporan_{$dateLabel}.xlsx";
    }

    private function pick($row, array $keys, $default = '')
    {
        foreach ($keys as $k) {
            if (is_array($row) && array_key_exists($k, $row) && $row[$k] !== null && $row[$k] !== '') {
                return $row[$k];
            }
        }
        return $default;
    }

    private function normalizePaymentMethod(string $raw): string
    {
        $m = strtoupper(trim($raw));
        if (in_array($m, ['CASH', 'TUNAI'], true)) {
            return 'CASH';
        }
        if ($m === 'QRIS') {
            return 'QRIS';
        }
        return $m !== '' ? $m : 'CASH';
    }

    private function queryByDate($db, string $table, array $candidates, string $from, string $to, int $limit = 1000): array
    {
        if (! $db->tableExists($table)) {
            return [];
        }

        $dateCol = null;
        foreach ($candidates as $col) {
            if ($db->fieldExists($col, $table)) {
                $dateCol = $col;
                break;
            }
        }

        $builder = $db->table($table);
        if ($dateCol !== null) {
            $builder->where("DATE({$dateCol}) >=", $from)
                ->where("DATE({$dateCol}) <=", $to)
                ->orderBy($dateCol, 'ASC');
        }

        return $builder->limit($limit)->get()->getResultArray();
    }

    private function getRecipeHppMap($db): array
    {
        $map = [];
        if (! $db->tableExists('product_recipes') || ! $db->tableExists('ingredients')) {
            return $map;
        }

        $ingCost = [];
        foreach ($db->table('ingredients')->get()->getResultArray() as $ing) {
            $iid = (string) $this->pick($ing, ['ingredient_id', 'id'], '');
            if ($iid !== '') {
                $ingCost[$iid] = (float) $this->pick($ing, ['unit_cost', 'cost_per_unit', 'cost', 'price'], 0);
            }
        }

        foreach ($db->table('product_recipes')->get()->getResultArray() as $rec) {
            $pid = (string) $this->pick($rec, ['product_id'], '');
            $iid = (string) $this->pick($rec, ['ingredient_id'], '');
            if ($pid === '' || $iid === '') {
                continue;
            }
            $reqQty = (float) $this->pick($rec, ['quantity_required', 'qty', 'quantity', 'amount'], 0);
            $unitCost = $ingCost[$iid] ?? 0.0;
            $map[$pid] = ($map[$pid] ?? 0.0) + ($reqQty * $unitCost);
        }

        return $map;
    }

    private function resolveDetailHppPerUnit(array $detailRow, array $recipeHppMap): float
    {
        $pid = (string) $this->pick($detailRow, ['product_id'], '');
        if ($pid !== '' && isset($recipeHppMap[$pid]) && $recipeHppMap[$pid] > 0) {
            return (float) $recipeHppMap[$pid];
        }
        return (float) $this->pick($detailRow, ['hpp_snapshot', 'hpp', 'cost_per_unit'], 0);
    }

    private function collectStats($db, string $from, string $to): array
    {
        $stats = [
            'tx_count'     => 0,
            'total_sales'  => 0.0,
            'cash_sales'   => 0.0,
            'qris_sales'   => 0.0,
            'other_sales'  => 0.0,
            'total_hpp'    => 0.0,
            'gross_profit' => 0.0,
            'expenses'     => 0.0,
            'cash_expense' => 0.0,
            'qris_expense' => 0.0,
            'net_profit'   => 0.0,
            'transactions' => [],
            'products'     => [],
            'expense_rows' => [],
        ];

        $salesRows = $this->queryByDate($db, 'sales', ['sale_date', 'confirmed_at', 'created_at'], $from, $to);
        $salesById = [];
        $validSaleIds = [];

        foreach ($salesRows as $s) {
            $status = strtoupper(trim((string) $this->pick($s, ['status'], 'CONFIRMED')));
            if (in_array($status, ['CANCELLED', 'VOID', 'FAILED'], true)) {
                continue;
            }

            $sid = (string) $this->pick($s, ['sale_id', 'id'], '');
            $dt  = (string) $this->pick($s, ['sale_date', 'confirmed_at', 'created_at'], '');
            $inv = (string) $this->pick($s, ['sale_number'], $sid !== '' ? "TRX-{$sid}" : 'TRX');
            $pay = $this->normalizePaymentMethod((string) $this->pick($s, ['payment_method', 'method'], 'CASH'));
            $amt = (float) $this->pick($s, ['total_amount', 'total', 'grand_total'], 0);

            $stats['tx_count']++;
            $stats['total_sales'] += $amt;
            if ($pay === 'CASH') {
                $stats['cash_sales'] += $amt;
            } elseif ($pay === 'QRIS') {
                $stats['qris_sales'] += $amt;
            } else {
                $stats['other_sales'] += $amt;
            }

            if ($sid !== '') {
                $validSaleIds[] = $sid;
                $salesById[$sid] = [
                    'sale_id' => $sid,
                    'date'    => $dt,
                    'invoice' => $inv,
                    'payment' => $pay,
                    'amount'  => $amt,
                    'status'  => $status,
                    'hpp'     => 0.0,
                    'items'   => [],
                ];
            } else {
                $stats['transactions'][] = [
                    'date'    => $dt,
                    'invoice' => $inv,
                    'payment' => $pay,
                    'amount'  => $amt,
                    'hpp'     => 0.0,
                    'items'   => '-',
                ];
            }
        }

        $productNames = [];
        if ($db->tableExists('products')) {
            foreach ($db->table('products')->get()->getResultArray() as $p) {
                $pid = (string) $this->pick($p, ['product_id', 'id'], '');
                if ($pid !== '') {
                    $productNames[$pid] = (string) $this->pick($p, ['product_name', 'name', 'title'], "Produk #{$pid}");
                }
            }
        }

        $recipeHppMap = $this->getRecipeHppMap($db);

        if ($validSaleIds !== [] && $db->tableExists('sale_details')) {
            $idCol = $db->fieldExists('sale_id', 'sale_details') ? 'sale_id' : 'id';
            $details = $db->table('sale_details')->whereIn($idCol, $validSaleIds)->get()->getResultArray();

            foreach ($details as $d) {
                $sid = (string) $this->pick($d, ['sale_id', 'id'], '');
                $pid = (string) $this->pick($d, ['product_id'], '');
                $pname = (string) $this->pick($d, ['product_name', 'name'], $productNames[$pid] ?? ($pid !== '' ? "Produk #{$pid}" : 'Produk'));
                $qty = (float) $this->pick($d, ['quantity', 'qty'], 1);
                $price = (float) $this->pick($d, ['selling_price_snapshot', 'price', 'unit_price'], 0);
                $hppUnit = $this->resolveDetailHppPerUnit($d, $recipeHppMap);
                $hppRow = $qty * $hppUnit;
                $sub = (float) $this->pick($d, ['subtotal', 'total_amount'], $qty * $price);

                $stats['total_hpp'] += $hppRow;

                if ($sid !== '' && isset($salesById[$sid])) {
                    $salesById[$sid]['hpp'] += $hppRow;
                    $salesById[$sid]['items'][] = "{$pname} ({$qty})";
                }

                $prodKey = $pid !== '' ? "id:{$pid}" : "name:" . mb_strtolower(trim($pname));
                if (! isset($stats['products'][$prodKey])) {
                    $stats['products'][$prodKey] = [
                        'name'     => $pname,
                        'qty'      => 0.0,
                        'price'    => $price,
                        'hpp'      => 0.0,
                        'subtotal' => 0.0,
                    ];
                }
                $stats['products'][$prodKey]['qty'] += $qty;
                $stats['products'][$prodKey]['hpp'] += $hppRow;
                $stats['products'][$prodKey]['subtotal'] += $sub;
                if ($price > 0) {
                    $stats['products'][$prodKey]['price'] = $price;
                }
            }
        }

        foreach ($salesById as $trx) {
            $stats['transactions'][] = [
                'date'    => $trx['date'],
                'invoice' => $trx['invoice'],
                'payment' => $trx['payment'],
                'amount'  => $trx['amount'],
                'hpp'     => $trx['hpp'],
                'items'   => $trx['items'] !== [] ? implode(', ', $trx['items']) : '-',
            ];
        }

        $expenseRows = $this->queryByDate($db, 'expenses', ['expense_date', 'created_at'], $from, $to);
        foreach ($expenseRows as $e) {
            $status = strtoupper(trim((string) $this->pick($e, ['status'], 'PAID')));
            if (in_array($status, ['CANCELLED', 'VOID', 'FAILED'], true)) {
                continue;
            }
            $amt = (float) $this->pick($e, ['amount', 'nominal', 'total'], 0);
            $pay = $this->normalizePaymentMethod((string) $this->pick($e, ['payment_method', 'method'], 'CASH'));
            $label = trim((string) $this->pick($e, ['expense_name', 'description', 'name', 'note'], '-'));
            $desc  = trim((string) $this->pick($e, ['description'], ''));
            $ket   = ($label !== '' && $desc !== '' && $label !== $desc) ? "{$label} ({$desc})" : ($label ?: ($desc ?: '-'));

            $stats['expenses'] += $amt;
            if ($pay === 'CASH') {
                $stats['cash_expense'] += $amt;
            } elseif ($pay === 'QRIS') {
                $stats['qris_expense'] += $amt;
            }

            $stats['expense_rows'][] = [
                'date'    => (string) $this->pick($e, ['expense_date', 'created_at'], ''),
                'note'    => $ket,
                'payment' => $pay,
                'status'  => $status,
                'amount'  => $amt,
            ];
        }

        $stats['gross_profit'] = $stats['total_sales'] - $stats['total_hpp'];
        $stats['net_profit'] = $stats['gross_profit'] - $stats['expenses'];

        return $stats;
    }

    private function writeDailyTransactions($sheet, array $stats): void
    {
        $sheet->fromArray(
            ['Tanggal / Waktu', 'No. Transaksi', 'Metode', 'Produk', 'HPP', 'Nominal'],
            null,
            'A1'
        );

        $r = 2;
        foreach ($stats['transactions'] as $t) {
            $sheet->fromArray([
                $t['date'],
                $t['invoice'],
                $t['payment'],
                $t['items'],
                $t['hpp'],
                $t['amount'],
            ], null, "A{$r}");
            $r++;
        }

        $sheet->fromArray(['Total Transaksi', '', '', '', $stats['total_hpp'], $stats['total_sales']], null, "A{$r}");
        $r++;
        $sheet->fromArray(['Total CASH', '', '', '', '', $stats['cash_sales']], null, "A{$r}");
        $r++;
        $sheet->fromArray(['Total QRIS', '', '', '', '', $stats['qris_sales']], null, "A{$r}");

        $sheet->getStyle("E2:F{$r}")->getNumberFormat()->setFormatCode('#,##0');
    }

    private function writeFinanceSummary($sheet, string $from, string $to, array $stats): void
    {
        $rows = [
            ['Keterangan', 'Nilai'],
            ['Periode', ($from === $to) ? $from : "{$from} s/d {$to}"],
            ['Jumlah Transaksi', (int) $stats['tx_count']],
            ['Total Penghasilan', (float) $stats['total_sales']],
            ['Penjualan CASH', (float) $stats['cash_sales']],
            ['Penjualan QRIS', (float) $stats['qris_sales']],
            ['Total HPP', (float) $stats['total_hpp']],
            ['Laba Kotor', (float) $stats['gross_profit']],
            ['Pengeluaran Operasional', (float) $stats['expenses']],
            ['Laba Bersih', (float) $stats['net_profit']],
        ];

        if ((float) $stats['other_sales'] > 0) {
            array_splice($rows, 6, 0, [['Penjualan Metode Lain', (float) $stats['other_sales']]]);
        }

        $rowNum = 1;
        foreach ($rows as $row) {
            $sheet->fromArray($row, null, "A{$rowNum}");
            $rowNum++;
        }

        $lastRow = $rowNum - 1;
        $sheet->getStyle("B3:B{$lastRow}")->getNumberFormat()->setFormatCode('#,##0');
    }

    private function writeSoldProducts($sheet, array $stats): void
    {
        $sheet->fromArray(
            ['Produk', 'Terjual (Qty)', 'Harga Satuan', 'Total HPP', 'Subtotal Penjualan'],
            null,
            'A1'
        );

        $r = 2;
        $totalQty = 0.0;
        foreach ($stats['products'] as $p) {
            $totalQty += (float) $p['qty'];
            $sheet->fromArray([
                $p['name'],
                (float) $p['qty'],
                (float) $p['price'],
                (float) $p['hpp'],
                (float) $p['subtotal'],
            ], null, "A{$r}");
            $r++;
        }

        $sheet->fromArray(
            ['Total', $totalQty, '', (float) $stats['total_hpp'], (float) $stats['total_sales']],
            null,
            "A{$r}"
        );
        $sheet->getStyle("B2:E{$r}")->getNumberFormat()->setFormatCode('#,##0');
    }

    private function writeExpenses($sheet, array $stats): void
    {
        $sheet->fromArray(
            ['Tanggal', 'Keterangan', 'Metode', 'Status', 'Nominal'],
            null,
            'A1'
        );

        $r = 2;
        foreach ($stats['expense_rows'] as $row) {
            $sheet->fromArray([
                $row['date'],
                $row['note'],
                $row['payment'],
                $row['status'],
                $row['amount'],
            ], null, "A{$r}");
            $r++;
        }

        $sheet->fromArray(['Total Pengeluaran', '', '', '', (float) $stats['expenses']], null, "A{$r}");
        $r++;
        $sheet->fromArray(['Total CASH', '', '', '', (float) $stats['cash_expense']], null, "A{$r}");
        $r++;
        $sheet->fromArray(['Total QRIS', '', '', '', (float) $stats['qris_expense']], null, "A{$r}");

        $sheet->getStyle("E2:E{$r}")->getNumberFormat()->setFormatCode('#,##0');
    }
}