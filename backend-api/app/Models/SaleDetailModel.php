<?php

namespace App\Models;

use CodeIgniter\Model;

class SaleDetailModel extends Model
{
    protected $table            = 'sale_details';
    protected $primaryKey       = 'sale_detail_id';
    protected $useAutoIncrement = true;
    protected $returnType       = 'array';
    protected $allowedFields    = [
        'sale_id',
        'product_id',
        'quantity',
        'selling_price_snapshot',
        'hpp_snapshot',
        'subtotal',
    ];
}