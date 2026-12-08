<?php

namespace App\Models;

use CodeIgniter\Model;

class PurchaseOrderDetailModel extends Model
{
    protected $table            = 'purchase_order_details';
    protected $primaryKey       = 'order_detail_id';
    protected $useAutoIncrement = true;
    protected $returnType       = 'array';
    protected $allowedFields    = [
        'order_id',
        'ingredient_id',
        'quantity',
        'package_size_snapshot',
        'package_price_snapshot',
    ];
}