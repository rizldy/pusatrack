<?php

namespace App\Controllers\Api\V1;

use App\Controllers\BaseController;
use App\Models\ActivityHistoryModel;
use App\Models\UserModel;
use CodeIgniter\HTTP\ResponseInterface;

class AuthController extends BaseController
{
    public function __construct()
    {
        helper('api');
    }

    public function login(): ResponseInterface
    {
        $payload  = $this->request->getJSON(true) ?: $this->request->getPost();
        $username = trim((string) ($payload['username'] ?? ''));
        $password = (string) ($payload['password'] ?? '');

        if ($username === '' || $password === '') {
            return api_error('Username dan password wajib diisi', [
                'username' => $username === '' ? 'Username wajib diisi' : null,
                'password' => $password === '' ? 'Password wajib diisi' : null,
            ], 422);
        }

        $userModel = new UserModel();
        $user      = $userModel->where('username', $username)->first();

        if (! $user || ! password_verify($password, (string) $user['password_hash'])) {
            return api_error('Username atau password salah', null, 401);
        }

        if ((int) ($user['is_active'] ?? 0) !== 1) {
            return api_error('Akun tidak aktif', null, 403);
        }

        $now = date('Y-m-d H:i:s');
        (new ActivityHistoryModel())->insert([
            'user_id'       => (int) $user['user_id'],
            'activity_type' => 'LOGIN',
            'description'   => "User {$user['username']} berhasil login",
            'activity_date' => $now,
        ]);

        return api_success([
            'user_id'   => (int) $user['user_id'],
            'username'  => $user['username'],
            'full_name' => $user['full_name'],
            'is_active' => (int) $user['is_active'],
            'token'     => base64_encode($user['user_id'] . ':' . $user['username'] . ':' . time()),
        ], 'Login berhasil');
    }
}