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

    private function formatUser(array $row): array
    {
        return [
            'user_id'    => (int) ($row['user_id'] ?? 0),
            'username'   => (string) ($row['username'] ?? ''),
            'full_name'  => (string) ($row['full_name'] ?? ''),
            'created_at' => (string) ($row['created_at'] ?? ''),
            'is_active'  => ((int) ($row['is_active'] ?? 1)) === 0 ? 0 : 1,
        ];
    }

    private function resolveActorId(int $fallbackId = 0): int
    {
        $authId = (int) ($this->request->authUser['user_id'] ?? 0);
        if ($authId > 0) {
            return $authId;
        }

        $payload = $this->request->getJSON(true) ?: $this->request->getPost();
        $payloadActorId = (int) ($payload['acting_user_id'] ?? $payload['user_id'] ?? 0);

        return $payloadActorId > 0 ? $payloadActorId : $fallbackId;
    }

    public function index(): ResponseInterface
    {
        $rows = (new UserModel())
            ->select('user_id, username, full_name, created_at, is_active')
            ->orderBy('user_id', 'DESC')
            ->findAll();

        $formatted = array_map(fn (array $row): array => $this->formatUser($row), $rows);

        return api_success($formatted, 'Daftar pengguna');
    }

    public function create(): ResponseInterface
    {
        $payload  = $this->request->getJSON(true) ?: $this->request->getPost();
        $username = strtolower(trim((string) ($payload['username'] ?? '')));
        $password = (string) ($payload['password'] ?? '');
        $fullName = trim((string) ($payload['full_name'] ?? ''));

        if ($username === '' || $password === '' || $fullName === '') {
            return api_error('username, password, dan full_name wajib diisi', null, 422);
        }

        if (! preg_match('/^[a-z0-9_]+$/', $username)) {
            return api_error('Username hanya boleh huruf kecil, angka, atau garis bawah (_)', null, 422);
        }

        if (mb_strlen($password) < 6) {
            return api_error('Password minimal 6 karakter', null, 422);
        }

        $userModel = new UserModel();
        if ($userModel->where('username', $username)->first()) {
            return api_error('Username sudah digunakan', null, 409);
        }

        $now      = date('Y-m-d H:i:s');
        $isActive = array_key_exists('is_active', $payload)
            ? (((int) $payload['is_active']) === 0 ? 0 : 1)
            : 1;

        $db = \Config\Database::connect();
        $db->transStart();

        $id = $userModel->insert([
            'username'      => $username,
            'password_hash' => password_hash($password, PASSWORD_DEFAULT),
            'full_name'     => $fullName,
            'created_at'    => $now,
            'is_active'     => $isActive,
        ], true);

        $actorId = $this->resolveActorId((int) $id);
        (new ActivityHistoryModel())->insert([
            'user_id'       => $actorId,
            'activity_type' => 'USER_CREATED',
            'description'   => "Menambahkan user baru: {$username} ({$fullName})",
            'activity_date' => $now,
        ]);

        $db->transComplete();

        if ($db->transStatus() === false) {
            return api_error('Gagal menambahkan user baru', null, 500);
        }

        $created = $userModel->select('user_id, username, full_name, created_at, is_active')->find((int) $id);

        return api_success($this->formatUser($created ?: []), 'User berhasil ditambahkan', 201);
    }

    public function update($id = null): ResponseInterface
    {
        $targetId  = (int) $id;
        $userModel = new UserModel();
        $target    = $userModel->find($targetId);
        if (! $target) {
            return api_error('User tidak ditemukan', null, 404);
        }

        $payload = $this->request->getJSON(true) ?: $this->request->getPost();
        $data    = [];
        $changes = [];

        if (isset($payload['full_name'])) {
            $newFullName = trim((string) $payload['full_name']);
            if ($newFullName === '') {
                return api_error('Nama lengkap wajib diisi', null, 422);
            }
            if ($newFullName !== (string) $target['full_name']) {
                $data['full_name'] = $newFullName;
                $changes[]         = "nama: {$newFullName}";
            }
        }

        if (isset($payload['username'])) {
            $newUsername = strtolower(trim((string) $payload['username']));
            if ($newUsername === '') {
                return api_error('Username wajib diisi', null, 422);
            }
            if (! preg_match('/^[a-z0-9_]+$/', $newUsername)) {
                return api_error('Username hanya boleh huruf kecil, angka, atau garis bawah (_)', null, 422);
            }
            if ($newUsername !== (string) $target['username']) {
                $duplicate = $userModel
                    ->where('username', $newUsername)
                    ->where('user_id !=', $targetId)
                    ->first();
                if ($duplicate) {
                    return api_error('Username sudah digunakan', null, 409);
                }
                $data['username'] = $newUsername;
                $changes[]        = "username: @{$newUsername}";
            }
        }

        if (isset($payload['password']) && (string) $payload['password'] !== '') {
            $newPassword = (string) $payload['password'];
            if (mb_strlen($newPassword) < 6) {
                return api_error('Password minimal 6 karakter', null, 422);
            }
            $data['password_hash'] = password_hash($newPassword, PASSWORD_DEFAULT);
            $changes[]             = 'password diperbarui';
        }

        if (array_key_exists('is_active', $payload)) {
            $nextActive = ((int) $payload['is_active']) === 0 ? 0 : 1;
            $actorId    = $this->resolveActorId(0);

            if ($nextActive === 0 && $actorId > 0 && $actorId === $targetId) {
                return api_error('Tidak dapat menonaktifkan akun yang sedang digunakan', null, 422);
            }

            if ($nextActive !== (int) $target['is_active']) {
                $data['is_active'] = $nextActive;
                $changes[]         = $nextActive === 1 ? 'diaktifkan' : 'dinonaktifkan';
            }
        }

        if ($data !== []) {
            $db = \Config\Database::connect();
            $db->transStart();

            $userModel->update($targetId, $data);

            $actorId = $this->resolveActorId($targetId);
            (new ActivityHistoryModel())->insert([
                'user_id'       => $actorId,
                'activity_type' => 'USER_UPDATED',
                'description'   => "Memperbarui user {$target['username']} (" . implode(', ', $changes) . ')',
                'activity_date' => date('Y-m-d H:i:s'),
            ]);

            $db->transComplete();

            if ($db->transStatus() === false) {
                return api_error('Gagal memperbarui data user', null, 500);
            }
        }

        $updated = $userModel->select('user_id, username, full_name, created_at, is_active')->find($targetId);

        return api_success($this->formatUser($updated ?: []), 'Data user berhasil diperbarui');
    }
}