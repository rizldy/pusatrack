<?php

use CodeIgniter\HTTP\ResponseInterface;

if (! function_exists('api_success')) {
    function api_success(mixed $data = null, string $message = 'Berhasil', int $code = 200): ResponseInterface
    {
        return service('response')
            ->setStatusCode($code)
            ->setJSON([
                'status'  => 'success',
                'message' => $message,
                'data'    => $data,
                'errors'  => null,
            ]);
    }
}

if (! function_exists('api_error')) {
    function api_error(string $message = 'Terjadi kesalahan', mixed $errors = null, int $code = 400): ResponseInterface
    {
        return service('response')
            ->setStatusCode($code)
            ->setJSON([
                'status'  => 'error',
                'message' => $message,
                'data'    => null,
                'errors'  => $errors,
            ]);
    }
}