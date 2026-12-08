<?php

namespace App\Models;

use CodeIgniter\Model;

class StockMovementModel extends Model
{
    protected $table            = 'stock_movements';
    protected $primaryKey       = 'movement_id';
    protected $useAutoIncrement = true;
    protected $returnType       = 'array';
    protected $allowedFields    = [
        'ingredient_id',
        'user_id',
        'activity_id',
        'movement_type',
        'quantity',
        'stock_before',
        'stock_after',
        'source_type',
        'source_id',
        'description',
        'reason',
        'movement_date',
    ];
}