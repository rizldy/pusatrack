<?php

namespace App\Controllers\Api\V1;

use App\Controllers\BaseController;
use App\Models\IngredientModel;
use CodeIgniter\HTTP\ResponseInterface;

class IngredientController extends BaseController
{
    public function __construct()
    {
        helper(['api', 'url']);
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
        $payload = $this->extractPayload();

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

        $uploadResult = $this->handleImageUpload();
        if (isset($uploadResult['error'])) {
            return api_error($uploadResult['error'], ['image' => $uploadResult['error']], 422);
        }

        $rawImageUrl = $uploadResult['url'] ?? ($payload['image_url'] ?? null);
        $imageUrl    = ($rawImageUrl === '' || $rawImageUrl === null) ? null : trim((string) $rawImageUrl);

        $procurementType = strtoupper(trim((string) ($payload['procurement_type'] ?? 'SUPPLIED')));
        if (! in_array($procurementType, ['SUPPLIED', 'DIRECT'], true)) {
            $procurementType = 'SUPPLIED';
        }

        $data = [
            'ingredient_name'  => $name,
            'purchase_unit'    => trim((string) ($payload['purchase_unit'] ?? 'pack')),
            'package_size'     => $packageSize,
            'package_price'    => $packagePrice,
            'usage_unit'       => trim((string) ($payload['usage_unit'] ?? 'gr')),
            'current_stock'    => $currentStock,
            'minimum_stock'    => $minimumStock,
            'unit_cost'        => $unitCost,
            'procurement_type' => $procurementType,
            'image_url'        => $imageUrl,
            'is_active'        => isset($payload['is_active']) ? (int) $payload['is_active'] : 1,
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

        $payload = $this->extractPayload();
        $data    = [];

        foreach (['ingredient_name', 'purchase_unit', 'usage_unit', 'is_active'] as $field) {
            if (array_key_exists($field, $payload) && ! is_array($payload[$field])) {
                $data[$field] = $field === 'is_active' ? (int) $payload[$field] : $payload[$field];
            }
        }

        if (array_key_exists('procurement_type', $payload) && ! is_array($payload['procurement_type'])) {
            $proc = strtoupper(trim((string) $payload['procurement_type']));
            if (in_array($proc, ['SUPPLIED', 'DIRECT'], true)) {
                $data['procurement_type'] = $proc;
            }
        }

        if (array_key_exists('image_url', $payload) && ! is_array($payload['image_url'])) {
            $val = $payload['image_url'];
            $data['image_url'] = ($val === null || trim((string) $val) === '') ? null : trim((string) $val);
        }

        $uploadResult = $this->handleImageUpload();
        if (isset($uploadResult['error'])) {
            return api_error($uploadResult['error'], ['image' => $uploadResult['error']], 422);
        }
        if (isset($uploadResult['url'])) {
            $data['image_url'] = $uploadResult['url'];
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
            $packagePrice      = (int) $existing['package_price'];
            $data['unit_cost'] = $packagePrice / $effectivePackageSize;
        }

        if ($data !== []) {
            $model->update((int) $id, $data);

            $oldImageUrl = $existing['image_url'] ?? null;
            if (array_key_exists('image_url', $data) && $data['image_url'] !== $oldImageUrl) {
                $this->deleteManagedImage(is_string($oldImageUrl) ? $oldImageUrl : null, 'ingredients');
            }
        }

        return api_success($model->find((int) $id), 'Bahan baku berhasil diperbarui');
    }

    public function uploadImage($id = null): ResponseInterface
    {
        $model    = new IngredientModel();
        $existing = $model->find((int) $id);
        if (! $existing) {
            return api_error('Bahan baku tidak ditemukan', null, 404);
        }

        $uploadResult = $this->handleImageUpload();
        if (isset($uploadResult['error'])) {
            return api_error($uploadResult['error'], ['image' => $uploadResult['error']], 422);
        }

        if (! isset($uploadResult['url'])) {
            return api_error('File gambar wajib dikirim pada field image', ['image' => 'Wajib diisi'], 422);
        }

        $model->update((int) $id, [
            'image_url' => $uploadResult['url'],
        ]);

        $oldImageUrl = $existing['image_url'] ?? null;
        if (is_string($oldImageUrl) && $oldImageUrl !== '' && $oldImageUrl !== $uploadResult['url']) {
            $this->deleteManagedImage($oldImageUrl, 'ingredients');
        }

        return api_success($model->find((int) $id), 'Foto bahan baku berhasil diunggah');
    }

    public function delete($id = null): ResponseInterface
    {
        $model    = new IngredientModel();
        $existing = $model->find((int) $id);
        if (! $existing) {
            return api_error('Bahan baku tidak ditemukan', null, 404);
        }

        $model->delete((int) $id);

        $oldImageUrl = $existing['image_url'] ?? null;
        if (is_string($oldImageUrl) && $oldImageUrl !== '') {
            $this->deleteManagedImage($oldImageUrl, 'ingredients');
        }

        return api_success(null, 'Bahan baku berhasil dihapus');
    }

    private function deleteManagedImage(?string $imageUrl, string $subFolder): void
    {
        if ($imageUrl === null || trim($imageUrl) === '') {
            return;
        }

        $cleanSubFolder = trim($subFolder, '/');
        $path           = parse_url($imageUrl, PHP_URL_PATH) ?: $imageUrl;
        $needle         = '/uploads/' . $cleanSubFolder . '/';
        $pos            = strpos($path, $needle);

        if ($pos === false) {
            return;
        }

        $fileName = basename(substr($path, $pos + strlen($needle)));
        if ($fileName === '' || $fileName === '.' || $fileName === '..') {
            return;
        }

        $fullPath   = FCPATH . 'uploads/' . $cleanSubFolder . '/' . $fileName;
        $realBase   = realpath(FCPATH . 'uploads/' . $cleanSubFolder);
        $realTarget = realpath($fullPath);

        if ($realBase !== false && $realTarget !== false && str_starts_with($realTarget, $realBase . DIRECTORY_SEPARATOR)) {
            if (is_file($realTarget)) {
                @unlink($realTarget);
            }
        }
    }

    private function extractPayload(): array
    {
        $contentType = strtolower((string) $this->request->getHeaderLine('Content-Type'));
        $rawBody     = trim((string) $this->request->getBody());

        if (str_contains($contentType, 'application/json') && $rawBody !== '') {
            try {
                $decoded = $this->request->getJSON(true);
                if (is_array($decoded)) {
                    return $decoded;
                }
            } catch (\Throwable $e) {
                return [];
            }
        }

        $post = $this->request->getPost();
        if (is_array($post) && $post !== []) {
            return $post;
        }

        if ($rawBody !== '' && (str_starts_with($rawBody, '{') || str_starts_with($rawBody, '['))) {
            $decoded = json_decode($rawBody, true);
            if (is_array($decoded)) {
                return $decoded;
            }
        }

        return [];
    }

    private function handleImageUpload(): array
    {
        $file = $this->request->getFile('image') ?? $this->request->getFile('image_url');
        if (! $file || $file->getError() === UPLOAD_ERR_NO_FILE) {
            return [];
        }

        if (! $file->isValid()) {
            return ['error' => $file->getErrorString() ?: 'File gambar tidak valid'];
        }

        $allowedMime = ['image/jpeg', 'image/png', 'image/webp'];
        $mimeType    = strtolower((string) $file->getMimeType());
        if (! in_array($mimeType, $allowedMime, true)) {
            return ['error' => 'Format gambar harus JPG, PNG, atau WEBP'];
        }

        if ($file->getSizeByUnit('mb') > 5) {
            return ['error' => 'Ukuran gambar maksimal 5 MB'];
        }

        $targetDir = FCPATH . 'uploads/ingredients';
        if (! is_dir($targetDir)) {
            mkdir($targetDir, 0775, true);
        }

        $newName = $file->getRandomName();
        $file->move($targetDir, $newName);

        return [
            'url' => base_url('uploads/ingredients/' . $newName),
        ];
    }
}