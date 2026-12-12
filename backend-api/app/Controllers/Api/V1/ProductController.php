<?php

namespace App\Controllers\Api\V1;

use App\Controllers\BaseController;
use App\Models\IngredientModel;
use App\Models\ProductModel;
use App\Models\ProductRecipeModel;
use CodeIgniter\HTTP\ResponseInterface;

class ProductController extends BaseController
{
    public function __construct()
    {
        helper(['api', 'url']);
    }

    private function formatProduct(array $product, bool $withRecipes = false): array
    {
        $product['product_id']    = (int) $product['product_id'];
        $product['selling_price'] = (int) round((float) $product['selling_price']);
        $product['is_active']     = (bool) ((int) ($product['is_active'] ?? 1));
        $rawImageUrl              = $product['image_url'] ?? null;
        $product['image_url']     = ($rawImageUrl === null || trim((string) $rawImageUrl) === '')
            ? null
            : trim((string) $rawImageUrl);

        if ($withRecipes) {
            $recipes = (new ProductRecipeModel())
                ->select('product_recipes.*, ingredients.ingredient_name, ingredients.usage_unit, ingredients.unit_cost')
                ->join('ingredients', 'ingredients.ingredient_id = product_recipes.ingredient_id', 'left')
                ->where('product_recipes.product_id', $product['product_id'])
                ->findAll();

            $hpp = 0.0;
            foreach ($recipes as &$item) {
                $item['recipe_id']         = (int) $item['recipe_id'];
                $item['product_id']        = (int) $item['product_id'];
                $item['ingredient_id']     = (int) $item['ingredient_id'];
                $item['quantity_required'] = (float) $item['quantity_required'];
                $item['unit_cost']         = isset($item['unit_cost']) ? (float) $item['unit_cost'] : 0.0;
                $hpp += $item['quantity_required'] * $item['unit_cost'];
            }
            unset($item);

            $product['recipes']       = $recipes;
            $product['estimated_hpp'] = (int) round($hpp);
        }

        return $product;
    }

    private function syncRecipes(int $productId, array $recipes): void
    {
        $recipeModel     = new ProductRecipeModel();
        $ingredientModel = new IngredientModel();

        $recipeModel->where('product_id', $productId)->delete();

        foreach ($recipes as $item) {
            $ingredientId = (int) ($item['ingredient_id'] ?? 0);
            $qtyRequired  = (float) ($item['quantity_required'] ?? 0);

            if ($ingredientId > 0 && $qtyRequired > 0 && $ingredientModel->find($ingredientId)) {
                $recipeModel->insert([
                    'product_id'        => $productId,
                    'ingredient_id'     => $ingredientId,
                    'quantity_required' => $qtyRequired,
                ]);
            }
        }
    }

    public function index(): ResponseInterface
    {
        $rows     = (new ProductModel())->orderBy('product_id', 'DESC')->findAll();
        $products = array_map(fn(array $row) => $this->formatProduct($row, true), $rows);

        return api_success($products, 'Daftar produk');
    }

    public function show($id = null): ResponseInterface
    {
        $product = (new ProductModel())->find((int) $id);
        if (! $product) {
            return api_error('Produk tidak ditemukan', null, 404);
        }

        return api_success($this->formatProduct($product, true), 'Detail produk & resep');
    }

    public function create(): ResponseInterface
    {
        $payload = $this->extractPayload();
        $name    = trim((string) ($payload['product_name'] ?? ''));

        if ($name === '') {
            return api_error('product_name wajib diisi', ['product_name' => 'Wajib diisi'], 422);
        }

        $uploadResult = $this->handleImageUpload();
        if (isset($uploadResult['error'])) {
            return api_error($uploadResult['error'], ['image' => $uploadResult['error']], 422);
        }

        $rawImageUrl = $uploadResult['url'] ?? ($payload['image_url'] ?? null);
        $imageUrl    = ($rawImageUrl === null || trim((string) $rawImageUrl) === '')
            ? null
            : trim((string) $rawImageUrl);

        $model = new ProductModel();
        $id    = (int) $model->insert([
            'product_name'  => $name,
            'selling_price' => (float) ($payload['selling_price'] ?? 0),
            'image_url'     => $imageUrl,
            'is_active'     => isset($payload['is_active']) ? (int) ((bool) $payload['is_active']) : 1,
        ], true);

        if (isset($payload['recipes']) && is_array($payload['recipes'])) {
            $this->syncRecipes($id, $payload['recipes']);
        }

        return api_success($this->formatProduct($model->find($id), true), 'Produk berhasil ditambahkan', 201);
    }

    public function update($id = null): ResponseInterface
    {
        $model    = new ProductModel();
        $existing = $model->find((int) $id);
        if (! $existing) {
            return api_error('Produk tidak ditemukan', null, 404);
        }

        $payload = $this->extractPayload();
        $data    = [];

        if (array_key_exists('product_name', $payload)) {
            $data['product_name'] = trim((string) $payload['product_name']);
        }
        if (array_key_exists('selling_price', $payload)) {
            $data['selling_price'] = (float) $payload['selling_price'];
        }
        if (array_key_exists('is_active', $payload)) {
            $data['is_active'] = (int) ((bool) $payload['is_active']);
        }
        if (array_key_exists('image_url', $payload) && ! is_array($payload['image_url'])) {
            $val = $payload['image_url'];
            $data['image_url'] = ($val === null || trim((string) $val) === '')
                ? null
                : trim((string) $val);
        }

        $uploadResult = $this->handleImageUpload();
        if (isset($uploadResult['error'])) {
            return api_error($uploadResult['error'], ['image' => $uploadResult['error']], 422);
        }
        if (isset($uploadResult['url'])) {
            $data['image_url'] = $uploadResult['url'];
        }

        if ($data !== []) {
            $model->update((int) $id, $data);

            $oldImageUrl = $existing['image_url'] ?? null;
            if (array_key_exists('image_url', $data) && $data['image_url'] !== $oldImageUrl) {
                $this->deleteManagedImage(is_string($oldImageUrl) ? $oldImageUrl : null, 'products');
            }
        }

        if (array_key_exists('recipes', $payload) && is_array($payload['recipes'])) {
            $this->syncRecipes((int) $id, $payload['recipes']);
        }

        return api_success($this->formatProduct($model->find((int) $id), true), 'Produk berhasil diperbarui');
    }

    public function uploadImage($id = null): ResponseInterface
    {
        $model    = new ProductModel();
        $existing = $model->find((int) $id);
        if (! $existing) {
            return api_error('Produk tidak ditemukan', null, 404);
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
            $this->deleteManagedImage($oldImageUrl, 'products');
        }

        return api_success($this->formatProduct($model->find((int) $id), true), 'Foto produk berhasil diunggah');
    }

    public function delete($id = null): ResponseInterface
    {
        $model    = new ProductModel();
        $existing = $model->find((int) $id);
        if (! $existing) {
            return api_error('Produk tidak ditemukan', null, 404);
        }

        (new ProductRecipeModel())->where('product_id', (int) $id)->delete();
        $model->delete((int) $id);

        $oldImageUrl = $existing['image_url'] ?? null;
        if (is_string($oldImageUrl) && $oldImageUrl !== '') {
            $this->deleteManagedImage($oldImageUrl, 'products');
        }

        return api_success(null, 'Produk berhasil dihapus');
    }

    public function addRecipe($id = null): ResponseInterface
    {
        $product = (new ProductModel())->find((int) $id);
        if (! $product) {
            return api_error('Produk tidak ditemukan', null, 404);
        }

        $payload      = $this->extractPayload();
        $ingredientId = (int) ($payload['ingredient_id'] ?? 0);
        $qtyRequired  = (float) ($payload['quantity_required'] ?? 0);

        if ($ingredientId <= 0 || $qtyRequired <= 0) {
            return api_error('ingredient_id dan quantity_required (> 0) wajib diisi', null, 422);
        }

        if (! (new IngredientModel())->find($ingredientId)) {
            return api_error('Bahan baku tidak ditemukan', null, 404);
        }

        $recipeModel = new ProductRecipeModel();
        $recipeId    = $recipeModel->insert([
            'product_id'        => (int) $id,
            'ingredient_id'     => $ingredientId,
            'quantity_required' => $qtyRequired,
        ], true);

        return api_success($recipeModel->find($recipeId), 'Komposisi resep berhasil ditambahkan', 201);
    }

    public function updateRecipe($productId = null, $recipeId = null): ResponseInterface
    {
        $recipeModel = new ProductRecipeModel();
        $recipe      = $recipeModel->where('product_id', (int) $productId)->find((int) $recipeId);

        if (! $recipe) {
            return api_error('Item resep tidak ditemukan', null, 404);
        }

        $payload     = $this->extractPayload();
        $qtyRequired = (float) ($payload['quantity_required'] ?? 0);

        if ($qtyRequired <= 0) {
            return api_error('quantity_required harus lebih dari 0', null, 422);
        }

        $recipeModel->update((int) $recipeId, [
            'quantity_required' => $qtyRequired,
        ]);

        return api_success($recipeModel->find((int) $recipeId), 'Takaran resep berhasil diperbarui');
    }

    public function deleteRecipe($productId = null, $recipeId = null): ResponseInterface
    {
        $recipeModel = new ProductRecipeModel();
        $recipe      = $recipeModel->where('product_id', (int) $productId)->find((int) $recipeId);

        if (! $recipe) {
            return api_error('Item resep tidak ditemukan', null, 404);
        }

        $recipeModel->delete((int) $recipeId);

        return api_success(null, 'Item resep berhasil dihapus');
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

        $allowedMime = ['image/jpeg', 'image/jpg', 'image/png', 'image/webp'];
        $allowedExt  = ['jpg', 'jpeg', 'png', 'webp'];
        $mimeType    = strtolower((string) $file->getMimeType());
        $clientMime  = strtolower((string) $file->getClientMimeType());
        $ext         = strtolower((string) $file->getClientExtension());

        $validMime = in_array($mimeType, $allowedMime, true) || in_array($clientMime, $allowedMime, true);
        $validExt  = in_array($ext, $allowedExt, true);

        if (! $validMime && ! $validExt) {
            return ['error' => 'Format gambar harus JPG, PNG, atau WEBP'];
        }

        if ($file->getSizeByUnit('mb') > 5) {
            return ['error' => 'Ukuran gambar maksimal 5 MB'];
        }

        $targetDir = FCPATH . 'uploads/products';
        if (! is_dir($targetDir)) {
            mkdir($targetDir, 0775, true);
        }

        $newName = $file->getRandomName();
        if (! $file->move($targetDir, $newName)) {
            return ['error' => 'Gagal menyimpan file gambar ke server'];
        }

        return [
            'url' => base_url('uploads/products/' . $newName),
        ];
    }
}