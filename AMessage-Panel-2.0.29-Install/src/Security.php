<?php
declare(strict_types=1);

namespace SeparePanel;

use PDO;

final class Security
{
    public static function e(?string $value): string
    {
        return htmlspecialchars((string) $value, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
    }

    public static function jsonResponse(array $data, int $statusCode = 200): never
    {
        http_response_code($statusCode);
        header('Content-Type: application/json; charset=utf-8');
        header('Cache-Control: no-store, no-cache, must-revalidate');
        echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        exit;
    }

    public static function readJsonBody(int $maxBytes = 131072): array
    {
        $raw = file_get_contents('php://input', false, null, 0, $maxBytes + 1);
        if ($raw === false || trim($raw) === '') {
            return [];
        }
        if (strlen($raw) > $maxBytes) {
            self::jsonResponse(['ok' => false, 'error' => 'Payload too large'], 413);
        }
        $decoded = json_decode($raw, true);
        if (!is_array($decoded)) {
            self::jsonResponse(['ok' => false, 'error' => 'Invalid JSON body'], 400);
        }
        return $decoded;
    }

    public static function hashPassword(string $password): string
    {
        if (defined('PASSWORD_ARGON2ID')) {
            return password_hash($password, PASSWORD_ARGON2ID);
        }
        return password_hash($password, PASSWORD_BCRYPT, ['cost' => 12]);
    }

    public static function verifyPassword(string $password, string $hash): bool
    {
        return password_verify($password, $hash);
    }

    public static function getBearerToken(): string
    {
        $header = $_SERVER['HTTP_AUTHORIZATION'] ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION'] ?? '';
        if ($header === '' && function_exists('apache_request_headers')) {
            $headers = apache_request_headers();
            foreach ($headers as $k => $v) {
                if (strcasecmp((string) $k, 'Authorization') === 0) {
                    $header = (string) $v;
                    break;
                }
            }
        }
        if (preg_match('/^Bearer\s+([A-Za-z0-9\-_\.=]+)$/i', trim($header), $m)) {
            return $m[1];
        }
        return '';
    }

    public static function clientIp(): string
    {
        return trim((string) ($_SERVER['REMOTE_ADDR'] ?? '0.0.0.0'));
    }

    public static function normalizeIranPhone(?string $raw): string
    {
        if ($raw === null) {
            return '';
        }
        $digits = strtr(trim($raw), [
            '۰' => '0', '۱' => '1', '۲' => '2', '۳' => '3', '۴' => '4',
            '۵' => '5', '۶' => '6', '۷' => '7', '۸' => '8', '۹' => '9',
            '٠' => '0', '١' => '1', '٢' => '2', '٣' => '3', '٤' => '4',
            '٥' => '5', '٦' => '6', '٧' => '7', '٨' => '8', '٩' => '9',
        ]);
        $digits = preg_replace('/[^\d+]/', '', $digits) ?? '';
        if (str_starts_with($digits, '+98')) {
            $digits = '0' . substr($digits, 3);
        } elseif (str_starts_with($digits, '0098')) {
            $digits = '0' . substr($digits, 4);
        } elseif (str_starts_with($digits, '98') && strlen($digits) === 12) {
            $digits = '0' . substr($digits, 2);
        } elseif (str_starts_with($digits, '9') && strlen($digits) === 10) {
            $digits = '0' . $digits;
        }
        return preg_match('/^09\d{9}$/', $digits) ? $digits : '';
    }

    public static function normalizeEmail(?string $raw): string
    {
        $email = strtolower(trim((string) $raw));
        return filter_var($email, FILTER_VALIDATE_EMAIL) ? $email : '';
    }

    public static function normalizeSender(string $raw): string
    {
        $stripped = preg_replace('/[\x{200C}\x{200D}\x{200E}\x{200F}\x{202A}-\x{202E}\x{2066}-\x{2069}\x{FEFF}]+/u', '', trim($raw)) ?? trim($raw);
        $digits = strtr($stripped, [
            '۰' => '0', '۱' => '1', '۲' => '2', '۳' => '3', '۴' => '4',
            '۵' => '5', '۶' => '6', '۷' => '7', '۸' => '8', '۹' => '9',
            '٠' => '0', '١' => '1', '٢' => '2', '٣' => '3', '٤' => '4',
            '٥' => '5', '٦' => '6', '٧' => '7', '٨' => '8', '٩' => '9',
        ]);
        $cleaned = preg_replace('/[\s\-()._]+/', '', $digits) ?? '';
        if (str_starts_with($cleaned, '+98')) {
            $cleaned = '98' . substr($cleaned, 3);
        } elseif (str_starts_with($cleaned, '0098')) {
            $cleaned = '98' . substr($cleaned, 4);
        } elseif (str_starts_with($cleaned, '09') && strlen($cleaned) === 11) {
            $cleaned = '98' . substr($cleaned, 1);
        } elseif (str_starts_with($cleaned, '0') && strlen($cleaned) >= 5 && preg_match('/^0\d+$/', $cleaned)) {
            $cleaned = '98' . substr($cleaned, 1);
        } elseif (strlen($cleaned) === 10 && preg_match('/^9\d{9}$/', $cleaned)) {
            $cleaned = '98' . $cleaned;
        }
        return strtolower($cleaned);
    }

    /**
     * Generates all equivalent canonical/variant forms of a sender or shortcode
     * (e.g. 0912..., 98912..., +98912..., 0098912..., 30001234, 9830001234, +9830001234, 030001234)
     * so duplicate checks catch pre-registered senders regardless of formatting.
     *
     * @return list<string>
     */
    public static function senderCandidates(string $rawSender, string $clientNormalized = ''): array
    {
        $map = [
            '۰' => '0', '۱' => '1', '۲' => '2', '۳' => '3', '۴' => '4',
            '۵' => '5', '۶' => '6', '۷' => '7', '۸' => '8', '۹' => '9',
            '٠' => '0', '١' => '1', '٢' => '2', '٣' => '3', '٤' => '4',
            '٥' => '5', '٦' => '6', '٧' => '7', '٨' => '8', '٩' => '9',
        ];
        $candidates = [];
        foreach ([$rawSender, $clientNormalized] as $src) {
            $stripped = preg_replace('/[\x{200C}\x{200D}\x{200E}\x{200F}\x{202A}-\x{202E}\x{2066}-\x{2069}\x{FEFF}]+/u', '', trim($src)) ?? trim($src);
            $trimmed = strtolower(preg_replace('/[\s\-()._]+/', '', strtr($stripped, $map)) ?? '');
            if ($trimmed === '') {
                continue;
            }
            $candidates[] = $trimmed;
            $norm = self::normalizeSender($trimmed);
            if ($norm !== '') {
                $candidates[] = $norm;
            }

            // Strip country/leading zero prefixes to obtain core digits when numeric
            $core = $trimmed;
            if (str_starts_with($core, '+98')) {
                $core = substr($core, 3);
            } elseif (str_starts_with($core, '0098')) {
                $core = substr($core, 4);
            } elseif (str_starts_with($core, '98') && strlen($core) >= 6) {
                $core = substr($core, 2);
            } elseif (str_starts_with($core, '0') && strlen($core) >= 5) {
                $core = substr($core, 1);
            }

            if ($core !== '' && preg_match('/^\d{4,15}$/', $core)) {
                $candidates[] = '98' . $core;
                $candidates[] = '+98' . $core;
                $candidates[] = '0098' . $core;
                $candidates[] = '0' . $core;
                $candidates[] = $core;
            }
        }

        return array_values(array_unique(array_filter($candidates, static fn (string $v): bool => $v !== '')));
    }

    /**
     * Normalizes a PREFIX_BLOCK value (strips wildcards, spaces, invisible chars, converts Persian digits)
     * and returns all prefix forms (98..., +98..., 0..., raw core) for accurate prefix matching.
     *
     * @return list<string>
     */
    public static function prefixCandidates(string $rawPrefix): array
    {
        $stripped = preg_replace('/[\x{200C}\x{200D}\x{200E}\x{200F}\x{202A}-\x{202E}\x{2066}-\x{2069}\x{FEFF}]+/u', '', trim($rawPrefix)) ?? trim($rawPrefix);
        $digits = strtr($stripped, [
            '۰' => '0', '۱' => '1', '۲' => '2', '۳' => '3', '۴' => '4',
            '۵' => '5', '۶' => '6', '۷' => '7', '۸' => '8', '۹' => '9',
            '٠' => '0', '١' => '1', '٢' => '2', '٣' => '3', '٤' => '4',
            '٥' => '5', '٦' => '6', '٧' => '7', '٨' => '8', '٩' => '9',
        ]);
        $clean = rtrim(strtolower(preg_replace('/[\s\-()._]+/', '', $digits) ?? ''), '%*');
        if ($clean === '') {
            return [];
        }
        $out = [$clean];
        $core = $clean;
        if (str_starts_with($core, '+98')) {
            $core = substr($core, 3);
        } elseif (str_starts_with($core, '0098')) {
            $core = substr($core, 4);
        } elseif (str_starts_with($core, '98') && strlen($core) >= 4) {
            $core = substr($core, 2);
        } elseif (str_starts_with($core, '0') && strlen($core) >= 3) {
            $core = substr($core, 1);
        }
        if ($core !== '' && preg_match('/^\d{2,15}$/', $core)) {
            $out[] = '98' . $core;
            $out[] = '+98' . $core;
            $out[] = '0098' . $core;
            $out[] = '0' . $core;
            $out[] = $core;
        }
        return array_values(array_unique(array_filter($out, static fn (string $v): bool => $v !== '')));
    }

    public static function normalizeSpamRuleValue(string $raw, string $ruleType): string
    {
        $stripped = preg_replace('/[\x{200C}\x{200D}\x{200E}\x{200F}\x{202A}-\x{202E}\x{2066}-\x{2069}\x{FEFF}]+/u', '', trim($raw)) ?? trim($raw);
        if ($stripped === '') {
            return '';
        }

        if ($ruleType === 'KEYWORD_BLOCK') {
            $collapsed = preg_replace('/\s+/u', ' ', $stripped) ?? $stripped;
            return function_exists('mb_strtolower')
                ? mb_strtolower(trim($collapsed), 'UTF-8')
                : strtolower(trim($collapsed));
        }

        $digits = strtr($stripped, [
            '۰' => '0', '۱' => '1', '۲' => '2', '۳' => '3', '۴' => '4',
            '۵' => '5', '۶' => '6', '۷' => '7', '۸' => '8', '۹' => '9',
            '٠' => '0', '١' => '1', '٢' => '2', '٣' => '3', '٤' => '4',
            '٥' => '5', '٦' => '6', '٧' => '7', '٨' => '8', '٩' => '9',
        ]);
        $clean = strtolower(preg_replace('/[\s\-()._]+/', '', $digits) ?? '');

        if ($ruleType === 'PREFIX_BLOCK') {
            $clean = rtrim($clean, '%*');
            if ($clean === '') {
                return '';
            }
            $core = $clean;
            if (str_starts_with($core, '+98')) {
                $core = substr($core, 3);
            } elseif (str_starts_with($core, '0098')) {
                $core = substr($core, 4);
            } elseif (str_starts_with($core, '98') && strlen($core) >= 4) {
                $core = substr($core, 2);
            } elseif (str_starts_with($core, '0') && strlen($core) >= 3) {
                $core = substr($core, 1);
            }
            if ($core !== '' && preg_match('/^\d{2,15}$/', $core)) {
                return '98' . $core;
            }
            return $clean;
        }

        // BLACKLIST
        if ($clean === '') {
            return '';
        }
        $core = $clean;
        if (str_starts_with($core, '+98')) {
            $core = substr($core, 3);
        } elseif (str_starts_with($core, '0098')) {
            $core = substr($core, 4);
        } elseif (str_starts_with($core, '98') && strlen($core) >= 6) {
            $core = substr($core, 2);
        } elseif (str_starts_with($core, '0') && strlen($core) >= 5) {
            $core = substr($core, 1);
        }
        if ($core !== '' && preg_match('/^\d{4,15}$/', $core)) {
            return '98' . $core;
        }
        return $clean;
    }

    public static function normalizePromoCode(string $raw): string
    {
        $stripped = preg_replace('/[\x{200C}\x{200D}\x{200E}\x{200F}\x{202A}-\x{202E}\x{2066}-\x{2069}\x{FEFF}\s]+/u', '', trim($raw)) ?? trim($raw);
        $digits = strtr($stripped, [
            '۰' => '0', '۱' => '1', '۲' => '2', '۳' => '3', '۴' => '4',
            '۵' => '5', '۶' => '6', '۷' => '7', '۸' => '8', '۹' => '9',
            '٠' => '0', '١' => '1', '٢' => '2', '٣' => '3', '٤' => '4',
            '٥' => '5', '٦' => '6', '٧' => '7', '٨' => '8', '٩' => '9',
        ]);
        return strtoupper($digits);
    }

    public static function toPersianDigits(string $input): string
    {
        return strtr($input, [
            '0' => '۰', '1' => '۱', '2' => '۲', '3' => '۳', '4' => '۴',
            '5' => '۵', '6' => '۶', '7' => '۷', '8' => '۸', '9' => '۹',
        ]);
    }

    /**
     * Converts a UTC MySQL datetime string ("Y-m-d H:i:s" or date) to Jalali (Tehran timezone).
     */
    public static function toJalali(?string $utcDateTime, bool $withTime = true, bool $shortDateOnly = false): string
    {
        if ($utcDateTime === null || trim($utcDateTime) === '' || $utcDateTime === '-') {
            return '-';
        }
        try {
            $tzUtc = new \DateTimeZone('UTC');
            $tzTeh = new \DateTimeZone('Asia/Tehran');
            $dt = new \DateTimeImmutable(trim($utcDateTime), $tzUtc);
            $local = $dt->setTimezone($tzTeh);
            $gy = (int) $local->format('Y');
            $gm = (int) $local->format('n');
            $gd = (int) $local->format('j');

            $gDaysInMonth = [31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31];
            $jDaysInMonth = [31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29];

            $gy2 = $gy - 1600;
            $gm2 = $gm - 1;
            $gd2 = $gd - 1;

            $gDayNo = 365 * $gy2 + intdiv($gy2 + 3, 4) - intdiv($gy2 + 99, 100) + intdiv($gy2 + 399, 400);
            for ($i = 0; $i < $gm2; ++$i) {
                $gDayNo += $gDaysInMonth[$i];
            }
            if ($gm2 > 1 && (($gy % 4 === 0 && $gy % 100 !== 0) || ($gy % 400 === 0))) {
                ++$gDayNo;
            }
            $gDayNo += $gd2;

            $jDayNo = $gDayNo - 79;
            $jNp = intdiv($jDayNo, 12053);
            $jDayNo %= 12053;
            $jy = 979 + 33 * $jNp + 4 * intdiv($jDayNo, 1461);
            $jDayNo %= 1461;
            if ($jDayNo >= 366) {
                $jy += intdiv($jDayNo - 1, 365);
                $jDayNo = ($jDayNo - 1) % 365;
            }
            for ($i = 0; $i < 11 && $jDayNo >= $jDaysInMonth[$i]; ++$i) {
                $jDayNo -= $jDaysInMonth[$i];
            }
            $jm = $i + 1;
            $jd = $jDayNo + 1;

            if ($shortDateOnly) {
                return self::toPersianDigits(sprintf('%02d/%02d', $jm, $jd));
            }
            $dateStr = sprintf('%04d/%02d/%02d', $jy, $jm, $jd);
            if ($withTime) {
                $dateStr .= ' ' . $local->format('H:i');
            }
            return self::toPersianDigits($dateStr);
        } catch (\Throwable) {
            return (string) $utcDateTime;
        }
    }

    public static function enforceRateLimit(PDO $pdo, string $bucket, int $maxHits, int $windowSeconds): void
    {
        $now = time();
        $stmt = $pdo->prepare('SELECT hits, window_start FROM rate_limits WHERE limit_key = ? LIMIT 1');
        $stmt->execute([$bucket]);
        $row = $stmt->fetch();

        if (!$row || ($now - (int) $row['window_start']) >= $windowSeconds) {
            $upsert = $pdo->prepare(
                'INSERT INTO rate_limits (limit_key, hits, window_start) VALUES (?, 1, ?)
                 ON DUPLICATE KEY UPDATE hits = 1, window_start = VALUES(window_start)'
            );
            $upsert->execute([$bucket, $now]);
            return;
        }

        $hits = (int) $row['hits'];
        if ($hits >= $maxHits) {
            self::jsonResponse([
                'ok' => false,
                'error' => 'تعداد درخواست‌ها بیش از حد مجاز است. لطفاً کمی بعد دوباره تلاش کنید.',
                'code' => 'RATE_LIMITED',
            ], 429);
        }

        $inc = $pdo->prepare('UPDATE rate_limits SET hits = hits + 1 WHERE limit_key = ?');
        $inc->execute([$bucket]);
    }

    public static function effectiveHmacSecret(): string
    {
        $secret = Env::get('HMAC_SECRET', '');
        if ($secret === '' || str_starts_with($secret, 'CHANGE_ME')) {
            return hash('sha256', __DIR__ . Env::get('DB_PASS', 'fallback'));
        }
        return $secret;
    }

    public static function hmacSecretSource(): string
    {
        $secret = Env::get('HMAC_SECRET', '');
        return ($secret === '' || str_starts_with($secret, 'CHANGE_ME')) ? 'derived' : 'env';
    }

    public static function signPayload(array $payload): string
    {
        $secret = self::effectiveHmacSecret();
        ksort($payload);
        $canonical = json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        return hash_hmac('sha256', (string) $canonical, $secret);
    }

    private static function tokenCipherKey(): string
    {
        $secret = Env::get('HMAC_SECRET', '');
        if ($secret === '' || str_starts_with($secret, 'CHANGE_ME')) {
            $secret = __DIR__ . '|' . Env::get('DB_PASS', 'fallback') . '|' . Env::get('DB_NAME', 'separe');
        }
        return hash('sha256', 'bazaar_tok_aes_v1:' . $secret, true);
    }

    public static function encryptToken(string $plain): string
    {
        if ($plain === '' || !function_exists('openssl_encrypt')) {
            return '';
        }
        $key = self::tokenCipherKey();
        $iv = random_bytes(12);
        $tag = '';
        $cipher = openssl_encrypt($plain, 'aes-256-gcm', $key, OPENSSL_RAW_DATA, $iv, $tag);
        if ($cipher === false || $tag === '') {
            return '';
        }
        return 'v1:' . base64_encode($iv . $tag . $cipher);
    }

    public static function decryptToken(?string $encoded): string
    {
        if ($encoded === null || $encoded === '' || !str_starts_with($encoded, 'v1:') || !function_exists('openssl_decrypt')) {
            return '';
        }
        $raw = base64_decode(substr($encoded, 3), true);
        if ($raw === false || strlen($raw) <= 28) {
            return '';
        }
        $iv = substr($raw, 0, 12);
        $tag = substr($raw, 12, 16);
        $cipher = substr($raw, 28);
        $plain = openssl_decrypt($cipher, 'aes-256-gcm', self::tokenCipherKey(), OPENSSL_RAW_DATA, $iv, $tag);
        return is_string($plain) ? $plain : '';
    }

    public static function startAdminSession(): void
    {
        if (session_status() === PHP_SESSION_ACTIVE) {
            return;
        }
        $isHttps = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off')
            || (($_SERVER['SERVER_PORT'] ?? '') === '443');
        session_set_cookie_params([
            'lifetime' => 86400,
            'path' => '/',
            'secure' => $isHttps,
            'httponly' => true,
            'samesite' => 'Lax',
        ]);
        session_name('SEPARE_ADMIN_SID');
        session_start();
    }

    public static function csrfToken(): string
    {
        self::startAdminSession();
        if (empty($_SESSION['csrf_token'])) {
            $_SESSION['csrf_token'] = bin2hex(random_bytes(32));
        }
        return (string) $_SESSION['csrf_token'];
    }

    public static function verifyCsrf(?string $token): bool
    {
        self::startAdminSession();
        $expected = (string) ($_SESSION['csrf_token'] ?? '');
        return $expected !== '' && $token !== null && hash_equals($expected, $token);
    }

    public static function auditLog(
        PDO $pdo,
        ?int $adminId,
        string $action,
        ?string $targetType = null,
        ?string $targetId = null,
        ?string $details = null
    ): void {
        try {
            $stmt = $pdo->prepare(
                'INSERT INTO admin_audit_logs (admin_id, action, target_type, target_id, details, ip_address)
                 VALUES (?, ?, ?, ?, ?, ?)'
            );
            $stmt->execute([$adminId, $action, $targetType, $targetId, $details, self::clientIp()]);
        } catch (\Throwable) {
            // Never crash primary flow on audit write failure
        }
    }
}
