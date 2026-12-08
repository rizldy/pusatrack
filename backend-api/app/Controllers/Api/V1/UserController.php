<?php

namespace App\Controllers\Api\V1;

use App\Controllers\BaseController;
use App\Models\ActivityHistoryModel;
use App\Models\UserModel;
use CodeIgniter\HTTP\ResponseInterface;

class UserController extends BaseController
{
    public function __construct()
    {
        helper('api');
    }

    public function index(): ResponseInterface
    {
        $rows = (new UserModel())
            ->select('user_id, username, full_name, created_at, is_active')
            ->orderBy('user_id', 'DESC')
            ->findAll();

        return api_success($rows, 'Daftar pengguna');
    }

    public function create(): ResponseInterface
    {
        $payload  = $this->request->getJSON(true) ?: $this->request->getPost();
        $username = trim((string) ($payload['username'] ?? ''));
        $password = (string) ($payload['password'] ?? '');
        $fullName = trim((string) ($payload['full_name'] ?? ''));

        if ($username === '' || $password === '' || $fullName === '') {
            return api_error('username, password, dan full_name wajib diisi', null, 422);
        }

        $userModel = new UserModel();
        if ($userModel->where('username', $username)->first()) {
            return api_error('Username sudah digunakan', null, 409);
        }

        $now = date('Y-m-d H:i:s');
        $id  = $userModel->insert([
            'username'      => $username,
            'password_hash' => password_hash($password, PASSWORD_DEFAULT),
            'full_name'     => $fullName,
            'created_at'    => $now,
            'is_active'     => isset($payload['is_active']) ? (int) $payload['is_active'] : 1,
        ], true);

        $actorId = (int) ($this->request->authUser['user_id'] ?? $id);
        (new ActivityHistoryModel())->insert([
            'user_id'       => $actorId,
            'activity_type' => 'USER_CREATED',
            'description'   => "Menambahkan user baru: {$username} ({$fullName})",
            'activity_date' => $now,
        ]);

        $created = $userModel->select('user_id, username, full_name, created_at, is_active')->find($id);

        return api_success($created, 'User berhasil ditambahkan', 201);
    }

    public function update($id = null): ResponseInterface
    {
        $userModel = new UserModel();
        $target    = $userModel->find((int) $id);
        if (! $target) {
            return api_error('User tidak ditemukan', null, 404);
        }

        $payload = $this->request->getJSON(true) ?: $this->request->getPost();
        $data    = [];

        if (isset($payload['full_name']) && trim((string) $payload['full_name']) !== '') {
            $data['full_name'] = trim((string) $payload['full_name']);
        }
        if (isset($payload['password']) && (string) $payload['password'] !== '') {
            $data['password_hash'] = password_hash((string) $payload['password'], PASSWORD_DEFAULT);
        }
        if (array_key_exists('is_active', $payload)) {
            $data['is_active'] = (int) $payload['is_active'];
        }

        if ($data !== []) {
            $userModel->update((int) $id, $data);
        }

        $updated = $userModel->select('user_id, username, full_name, created_at, is_active')->find((int) $id);

        return api_success($updated, 'Data user berhasil diperbarui');
    }
}