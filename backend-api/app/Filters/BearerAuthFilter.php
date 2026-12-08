<?php

namespace App\Filters;

use App\Models\UserModel;
use CodeIgniter\Filters\FilterInterface;
use CodeIgniter\HTTP\RequestInterface;
use CodeIgniter\HTTP\ResponseInterface;

class BearerAuthFilter implements FilterInterface
{
    public function before(RequestInterface $request, $arguments = null)
    {
        helper('api');

        $authHeader = $request->getHeaderLine('Authorization');
        if (! preg_match('/^Bearer\s+(.+)$/i', trim($authHeader), $matches)) {
            return api_error('Token autentikasi tidak ditemukan. Silakan login terlebih dahulu.', null, 401);
        }

        $decoded = base64_decode($matches[1], true);
        if ($decoded === false || substr_count($decoded, ':') < 2) {
            return api_error('Format token tidak valid.', null, 401);
        }

        [$userId, $username] = explode(':', $decoded, 3);
        $user = (new UserModel())->find((int) $userId);

        if (! $user || $user['username'] !== $username) {
            return api_error('Token tidak dikenali.', null, 401);
        }

        if ((int) ($user['is_active'] ?? 0) !== 1) {
            return api_error('Akun Anda dinonaktifkan.', null, 403);
        }

        // Simpan user yang sedang login ke property request agar bisa dipakai di semua controller
        $request->authUser = $user;
    }

    public function after(RequestInterface $request, ResponseInterface $response, $arguments = null)
    {
    }
}