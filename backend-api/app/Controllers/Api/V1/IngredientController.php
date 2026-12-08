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

        $data = [
            'ingredient_name' => $name,
            'purchase_unit'   => trim((string) ($payload['purchase_unit'] ?? 'pack')),
            'package_size'    => (float) ($payload['package_size'] ?? 1),
            'usage_unit'      => trim((string) ($payload['usage_unit'] ?? 'gr')),
            'current_stock'   => (float) ($payload['current_stock'] ?? 0),
            'minimum_stock'   => (float) ($payload['minimum_stock'] ?? 0),
            'unit_cost'       => (float) ($payload['unit_cost'] ?? 0),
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

        foreach (['ingredient_name', 'purchase_unit', 'package_size', 'usage_unit', 'current_stock', 'minimum_stock', 'unit_cost', 'image_url', 'is_active'] as $field) {
            if (array_key_exists($field, $payload)) {
                $data[$field] = $payload[$field];
            }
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