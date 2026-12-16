<?php
declare(strict_types=1);

namespace SeparePanel;

use PDO;

final class BazaarClient
{
    private const DEV_AUTHORIZE_URL = 'https://pardakht.cafebazaar.ir/devapi/v2/auth/authorize/';
    private const AUTH_URL = 'https://pardakht.cafebazaar.ir/devapi/v2/auth/token/';

    /** آدرس سرویس توکن (قابل بازنویسی با BAZAAR_AUTH_TOKEN_URL برای تست/پروکسی) */
    private static function authTokenUrl(): string
    {
        $override = trim((string) Env::get('BAZAAR_AUTH_TOKEN_URL', ''));
        return ($override !== '') ? $override : self::AUTH_URL;
    }

    /** ترجمه خطاهای رسمی سرویس توکن کافه‌بازار به راهنمای دقیق فارسی (جدول خطاهای مستندات رسمی) */
    private static function mapAuthError(int $httpCode, ?array $json, string $rawBody): string
    {
        $err = is_array($json) ? (string) ($json['error'] ?? '') : '';
        $desc = is_array($json) ? trim((string) ($json['error_description'] ?? '')) : '';
        $detail = ($desc !== '') ? $desc : trim(strip_tags($rawBody));
        $detail = mb_substr($detail, 0, 200);

        if ($err === 'invalid_client' || $httpCode === 401) {
            return 'Client ID یا Client Secret معتبر نیست (invalid_client). کلیدها را از «پیشخان بازار ← تنظیمات ← API توسعه‌دهندگان (کلاینت‌ها)» بگیرید — نه از بخش ورود کاربران — و بدون فاصله اضافه کامل کپی کنید.'
                . ($detail !== '' ? ' — جزئیات: ' . $detail : '');
        }
        if ($err === 'invalid_grant') {
            return 'کد تایید نامعتبر است (invalid_grant). کد یک‌بارمصرف و کوتاه‌عمر است: یک کد تازه از لینک تایید همین پنجره بگیرید، در همان پنجره جای‌گذارید و مطمئن شوید «Redirect URI» ارسالی دقیقاً همان مقداری است که هنگام ساخت کلاینت در پنل کافه‌بازار ثبت کرده‌اید.'
                . ($detail !== '' ? ' — جزئیات: ' . $detail : '');
        }
        if ($err === 'invalid_request' || $err === 'unsupported_grant_type') {
            return 'فیلدهای ارسالی ناقص یا نامعتبر است (' . ($err !== '' ? $err : 'HTTP ' . $httpCode) . ').'
                . ($detail !== '' ? ' — جزئیات: ' . $detail : '');
        }
        if ($httpCode >= 400 && $httpCode < 500 && $detail !== '') {
            return 'کافه‌بازار درخواست را رد کرد (کد ' . $httpCode . '): ' . $detail;
        }
        return 'دریافت توکن از کافه‌بازار ناموفق بود (کد HTTP ' . $httpCode . ').'
            . ($detail !== '' ? ' — پاسخ: ' . $detail : '');
    }
    private const VALIDATE_SUB_URL = '/devapi/v2/api/applications/%s/subscriptions/%s/purchases/%s/';
    private const VALIDATE_INAPP_URL = '/devapi/v2/api/validate/%s/inapp/%s/purchases/%s/';
    /**
     * گزارش‌های مالی بازار — فهرست کامل پرداخت‌ها (۰/۰ = از ابتدا تا کنون).
     * مهم (v2.0.23): در مستندات عمومی API کافه‌بازار سرویس «فهرست همهٔ پرداخت‌ها» ثبت
     * نشده و سرور پرداخت بازار روی همهٔ اشکال این مسیر 404 برمی‌گرداند (آزمایش شد).
     * کاندیدها با شکل صحیح (خط تیره، بدون فاصله) حفظ شده‌اند تا اگر بازار این سرویس
     * را فعال کند، دریافت گزارش خودکار کار کند؛ تا آن زمان استعلام تک‌تک رسیدها
     * (مسیر رسمی validate) منبع داده واقعی باقی می‌ماند.
     */
    private const APP_PAYMENTS_URL_CANDIDATES = [
        '/devapi/v2/api/app-payments/%s/%s/',
        '/devapi/v2/api/apppayments/%s/%s/',
        '/devapi/v2/api/applications/payments/%s/%s/',
    ];

    /** آدرس پایه سرویس تایید خرید (قابل بازنویسی با BAZAAR_DEVAPI_BASE_URL برای تست/پروکسی) */
    private static function validateBaseUrl(): string
    {
        $override = rtrim(trim((string) Env::get('BAZAAR_DEVAPI_BASE_URL', '')), '/');
        return ($override !== '') ? $override : 'https://pardakht.cafebazaar.ir';
    }
    private const PISHKHAN_HEADER = 'CAFEBAZAAR-PISHKHAN-API-SECRET';
    private const USER_AGENT = 'SeparePayamak-Backend/1.0';

    public static function sanitizeCredential(string $raw): string
    {
        $cleaned = preg_replace('/[\s\x{200B}-\x{200F}\x{202A}-\x{202E}\x{2066}-\x{2069}\x{FEFF}\x{00A0}]+/u', '', $raw) ?? trim($raw);
        return trim($cleaned, "\"'`");
    }

    public static function defaultDevRedirectUrl(): string
    {
        $appUrl = rtrim(trim(Env::get('APP_URL', '')), '/');
        $isHttps = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off')
            || (strtolower((string) ($_SERVER['HTTP_X_FORWARDED_PROTO'] ?? '')) === 'https')
            || ((int) ($_SERVER['SERVER_PORT'] ?? 0) === 443);
        $scheme = $isHttps ? 'https' : 'http';
        $host = trim((string) ($_SERVER['HTTP_HOST'] ?? 'localhost'));
        $scriptDir = rtrim(str_replace('\\', '/', dirname((string) ($_SERVER['SCRIPT_NAME'] ?? '/'))), '/');
        $scriptDir = preg_replace('#/(admin|api)$#', '', $scriptDir) ?? '';
        if ($scriptDir === '.' || $scriptDir === '/') {
            $scriptDir = '';
        }
        $detected = $scheme . '://' . $host . $scriptDir;
        if ($appUrl === '') {
            $appUrl = $detected;
        } elseif ($isHttps && str_starts_with($appUrl, 'http://')) {
            $envHost = (string) parse_url($appUrl, PHP_URL_HOST);
            $detHost = (string) parse_url($detected, PHP_URL_HOST);
            if ($envHost !== '' && strcasecmp($envHost, $detHost) === 0) {
                $appUrl = 'https://' . substr($appUrl, 7);
            }
        }
        $appUrlClean = rtrim($appUrl, '/');
        $appUrlClean = preg_replace('#/(?:admin/)?index\.php(?:\?.*)?$#i', '', $appUrlClean) ?? $appUrlClean;
        return rtrim($appUrlClean, '/') . '/index.php?page=plans';
    }

    public static function normalizeRedirectUri(string $raw): string
    {
        $clean = trim((string) (preg_replace('/[\r\n\t\x{200B}-\x{200F}\x{202A}-\x{202E}\x{2066}-\x{2069}\x{FEFF}]+/u', '', $raw) ?? $raw));
        if ($clean === '') {
            return self::defaultDevRedirectUrl();
        }
        // اصلاح باگ نسخه‌های قبلی که هنگام اجرا از /admin/api.php آدرس غیرموجود /admin/index.php را ذخیره می‌کرد
        $clean = preg_replace('#/admin/index\.php(\?page=plans)?$#i', '/index.php$1', $clean) ?? $clean;
        return $clean;
    }

    public static function buildDeveloperAuthorizeUrl(string $clientId, string $redirectUri, ?string $scope = null): string
    {
        $cleanClientId = self::sanitizeCredential($clientId);
        $cleanRedirect = self::normalizeRedirectUri($redirectUri);
        $params = [
            'response_type' => 'code',
            'access_type' => 'offline',
            'redirect_uri' => $cleanRedirect,
            'client_id' => $cleanClientId,
        ];
        if ($scope !== null && trim($scope) !== '') {
            $params['scope'] = trim($scope);
        }
        return self::DEV_AUTHORIZE_URL . '?' . http_build_query($params, '', '&', PHP_QUERY_RFC3986);
    }

    public static function extractAuthCode(string $rawCodeOrUrl): string
    {
        $trimmed = trim($rawCodeOrUrl);
        if ($trimmed === '') {
            return '';
        }
        if (str_contains($trimmed, '://') || str_contains($trimmed, 'code=')) {
            $queryStr = str_contains($trimmed, '?') ? (string) parse_url($trimmed, PHP_URL_QUERY) : $trimmed;
            parse_str($queryStr, $parts);
            if (!empty($parts['code']) && is_string($parts['code'])) {
                return trim($parts['code']);
            }
        }
        return self::sanitizeCredential($trimmed);
    }

    private static function extractAuthCallbackError(string $rawCodeOrUrl): ?string
    {
        $trimmed = trim($rawCodeOrUrl);
        if (!str_contains($trimmed, 'error=')) {
            return null;
        }
        $queryStr = str_contains($trimmed, '?') ? (string) parse_url($trimmed, PHP_URL_QUERY) : $trimmed;
        parse_str($queryStr, $parts);
        if (!empty($parts['error']) && is_string($parts['error'])) {
            $err = trim($parts['error']);
            $desc = !empty($parts['error_description']) && is_string($parts['error_description'])
                ? trim($parts['error_description'])
                : '';
            return $desc !== '' ? ($err . ' — ' . $desc) : $err;
        }
        return null;
    }

    public static function exchangeDeveloperAuthCode(
        PDO $pdo,
        string $rawCodeOrUrl,
        string $redirectUri,
        ?string $clientIdOverride = null,
        ?string $clientSecretOverride = null
    ): array {
        $cbErr = self::extractAuthCallbackError($rawCodeOrUrl);
        if ($cbErr !== null) {
            return ['ok' => false, 'error' => 'کافه‌بازار به جای کد تایید، خطا برگردانده است: ' . $cbErr];
        }
        $code = self::extractAuthCode($rawCodeOrUrl);
        if ($code === '') {
            return ['ok' => false, 'error' => 'کد تایید (Authorization Code) یا لینک بازگشتی کافه‌بازار را وارد کنید.'];
        }

        $clientId = self::sanitizeCredential((string) ($clientIdOverride ?: Database::getSetting($pdo, 'bazaar_client_id', Env::get('BAZAAR_CLIENT_ID', ''))));
        $clientSecret = self::sanitizeCredential((string) ($clientSecretOverride ?: Database::getSetting($pdo, 'bazaar_client_secret', Env::get('BAZAAR_CLIENT_SECRET', ''))));
        $redirectUri = self::normalizeRedirectUri($redirectUri);
        if ($clientId === '' || $clientSecret === '') {
            return ['ok' => false, 'error' => 'ابتدا Client ID و Client Secret کافه‌بازار را وارد کنید.'];
        }

        // طبق مستندات رسمی (روش قدیمی): POST به سرویس توکن با grant_type=authorization_code
        // و redirect_uri باید «عیناً» همان مقدار ثبت‌شده روی کلاینت در پنل کافه‌بازار باشد.
        $ch = curl_init(self::authTokenUrl());
        curl_setopt_array($ch, [
            CURLOPT_POST => true,
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_TIMEOUT => 20,
            CURLOPT_POSTFIELDS => http_build_query([
                'grant_type' => 'authorization_code',
                'code' => $code,
                'client_id' => $clientId,
                'client_secret' => $clientSecret,
                'redirect_uri' => $redirectUri,
            ]),
            CURLOPT_HTTPHEADER => [
                'Content-Type: application/x-www-form-urlencoded',
                'Accept: application/json',
                'User-Agent: ' . self::USER_AGENT,
            ],
        ]);

        $raw = curl_exec($ch);
        $httpCode = (int) curl_getinfo($ch, CURLINFO_HTTP_CODE);
        $curlErr = curl_error($ch);
        curl_close($ch);

        if ($raw === false) {
            return [
                'ok' => false,
                'error' => 'اتصال از سرور شما به pardakht.cafebazaar.ir برقرار نشد: ' . $curlErr . ' — خروجی HTTPS سرور (فایروال/cURL) را بررسی کنید.',
                'error_code' => 'curl_error',
                'debug' => [
                    'token_endpoint' => self::authTokenUrl(),
                    'curl_error' => $curlErr,
                    'redirect_uri' => $redirectUri,
                    'client_id' => $clientId,
                ],
            ];
        }

        $json = json_decode($raw, true);
        if ($httpCode >= 200 && $httpCode < 300 && is_array($json) && (!empty($json['refresh_token']) || !empty($json['access_token']))) {
            if (!empty($json['refresh_token'])) {
                Database::setSetting($pdo, 'bazaar_refresh_token', (string) $json['refresh_token']);
            }
            if (!empty($json['access_token'])) {
                $ttl = max(300, (int) ($json['expires_in'] ?? 3600));
                Database::setSetting($pdo, 'bazaar_access_token', (string) $json['access_token']);
                Database::setSetting($pdo, 'bazaar_access_token_expires_at', (string) (time() + $ttl));
            }
            return [
                'ok' => true,
                'has_refresh_token' => !empty($json['refresh_token']),
                'has_access_token' => !empty($json['access_token']),
            ];
        }

        $errCode = is_array($json) ? (string) ($json['error'] ?? '') : '';
        return [
            'ok' => false,
            'error' => self::mapAuthError($httpCode, is_array($json) ? $json : null, (string) $raw),
            'error_code' => $errCode,
            'debug' => [
                'token_endpoint' => self::authTokenUrl(),
                'http_code' => $httpCode,
                'bazaar_error' => $errCode,
                'bazaar_error_description' => is_array($json) ? mb_substr((string) ($json['error_description'] ?? ''), 0, 200) : '',
                'redirect_uri' => $redirectUri,
                'client_id' => $clientId,
                'raw_snippet' => mb_substr(trim(strip_tags((string) $raw)), 0, 200),
            ],
        ];
    }

    public static function getPishkhanSecret(PDO $pdo): string
    {
        return self::sanitizeCredential(Database::getSetting(
            $pdo,
            'bazaar_pishkhan_secret',
            Env::get('BAZAAR_PISHKHAN_API_SECRET', '')
        ));
    }

    public static function isOAuthConfigured(PDO $pdo): bool
    {
        $clientId = self::sanitizeCredential(Database::getSetting($pdo, 'bazaar_client_id', Env::get('BAZAAR_CLIENT_ID', '')));
        $clientSecret = self::sanitizeCredential(Database::getSetting($pdo, 'bazaar_client_secret', Env::get('BAZAAR_CLIENT_SECRET', '')));
        $refreshToken = self::sanitizeCredential(Database::getSetting($pdo, 'bazaar_refresh_token', Env::get('BAZAAR_REFRESH_TOKEN', '')));
        return $clientId !== '' && $clientSecret !== '' && $refreshToken !== '';
    }

    private static function resolvePackageName(PDO $pdo): string
    {
        $pkg = trim((string) Database::getSetting(
            $pdo,
            'bazaar_package_name',
            Env::get('BAZAAR_PACKAGE_NAME', 'com.AMessage.apktak')
        ));
        if ($pkg === '') {
            $pkg = trim((string) Env::get('BAZAAR_PACKAGE_NAME', 'com.AMessage.apktak'));
        }
        return $pkg !== '' ? $pkg : 'com.AMessage.apktak';
    }

    public static function getCredentialStatus(PDO $pdo): array
    {
        $pkg = self::resolvePackageName($pdo);
        $cid = self::sanitizeCredential(Database::getSetting($pdo, 'bazaar_client_id', Env::get('BAZAAR_CLIENT_ID', '')));
        $secret = self::sanitizeCredential(Database::getSetting($pdo, 'bazaar_client_secret', Env::get('BAZAAR_CLIENT_SECRET', '')));
        $refresh = self::sanitizeCredential(Database::getSetting($pdo, 'bazaar_refresh_token', Env::get('BAZAAR_REFRESH_TOKEN', '')));
        $access = trim(Database::getSetting($pdo, 'bazaar_access_token', ''));
        $expiresAt = (int) Database::getSetting($pdo, 'bazaar_access_token_expires_at', '0');
        $pishkhanSecret = self::getPishkhanSecret($pdo);

        $oauthReady = $cid !== '' && $secret !== '' && $refresh !== '';
        return [
            'package_name' => $pkg,
            'has_pishkhan_secret' => $pishkhanSecret !== '',
            'has_client_id' => $cid !== '',
            'has_client_secret' => $secret !== '',
            'has_refresh_token' => $refresh !== '',
            'has_valid_access_token' => $access !== '' && $expiresAt > (time() + 120),
            'access_token_expires_at' => $expiresAt,
            'oauth_ready' => $oauthReady,
            'ready' => $pkg !== '' && ($pishkhanSecret !== '' || $oauthReady),
        ];
    }

    /**
     * تست کامل اتصال به کافه‌بازار (برای دکمه «تست اتصال» پنل).
     * همهٔ روش‌های تنظیم‌شده (توکن پیشخان و در صورت تنظیم OAuth2) بررسی می‌شوند تا هیچ
     * پاسخ ۵xx یا ۴۰۱/۴۰۳ یا HTML بی‌ربط اشتباهاً «سالم» گزارش نشود.
     */
    public static function testConnection(PDO $pdo): array
    {
        $status = self::getCredentialStatus($pdo);
        $pishkhanSecret = self::getPishkhanSecret($pdo);
        $oauthReady = !empty($status['oauth_ready']);
        $pkg = (string) $status['package_name'];
        $probeUrl = sprintf(
            self::validateBaseUrl() . self::VALIDATE_SUB_URL,
            rawurlencode($pkg),
            rawurlencode('test_connection_probe'),
            rawurlencode('test_connection_probe')
        );

        $pishkhanOk = false;
        $pishkhanError = '';
        if ($pishkhanSecret !== '') {
            $res = self::callValidateEndpoint($probeUrl, $pishkhanSecret, 'pishkhan');
            if (($res['curl_error'] ?? '') !== '') {
                return [
                    'ok' => false,
                    'method' => 'pishkhan',
                    'error' => 'اتصال از سرور شما به pardakht.cafebazaar.ir برقرار نشد: ' . $res['curl_error'] . ' — خروجی HTTPS سرور (فایروال/cURL) را بررسی کنید.',
                    'status' => $status,
                ];
            }
            $code = (int) ($res['http_code'] ?? 0);
            if ($code === 401 || $code === 403) {
                $detail = self::extractBazaarErrorDetail($res['json'] ?? null, (string) ($res['raw_body'] ?? ''));
                $pishkhanError = 'کلید API پیشخان بازار پذیرفته نشد (HTTP ' . $code . '). توکن را از «پیشخان بازار ← برنامهٔ شما ← API پیشخان بازار ← دریافت توکن جدید» بگیرید و مطمئن شوید توکنِ همین برنامه است.'
                    . ($detail !== '' ? ' — پاسخ: ' . mb_substr($detail, 0, 160) : '');
            } elseif (in_array($code, [200, 400, 404], true)) {
                $pishkhanOk = true;
            } else {
                $detail = self::extractBazaarErrorDetail($res['json'] ?? null, (string) ($res['raw_body'] ?? ''));
                $pishkhanError = 'پاسخ غیرعادی از کافه‌بازار با توکن پیشخان (کد HTTP ' . $code . ')'
                    . ($detail !== '' ? ' — ' . mb_substr($detail, 0, 160) : '');
            }
        }

        $oauthOk = false;
        $oauthError = '';
        if ($oauthReady) {
            $tokenRes = self::getAccessToken($pdo, true);
            if (empty($tokenRes['ok'])) {
                $oauthError = (string) ($tokenRes['error'] ?? 'تمدید توکن دسترسی OAuth2 ناموفق بود.');
            } else {
                $freshToken = (string) ($tokenRes['access_token'] ?? '');
                $probe = self::callValidateEndpoint($probeUrl, $freshToken, 'bearer');
                if (($probe['curl_error'] ?? '') !== '') {
                    $oauthError = 'ارتباط OAuth2 با سرویس استعلام خرید کافه‌بازار برقرار نشد: ' . $probe['curl_error'];
                } else {
                    $pCode = (int) ($probe['http_code'] ?? 0);
                    if ($pCode === 401 || $pCode === 403) {
                        $detail = self::extractBazaarErrorDetail($probe['json'] ?? null, (string) ($probe['raw_body'] ?? ''));
                        $oauthError = 'توکن OAuth2 دریافت شد اما سرویس تایید خرید دسترسی آن را رد کرد (HTTP ' . $pCode . '). لینک تایید OAuth2 را بدون محدودیت اسکوپ از نو بگیرید.'
                            . ($detail !== '' ? ' — ' . $detail : '');
                    } elseif (in_array($pCode, [200, 400, 404], true)) {
                        $oauthOk = true;
                    } else {
                        $detail = self::extractBazaarErrorDetail($probe['json'] ?? null, (string) ($probe['raw_body'] ?? ''));
                        $oauthError = 'پاسخ غیرعادی سرویس استعلام خرید برای OAuth2 (کد HTTP ' . $pCode . ')'
                            . ($detail !== '' ? ' — ' . $detail : '');
                    }
                }
            }
        }

        if ($pishkhanSecret !== '' && $oauthReady) {
            if ($pishkhanOk && $oauthOk) {
                return [
                    'ok' => true,
                    'method' => 'both',
                    'message' => 'اتصال به کافه‌بازار با هر دو روش «توکن پیشخان» و «OAuth2» سالم است.',
                    'status' => self::getCredentialStatus($pdo),
                ];
            }
            if ($pishkhanOk || $oauthOk) {
                $working = $pishkhanOk ? 'توکن پیشخان' : 'OAuth2';
                $warn = $pishkhanOk ? $oauthError : $pishkhanError;
                return [
                    'ok' => true,
                    'method' => $pishkhanOk ? 'pishkhan' : 'oauth',
                    'message' => "اتصال با روش «{$working}» برقرار است (روش جایگزین هشدار دارد: {$warn}).",
                    'status' => self::getCredentialStatus($pdo),
                ];
            }
            return [
                'ok' => false,
                'method' => 'both',
                'error' => trim($pishkhanError . ($oauthError !== '' ? ' | خطای OAuth2: ' . $oauthError : '')),
                'status' => self::getCredentialStatus($pdo),
            ];
        }

        if ($pishkhanSecret !== '') {
            if ($pishkhanOk) {
                return [
                    'ok' => true,
                    'method' => 'pishkhan',
                    'message' => 'اتصال به کافه‌بازار با روش «توکن پیشخان» سالم است؛ کلید پذیرفته شد.',
                    'status' => $status,
                ];
            }
            return [
                'ok' => false,
                'method' => 'pishkhan',
                'error' => $pishkhanError,
                'status' => $status,
            ];
        }

        if ($oauthReady) {
            if ($oauthOk) {
                return [
                    'ok' => true,
                    'method' => 'oauth',
                    'message' => 'اتصال به کافه‌بازار با روش OAuth2 سالم است؛ توکن دسترسی معتبر دریافت و توسط سرویس استعلام تایید شد.',
                    'status' => self::getCredentialStatus($pdo),
                ];
            }
            return [
                'ok' => false,
                'method' => 'oauth',
                'error' => $oauthError,
                'status' => self::getCredentialStatus($pdo),
            ];
        }

        return [
            'ok' => false,
            'method' => 'none',
            'error' => 'توکن API پیشخان کافه‌بازار تنظیم نشده است.',
            'status' => $status,
        ];
    }

    public static function isConfigured(PDO $pdo): bool
    {
        return self::getPishkhanSecret($pdo) !== '' || self::isOAuthConfigured($pdo);
    }

    public static function getAccessToken(PDO $pdo, bool $forceRefresh = false): array
    {
        $cachedToken = Database::getSetting($pdo, 'bazaar_access_token', '');
        $expiresAt = (int) Database::getSetting($pdo, 'bazaar_access_token_expires_at', '0');

        if (!$forceRefresh && $cachedToken !== '' && $expiresAt > (time() + 120)) {
            return ['ok' => true, 'access_token' => $cachedToken];
        }

        $clientId = self::sanitizeCredential(Database::getSetting($pdo, 'bazaar_client_id', Env::get('BAZAAR_CLIENT_ID', '')));
        $clientSecret = self::sanitizeCredential(Database::getSetting($pdo, 'bazaar_client_secret', Env::get('BAZAAR_CLIENT_SECRET', '')));
        $refreshToken = self::sanitizeCredential(Database::getSetting($pdo, 'bazaar_refresh_token', Env::get('BAZAAR_REFRESH_TOKEN', '')));

        if ($clientId === '' || $clientSecret === '' || $refreshToken === '') {
            return [
                'ok' => false,
                'error' => 'تنظیمات احراز هویت کافه‌بازار (کلید API پیشخان یا Client ID / Secret / Refresh Token) در پنل تکمیل نشده است.',
                'code' => 'BAZAAR_NOT_CONFIGURED',
            ];
        }

        // طبق مستندات رسمی: تمدید توکن با grant_type=refresh_token (بدون redirect_uri)
        $ch = curl_init(self::authTokenUrl());
        curl_setopt_array($ch, [
            CURLOPT_POST => true,
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_TIMEOUT => 20,
            CURLOPT_POSTFIELDS => http_build_query([
                'grant_type' => 'refresh_token',
                'client_id' => $clientId,
                'client_secret' => $clientSecret,
                'refresh_token' => $refreshToken,
            ]),
            CURLOPT_HTTPHEADER => [
                'Content-Type: application/x-www-form-urlencoded',
                'Accept: application/json',
                'User-Agent: ' . self::USER_AGENT,
            ],
        ]);

        $raw = curl_exec($ch);
        $httpCode = (int) curl_getinfo($ch, CURLINFO_HTTP_CODE);
        $curlErr = curl_error($ch);
        curl_close($ch);

        if ($raw === false) {
            return ['ok' => false, 'error' => 'اتصال از سرور شما به pardakht.cafebazaar.ir برقرار نشد: ' . $curlErr . ' — خروجی HTTPS سرور (فایروال/cURL) را بررسی کنید.', 'code' => 'BAZAAR_NETWORK_ERROR'];
        }

        $json = json_decode($raw, true);
        if ($httpCode >= 200 && $httpCode < 300 && !empty($json['access_token'])) {
            $token = (string) $json['access_token'];
            $ttl = max(300, (int) ($json['expires_in'] ?? 3600));
            Database::setSetting($pdo, 'bazaar_access_token', $token);
            Database::setSetting($pdo, 'bazaar_access_token_expires_at', (string) (time() + $ttl));
            return ['ok' => true, 'access_token' => $token];
        }

        $errCode = is_array($json) ? (string) ($json['error'] ?? '') : '';
        $hint = '';
        if ($errCode === 'invalid_grant') {
            // طبق مستندات رسمی، Refresh Token ممکن است باطل/منقضی شود؛ توکن پیشخان (روش جدید) بدون انقضا است
            $hint = ' Refresh Token منقضی یا باطل شده است؛ با دکمه «گرفتن لینک تایید» یک بار دیگر بگیرید یا «توکن پیشخان بازار» را بررسی کنید.';
        }
        return [
            'ok' => false,
            'error' => self::mapAuthError($httpCode, is_array($json) ? $json : null, (string) $raw) . $hint,
            'code' => 'BAZAAR_AUTH_FAILED',
        ];
    }

    private static function extractBazaarErrorDetail($data, string $rawBody): string
    {
        if (is_array($data)) {
            foreach (['error_description', 'detail', 'message', 'error'] as $k) {
                if (!empty($data[$k]) && is_string($data[$k])) {
                    $clean = trim($data[$k]);
                    if ($clean !== '') {
                        return mb_substr($clean, 0, 200);
                    }
                }
            }
        }
        $plain = trim(strip_tags((string) preg_replace('#<(style|script)\b[^>]*>.*?</\1>#is', ' ', $rawBody)));
        // حذف قطعات CSS/خام باقی‌مانده از صفحات خطا (مثل 404 فریم‌ورک بازار) و فشرده‌سازی فاصله‌ها
        $plain = trim((string) preg_replace('/[\s\h]+/u', ' ', $plain));
        if ($plain !== '' && !str_starts_with($plain, '{') && !preg_match('/^[\{<>]/', $plain) && !str_contains($plain, '{color:')) {
            return mb_substr($plain, 0, 160);
        }
        return '';
    }

    private static function normalizeTimestampMs($raw): int
    {
        $ts = (int) $raw;
        if ($ts > 0 && $ts < 10_000_000_000) {
            return $ts * 1000;
        }
        return $ts;
    }

    public static function validateSubscriptionPurchase(
        PDO $pdo,
        string $subscriptionSku,
        string $purchaseToken,
        int $fallbackDurationDays = 0
    ): array {
        $packageName = self::resolvePackageName($pdo);

        $pishkhanSecret = self::getPishkhanSecret($pdo);
        $oauthConfigured = self::isOAuthConfigured($pdo);

        if ($pishkhanSecret === '' && !$oauthConfigured) {
            return [
                'ok' => false,
                'error' => 'تنظیمات احراز هویت کافه‌بازار (کلید API پیشخان یا کلیدهای OAuth2) در پنل مدیریت تکمیل نشده است.',
                'code' => 'BAZAAR_NOT_CONFIGURED',
            ];
        }

        $accessToken = '';
        if ($oauthConfigured) {
            $tokenRes = self::getAccessToken($pdo, false);
            if ($tokenRes['ok']) {
                $accessToken = (string) $tokenRes['access_token'];
            } elseif ($pishkhanSecret === '') {
                return $tokenRes;
            }
        }

        $subUrl = sprintf(
            self::validateBaseUrl() . self::VALIDATE_SUB_URL,
            rawurlencode($packageName),
            rawurlencode($subscriptionSku),
            rawurlencode($purchaseToken)
        );

        $res = self::callValidateWithAuthRetry($pdo, $subUrl, $accessToken, $pishkhanSecret);
        if (isset($res['auth_error']) && $pishkhanSecret === '') {
            return $res['auth_error'];
        }
        $accessToken = (string) ($res['access_token'] ?? $accessToken);

        // Brief retry once on HTTP 404 in case Cafe Bazaar has short post-purchase replication delay
        if (($res['curl_error'] ?? '') === '' && (int) ($res['http_code'] ?? 0) === 404) {
            usleep(500_000);
            $res = self::callValidateWithAuthRetry($pdo, $subUrl, $accessToken, $pishkhanSecret);
            if (isset($res['auth_error']) && $pishkhanSecret === '') {
                return $res['auth_error'];
            }
            $accessToken = (string) ($res['access_token'] ?? $accessToken);
        }

        // If subscriptions endpoint returns 400, 403, or 404, also check in-app product endpoint
        // in case SKU is configured as an in-app product or token scope/routing differs.
        $subCode = (int) ($res['http_code'] ?? 0);
        if (($res['curl_error'] ?? '') === '' && in_array($subCode, [400, 403, 404], true)) {
            $inappUrl = sprintf(
                self::validateBaseUrl() . self::VALIDATE_INAPP_URL,
                rawurlencode($packageName),
                rawurlencode($subscriptionSku),
                rawurlencode($purchaseToken)
            );
            $inappRes = self::callValidateWithAuthRetry($pdo, $inappUrl, $accessToken, $pishkhanSecret);
            if (isset($inappRes['auth_error']) && $pishkhanSecret === '') {
                return $inappRes['auth_error'];
            }
            if (($inappRes['curl_error'] ?? '') === '') {
                $inappCode = (int) ($inappRes['http_code'] ?? 0);
                $inappData = $inappRes['json'] ?? null;
                if ($inappCode >= 200 && $inappCode < 300 && is_array($inappData)) {
                    $purchaseState = (int) ($inappData['purchaseState'] ?? 1);
                    if ($purchaseState !== 0) {
                        return [
                            'ok' => false,
                            'error' => 'این خرید توسط کاربر یا کافه‌بازار لغو/بازپرداخت شده است.',
                            'code' => 'BAZAAR_INVALID_PURCHASE',
                            'http_code' => $inappCode,
                            'raw' => $inappData,
                            'raw_body' => $inappRes['raw_body'] ?? '',
                        ];
                    }
                    $initiationMs = self::normalizeTimestampMs($inappData['purchaseTime'] ?? (time() * 1000));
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
            return ['ok' => false, 'error' => 'خطا در ارتباط با سرور کافه‌بازار: ' . $res['curl_error'], 'code' => 'BAZAAR_NETWORK_ERROR'];
        }

        $httpCode = (int) ($res['http_code'] ?? 0);
        $data = $res['json'] ?? null;
        $rawBody = (string) ($res['raw_body'] ?? '');

        if ($httpCode === 401 || $httpCode === 403) {
            $detail = self::extractBazaarErrorDetail($data, $rawBody);
            $hint = $detail !== '' ? " — {$detail}" : '';
            return [
                'ok' => false,
                'error' => 'دسترسی سرور به سرویس تایید خرید کافه‌بازار رد شد (کد ' . $httpCode . $hint . '). لطفاً در پنل مدیریت ← پلن‌ها و کافه‌بازار، کلید «API پیشخان کافه‌بازار» (CAFEBAZAAR-PISHKHAN-API-SECRET) را ثبت کرده یا دسترسی کلاینت OAuth2 و تطابق Package Name را بررسی کنید.',
                'code' => 'BAZAAR_FORBIDDEN',
                'http_code' => $httpCode,
                'raw' => $data,
                'raw_body' => $rawBody,
            ];
        }

        if ($httpCode === 404) {
            $detail = self::extractBazaarErrorDetail($data, $rawBody);
            $hint = $detail !== '' ? " — {$detail}" : '';
            return [
                'ok' => false,
                'error' => 'رسید خرید از سوی کافه‌بازار معتبر شناخته نشد (کد 404' . $hint . '). لطفاً از تطابق Package Name و SKU در پنل با پیشخوان کافه‌بازار مطمئن شوید.',
                'code' => 'BAZAAR_NOT_FOUND',
                'http_code' => $httpCode,
                'raw' => $data,
                'raw_body' => $rawBody,
            ];
        }

        if ($httpCode >= 400 && $httpCode < 500) {
            $detail = self::extractBazaarErrorDetail($data, $rawBody);
            $hint = $detail !== '' ? " — {$detail}" : '';
            return [
                'ok' => false,
                'error' => 'رسید خرید از سوی کافه‌بازار معتبر شناخته نشد (کد ' . $httpCode . $hint . ').',
                'code' => 'BAZAAR_INVALID_PURCHASE',
                'http_code' => $httpCode,
                'raw' => $data,
                'raw_body' => $rawBody,
            ];
        }

        if ($httpCode < 200 || $httpCode >= 300 || !is_array($data)) {
            return [
                'ok' => false,
                'error' => 'پاسخ نامعتبر از سرویس کافه‌بازار (کد ' . $httpCode . ').',
                'code' => 'BAZAAR_UPSTREAM_ERROR',
                'http_code' => $httpCode,
                'raw' => $data,
                'raw_body' => $rawBody,
            ];
        }

        $validUntilMs = self::normalizeTimestampMs($data['validUntilTimestampMsec'] ?? 0);
        $initiationMs = self::normalizeTimestampMs($data['initiationTime'] ?? ($data['initiationTimestampMsec'] ?? (time() * 1000)));
        if ($initiationMs <= 0) {
            $initiationMs = (int) round(microtime(true) * 1000);
        }
        $autoRenewing = !empty($data['autoRenewing']);
        $nowMs = (int) round(microtime(true) * 1000);
        $isActive = $validUntilMs > $nowMs;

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

    private static function callValidateWithAuthRetry(
        PDO $pdo,
        string $url,
        string $accessToken,
        string $pishkhanSecret = ''
    ): array {
        $isAuthReject = static fn(array $r): bool =>
            ($r['curl_error'] ?? '') === '' && in_array((int) ($r['http_code'] ?? 0), [401, 403], true);
        $isSuccessJson = static fn(array $r): bool =>
            ($r['curl_error'] ?? '') === ''
            && (int) ($r['http_code'] ?? 0) >= 200
            && (int) ($r['http_code'] ?? 0) < 300
            && is_array($r['json'] ?? null);
        $urls = array_values(array_unique([$url, rtrim($url, '/')]));

        $lastRes = null;
        $bestDefinitive = null;

        // 1. Try Pishkhan API Secret if configured
        if ($pishkhanSecret !== '') {
            foreach ($urls as $idx => $candidateUrl) {
                $res = self::callValidateEndpoint($candidateUrl, $pishkhanSecret, 'pishkhan');
                if (($res['curl_error'] ?? '') !== '') {
                    $res['access_token'] = $accessToken;
                    return $res;
                }
                if ($isSuccessJson($res)) {
                    $res['access_token'] = $accessToken;
                    return $res;
                }
                $code = (int) ($res['http_code'] ?? 0);
                // Save structured 400/404 response; if no OAuth2 fallback is available and Bazaar returned valid JSON 400/404, return immediately
                if (in_array($code, [400, 404], true) && is_array($res['json'] ?? null)) {
                    $bestDefinitive ??= $res;
                    if ($accessToken === '') {
                        $res['access_token'] = $accessToken;
                        return $res;
                    }
                    break;
                }
                if ($idx === 0) {
                    $lastRes = $res;
                }
                if (!$isAuthReject($res) && $accessToken === '') {
                    // Only try alternate slash if response wasn't even valid JSON
                    if (is_array($res['json'] ?? null)) {
                        $res['access_token'] = $accessToken;
                        return $res;
                    }
                }
            }
        }

        // 2. Try OAuth2 access token across formats (Bearer header, raw Authorization header, query param) and slash variants
        if ($accessToken !== '') {
            $tryToken = static function (string $tok) use ($urls, $isSuccessJson, $isAuthReject, &$lastRes, &$bestDefinitive): ?array {
                foreach (['bearer', 'raw_auth', 'query'] as $mode) {
                    foreach ($urls as $candidateUrl) {
                        $res = self::callValidateEndpoint($candidateUrl, $tok, $mode);
                        if (($res['curl_error'] ?? '') !== '') {
                            return $res;
                        }
                        if ($isSuccessJson($res)) {
                            return $res;
                        }
                        $code = (int) ($res['http_code'] ?? 0);
                        if (in_array($code, [400, 404], true) && is_array($res['json'] ?? null)) {
                            $bestDefinitive = $res;
                            return $res;
                        }
                        $lastRes = $res;
                        if ($isAuthReject($res)) {
                            // No need to repeat same rejected auth mode without slash
                            break;
                        }
                    }
                }
                return null;
            };

            $hit = $tryToken($accessToken);
            if ($hit !== null) {
                $hit['access_token'] = $accessToken;
                return $hit;
            }

            // Force refresh OAuth2 access token and retry
            $tokenRes = self::getAccessToken($pdo, true);
            if (!empty($tokenRes['ok'])) {
                $freshToken = (string) $tokenRes['access_token'];
                $accessToken = $freshToken;
                $hit = $tryToken($freshToken);
                if ($hit !== null) {
                    $hit['access_token'] = $freshToken;
                    return $hit;
                }
            } elseif ($lastRes === null && $bestDefinitive === null) {
                return ['auth_error' => $tokenRes, 'access_token' => $accessToken];
            }
        }

        if ($bestDefinitive !== null) {
            $bestDefinitive['access_token'] = $accessToken;
            return $bestDefinitive;
        }
        if ($lastRes === null) {
            return [
                'http_code' => 401,
                'curl_error' => '',
                'json' => null,
                'raw_body' => '',
                'access_token' => $accessToken,
            ];
        }
        $lastRes['access_token'] = $accessToken;
        return $lastRes;
    }

    /**
     * استعلام مجدد خریدهای کافه‌بازار از سرور رسمی بازار (منبع حقیقت) و هم‌گام‌سازی وضعیت‌ها.
     *
     * هر خریدِ دارای توکن رمزشده دوباره با API کافه‌بازار بررسی می‌شود و:
     *  - وضعیت استعلام (verified_active / verified_expired / invalid_receipt / bazaar_api_error)
     *    به همراه تاریخ اعتبار و تمدید خودکار در bazaar_purchases به‌روز می‌شود؛
     *  - اشتراک متصل (subscriptions) فقط در صورت استعلام موفق هم‌گام می‌شود (اشتراک لغو‌شده
     *    توسط مدیر هرگز زنده نمی‌شود؛ در خطای موقت شبکه هم چیزی تغییر نمی‌کند).
     * خریدهای لغو/حذف‌شده از پنل و توکن‌های بن‌بست‌شده هرگز بازنگری نمی‌شوند.
     *
     * @param int   $limit          حداکثر تعداد خرید در هر اجرا
     * @param float $timeBudgetSec  بودجه زمانی اجرا (ثانیه)؛ بعد از پر شدن، اجرا با نتیجه جزئی برمی‌گردد
     * @param bool  $onlyStale      اگر true فقط خریدهای قدیمی‌تر از $staleHours ساعت بازنگری شوند
     *
     * @return array{ok:bool,error?:string,code?:string,checked:int,verified_active:int,verified_expired:int,invalid:int,errors:int,skipped:int,remaining:int,last_error?:string}
     */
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
                'error' => 'تنظیمات اتصال کافه‌بازار (توکن API پیشخان یا OAuth2) در پنل تکمیل نشده است. از بخش «پلن‌ها و کافه‌بازار» تنظیم و با «تست اتصال» بررسی کنید.',
                'code' => 'BAZAAR_NOT_CONFIGURED',
                'checked' => 0, 'verified_active' => 0, 'verified_expired' => 0, 'invalid' => 0,
                'errors' => 0, 'skipped' => 0, 'remaining' => 0, 'last_error' => '',
            ];
        }

        $limit = max(1, min(200, $limit));
        $startedAt = microtime(true);
        $staleSql = $onlyStale ? " AND (bp.updated_at < DATE_SUB(UTC_TIMESTAMP(), INTERVAL " . max(1, $staleHours) . " HOUR) OR bp.verification_status = 'pending_verification')" : '';

        // خریدهای قابل استعلام: توکن رمزشده دارند، وضعیت‌شان بازنگری‌شدنی است و مسدود نشده‌اند
        $rowsStmt = $pdo->prepare(
            "SELECT bp.id, bp.bazaar_sku, bp.plan_code, bp.purchase_token_hash, bp.purchase_token_enc, bp.verification_status
             FROM bazaar_purchases bp
             WHERE bp.purchase_token_enc IS NOT NULL AND bp.purchase_token_enc <> ''
               AND bp.verification_status IN ('verified_active', 'verified_expired', 'bazaar_api_error', 'sku_mismatch', 'invalid_receipt', 'pending_verification')
               AND bp.app_market = 'bazaar'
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
                // بودجه زمانی تمام شد؛ ردیف‌های باقی‌مانده برای اجرای بعدی (کرون/دکمه بروزرسانی) می‌مانند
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
            if (in_array($code, ['BAZAAR_INVALID_PURCHASE', 'BAZAAR_NOT_FOUND'], true)) {
                // بازار این رسید را معتبر نمی‌شناسد (بازپرداخت/لغو/مغایرت پکیج) — اشتراک دست‌نخورده می‌ماند تا سیاست انقضا خودش را اعمال کند
                $rawJson = !empty($verify['raw_body']) ? mb_substr((string) $verify['raw_body'], 0, 1000) : mb_substr((string) ($verify['error'] ?? ''), 0, 1000);
                $updPurchase->execute(['invalid_receipt', null, null, 0, (int) ($verify['http_code'] ?? 0), $rawJson, (int) $row['id']]);
                $summary['invalid']++;
            } else {
                // خطای موقت شبکه/سرور یا احراز هویت — وضعیت قبلی حفظ می‌شود تا استعلام بعدی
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

    /* ================================================================== */
    /* گزارش‌های مالی کافه‌بازار (همه پرداخت‌ها: موفق، ناموفق، لغو، …)         */
    /* ================================================================== */

    /** تبدیل زمان تهرانِ گزارش بازار («Y-m-d H:i» به وقت ایران) به UTC */
    private static function tehranTimeToUtc(string $tehranTime): ?string
    {
        $trimmed = trim($tehranTime);
        if ($trimmed === '') {
            return null;
        }
        // فقط الگوی تاریخ/ساعت؛ ثانیه اختیاری است
        if (!preg_match('#^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})(?::(\d{2}))?$#', $trimmed, $m)) {
            return null;
        }
        $ts = gmmktime((int) $m[4], (int) $m[5], (int) ($m[6] ?? 0), (int) $m[2], (int) $m[3], (int) $m[1]);
        if ($ts === false) {
            return null;
        }
        // آفست ایران: از ۲۰۲۲ ساعت تابستانی لغو شده و همیشه +۳:۳۰ است؛
        // قبل از آن، حدود ۲۱ فروردین تا ۲۲ شهریور +۴:۳۰ بود.
        $offsetHours = 3.5;
        $y = (int) $m[1];
        $mo = (int) $m[2];
        $d = (int) $m[3];
        if ($y < 2022) {
            $isDst = ($mo > 3 && $mo < 10) || ($mo === 3 && $d >= 21) || ($mo === 10 && $d <= 1);
            if ($isDst) {
                $offsetHours = 4.5;
            }
        }
        return gmdate('Y-m-d H:i:s', $ts - (int) round($offsetHours * 3600));
    }

    /** نرمال‌سازی وضعیت پرداخت بازار به کلیدهای داخلی پنل */
    public static function mapPaymentStatus(string $rawStatus): string
    {
        $s = mb_strtolower(trim($rawStatus));
        $s = str_replace(['-', '_', ' '], '', $s);
        if (in_array($s, ['successful', 'success', 'succeeded', 'paid', 'ok', 'موفق', 'موفقیت'], true)) {
            return 'successful';
        }
        if (in_array($s, ['failed', 'unsuccessful', 'failure', 'error', 'ناموفق', 'شکستخورده'], true)) {
            return 'failed';
        }
        if (in_array($s, ['canceled', 'cancelled', 'cancel', 'لغوشده', 'لغو'], true)) {
            return 'canceled';
        }
        if (in_array($s, ['refunded', 'refund', 'chargeback', 'reversed', 'بازگشتوجه'], true)) {
            return 'refunded';
        }
        if (in_array($s, ['pending', 'waiting', 'inprogress', 'progress', 'درانتظار'], true)) {
            return 'pending';
        }
        return 'other';
    }

    /** وضعیت پرداخت بازار → وضعیت استعلام پنل (برای ردیف‌های فقط-گزارش بدون توکن) */
    private static function reportStatusToVerification(string $mappedStatus): string
    {
        switch ($mappedStatus) {
            case 'successful': return 'bazaar_successful';
            case 'failed': return 'bazaar_failed';
            case 'canceled': return 'bazaar_canceled';
            case 'refunded': return 'bazaar_refunded';
            case 'pending': return 'bazaar_pending';
            default: return 'bazaar_other';
        }
    }

    /**
     * دریافت فهرست کامل پرداخت‌های برنامه از «گزارش‌های مالی» کافه‌بازار.
     * همه وضعیت‌ها (موفق/ناموفق/لغو/بازگشت وجه/…) برگردانده می‌شوند.
     * نیازمند توکن OAuth با scope=financial است (یا کلید پیشخان در صورت پشتیبانی بازار).
     *
     * @return array{ok:bool,error?:string,code?:string,payments?:array<int,array<string,mixed>>}
     */
    public static function fetchAppPayments(PDO $pdo): array
    {
        $pishkhanSecret = self::getPishkhanSecret($pdo);
        $oauthConfigured = self::isOAuthConfigured($pdo);

        if ($pishkhanSecret === '' && !$oauthConfigured) {
            return [
                'ok' => false,
                'error' => 'تنظیمات اتصال کافه‌بازار در پنل تکمیل نشده است. از بخش «پلن‌ها و کافه‌بازار»، کلید API پیشخان بازار را ثبت کنید یا Client ID / Secret را وارد و Refresh Token بگیرید.',
                'code' => 'BAZAAR_NOT_CONFIGURED',
            ];
        }

        $accessToken = '';
        if ($oauthConfigured) {
            $tokenRes = self::getAccessToken($pdo, false);
            if ($tokenRes['ok']) {
                $accessToken = (string) $tokenRes['access_token'];
            } elseif ($pishkhanSecret === '') {
                return $tokenRes;
            }
        }

        // دو شکل آدرس برای هر کاندید: با اسلش انتهایی و بدون آن (مسیریابی بازار در نسخه‌ها متفاوت است)
        $urls = [];
        foreach (self::APP_PAYMENTS_URL_CANDIDATES as $candidate) {
            $withSlash = self::validateBaseUrl() . sprintf($candidate, '0', '0');
            $urls[] = $withSlash;
            $urls[] = rtrim($withSlash, '/');
        }

        $lastAuthReject = null;
        $lastResult = null;
        $sawNon404 = false;

        $attempts = [];
        if ($pishkhanSecret !== '') {
            $attempts[] = [$pishkhanSecret, 'pishkhan'];
        }
        if ($accessToken !== '') {
            $attempts[] = [$accessToken, 'bearer'];
            $attempts[] = [$accessToken, 'query'];
        }

        foreach ($urls as $url) {
            foreach ($attempts as [$secret, $mode]) {
                $res = self::callValidateEndpoint($url, $secret, $mode);
                $code = (int) ($res['http_code'] ?? 0);
                if (($res['curl_error'] ?? '') !== '') {
                    return [
                        'ok' => false,
                        'error' => 'خطا در ارتباط با سرور گزارش‌های مالی کافه‌بازار: ' . $res['curl_error'],
                        'code' => 'BAZAAR_NETWORK_ERROR',
                    ];
                }
                if ($code >= 200 && $code < 300) {
                    $data = $res['json'];
                    if (is_array($data)) {
                        // بازار ممکن است پاسخ را داخل کلید results/payments هم بپیچد
                        if (!isset($data[0]) && ($data['results'] ?? null) && is_array($data['results'])) {
                            $data = $data['results'];
                        }
                        return ['ok' => true, 'payments' => array_values(array_filter($data, 'is_array'))];
                    }
                    $lastResult = $res;
                    $sawNon404 = true;
                    continue;
                }
                if ($code === 401 || $code === 403) {
                    $lastAuthReject = $res;
                    $sawNon404 = true;
                    continue;
                }
                if ($code !== 404) {
                    $sawNon404 = true;
                }
                $lastResult = $res;
            }
        }

        if ($lastAuthReject !== null) {
            $detail = self::extractBazaarErrorDetail($lastAuthReject['json'] ?? null, (string) $lastAuthReject['raw_body']);
            $hint = $detail !== '' ? " — {$detail}" : '';
            return [
                'ok' => false,
                'error' => 'دسترسی به «گزارش‌های مالی» کافه‌بازار رد شد (کد ' . (int) $lastAuthReject['http_code'] . $hint . '). برای دریافت همه پرداخت‌ها، توکن باید دسترسی مالی (scope=financial) داشته باشد: از بخش «پلن‌ها و کافه‌بازار» یک بار دیگر دکمه «دریافت خودکار Refresh Token» را بزنید (لینک تایید جدید حالا اسکوپ financial را درخواست می‌کند) و کد بازگشتی را در همان پنجره جای‌گذاری کنید. اگر از «توکن API پیشخان» استفاده می‌کنید و خطا ادامه داشت، روش OAuth2 (Client ID/Secret + Refresh Token) را کامل تنظیم کنید.',
                'code' => 'BAZAAR_SCOPE_DENIED',
            ];
        }

        // همهٔ مسیرها 404 داده‌اند: سرویس «فهرست کامل پرداخت‌ها» روی این حساب/سرور بازار
        // فعال نیست. این خطای پنل نیست؛ محدودیت سمت کافه‌بازار است. استعلام تک‌تک رسیدها
        // (مسیر رسمی validate) همچنان منبع داده واقعی وضعیت‌هاست و همگام‌سازی ادامه می‌یابد.
        if (!$sawNon404) {
            return [
                'ok' => false,
                'error' => 'سرویس «فهرست کامل پرداخت‌ها» در API کافه‌بازار برای این حساب فعال نیست (پاسخ 404 از همهٔ مسیرهای گزارش مالی). این محدودیت سمت بازار است؛ وضعیت واقعی هر خرید از طریق استعلام رسمی رسیدها به‌روزرسانی می‌شود و خریدهای ناموفق/لغوشدهٔ ثبت‌شده از سمت اپ در دفتر خریدها دیده می‌شوند.',
                'code' => 'BAZAAR_REPORTS_UNAVAILABLE',
            ];
        }

        $detail = self::extractBazaarErrorDetail($lastResult['json'] ?? null, (string) ($lastResult['raw_body'] ?? ''));
        return [
            'ok' => false,
            'error' => 'دریافت گزارش پرداخت‌ها از کافه‌بازار ناموفق بود (کد HTTP ' . (int) ($lastResult['http_code'] ?? 0) . ')' . ($detail !== '' ? ' — ' . $detail : ''),
            'code' => 'BAZAAR_UPSTREAM_ERROR',
        ];
    }

    /**
     * همگام‌سازی کامل خریدهای کافه‌بازار از «گزارش‌های مالی» بازار:
     * همه پرداخت‌ها (موفق، ناموفق، لغو، بازگشت وجه و…) دریافت و در دفتر خریدها ثبت می‌شوند؛
     * پرداختی که به خرید ثبت‌شده اپ (با توکن) بخورد، به همان ردیف وصل می‌شود و ردیف تکراری نمی‌سازد.
     *
     * @return array{ok:bool,error?:string,code?:string,fetched:int,imported:int,updated:int,matched:int,
     *               successful:int,failed:int,canceled:int,refunded:int,pending:int,other:int}
     */
    public static function syncBazaarPaymentReports(PDO $pdo): array
    {
        $summary = [
            'ok' => false, 'error' => '', 'code' => '',
            'fetched' => 0, 'imported' => 0, 'updated' => 0, 'matched' => 0,
            'successful' => 0, 'failed' => 0, 'canceled' => 0, 'refunded' => 0, 'pending' => 0, 'other' => 0,
        ];

        $fetch = self::fetchAppPayments($pdo);
        if (empty($fetch['ok'])) {
            $summary['error'] = (string) ($fetch['error'] ?? 'خطای ناشناخته در دریافت گزارش پرداخت‌ها.');
            $summary['code'] = (string) ($fetch['code'] ?? 'BAZAAR_ERROR');
            return $summary;
        }

        $payments = (array) ($fetch['payments'] ?? []);
        $summary['fetched'] = count($payments);
        if ($summary['fetched'] === 0) {
            $summary['ok'] = true;
            return $summary;
        }

        $packageName = mb_strtolower(trim(Database::getSetting($pdo, 'bazaar_package_name', Env::get('BAZAAR_PACKAGE_NAME', 'com.AMessage.apktak'))));

        $findByKey = $pdo->prepare('SELECT id FROM bazaar_purchases WHERE report_key = ? LIMIT 1');
        // حذف/لغو شده از پنل: رسیدش بن‌بست شده و در همگام‌سازی بعدی نباید زنده شود
        $isBlocked = $pdo->prepare('SELECT id FROM blocked_purchase_tokens WHERE purchase_token_hash = ? LIMIT 1');
        // تطبیق با خرید ثبت‌شده اپ: همان SKU، مبلغ نزدیک، فاصله زمانی کمتر از ~۳۰ دقیقه، بدون گزارش وصل‌شده
        $findMatch = $pdo->prepare(
            "SELECT id FROM bazaar_purchases
             WHERE app_market = 'bazaar'
               AND bazaar_sku = ?
               AND amount_toman BETWEEN ? AND ?
               AND report_key IS NULL
               AND purchase_token_enc IS NOT NULL AND purchase_token_enc <> ''
               AND ((initiation_at IS NOT NULL AND initiation_at BETWEEN ? AND ?)
                 OR (initiation_at IS NULL AND created_at BETWEEN ? AND ?))
             ORDER BY id ASC
             LIMIT 1"
        );
        $updByKey = $pdo->prepare(
            'UPDATE bazaar_purchases
             SET bazaar_payment_status = ?,
                 amount_toman = IF(? > 0, ?, amount_toman),
                 verification_status = IF(purchase_token_enc IS NULL OR purchase_token_enc = \'\', ?, verification_status),
                 bazaar_response_json = ?,
                 updated_at = UTC_TIMESTAMP()
             WHERE id = ?'
        );
        $updMatch = $pdo->prepare(
            'UPDATE bazaar_purchases
             SET report_key = ?, bazaar_payment_status = ?, amount_toman = IF(? > 0, ?, amount_toman),
                 updated_at = UTC_TIMESTAMP()
             WHERE id = ?'
        );
        $planStmt = $pdo->prepare('SELECT code FROM subscription_plans WHERE bazaar_sku = ? AND is_active = 1 ORDER BY id ASC LIMIT 1');
        $ins = $pdo->prepare(
            'INSERT INTO bazaar_purchases
             (user_id, subscription_id, app_market, plan_code, bazaar_sku, order_id, purchase_token_hash,
              amount_toman, verification_status, bazaar_payment_status, bazaar_http_code, bazaar_response_json,
              report_key, initiation_at, created_at)
             VALUES (NULL, NULL, ?, ?, ?, NULL, ?, ?, ?, ?, 200, ?, ?, ?, ?)'
        );

        foreach ($payments as $row) {
            $sku = mb_substr(trim((string) ($row['product_name'] ?? ($row['productId'] ?? ''))), 0, 96);
            $amount = max(0, (int) ($row['amount'] ?? 0));
            $statusRaw = mb_substr(trim((string) ($row['status'] ?? '')), 0, 48);
            $creationTehran = trim((string) ($row['creation_time'] ?? ($row['creationTime'] ?? '')));
            $gateway = mb_substr(trim((string) ($row['gateway'] ?? '')), 0, 64);
            $kind = mb_substr(trim((string) ($row['kind'] ?? ($row['type'] ?? ''))), 0, 64);
            $pkg = mb_strtolower(trim((string) ($row['package_name'] ?? ($row['packageName'] ?? ''))));

            if ($sku === '') {
                continue; // بدون SKU قابل تطبیق با پلن‌ها نیست
            }
            // فقط پرداخت‌های همین برنامه (اگر بازار چند برنامه برگرداند)
            if ($pkg !== '' && $packageName !== '' && $pkg !== mb_strtolower($packageName)) {
                continue;
            }

            $mapped = self::mapPaymentStatus($statusRaw);
            $summary[$mapped] = (int) ($summary[$mapped] ?? 0) + 1;

            $paidAtUtc = self::tehranTimeToUtc($creationTehran);
            $reportKey = hash('sha256', implode('|', [$pkg, $sku, (string) $amount, $creationTehran, $gateway, $kind]));
            $rawJson = mb_substr((string) json_encode($row, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES), 0, 4000);

            try {
                // ۰) رسید بن‌بست‌شده (حذف/لغو از پنل) → هرگز زنده نمی‌شود
                $isBlocked->execute([$reportKey]);
                if ($isBlocked->fetchColumn()) {
                    continue;
                }

                // ۱) همین پرداخت قبلاً دریافت شده → فقط بروزرسانی وضعیت/مبلغ
                $findByKey->execute([$reportKey]);
                $existingId = $findByKey->fetchColumn();
                if ($existingId) {
                    $updByKey->execute([$statusRaw, $amount, $amount, self::reportStatusToVerification($mapped), $rawJson, (int) $existingId]);
                    $summary['updated']++;
                    continue;
                }

                // ۲) تطبیق با خرید ثبت‌شده اپ (توکن‌دار) → اتصال به همان ردیف
                if ($paidAtUtc !== null) {
                    $from = gmdate('Y-m-d H:i:s', strtotime($paidAtUtc . ' UTC') - 1800);
                    $to = gmdate('Y-m-d H:i:s', strtotime($paidAtUtc . ' UTC') + 1800);
                    $findMatch->execute([$sku, max(0, $amount - 200), $amount + 200, $from, $to, $from, $to]);
                    $matchId = $findMatch->fetchColumn();
                    if ($matchId) {
                        $updMatch->execute([$reportKey, $statusRaw, $amount, $amount, (int) $matchId]);
                        $summary['matched']++;
                        continue;
                    }
                }

                // ۳) پرداخت جدید (موفق یا ناموفق) → ثبت در دفتر خریدها
                $planStmt->execute([$sku]);
                $planCode = (string) ($planStmt->fetchColumn() ?: 'custom');
                $ins->execute([
                    'bazaar',
                    $planCode,
                    $sku,
                    $reportKey,
                    $amount,
                    self::reportStatusToVerification($mapped),
                    $statusRaw,
                    $rawJson,
                    $reportKey,
                    $paidAtUtc,
                    $paidAtUtc ?? gmdate('Y-m-d H:i:s'),
                ]);
                $summary['imported']++;
            } catch (\Throwable) {
                // ردیف معیوب/تکراری نباید کل همگام‌سازی را متوقف کند
            }
        }

        $summary['ok'] = true;
        return $summary;
    }

    private static function callValidateEndpoint(string $url, string $token, string $authMode = 'bearer'): array
    {
        $requestUrl = $url;
        $headers = [
            'Accept: application/json',
            'User-Agent: ' . self::USER_AGENT,
        ];

        switch ($authMode) {
            case 'pishkhan':
                $headers[] = self::PISHKHAN_HEADER . ': ' . $token;
                break;
            case 'raw_auth':
                $headers[] = 'Authorization: ' . $token;
                break;
            case 'query':
                $requestUrl = $url . (str_contains($url, '?') ? '&' : '?') . 'access_token=' . rawurlencode($token);
                break;
            case 'bearer':
            default:
                $headers[] = 'Authorization: Bearer ' . $token;
                break;
        }

        $ch = curl_init($requestUrl);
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

}
