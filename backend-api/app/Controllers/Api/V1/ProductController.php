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
        helper('api');
    }

    public function index(): ResponseInterface
    {
        $products = (new ProductModel())->orderBy('product_id', 'DESC')->findAll();

        return api_success($products, 'Daftar produk');
    }

    public function show($id = null): ResponseInterface
    {
        $product = (new ProductModel())->find((int) $id);
        if (! $product) {
            return api_error('Produk tidak ditemukan', null, 404);
        }

        $recipes = (new ProductRecipeModel())
            ->select('product_recipes.*, ingredients.ingredient_name, ingredients.usage_unit, ingredients.unit_cost')
            ->join('ingredients', 'ingredients.ingredient_id = product_recipes.ingredient_id', 'left')
            ->where('product_recipes.product_id', (int) $id)
            ->findAll();

        $hpp = 0.0;
        foreach ($recipes as $item) {
            $hpp += (float) $item['quantity_required'] * (float) ($item['unit_cost'] ?? 0);
        }

        $product['recipes']       = $recipes;
        $product['estimated_hpp'] = round($hpp, 2);

        return api_success($product, 'Detail produk & resep');
    }

    public function create(): ResponseInterface
    {
        $payload = $this->request->getJSON(true) ?: $this->request->getPost();
        $name    = trim((string) ($payload['product_name'] ?? ''));

        if ($name === '') {
            return api_error('product_name wajib diisi', ['product_name' => 'Wajib diisi'], 422);
        }

        $model = new ProductModel();
        $id    = $model->insert([
            'product_name'  => $name,
            'selling_price' => (float) ($payload['selling_price'] ?? 0),
            'is_active'     => isset($payload['is_active']) ? (int) $payload['is_active'] : 1,
        ], true);

        return api_success($model->find($id), 'Produk berhasil ditambahkan', 201);
    }

    public function addRecipe($id = null): ResponseInterface
    {
        $product = (new ProductModel())->find((int) $id);
        if (! $product) {
            return api_error('Produk tidak ditemukan', null, 404);
        }

        $payload      = $this->request->getJSON(true) ?: $this->request->getPost();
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

    public function update($id = null): ResponseInterface
    {
        $model    = new ProductModel();
        $existing = $model->find((int) $id);
        if (! $existing) {
            return api_error('Produk tidak ditemukan', null, 404);
        }

        $payload = $this->request->getJSON(true) ?: $this->request->getPost();
        $data    = [];

        if (array_key_exists('product_name', $payload)) {
            $data['product_name'] = trim((string) $payload['product_name']);
        }
        if (array_key_exists('selling_price', $payload)) {
            $data['selling_price'] = (float) $payload['selling_price'];
        }
        if (array_key_exists('is_active', $payload)) {
            $data['is_active'] = (int) $payload['is_active'];
        }

        if ($data !== []) {
            $model->update((int) $id, $data);
        }

        return api_success($model->find((int) $id), 'Produk berhasil diperbarui');
    }

    public function delete($id = null): ResponseInterface
    {
        $model = new ProductModel();
        if (! $model->find((int) $id)) {
            return api_error('Produk tidak ditemukan', null, 404);
        }

        // Hapus resep terkait dulu agar tidak bentrok foreign key
        (new ProductRecipeModel())->where('product_id', (int) $id)->delete();
        $model->delete((int) $id);

        return api_success(null, 'Produk berhasil dihapus');
    }

    public function updateRecipe($productId = null, $recipeId = null): ResponseInterface
    {
        $recipeModel = new ProductRecipeModel();
        $recipe      = $recipeModel->where('product_id', (int) $productId)->find((int) $recipeId);

        if (! $recipe) {
            return api_error('Item resep tidak ditemukan', null, 404);
        }

        $payload     = $this->request->getJSON(true) ?: $this->request->getPost();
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


}