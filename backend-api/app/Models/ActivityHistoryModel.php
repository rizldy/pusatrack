<?php

namespace App\Models;

use CodeIgniter\Model;

class ActivityHistoryModel extends Model
{
    protected $table            = 'activity_history';
    protected $primaryKey       = 'activity_id';
    protected $useAutoIncrement = true;
    protected $returnType       = 'array';
    protected $allowedFields    = [
        'user_id',
        'activity_type',
        'description',
        'activity_date',
    ];
}