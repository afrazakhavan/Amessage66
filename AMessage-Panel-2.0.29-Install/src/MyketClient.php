<?php
declare(strict_types=1);

namespace SeparePanel;

use PDO;

/**
 * کلاینت رسمی سرورساید برای استعلام و تایید خریدها و اشتراک‌های مایکت (Myket Developer API v2).
 *
 * مستندات رسمی مایکت:
 *   - اشتراک‌ها:  GET https://developer.myket.ir/api/partners/applications/{packageName}/purchases/subscriptions/{sku}/tokens/{token}
 *   - درون‌برنامه: GET https://developer.myket.ir/api/applications/{packageName}/purchases/products/{sku}/tokens/{token}
 *   - هدر احراز هویت: X-Access-Token: {MYKET_ACCESS_TOKEN}
 */
final class MyketClient
{
    private const DEFAULT_BASE_URL = 'https://developer.myket.ir';
    private const VALIDATE_SUB_URL = '/api/partners/applications/%s/purchases/subscriptions/%s/tokens/%s';
    private const VALIDATE_INAPP_URL = '/api/applications/%s/purchases/products/%s/tokens/%s';
    private const VALIDATE_INAPP_PARTNER_URL = '/api/partners/applications/%s/purchases/products/%s/tokens/%s';
    private const USER_AGENT = 'SeparePayamak-Backend/1.0';

    private static function baseUrl(): string
    {
        $override = trim((string) Env::get('MYKET_DEVAPI_BASE_URL', ''));
        return $override !== '' ? rtrim($override, '/') : self::DEFAULT_BASE_URL;
    }

    public static function sanitizeCredential(string $raw): string
    {
        $clean = preg_replace('/[\s\x{200B}-\x{200F}\x{202A}-\x{202E}\x{2066}-\x{2069}\x{FEFF}\x{00A0}]+/u', '', $raw) ?? '';
        return trim($clean, "\"'`");
    }

    public static function getAccessToken(PDO $pdo): string
    {
        return self::sanitizeCredential(Database::getSetting(
            $pdo,
            'myket_access_token',
            Env::get('MYKET_ACCESS_TOKEN', '')
        ));
    }

    public static function resolvePackageName(PDO $pdo): string
    {
        $pkg = trim((string) Database::getSetting(
            $pdo,
            'myket_package_name',
            Env::get('MYKET_PACKAGE_NAME', '')
        ));
        if ($pkg === '') {
            $pkg = trim((string) Database::getSetting(
                $pdo,
                'bazaar_package_name',
                Env::get('BAZAAR_PACKAGE_NAME', 'com.AMessage.apktak')
            ));
        }
        return $pkg !== '' ? $pkg : 'com.AMessage.apktak';
    }

    public static function isConfigured(PDO $pdo): bool
    {
        return self::resolvePackageName($pdo) !== '' && self::getAccessToken($pdo) !== '';
    }

    public static function getCredentialStatus(PDO $pdo): array
    {
        $pkg = self::resolvePackageName($pdo);
        $accessToken = self::getAccessToken($pdo);
        return [
            'package_name' => $pkg,
            'has_access_token' => $accessToken !== '',
            'ready' => $pkg !== '' && $accessToken !== '',
        ];
    }

    public static function testConnection(PDO $pdo): array
    {
        $status = self::getCredentialStatus($pdo);
        $token = self::getAccessToken($pdo);
        $pkg = (string) $status['package_name'];

        if ($token === '') {
            return [
                'ok' => false,
                'error' => 'توکن دسترسی مایکت (Access Token) هنوز در پنل ثبت نشده است.',
                'status' => $status,
            ];
        }

        $probeUrl = sprintf(
            self::baseUrl() . self::VALIDATE_SUB_URL,
            rawurlencode($pkg),
            rawurlencode('test_connection_probe'),
            rawurlencode('test_connection_probe')
        );
        $res = self::callEndpoint($probeUrl, $token);
        if (($res['curl_error'] ?? '') !== '') {
            return [
                'ok' => false,
                'error' => 'اتصال از سرور شما به developer.myket.ir برقرار نشد: ' . $res['curl_error'] . ' — خروجی HTTPS سرور (فایروال/cURL) را بررسی کنید.',
                'status' => $status,
            ];
        }

        $code = (int) ($res['http_code'] ?? 0);
        $rawBody = (string) ($res['raw_body'] ?? '');
        if ($code === 401 || $code === 403) {
            $detail = self::extractErrorDetail($res['json'] ?? null, $rawBody);
            return [
                'ok' => false,
                'error' => 'توکن دسترسی مایکت (X-Access-Token) پذیرفته نشد (HTTP ' . $code . '). توکن را از «پنل توسعه‌دهندگان مایکت ← سرویس‌های مایکت / API پرداخت ← Access Token» دریافت و با پکیج‌نام مطابقت دهید.'
                    . ($detail !== '' ? ' — پاسخ: ' . mb_substr($detail, 0, 160) : ''),
                'status' => $status,
            ];
        }

        $looksLikeHtml = stripos($rawBody, '<html') !== false || stripos($rawBody, '<!doctype') !== false;
        if (in_array($code, [200, 400, 404], true) && !$looksLikeHtml) {
            return [
                'ok' => true,
                'message' => 'اتصال به سرور مایکت (Developer API v2) سالم است و Access Token پذیرفته شد.',
                'status' => $status,
            ];
        }

        $detail = self::extractErrorDetail($res['json'] ?? null, $rawBody);
        return [
            'ok' => false,
            'error' => 'پاسخ غیرعادی از سرور مایکت دریافت شد (کد HTTP ' . $code . ')'
                . ($detail !== '' ? ' — ' . mb_substr($detail, 0, 160) : ''),
            'status' => $status,
        ];
    }

    public static function validateSubscriptionPurchase(
        PDO $pdo,
        string $sku,
        string $purchaseToken,
        int $fallbackDurationDays = 0
    ): array {
        $packageName = self::resolvePackageName($pdo);
        $accessToken = self::getAccessToken($pdo);

        if ($accessToken === '') {
            return [
                'ok' => false,
                'error' => 'تنظیمات اتصال مایکت (Access Token) در پنل مدیریت تکمیل نشده است.',
                'code' => 'MYKET_NOT_CONFIGURED',
            ];
        }

        $subUrl = sprintf(
            self::baseUrl() . self::VALIDATE_SUB_URL,
            rawurlencode($packageName),
            rawurlencode($sku),
            rawurlencode($purchaseToken)
        );
        $res = self::callEndpoint($subUrl, $accessToken);

        // اگر مایکت تاخیر کوتاه ثبت رسید داشته باشد یک‌بار پس از ۵۰۰ میلی‌ثانیه تکرار کن
        if (($res['curl_error'] ?? '') === '' && (int) ($res['http_code'] ?? 0) === 404) {
            usleep(500_000);
            $res = self::callEndpoint($subUrl, $accessToken);
        }

        // در صورت 400/404 از مسیر اشتراک، مسیر خرید درون‌برنامه‌ای (Managed/In-App) را بررسی کن
        $subCode = (int) ($res['http_code'] ?? 0);
        if (($res['curl_error'] ?? '') === '' && in_array($subCode, [400, 403, 404], true)) {
            $inappCandidates = [
                sprintf(self::baseUrl() . self::VALIDATE_INAPP_URL, rawurlencode($packageName), rawurlencode($sku), rawurlencode($purchaseToken)),
                sprintf(self::baseUrl() . self::VALIDATE_INAPP_PARTNER_URL, rawurlencode($packageName), rawurlencode($sku), rawurlencode($purchaseToken)),
            ];
            foreach ($inappCandidates as $inappUrl) {
                $inappRes = self::callEndpoint($inappUrl, $accessToken);
                if (($inappRes['curl_error'] ?? '') !== '') {
                    continue;
                }
                $inappCode = (int) ($inappRes['http_code'] ?? 0);
                $inappData = $inappRes['json'] ?? null;
                if ($inappCode >= 200 && $inappCode < 300 && is_array($inappData)) {
                    $purchaseState = (int) ($inappData['purchaseState'] ?? 0);
                    if ($purchaseState === 1) {
                        return [
                            'ok' => false,
                            'error' => 'این خرید توسط کاربر یا مایکت لغو یا بازپرداخت شده است.',
                            'code' => 'MYKET_INVALID_PURCHASE',
                            'http_code' => $inappCode,
                            'raw' => $inappData,
                            'raw_body' => $inappRes['raw_body'] ?? '',
                        ];
                    }
                    if ($purchaseState === 2) {
                        return [
                            'ok' => false,
                            'error' => 'پرداخت مایکت هنوز در وضعیت انتظار است و نهایی نشده است.',
                            'code' => 'MYKET_UPSTREAM_ERROR',
                            'http_code' => $inappCode,
                            'raw' => $inappData,
                            'raw_body' => $inappRes['raw_body'] ?? '',
                        ];
                    }
                    $initiationMs = self::normalizeTimestampMs($inappData['purchaseTime'] ?? ($inappData['startTimeMillis'] ?? (time() * 1000)));
                    if ($initiationMs <= 0) {
                        $initiationMs = (int) round(microtime(true) * 1000);
                    }
                    $days = $fallbackDurationDays > 0 ? $fallbackDurationDays : 30;
                    $validUntilMs = $initiationMs + ($days * 86400 * 1000);
                    $nowMs = (int) round(microtime(true) * 1000);
                    return [
                        'ok' => true,
                        'is_active' => $validUntilMs > $nowMs,
                        'valid_until_ms' => $validUntilMs,
                        'initiation_ms' => $initiationMs,
                        'auto_renewing' => false,
                        'http_code' => $inappCode,
                        'raw' => $inappData,
                        'raw_body' => $inappRes['raw_body'] ?? '',
                    ];
                }
                if ($subCode === 404 && in_array($inappCode, [401, 403], true)) {
                    $res = $inappRes;
                }
            }
        }

        if (($res['curl_error'] ?? '') !== '') {
            return [
                'ok' => false,
                'error' => 'خطا در ارتباط با سرور مایکت: ' . $res['curl_error'],
                'code' => 'MYKET_NETWORK_ERROR',
            ];
        }

        $httpCode = (int) ($res['http_code'] ?? 0);
        $data = $res['json'] ?? null;
        $rawBody = (string) ($res['raw_body'] ?? '');

        if ($httpCode === 401 || $httpCode === 403) {
            $detail = self::extractErrorDetail($data, $rawBody);
            $hint = $detail !== '' ? " — {$detail}" : '';
            return [
                'ok' => false,
                'error' => 'دسترسی سرور به سرویس تایید خرید مایکت رد شد (کد ' . $httpCode . $hint . '). لطفاً در پنل مدیریت ← پلن‌ها و مارکت‌ها، توکن Access Token مایکت و تطابق Package Name را بررسی کنید.',
                'code' => 'MYKET_FORBIDDEN',
                'http_code' => $httpCode,
                'raw' => $data,
                'raw_body' => $rawBody,
            ];
        }

        if ($httpCode === 404) {
            $detail = self::extractErrorDetail($data, $rawBody);
            $hint = $detail !== '' ? " — {$detail}" : '';
            return [
                'ok' => false,
                'error' => 'رسید خرید از سوی مایکت معتبر شناخته نشد (کد 404' . $hint . '). لطفاً از تطابق Package Name و SKU در پنل با پنل مایکت مطمئن شوید.',
                'code' => 'MYKET_NOT_FOUND',
                'http_code' => $httpCode,
                'raw' => $data,
                'raw_body' => $rawBody,
            ];
        }

        if ($httpCode >= 400 && $httpCode < 500) {
            $detail = self::extractErrorDetail($data, $rawBody);
            $hint = $detail !== '' ? " — {$detail}" : '';
            return [
                'ok' => false,
                'error' => 'رسید خرید از سوی مایکت معتبر شناخته نشد (کد ' . $httpCode . $hint . ').',
                'code' => 'MYKET_INVALID_PURCHASE',
                'http_code' => $httpCode,
                'raw' => $data,
                'raw_body' => $rawBody,
            ];
        }

        if ($httpCode < 200 || $httpCode >= 300 || !is_array($data)) {
            return [
                'ok' => false,
                'error' => 'پاسخ نامعتبر از سرویس مایکت (کد ' . $httpCode . ').',
                'code' => 'MYKET_UPSTREAM_ERROR',
                'http_code' => $httpCode,
                'raw' => $data,
                'raw_body' => $rawBody,
            ];
        }

        if (isset($data['purchaseState']) && (int) $data['purchaseState'] === 1) {
            return [
                'ok' => false,
                'error' => 'این خرید توسط کاربر یا مایکت لغو یا بازپرداخت شده است.',
                'code' => 'MYKET_INVALID_PURCHASE',
                'http_code' => $httpCode,
                'raw' => $data,
                'raw_body' => $rawBody,
            ];
        }

        $initiationMs = self::normalizeTimestampMs(
            $data['startTimeMillis']
                ?? ($data['initiationTime']
                ?? ($data['purchaseTime'] ?? (time() * 1000)))
        );
        if ($initiationMs <= 0) {
            $initiationMs = (int) round(microtime(true) * 1000);
        }

        $validUntilMs = self::normalizeTimestampMs(
            $data['expiryTimeMillis']
                ?? ($data['validUntilTimestampMsec']
                ?? ($data['expiryTime'] ?? 0))
        );
        if ($validUntilMs <= 0) {
            $days = $fallbackDurationDays > 0 ? $fallbackDurationDays : 30;
            $validUntilMs = $initiationMs + ($days * 86400 * 1000);
        }

        $autoRenewing = !empty($data['autoRenewing']);
        $nowMs = (int) round(microtime(true) * 1000);
        $isActive = $validUntilMs > $nowMs;
        if (isset($data['paymentState']) && (int) $data['paymentState'] === 0 && !$isActive) {
            $isActive = false;
        }

        return [
            'ok' => true,
            'is_active' => $isActive,
            'valid_until_ms' => $validUntilMs,
            'initiation_ms' => $initiationMs,
            'auto_renewing' => $autoRenewing,
            'http_code' => $httpCode,
            'raw' => $data,
            'raw_body' => $rawBody,
        ];
    }

    public static function refreshPurchaseStatuses(
        PDO $pdo,
        int $limit = 40,
        float $timeBudgetSec = 0.0,
        bool $onlyStale = true,
        int $staleHours = 6
    ): array {
        if (!self::isConfigured($pdo)) {
            return [
                'ok' => false,
                'error' => 'تنظیمات اتصال مایکت (Access Token) در پنل تکمیل نشده است.',
                'code' => 'MYKET_NOT_CONFIGURED',
                'checked' => 0, 'verified_active' => 0, 'verified_expired' => 0, 'invalid' => 0,
                'errors' => 0, 'skipped' => 0, 'remaining' => 0, 'last_error' => '',
            ];
        }

        $limit = max(1, min(200, $limit));
        $startedAt = microtime(true);
        $staleSql = $onlyStale
            ? " AND (bp.updated_at < DATE_SUB(UTC_TIMESTAMP(), INTERVAL " . max(1, $staleHours) . " HOUR) OR bp.verification_status = 'pending_verification')"
            : '';

        $rowsStmt = $pdo->prepare(
            "SELECT bp.id, bp.bazaar_sku, bp.plan_code, bp.purchase_token_hash, bp.purchase_token_enc, bp.verification_status
             FROM bazaar_purchases bp
             WHERE bp.purchase_token_enc IS NOT NULL AND bp.purchase_token_enc <> ''
               AND bp.verification_status IN ('verified_active', 'verified_expired', 'bazaar_api_error', 'sku_mismatch', 'invalid_receipt', 'pending_verification')
               AND bp.app_market = 'myket'
               {$staleSql}
               AND NOT EXISTS (SELECT 1 FROM blocked_purchase_tokens bpt WHERE bpt.purchase_token_hash = bp.purchase_token_hash)
             ORDER BY bp.updated_at ASC, bp.id ASC
             LIMIT " . ($limit + 1)
        );
        $rowsStmt->execute();
        $rows = $rowsStmt->fetchAll();
        $remaining = max(0, count($rows) - $limit);
        $rows = array_slice($rows, 0, $limit);

        $planDaysStmt = $pdo->prepare('SELECT duration_days FROM subscription_plans WHERE bazaar_sku = ? ORDER BY is_active DESC, id ASC LIMIT 1');
        $updPurchase = $pdo->prepare(
            'UPDATE bazaar_purchases
             SET verification_status = ?, valid_until_at = ?, initiation_at = ?, auto_renewing = ?,
                 bazaar_http_code = ?, bazaar_response_json = ?, updated_at = UTC_TIMESTAMP()
             WHERE id = ?'
        );
        $updSub = $pdo->prepare(
            "UPDATE subscriptions
             SET status = ?, expires_at = ?, auto_renewing = ?, last_verified_at = UTC_TIMESTAMP()
             WHERE purchase_token_hash = ? AND status <> 'revoked'"
        );
        $touchPurchase = $pdo->prepare('UPDATE bazaar_purchases SET updated_at = UTC_TIMESTAMP() WHERE id = ?');

        $summary = [
            'ok' => true,
            'checked' => 0,
            'verified_active' => 0,
            'verified_expired' => 0,
            'invalid' => 0,
            'errors' => 0,
            'skipped' => 0,
            'remaining' => $remaining,
            'last_error' => '',
        ];

        foreach ($rows as $row) {
            if ($timeBudgetSec > 0.0 && (microtime(true) - $startedAt) > $timeBudgetSec) {
                $remaining++;
                $summary['remaining'] = $remaining;
                continue;
            }
            $token = Security::decryptToken((string) $row['purchase_token_enc']);
            if ($token === '') {
                $summary['skipped']++;
                $touchPurchase->execute([(int) $row['id']]);
                continue;
            }

            $planDaysStmt->execute([(string) $row['bazaar_sku']]);
            $durRow = $planDaysStmt->fetchColumn();
            $fallbackDays = $durRow ? max(1, (int) $durRow) : 30;

            $verify = self::validateSubscriptionPurchase($pdo, (string) $row['bazaar_sku'], $token, $fallbackDays);
            $summary['checked']++;

            if (!empty($verify['ok'])) {
                $isActive = !empty($verify['is_active']);
                $expiresSql = gmdate('Y-m-d H:i:s', (int) floor(((int) $verify['valid_until_ms']) / 1000));
                $startsSql = gmdate('Y-m-d H:i:s', (int) floor(((int) $verify['initiation_ms']) / 1000));
                $autoRenew = !empty($verify['auto_renewing']) ? 1 : 0;
                $newStatus = $isActive ? 'verified_active' : 'verified_expired';
                $rawJson = isset($verify['raw']) && is_array($verify['raw'])
                    ? mb_substr((string) json_encode($verify['raw'], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES), 0, 4000)
                    : null;

                $updPurchase->execute([$newStatus, $expiresSql, $startsSql, $autoRenew, (int) ($verify['http_code'] ?? 200), $rawJson, (int) $row['id']]);
                $updSub->execute([$isActive ? 'active' : 'expired', $expiresSql, $autoRenew, (string) $row['purchase_token_hash']]);

                if ($isActive) {
                    $summary['verified_active']++;
                } else {
                    $summary['verified_expired']++;
                }
                continue;
            }

            $code = (string) ($verify['code'] ?? '');
            if (in_array($code, ['MYKET_INVALID_PURCHASE', 'MYKET_NOT_FOUND'], true)) {
                $rawJson = !empty($verify['raw_body'])
                    ? mb_substr((string) $verify['raw_body'], 0, 1000)
                    : mb_substr((string) ($verify['error'] ?? ''), 0, 1000);
                $updPurchase->execute(['invalid_receipt', null, null, 0, (int) ($verify['http_code'] ?? 0), $rawJson, (int) $row['id']]);
                $summary['invalid']++;
            } else {
                $summary['errors']++;
                if ($summary['last_error'] === '' && !empty($verify['error'])) {
                    $summary['last_error'] = mb_substr((string) $verify['error'], 0, 320);
                }
                $touchPurchase->execute([(int) $row['id']]);
            }
        }

        $summary['ok'] = true;
        return $summary;
    }

    private static function callEndpoint(string $url, string $accessToken): array
    {
        $headers = [
            'Accept: application/json',
            'User-Agent: ' . self::USER_AGENT,
            'X-Access-Token: ' . $accessToken,
        ];

        $ch = curl_init($url);
        curl_setopt_array($ch, [
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_TIMEOUT => 15,
            CURLOPT_FOLLOWLOCATION => true,
            CURLOPT_HTTPHEADER => $headers,
        ]);
        $raw = curl_exec($ch);
        $httpCode = (int) curl_getinfo($ch, CURLINFO_HTTP_CODE);
        $curlErr = curl_error($ch);
        curl_close($ch);

        return [
            'http_code' => $httpCode,
            'curl_error' => $curlErr,
            'json' => is_string($raw) ? json_decode($raw, true) : null,
            'raw_body' => is_string($raw) ? $raw : '',
        ];
    }

    private static function normalizeTimestampMs(mixed $raw): int
    {
        $ts = (int) $raw;
        if ($ts > 0 && $ts < 10_000_000_000) {
            return $ts * 1000;
        }
        return $ts;
    }

    private static function extractErrorDetail(?array $json, string $rawBody): string
    {
        if (is_array($json)) {
            $detail = (string) ($json['error_description']
                ?? ($json['message']
                ?? ($json['errorMessage']
                ?? ($json['error'] ?? ($json['detail'] ?? '')))));
            if (is_array($json['error'] ?? null)) {
                $detail = (string) (($json['error']['message'] ?? '') ?: ($json['error']['code'] ?? ''));
            }
            $detail = trim(preg_replace('/\s+/u', ' ', strip_tags($detail)) ?? '');
            if ($detail !== '') {
                return mb_substr($detail, 0, 160);
            }
        }
        $trimmed = trim($rawBody);
        if ($trimmed === '' || stripos($trimmed, '<html') !== false || stripos($trimmed, '<!doctype') !== false || stripos($trimmed, '<style') !== false) {
            return '';
        }
        $plain = trim(preg_replace('/\s+/u', ' ', strip_tags($trimmed)) ?? '');
        if ($plain === '' || preg_match('/^[.#a-z0-9_-]+\s*\{/i', $plain)) {
            return '';
        }
        return mb_substr($plain, 0, 160);
    }
}
