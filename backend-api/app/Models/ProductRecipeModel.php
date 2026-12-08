<?php

namespace App\Models;

use CodeIgniter\Model;

class ProductRecipeModel extends Model
{
    protected $table            = 'product_recipes';
    protected $primaryKey       = 'recipe_id';
    protected $useAutoIncrement = true;
    protected $returnType       = 'array';
    protected $allowedFields    = [
        'product_id',
        'ingredient_id',
        'quantity_required',
    ];
}
