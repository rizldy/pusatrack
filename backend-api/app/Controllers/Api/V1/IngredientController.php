<?php

namespace App\Controllers\Api\V1;

use App\Controllers\BaseController;
use App\Models\IngredientModel;
use CodeIgniter\HTTP\ResponseInterface;

class IngredientController extends BaseController
{
    public function __construct()
    {
        helper('api');
    }

    public function index(): ResponseInterface
    {
        $model = new IngredientModel();
        $rows  = $model->orderBy('ingredient_id', 'DESC')->findAll();

        return api_success($rows, 'Daftar bahan baku');
    }

    public function show($id = null): ResponseInterface
    {
        $row = (new IngredientModel())->find((int) $id);
        if (! $row) {
            return api_error('Bahan baku tidak ditemukan', null, 404);
        }

        return api_success($row, 'Detail bahan baku');
    }

    public function create(): ResponseInterface
    {
        $payload = $this->request->getJSON(true) ?: $this->request->getPost();

        $name = trim((string) ($payload['ingredient_name'] ?? ''));
        if ($name === '') {
            return api_error('ingredient_name wajib diisi', ['ingredient_name' => 'Wajib diisi'], 422);
        }

        $packageSize = (float) ($payload['package_size'] ?? 1);
        if ($packageSize <= 0) {
            $packageSize = 1;
        }

        if (array_key_exists('current_stock', $payload) && $payload['current_stock'] !== null && $payload['current_stock'] !== '') {
            $currentStock = (float) $payload['current_stock'];
        } else {
            $openingPackages = (float) ($payload['opening_stock_packages'] ?? 0);
            $currentStock    = $openingPackages * $packageSize;
        }

        if (array_key_exists('minimum_stock', $payload) && $payload['minimum_stock'] !== null && $payload['minimum_stock'] !== '') {
            $minimumStock = (float) $payload['minimum_stock'];
        } else {
            $minPackages  = (float) ($payload['minimum_stock_packages'] ?? 0);
            $minimumStock = $minPackages * $packageSize;
        }

        if (array_key_exists('package_price', $payload) && $payload['package_price'] !== null && $payload['package_price'] !== '') {
            $packagePrice = max(0, (int) round((float) $payload['package_price']));
            $unitCost     = $packageSize > 0 ? ($packagePrice / $packageSize) : 0;
        } elseif (array_key_exists('unit_cost', $payload) && $payload['unit_cost'] !== null && $payload['unit_cost'] !== '') {
            $unitCost     = (float) $payload['unit_cost'];
            $packagePrice = max(0, (int) round($unitCost * $packageSize));
        } else {
            $unitCost     = 0;
            $packagePrice = 0;
        }

        $data = [
            'ingredient_name' => $name,
            'purchase_unit'   => trim((string) ($payload['purchase_unit'] ?? 'pack')),
            'package_size'    => $packageSize,
            'package_price'   => $packagePrice,
            'usage_unit'      => trim((string) ($payload['usage_unit'] ?? 'gr')),
            'current_stock'   => $currentStock,
            'minimum_stock'   => $minimumStock,
            'unit_cost'       => $unitCost,
            'image_url'       => $payload['image_url'] ?? null,
            'is_active'       => isset($payload['is_active']) ? (int) $payload['is_active'] : 1,
        ];

        $model = new IngredientModel();
        $id    = $model->insert($data, true);

        return api_success($model->find($id), 'Bahan baku berhasil ditambahkan', 201);
    }

    public function update($id = null): ResponseInterface
    {
        $model    = new IngredientModel();
        $existing = $model->find((int) $id);
        if (! $existing) {
            return api_error('Bahan baku tidak ditemukan', null, 404);
        }

        $payload = $this->request->getJSON(true) ?: $this->request->getPost();
        $data    = [];

        foreach (['ingredient_name', 'purchase_unit', 'usage_unit', 'image_url', 'is_active'] as $field) {
            if (array_key_exists($field, $payload)) {
                $data[$field] = $field === 'is_active' ? (int) $payload[$field] : $payload[$field];
            }
        }

        $effectivePackageSize = array_key_exists('package_size', $payload)
            ? (float) $payload['package_size']
            : (float) ($existing['package_size'] ?? 1);

        if ($effectivePackageSize <= 0) {
            $effectivePackageSize = 1;
        }

        if (array_key_exists('package_size', $payload)) {
            $data['package_size'] = $effectivePackageSize;
        }

        if (array_key_exists('current_stock', $payload)) {
            $data['current_stock'] = (float) $payload['current_stock'];
        }

        if (array_key_exists('minimum_stock', $payload)) {
            $data['minimum_stock'] = (float) $payload['minimum_stock'];
        } elseif (array_key_exists('minimum_stock_packages', $payload)) {
            $data['minimum_stock'] = (float) $payload['minimum_stock_packages'] * $effectivePackageSize;
        }

        if (array_key_exists('package_price', $payload) && $payload['package_price'] !== null && $payload['package_price'] !== '') {
            $packagePrice          = max(0, (int) round((float) $payload['package_price']));
            $data['package_price'] = $packagePrice;
            $data['unit_cost']     = $packagePrice / $effectivePackageSize;
        } elseif (array_key_exists('unit_cost', $payload) && $payload['unit_cost'] !== null && $payload['unit_cost'] !== '') {
            $unitCost              = (float) $payload['unit_cost'];
            $data['unit_cost']     = $unitCost;
            $data['package_price'] = max(0, (int) round($unitCost * $effectivePackageSize));
        } elseif (array_key_exists('package_size', $payload) && isset($existing['package_price'])) {
            $packagePrice          = (int) $existing['package_price'];
            $data['unit_cost']     = $packagePrice / $effectivePackageSize;
        }

        if ($data !== []) {
            $model->update((int) $id, $data);
        }

        return api_success($model->find((int) $id), 'Bahan baku berhasil diperbarui');
    }

    public function delete($id = null): ResponseInterface
    {
        $model    = new IngredientModel();
        $existing = $model->find((int) $id);
        if (! $existing) {
            return api_error('Bahan baku tidak ditemukan', null, 404);
        }

        $model->delete((int) $id);

        return api_success(null, 'Bahan baku berhasil dihapus');
    }
}