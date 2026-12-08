<?php

namespace App\Models;

use CodeIgniter\Model;

class StockCountModel extends Model
{
    protected $table            = 'stock_counts';
    protected $primaryKey       = 'count_id';
    protected $useAutoIncrement = true;
    protected $returnType       = 'array';
    protected $allowedFields    = [
        'user_id',
        'count_date',
        'notes',
        'status',
    ];
}