<?php

namespace App\Models;

use CodeIgniter\Model;

class IngredientModel extends Model
{
    protected $table            = 'ingredients';
    protected $primaryKey       = 'ingredient_id';
    protected $useAutoIncrement = true;
    protected $returnType       = 'array';
    protected $allowedFields    = [
        'ingredient_name',
        'purchase_unit',
        'package_size',
        'package_price',
        'usage_unit',
        'current_stock',
        'minimum_stock',
        'unit_cost',
        'image_url',
        'is_active',
    ];
}