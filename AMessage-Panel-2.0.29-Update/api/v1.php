<?php
declare(strict_types=1);

require_once dirname(__DIR__) . '/src/bootstrap.php';

use SeparePanel\BazaarClient;
use SeparePanel\Database;
use SeparePanel\EntitlementService;
use SeparePanel\MyketClient;
use SeparePanel\Security;
use SeparePanel\UpdaterService;

header('Content-Type: application/json; charset=utf-8');

try {
    $pdo = Database::pdo();
} catch (\Throwable $e) {
    Security::jsonResponse([
        'ok' => false,
        'error' => 'خطا در اتصال به پایگاه داده سرور.',
        'code' => 'DB_UNAVAILABLE',
    ], 500);
}

try {
    UpdaterService::ensureSchemaFresh($pdo);
} catch (\Throwable) {
}

$method = strtoupper($_SERVER['REQUEST_METHOD'] ?? 'GET');
$route = trim((string) ($_GET['route'] ?? ''), '/');
if ($route === '') {
    $uriPath = (string) parse_url($_SERVER['REQUEST_URI'] ?? '', PHP_URL_PATH);
    if (preg_match('#/api/v1/(.*)$#', $uriPath, $m)) {
        $route = trim($m[1], '/');
    }
}

function requireAuth(PDO $pdo): array
{
    $bearer = Security::getBearerToken();
    if ($bearer === '') {
        Security::jsonResponse(['ok' => false, 'error' => 'نیاز به ورود به حساب کاربری دارید.', 'code' => 'UNAUTHORIZED'], 401);
    }
    $hash = hash('sha256', $bearer);
    $stmt = $pdo->prepare(
        "SELECT t.id AS token_id, t.user_id, t.device_id, u.bazaar_account_id, u.google_sub, u.email, u.phone, u.full_name, u.avatar_url,
                u.auth_provider, u.app_market, u.is_guest, u.guest_code, u.upgraded_at, u.status,
                d.device_hash, d.is_revoked AS device_revoked
         FROM user_tokens t
         INNER JOIN users u ON u.id = t.user_id
         LEFT JOIN user_devices d ON d.id = t.device_id
         WHERE t.token_hash = ? AND t.revoked_at IS NULL AND t.expires_at > UTC_TIMESTAMP()
         LIMIT 1"
    );
    $stmt->execute([$hash]);
    $row = $stmt->fetch();
    if (!$row) {
        Security::jsonResponse(['ok' => false, 'error' => 'نشست کاربری منقضی شده است. لطفاً دوباره وارد شوید.', 'code' => 'TOKEN_EXPIRED'], 401);
    }
    if ($row['status'] !== 'active') {
        Security::jsonResponse(['ok' => false, 'error' => 'حساب کاربری شما مسدود شده است.', 'code' => 'ACCOUNT_BANNED'], 403);
    }
    if (!empty($row['device_revoked'])) {
        Security::jsonResponse(['ok' => false, 'error' => 'دسترسی این دستگاه لغو شده است.', 'code' => 'DEVICE_REVOKED'], 403);
    }
    return $row;
}

function inspectAuthState(PDO $pdo): array
{
    $bearer = Security::getBearerToken();
    if ($bearer === '') {
        return ['state' => 'none', 'auth' => null, 'error' => null];
    }
    $hash = hash('sha256', $bearer);
    $stmt = $pdo->prepare(
        "SELECT t.id AS token_id, t.user_id, t.device_id, u.bazaar_account_id, u.google_sub, u.email, u.phone, u.sim1_phone, u.sim2_phone, u.full_name, u.avatar_url,
                u.auth_provider, u.app_market, u.is_guest, u.guest_code, u.upgraded_at, u.status, u.ban_reason,
                d.device_hash, d.is_revoked AS device_revoked
         FROM user_tokens t
         INNER JOIN users u ON u.id = t.user_id
         LEFT JOIN user_devices d ON d.id = t.device_id
         WHERE t.token_hash = ? AND t.revoked_at IS NULL AND t.expires_at > UTC_TIMESTAMP()
         LIMIT 1"
    );
    $stmt->execute([$hash]);
    $row = $stmt->fetch();
    if (!$row) {
        // توکن ممکن است توسط مدیر باطل شده باشد (مسدودسازی/لغو دسترسی).
        // در آن صورت باید پیام واقعی («مسدود شدید») به اپ برسد نه «منقضی شد».
        $revokedStmt = $pdo->prepare(
            "SELECT t.user_id, u.status, u.ban_reason, d.is_revoked AS device_revoked
             FROM user_tokens t
             INNER JOIN users u ON u.id = t.user_id
             LEFT JOIN user_devices d ON d.id = t.device_id
             WHERE t.token_hash = ?
             ORDER BY t.id DESC LIMIT 1"
        );
        $revokedStmt->execute([$hash]);
        $revoked = $revokedStmt->fetch();
        if ($revoked) {
            if ($revoked['status'] !== 'active') {
                $reason = trim((string) ($revoked['ban_reason'] ?? ''));
                $msg = 'حساب کاربری شما مسدود شده است' . ($reason !== '' ? ': ' . $reason : '.');
                return ['state' => 'banned', 'auth' => null, 'error' => $msg];
            }
            if (!empty($revoked['device_revoked'])) {
                return ['state' => 'revoked', 'auth' => null, 'error' => 'دسترسی این دستگاه لغو شده است.'];
            }
        }
        return ['state' => 'expired', 'auth' => null, 'error' => 'نشست کاربری منقضی شده یا باطل شده است.'];
    }
    if ($row['status'] !== 'active') {
        $reason = trim((string) ($row['ban_reason'] ?? ''));
        $msg = 'حساب کاربری شما مسدود شده است' . ($reason !== '' ? ': ' . $reason : '.');
        return ['state' => 'banned', 'auth' => null, 'error' => $msg];
    }
    if (!empty($row['device_revoked'])) {
        return ['state' => 'revoked', 'auth' => null, 'error' => 'دسترسی این دستگاه لغو شده است.'];
    }
    return ['state' => 'ok', 'auth' => $row, 'error' => null];
}

function optionalAuth(PDO $pdo): ?array
{
    $info = inspectAuthState($pdo);
    return $info['state'] === 'ok' ? $info['auth'] : null;
}

function formatUserResponse(array $u): array
{
    $provider = (string) ($u['auth_provider'] ?? 'phone');
    $isGuest = isset($u['is_guest']) ? ((int) $u['is_guest'] === 1) : ($provider === 'guest');
    return [
        'id' => (int) ($u['id'] ?? $u['user_id'] ?? 0),
        'email' => $u['email'] ?? null,
        'phone' => $u['phone'] ?? null,
        'sim1_phone' => $u['sim1_phone'] ?? null,
        'sim2_phone' => $u['sim2_phone'] ?? null,
        'full_name' => $u['full_name'] ?? null,
        'avatar_url' => $u['avatar_url'] ?? null,
        'auth_provider' => $provider,
        'app_market' => EntitlementService::normalizeAppMarket((string) ($u['app_market'] ?? 'bazaar')),
        'is_guest' => $isGuest,
        'guest_code' => !empty($u['guest_code']) ? (string) $u['guest_code'] : null,
        'upgraded_at' => $u['upgraded_at'] ?? null,
    ];
}

/**
 * Collects every active user ID associated with the current auth session,
 * device_hash (either guest_device_hash or user_devices), or immutable guest_code.
 *
 * @return list<int>
 */
function resolveLinkedUserIds(PDO $pdo, ?int $authUserId, string $deviceHash, ?string $guestCode = null, ?string $hardwareId = null): array
{
    $ids = [];
    if ($authUserId !== null && $authUserId > 0) {
        $ids[$authUserId] = true;
    }
    $cleanHash = EntitlementService::normalizeDeviceHash($deviceHash);
    $cleanHw = EntitlementService::normalizeHardwareId($hardwareId);
    $cleanGuestCode = EntitlementService::normalizeGuestCodeCandidate($guestCode);

    try {
        if ($cleanHw !== '') {
            $hwStmt = $pdo->prepare('SELECT id FROM users WHERE hardware_id = ? ORDER BY is_guest ASC, id ASC LIMIT 5');
            $hwStmt->execute([$cleanHw]);
            foreach ($hwStmt->fetchAll(\PDO::FETCH_COLUMN) as $huid) {
                if ((int) $huid > 0) {
                    $ids[(int) $huid] = true;
                }
            }
            $dhwStmt = $pdo->prepare('SELECT user_id FROM user_devices WHERE hardware_id = ? AND is_revoked = 0 ORDER BY last_seen_at DESC LIMIT 5');
            $dhwStmt->execute([$cleanHw]);
            foreach ($dhwStmt->fetchAll(\PDO::FETCH_COLUMN) as $dhuid) {
                if ((int) $dhuid > 0) {
                    $ids[(int) $dhuid] = true;
                }
            }
        }
        if ($cleanHash !== '') {
            $gStmt = $pdo->prepare('SELECT id FROM users WHERE guest_device_hash = ? LIMIT 1');
            $gStmt->execute([$cleanHash]);
            $gid = $gStmt->fetchColumn();
            if ($gid) {
                $ids[(int) $gid] = true;
            }

            $dStmt = $pdo->prepare('SELECT user_id FROM user_devices WHERE device_hash = ? AND is_revoked = 0 ORDER BY last_seen_at DESC LIMIT 5');
            $dStmt->execute([$cleanHash]);
            foreach ($dStmt->fetchAll(\PDO::FETCH_COLUMN) as $duid) {
                if ((int) $duid > 0) {
                    $ids[(int) $duid] = true;
                }
            }
        }
        if ($cleanGuestCode !== '') {
            $cStmt = $pdo->prepare('SELECT id FROM users WHERE guest_code = ? LIMIT 1');
            $cStmt->execute([$cleanGuestCode]);
            $cid = $cStmt->fetchColumn();
            if ($cid) {
                $ids[(int) $cid] = true;
            }
        }
    } catch (\Throwable) {
    }

    return array_keys($ids);
}

function resolveUserAudienceMeta(PDO $pdo, ?int $userId, string $deviceHash, ?string $hardwareId = null): array
{
    $isGuest = null;
    $createdAt = null;
    $appMarket = null;
    $resolvedUserId = $userId;
    $cleanHw = EntitlementService::normalizeHardwareId($hardwareId);
    try {
        $u = false;
        if ($resolvedUserId !== null && $resolvedUserId > 0) {
            $st = $pdo->prepare('SELECT id, is_guest, auth_provider, app_market, created_at FROM users WHERE id = ? LIMIT 1');
            $st->execute([$resolvedUserId]);
            $u = $st->fetch();
        } else {
            if ($cleanHw !== '') {
                $hwSt = $pdo->prepare('SELECT id, is_guest, auth_provider, app_market, created_at FROM users WHERE hardware_id = ? ORDER BY is_guest ASC, id ASC LIMIT 1');
                $hwSt->execute([$cleanHw]);
                $u = $hwSt->fetch();
                if (!$u) {
                    $dhwSt = $pdo->prepare(
                        'SELECT u.id, u.is_guest, u.auth_provider, u.app_market, u.created_at
                         FROM user_devices d
                         INNER JOIN users u ON u.id = d.user_id
                         WHERE d.hardware_id = ? AND d.is_revoked = 0
                         ORDER BY d.last_seen_at DESC LIMIT 1'
                    );
                    $dhwSt->execute([$cleanHw]);
                    $u = $dhwSt->fetch();
                }
            }
            if (!$u && $deviceHash !== '') {
                $st = $pdo->prepare('SELECT id, is_guest, auth_provider, app_market, created_at FROM users WHERE guest_device_hash = ? LIMIT 1');
                $st->execute([$deviceHash]);
                $u = $st->fetch();
                if (!$u) {
                    $dSt = $pdo->prepare(
                        'SELECT u.id, u.is_guest, u.auth_provider, u.app_market, u.created_at
                         FROM user_devices d
                         INNER JOIN users u ON u.id = d.user_id
                         WHERE d.device_hash = ? AND d.is_revoked = 0
                         ORDER BY d.last_seen_at DESC LIMIT 1'
                    );
                    $dSt->execute([$deviceHash]);
                    $u = $dSt->fetch();
                }
            }
        }
        if ($u) {
            $resolvedUserId = (int) $u['id'];
            $isGuest = isset($u['is_guest'])
                ? ((int) $u['is_guest'] === 1)
                : ((string) ($u['auth_provider'] ?? 'phone') === 'guest');
            $createdAt = !empty($u['created_at']) ? (string) $u['created_at'] : null;
            $appMarket = !empty($u['app_market']) ? EntitlementService::normalizeAppMarket((string) $u['app_market']) : null;
        }
    } catch (\Throwable) {
    }
    return ['user_id' => $resolvedUserId, 'is_guest' => $isGuest, 'created_at' => $createdAt, 'app_market' => $appMarket];
}

function fetchNotificationsForClient(
    PDO $pdo,
    int $versionCode,
    ?int $userId,
    bool $isVip,
    string $deviceHash,
    ?bool $isGuest = null,
    ?string $userCreatedAt = null,
    string $appMarket = 'all',
    ?string $hardwareId = null
): array {
    // «هر دستگاه یک بار»: تطبیق تحویل از طریق هش دستگاه یا شناسه سخت‌افزاری.
    // شناسه سخت‌افزاری (لنگر MediaDrm) بعد از حذف و نصب مجدد اپ هم ثابت می‌ماند،
    // پس اعلانی که یک بار به این دستگاه تحویل شده، هرگز دوباره ارسال نمی‌شود.
    $hwKey = EntitlementService::normalizeHardwareId($hardwareId);
    $runQuery = static function () use ($pdo, $versionCode, $userId, $isVip, $deviceHash, $isGuest, $userCreatedAt, $appMarket, $hwKey): array {
        $scopeFilter = $isVip ? 'vip' : 'free';
        $accountScope = $isGuest === true ? 'guest' : ($isGuest === false ? 'registered' : '');
        $uid = ($userId !== null && $userId > 0) ? $userId : 0;
        $cleanMarket = EntitlementService::normalizeAppMarket($appMarket, true);

        $stmt = $pdo->prepare(
            "SELECT n.id, n.title, n.body, n.notif_type,
                    COALESCE(n.delivery_channel, 'both') AS delivery_channel,
                    COALESCE(n.show_push, CASE WHEN COALESCE(n.delivery_channel, 'both') = 'in_app' THEN 0 ELSE 1 END) AS show_push,
                    COALESCE(n.show_dashboard, CASE WHEN COALESCE(n.delivery_channel, 'both') = 'push' THEN 0 ELSE 1 END) AS show_dashboard,
                    COALESCE(n.show_in_app, CASE WHEN COALESCE(n.delivery_channel, 'both') = 'push' THEN 0 ELSE 1 END) AS show_in_app,
                    COALESCE(n.priority, 'high') AS priority,
                    COALESCE(n.sound_enabled, 1) AS sound_enabled,
                    COALESCE(n.banner_style, 'card') AS banner_style,
                    COALESCE(n.dismissible, 1) AS dismissible,
                    n.action_text, n.action_url, n.promo_code,
                    COALESCE(n.target_market, 'all') AS target_market,
                    COALESCE(n.max_recipients, 0) AS max_recipients,
                    COALESCE(n.include_new_users, 1) AS include_new_users,
                    n.created_at,
                    d.read_at,
                    (d.id IS NOT NULL) AS already_delivered,
                    (SELECT COUNT(*) FROM app_notification_deliveries d2 WHERE d2.notification_id = n.id) AS delivered_count
             FROM app_notifications n
             LEFT JOIN app_notification_deliveries d
               ON d.notification_id = n.id
              AND (d.device_hash = ? OR (? <> '' AND d.hardware_id = ?))
             WHERE n.is_active = 1
               AND n.min_version_code <= ?
               AND n.max_version_code >= ?
               AND (n.expires_at IS NULL OR n.expires_at > UTC_TIMESTAMP())
               AND (COALESCE(n.target_market, 'all') = 'all' OR ? = 'all' OR n.target_market = ?)
               AND (
                   n.target_scope = 'all'
                   OR n.target_scope = ?
                   OR (? <> '' AND n.target_scope = ?)
                   OR (? > 0 AND n.target_scope = 'user' AND (n.target_user_id = ? OR FIND_IN_SET(?, COALESCE(n.target_user_ids, '')) > 0))
               )
             ORDER BY n.id DESC
             LIMIT 40"
        );
        $stmt->execute([$deviceHash, $hwKey, $hwKey, $versionCode, $versionCode, $cleanMarket, $cleanMarket, $scopeFilter, $accountScope, $accountScope, $uid, $uid, $uid]);

        $out = [];
        $userCreatedTs = $userCreatedAt ? strtotime($userCreatedAt . ' UTC') : false;
        foreach ($stmt->fetchAll() as $row) {
            // اعلان قبلاً به همین دستگاه (یا همین سخت‌افزار پس از نصب مجدد) تحویل شده → هرگز دوباره ارسال نمی‌شود
            if (!empty($row['already_delivered'])) {
                continue;
            }
            $incNew = !isset($row['include_new_users']) || (int) $row['include_new_users'] === 1;
            if (!$incNew) {
                $notifTs = !empty($row['created_at']) ? strtotime((string) $row['created_at'] . ' UTC') : false;
                if ($userCreatedTs === false || ($notifTs !== false && $userCreatedTs > $notifTs)) {
                    continue;
                }
            }

            $notifId = (int) $row['id'];
            $maxRec = max(0, (int) ($row['max_recipients'] ?? 0));
            $deliveredCnt = (int) ($row['delivered_count'] ?? 0);
            if ($maxRec > 0) {
                if ($deliveredCnt >= $maxRec) {
                    continue;
                }
                if ($deviceHash !== '') {
                    // Atomically verify & reserve slot so recipient limit is never exceeded
                    $capChk = $pdo->prepare('SELECT COUNT(*) FROM app_notification_deliveries WHERE notification_id = ?');
                    $capChk->execute([$notifId]);
                    if ((int) $capChk->fetchColumn() >= $maxRec) {
                        continue;
                    }
                    $pdo->prepare(
                        'INSERT IGNORE INTO app_notification_deliveries (notification_id, user_id, device_hash, hardware_id, delivered_at)
                         VALUES (?, ?, ?, ?, UTC_TIMESTAMP())'
                    )->execute([$notifId, $uid > 0 ? $uid : null, $deviceHash, $hwKey !== '' ? $hwKey : null]);
                }
            } elseif ($deviceHash !== '') {
                // تحویل در همان لحظه ارسال ثبت می‌شود؛ صبر برای ack اپ لازم نیست چون
                // محلی بودن وضعیت «دیده‌شده» اپ با حذف/نصب مجدد پاک می‌شود.
                $pdo->prepare(
                    'INSERT IGNORE INTO app_notification_deliveries (notification_id, user_id, device_hash, hardware_id, delivered_at)
                     VALUES (?, ?, ?, ?, UTC_TIMESTAMP())'
                )->execute([$notifId, $uid > 0 ? $uid : null, $deviceHash, $hwKey !== '' ? $hwKey : null]);
            }

            $showPush = (int) ($row['show_push'] ?? 1) === 1;
            $showDashboard = (int) ($row['show_dashboard'] ?? 1) === 1;
            $showInApp = (int) ($row['show_in_app'] ?? 1) === 1;
            $out[] = [
                'id' => $notifId,
                'title' => (string) $row['title'],
                'body' => (string) $row['body'],
                'notif_type' => (string) $row['notif_type'],
                'delivery_channel' => (string) ($row['delivery_channel'] ?? 'both'),
                'show_push' => $showPush,
                'show_dashboard' => $showDashboard,
                'show_in_app' => $showInApp,
                'priority' => (string) ($row['priority'] ?? 'high'),
                'sound_enabled' => (int) ($row['sound_enabled'] ?? 1) === 1,
                'banner_style' => (string) ($row['banner_style'] ?? 'card'),
                'dismissible' => (int) ($row['dismissible'] ?? 1) === 1,
                'action_text' => $row['action_text'],
                'action_url' => $row['action_url'],
                'promo_code' => !empty($row['promo_code']) ? (string) $row['promo_code'] : null,
                'created_at' => (string) $row['created_at'],
                'is_read' => !empty($row['read_at']),
            ];
            if (count($out) >= 30) {
                break;
            }
        }
        return $out;
    };

    try {
        return $runQuery();
    } catch (\Throwable) {
        try {
            UpdaterService::applyPendingMigrations($pdo);
            return $runQuery();
        } catch (\Throwable) {
            return [];
        }
    }
}

function issueUserToken(PDO $pdo, int $userId, int $deviceId): string
{
    $raw = bin2hex(random_bytes(32));
    $hash = hash('sha256', $raw);
    $expiresAt = gmdate('Y-m-d H:i:s', time() + (90 * 86400));
    $stmt = $pdo->prepare('INSERT INTO user_tokens (user_id, device_id, token_hash, expires_at) VALUES (?, ?, ?, ?)');
    $stmt->execute([$userId, $deviceId, $hash, $expiresAt]);
    return $raw;
}

// =========================================================================
// ROUTE DISPATCHER
// =========================================================================

if ($route === 'health' && $method === 'GET') {
    Security::jsonResponse([
        'ok' => true,
        'server_time_ms' => (int) round(microtime(true) * 1000),
        'bazaar_configured' => BazaarClient::isConfigured($pdo),
        'bazaar_package_name' => Database::getSetting($pdo, 'bazaar_package_name', 'com.AMessage.apktak'),
        'myket_configured' => MyketClient::isConfigured($pdo),
        'myket_package_name' => MyketClient::resolvePackageName($pdo),
    ]);
}

if ($route === 'bootstrap' && $method === 'GET') {
    $versionCode = max(1, (int) ($_GET['versionCode'] ?? 1));
    $clientBlocklistVer = (int) ($_GET['blocklistVersion'] ?? 0);
    $reqDeviceHash = trim((string) ($_GET['deviceHash'] ?? ''));
    $reqHardwareId = trim((string) ($_GET['hardwareId'] ?? ($_GET['hardware_id'] ?? '')));
    $reqGuestCode = trim((string) ($_GET['guestCode'] ?? ''));
    $reqSimPhones = EntitlementService::normalizeSimPhonesList((string) ($_GET['simPhones'] ?? ''));
    $reqFullName = mb_substr(trim((string) ($_GET['fullName'] ?? '')), 0, 120);
    $reqSim1Phone = trim((string) ($_GET['sim1Phone'] ?? ''));
    $reqSim2Phone = trim((string) ($_GET['sim2Phone'] ?? ''));
    $reqDeviceName = mb_substr(trim((string) ($_GET['deviceName'] ?? 'Android Device')), 0, 120);
    $reqAppMarket = EntitlementService::normalizeAppMarket((string) ($_GET['appMarket'] ?? ($_GET['app_market'] ?? 'bazaar')));

    $authStateInfo = inspectAuthState($pdo);
    $auth = $authStateInfo['auth'];
    $authUserId = $auth ? (int) $auth['user_id'] : null;
    $devHash = $reqDeviceHash !== '' ? $reqDeviceHash : (string) ($auth['device_hash'] ?? '');

    $guestOrUser = null;
    if ($devHash !== '' || $reqHardwareId !== '' || $authUserId !== null || $reqGuestCode !== '') {
        try {
            // Do NOT create a blank guest user during bootstrap before permissions & SIM/name registration
            $guestOrUser = EntitlementService::resolveOrCreateGuestUser(
                $pdo,
                $devHash,
                $reqGuestCode !== '' ? $reqGuestCode : null,
                $reqSimPhones,
                $reqDeviceName ?: 'Android Device',
                (string) $versionCode,
                $authUserId,
                $reqFullName !== '' ? $reqFullName : null,
                $reqSim1Phone !== '' ? $reqSim1Phone : null,
                $reqSim2Phone !== '' ? $reqSim2Phone : null,
                false,
                $reqHardwareId !== '' ? $reqHardwareId : null,
                $reqAppMarket
            );
        } catch (\Throwable) {
            $guestOrUser = null;
        }
    }
    $linkedUserIds = resolveLinkedUserIds($pdo, $authUserId, $devHash, $reqGuestCode, $reqHardwareId);
    $effectiveUserId = $authUserId ?: ($guestOrUser ? (int) $guestOrUser['id'] : ($linkedUserIds[0] ?? null));
    $audMeta = resolveUserAudienceMeta($pdo, $effectiveUserId, $devHash, $reqHardwareId);
    if ($effectiveUserId === null && $audMeta['user_id'] !== null) {
        $effectiveUserId = $audMeta['user_id'];
    }
    $isGuestFlag = $audMeta['is_guest'];
    $userCreatedAt = $audMeta['created_at'];
    $effectiveMarket = EntitlementService::normalizeAppMarket((string) ($reqAppMarket ?: ($guestOrUser['app_market'] ?? ($audMeta['app_market'] ?? 'bazaar'))));

    // Plans inherit market & user/device discount codes when available, while remaining functional without login
    $plans = EntitlementService::resolvePersonalizedPlans($pdo, $effectiveUserId, $devHash, $effectiveMarket);

    $blocklistVersion = (int) Database::getSetting($pdo, 'blocklist_version', '1');
    $welcomeTrialDays = (int) Database::getSetting($pdo, 'welcome_trial_days', '7');
    $spamSyncIntervalHours = 24; // The client bank is refreshed once per day by policy.
    $supportEmail = Database::getSetting($pdo, 'support_email', 'afrazdeveloper@gmail.com');
    $googleWebClientId = ''; // ورود با گوگل از نسخه 2.0.5 به‌طور کامل حذف شده است
    $googleLoginEnabled = false;

    $entitlement = $devHash !== '' ? EntitlementService::buildSignedEntitlementForDevice($pdo, $devHash, $effectiveUserId, $reqHardwareId, $authUserId) : null;
    $isVip = !empty($entitlement['is_vip']);

    // Active Remote Dialog matching app version, market, audience, cap & include_new_users rule
    $dialog = null;
    $loadDialog = static function () use ($pdo, $versionCode, $effectiveUserId, $isVip, $devHash, $isGuestFlag, $userCreatedAt, $effectiveMarket, $reqHardwareId): ?array {
        $scopeFilter = $isVip ? 'vip' : 'free';
        $accountScope = $isGuestFlag === true ? 'guest' : ($isGuestFlag === false ? 'registered' : '');
        $uid = ($effectiveUserId !== null && $effectiveUserId > 0) ? $effectiveUserId : 0;
        // «هر دستگاه یک بار»: تطبیق تحویل با هش دستگاه یا شناسه سخت‌افزاری (پایدار پس از نصب مجدد)
        $hwKey = EntitlementService::normalizeHardwareId($reqHardwareId);

        $dialogStmt = $pdo->prepare(
            "SELECT d.id, d.title, d.body, d.dialog_type, d.is_mandatory, d.dismissible,
                    d.min_version_code, d.max_version_code, d.cta_text, d.cta_url, d.promo_code,
                    COALESCE(d.target_market, 'all') AS target_market,
                    COALESCE(d.max_recipients, 0) AS max_recipients,
                    COALESCE(d.include_new_users, 1) AS include_new_users,
                    d.created_at,
                    (dd.id IS NOT NULL) AS already_delivered,
                    (SELECT COUNT(*) FROM remote_dialog_deliveries dd2 WHERE dd2.dialog_id = d.id) AS delivered_count
             FROM remote_dialogs d
             LEFT JOIN remote_dialog_deliveries dd
               ON dd.dialog_id = d.id
              AND (dd.device_hash = ? OR (? <> '' AND dd.hardware_id = ?))
             WHERE d.is_active = 1
               AND d.min_version_code <= ?
               AND d.max_version_code >= ?
               AND (d.starts_at IS NULL OR d.starts_at <= UTC_TIMESTAMP())
               AND (d.ends_at IS NULL OR d.ends_at >= UTC_TIMESTAMP())
               AND (COALESCE(d.target_market, 'all') = 'all' OR d.target_market = ?)
               AND (
                   COALESCE(d.target_scope, 'all') = 'all'
                   OR d.target_scope = ?
                   OR (? <> '' AND d.target_scope = ?)
                   OR (? > 0 AND d.target_scope = 'user' AND (d.target_user_id = ? OR FIND_IN_SET(?, COALESCE(d.target_user_ids, '')) > 0))
               )
             ORDER BY d.is_mandatory DESC, d.id DESC
             LIMIT 10"
        );
        $dialogStmt->execute([$devHash, $hwKey, $hwKey, $versionCode, $versionCode, $effectiveMarket, $scopeFilter, $accountScope, $accountScope, $uid, $uid, $uid]);
        $userCreatedTs = $userCreatedAt ? strtotime($userCreatedAt . ' UTC') : false;

        foreach ($dialogStmt->fetchAll() as $dialogRow) {
            // دیالوگ قبلاً به همین دستگاه تحویل شده → دوباره نمایش داده نمی‌شود (حتی پس از نصب مجدد اپ)
            if (!empty($dialogRow['already_delivered'])) {
                continue;
            }
            $incNew = !isset($dialogRow['include_new_users']) || (int) $dialogRow['include_new_users'] === 1;
            if (!$incNew) {
                $dlgTs = !empty($dialogRow['created_at']) ? strtotime((string) $dialogRow['created_at'] . ' UTC') : false;
                if ($userCreatedTs === false || ($dlgTs !== false && $userCreatedTs > $dlgTs)) {
                    continue;
                }
            }
            $maxRec = max(0, (int) ($dialogRow['max_recipients'] ?? 0));
            $delCnt = (int) ($dialogRow['delivered_count'] ?? 0);
            if ($maxRec > 0) {
                if ($delCnt >= $maxRec) {
                    continue;
                }
                if ($devHash !== '') {
                    $capChk = $pdo->prepare('SELECT COUNT(*) FROM remote_dialog_deliveries WHERE dialog_id = ?');
                    $capChk->execute([(int) $dialogRow['id']]);
                    if ((int) $capChk->fetchColumn() >= $maxRec) {
                        continue;
                    }
                    $pdo->prepare(
                        'INSERT IGNORE INTO remote_dialog_deliveries (dialog_id, user_id, device_hash, hardware_id, delivered_at)
                         VALUES (?, ?, ?, ?, UTC_TIMESTAMP())'
                    )->execute([(int) $dialogRow['id'], $uid > 0 ? $uid : null, $devHash, $hwKey !== '' ? $hwKey : null]);
                }
            } elseif ($devHash !== '') {
                $pdo->prepare(
                    'INSERT IGNORE INTO remote_dialog_deliveries (dialog_id, user_id, device_hash, hardware_id, delivered_at)
                     VALUES (?, ?, ?, ?, UTC_TIMESTAMP())'
                )->execute([(int) $dialogRow['id'], $uid > 0 ? $uid : null, $devHash, $hwKey !== '' ? $hwKey : null]);
            }

            return [
                'id' => (int) $dialogRow['id'],
                'title' => $dialogRow['title'],
                'body' => $dialogRow['body'],
                'dialog_type' => $dialogRow['dialog_type'],
                'is_mandatory' => (bool) $dialogRow['is_mandatory'],
                'dismissible' => $dialogRow['is_mandatory'] ? false : (bool) $dialogRow['dismissible'],
                'cta_text' => $dialogRow['cta_text'],
                'cta_url' => $dialogRow['cta_url'],
                'promo_code' => !empty($dialogRow['promo_code']) ? (string) $dialogRow['promo_code'] : null,
            ];
        }
        return null;
    };
    try {
        $dialog = $loadDialog();
    } catch (\Throwable) {
        try {
            UpdaterService::applyPendingMigrations($pdo);
            $dialog = $loadDialog();
        } catch (\Throwable) {
            $dialog = null;
        }
    }

    $notifications = fetchNotificationsForClient($pdo, $versionCode, $effectiveUserId, $isVip, $devHash, $isGuestFlag, $userCreatedAt, $effectiveMarket, $reqHardwareId);

    Security::jsonResponse([
        'ok' => true,
        'server_time_ms' => (int) round(microtime(true) * 1000),
        'auth_state' => $authStateInfo['state'],
        'auth_error' => $authStateInfo['error'],
        'user' => $guestOrUser ? formatUserResponse($guestOrUser) : null,
        'config' => [
            'welcome_trial_days' => $welcomeTrialDays,
            'support_email' => $supportEmail,
            'blocklist_version' => $blocklistVersion,
            'blocklist_has_update' => $blocklistVersion > $clientBlocklistVer,
            'spam_sync_interval_hours' => $spamSyncIntervalHours,
            'google_login_enabled' => $googleLoginEnabled,
            'google_web_client_id' => $googleWebClientId,
            'app_market' => $effectiveMarket,
        ],
        'plans' => $plans,
        'remote_dialog' => $dialog,
        'entitlement' => $entitlement,
        'notifications' => $notifications,
    ]);
}

if ($route === 'auth/guest' && $method === 'POST') {
    Security::enforceRateLimit($pdo, 'guest_auth_' . Security::clientIp(), 60, 300);
    $auth = optionalAuth($pdo);
    $authUserId = $auth ? (int) $auth['user_id'] : null;
    $body = Security::readJsonBody();

    $deviceHash = trim((string) ($body['device_hash'] ?? ($auth['device_hash'] ?? '')));
    $hardwareId = trim((string) ($body['hardware_id'] ?? ''));
    $guestCode = trim((string) ($body['guest_code'] ?? ''));
    $fullName = mb_substr(trim((string) ($body['full_name'] ?? '')), 0, 120);
    $sim1Phone = trim((string) ($body['sim1_phone'] ?? ''));
    $sim2Phone = trim((string) ($body['sim2_phone'] ?? ''));
    $simPhones = EntitlementService::normalizeSimPhonesList($body['sim_phones'] ?? []);
    $deviceName = mb_substr(trim((string) ($body['device_name'] ?? 'Android Device')), 0, 120);
    $appVersion = mb_substr(trim((string) ($body['app_version'] ?? '1.0')), 0, 32);
    $appMarket = EntitlementService::normalizeAppMarket((string) ($body['app_market'] ?? ($body['appMarket'] ?? 'bazaar')));

    if ($deviceHash === '') {
        Security::jsonResponse(['ok' => false, 'error' => 'شناسه دستگاه ارسال نشده است.'], 422);
    }

    try {
        $guestUser = EntitlementService::resolveOrCreateGuestUser(
            $pdo,
            $deviceHash,
            $guestCode !== '' ? $guestCode : null,
            $simPhones,
            $deviceName ?: 'Android Device',
            $appVersion ?: '1.0',
            $authUserId,
            $fullName !== '' ? $fullName : null,
            $sim1Phone !== '' ? $sim1Phone : null,
            $sim2Phone !== '' ? $sim2Phone : null,
            true,
            $hardwareId !== '' ? $hardwareId : null,
            $appMarket
        );
    } catch (\Throwable $e) {
        Security::jsonResponse(['ok' => false, 'error' => 'خطا در ثبت کاربر مهمان روی سرور.'], 500);
    }

    if (!$guestUser) {
        Security::jsonResponse(['ok' => false, 'error' => 'امکان ثبت کاربر مهمان وجود ندارد.'], 500);
    }

    // هدیه اولین ورود کاربر مهمان (طبق تنظیمات پنل: فعال/غیرفعال + تعداد روز)
    $guestTrial = EntitlementService::grantGuestTrialIfEligible(
        $pdo,
        (int) $guestUser['id'],
        $deviceHash,
        $hardwareId !== '' ? $hardwareId : null,
        $appMarket
    );

    // کاربر مسدودشده (حساب مهمان یا دارنده همین دستگاه) نباید بتواند با کاربر مهمان وارد شود
    if (($guestUser['status'] ?? 'active') !== 'active') {
        $reason = trim((string) ($guestUser['ban_reason'] ?? ''));
        Security::jsonResponse([
            'ok' => false,
            'code' => 'ACCOUNT_BANNED',
            'error' => 'شما توسط مدیر مسدود شده‌اید' . ($reason !== '' ? ': ' . $reason : '.') . ' لطفاً برای بررسی و رفع مسدودی با پشتیبانی در ارتباط باشید.',
        ], 403);
    }

    // دستگاهِ لغوشده (لغو دسترسی از پنل یا حساب کاربر) هم همین‌طور؛
    // وگرنه فقط entitlement خاموش می‌شد و کاربر دلیلش را نمی‌فهمید.
    if ($deviceHash !== '') {
        $gDevStmt = $pdo->prepare(
            "SELECT SUM(CASE WHEN is_revoked = 0 THEN 1 ELSE 0 END) AS active_cnt, SUM(CASE WHEN is_revoked = 1 THEN 1 ELSE 0 END) AS revoked_cnt
             FROM user_devices WHERE device_hash = ?"
        );
        $gDevStmt->execute([$deviceHash]);
        $gDevRow = $gDevStmt->fetch();
        if ($gDevRow && (int) $gDevRow['active_cnt'] === 0 && (int) $gDevRow['revoked_cnt'] > 0) {
            Security::jsonResponse([
                'ok' => false,
                'code' => 'DEVICE_REVOKED',
                'error' => 'دسترسی این دستگاه توسط مدیر یا صاحب حساب مسدود شده است.',
            ], 403);
        }
    }

    Security::jsonResponse([
        'ok' => true,
        'user' => formatUserResponse($guestUser),
        'trial' => $guestTrial,
        'entitlement' => EntitlementService::buildSignedEntitlementForDevice(
            $pdo,
            $deviceHash,
            (int) $guestUser['id'],
            $hardwareId !== '' ? $hardwareId : null
        ),
    ]);
}

if ($route === 'auth/logout' && $method === 'POST') {
    $auth = requireAuth($pdo);
    $pdo->prepare('UPDATE user_tokens SET revoked_at = UTC_TIMESTAMP() WHERE id = ?')->execute([$auth['token_id']]);
    Security::jsonResponse(['ok' => true]);
}

if ($route === 'auth/phone' && $method === 'POST') {
    Security::enforceRateLimit($pdo, 'phone_auth_' . Security::clientIp(), 25, 300);
    $body = Security::readJsonBody();

    $phone = trim((string) ($body['phone'] ?? ''));
    $fullName = trim((string) ($body['full_name'] ?? ''));
    $password = (string) ($body['password'] ?? '');
    $authMode = trim((string) ($body['mode'] ?? 'auto'));
    $deviceHash = trim((string) ($body['device_hash'] ?? ''));
    $hardwareId = trim((string) ($body['hardware_id'] ?? ''));
    $appMarket = EntitlementService::normalizeAppMarket((string) ($body['app_market'] ?? ($body['appMarket'] ?? 'bazaar')));
    $guestCode = trim((string) ($body['guest_code'] ?? ''));
    $sim1Phone = trim((string) ($body['sim1_phone'] ?? ''));
    $sim2Phone = trim((string) ($body['sim2_phone'] ?? ''));
    $simPhones = EntitlementService::normalizeSimPhonesList($body['sim_phones'] ?? []);
    $deviceName = mb_substr(trim((string) ($body['device_name'] ?? 'Android Device')), 0, 120);
    $appVersion = mb_substr(trim((string) ($body['app_version'] ?? '1.0')), 0, 32);

    if ($deviceHash === '') {
        Security::jsonResponse(['ok' => false, 'error' => 'شناسه دستگاه ارسال نشده است.'], 422);
    }

    $phoneRes = EntitlementService::registerOrLoginWithPhoneAndName(
        $pdo,
        $phone,
        $fullName,
        $password,
        $authMode,
        $deviceHash,
        $hardwareId !== '' ? $hardwareId : null,
        $appMarket,
        $guestCode !== '' ? $guestCode : null,
        $simPhones,
        $sim1Phone !== '' ? $sim1Phone : null,
        $sim2Phone !== '' ? $sim2Phone : null
    );
    if (empty($phoneRes['ok'])) {
        Security::jsonResponse([
            'ok' => false,
            'error' => (string) ($phoneRes['error'] ?? 'خطا در ورود با شماره موبایل.'),
            'code' => (string) ($phoneRes['code'] ?? 'PHONE_AUTH_ERROR'),
        ], (int) ($phoneRes['http_code'] ?? 500));
    }

    $userId = (int) $phoneRes['user_id'];
    $devRes = EntitlementService::registerOrTouchDevice(
        $pdo,
        $userId,
        $deviceHash,
        $deviceName ?: 'Android Device',
        $appVersion ?: '1.0',
        $hardwareId !== '' ? $hardwareId : null,
        $appMarket
    );
    if (!$devRes['ok']) {
        Security::jsonResponse(['ok' => false, 'error' => $devRes['error'], 'code' => $devRes['code'] ?? 'DEVICE_ERROR'], 403);
    }

    $token = issueUserToken($pdo, $userId, (int) $devRes['device_id']);
    $trial = ['granted' => false, 'days' => 0, 'reason' => 'disabled', 'is_first_on_device' => true];
    if (Database::getSetting($pdo, 'welcome_trial_enabled', '1') === '1') {
        $trial = EntitlementService::grantWelcomeTrialIfEligible(
            $pdo,
            $userId,
            $devRes['device_hash'],
            $hardwareId !== '' ? $hardwareId : null,
            $appMarket
        );
    }
    $entitlement = EntitlementService::buildSignedEntitlementForDevice($pdo, $devRes['device_hash'], $userId, $hardwareId, $userId);

    $freshStmt = $pdo->prepare(
        'SELECT id, google_sub, bazaar_account_id, email, phone, sim1_phone, sim2_phone, full_name, avatar_url, auth_provider, app_market, is_guest, guest_code, upgraded_at
         FROM users WHERE id = ? LIMIT 1'
    );
    $freshStmt->execute([$userId]);
    $freshUser = $freshStmt->fetch() ?: [
        'id' => $userId,
        'google_sub' => null,
        'bazaar_account_id' => null,
        'email' => null,
        'phone' => Security::normalizeIranPhone($phone),
        'sim1_phone' => null,
        'sim2_phone' => null,
        'full_name' => $fullName,
        'avatar_url' => null,
        'auth_provider' => 'phone',
        'app_market' => $appMarket,
        'is_guest' => 0,
        'guest_code' => $guestCode !== '' ? $guestCode : null,
        'upgraded_at' => gmdate('Y-m-d H:i:s'),
    ];

    $devStmt = $pdo->prepare(
        'SELECT id, device_name, app_version, app_market, last_seen_at, is_revoked, (device_hash = ?) AS is_current
         FROM user_devices WHERE user_id = ? AND is_revoked = 0 ORDER BY last_seen_at DESC'
    );
    $devStmt->execute([$devRes['device_hash'], $userId]);

    Security::jsonResponse([
        'ok' => true,
        'token' => $token,
        'user' => formatUserResponse($freshUser),
        'devices' => $devStmt->fetchAll(),
        'trial' => $trial,
        'entitlement' => $entitlement,
        'is_first_on_device' => (bool) ($phoneRes['is_first_on_device'] ?? ($trial['is_first_on_device'] ?? true)),
        'device_accounts_count' => (int) ($phoneRes['device_accounts_count'] ?? 1),
    ]);
}

if ($route === 'auth/google' && $method === 'POST') {
    // نسخه 2.0.5: ورود با حساب گوگل به‌طور کامل از سرور حذف شده است. پاسخ 410 با حفظ ساختار JSON برای سازگاری کلاینت‌های قدیمی.
    Security::jsonResponse([
        'ok' => false,
        'error' => 'ورود با حساب گوگل حذف شده است. لطفاً با شماره موبایل و نام و نام خانوادگی وارد شوید.',
        'code' => 'GOOGLE_LOGIN_REMOVED',
    ], 410);
}


if ($route === 'account/status' && $method === 'GET') {
    $auth = requireAuth($pdo);
    $userId = (int) $auth['user_id'];
    $devHash = trim((string) ($_GET['deviceHash'] ?? $auth['device_hash'] ?? ''));

    if ($devHash !== '') {
        $pdo->prepare('UPDATE user_devices SET last_seen_at = UTC_TIMESTAMP() WHERE user_id = ? AND device_hash = ? AND is_revoked = 0')
            ->execute([$userId, $devHash]);
    }

    $freshStmt = $pdo->prepare('SELECT id, google_sub, bazaar_account_id, email, phone, sim1_phone, sim2_phone, full_name, avatar_url, auth_provider, app_market, is_guest, guest_code, upgraded_at FROM users WHERE id = ? LIMIT 1');
    $freshStmt->execute([$userId]);
    $freshUser = $freshStmt->fetch() ?: $auth;

    $devStmt = $pdo->prepare(
        'SELECT id, device_name, app_version, app_market, last_seen_at, is_revoked, (device_hash = ?) AS is_current
         FROM user_devices WHERE user_id = ? AND is_revoked = 0 ORDER BY last_seen_at DESC'
    );
    $devStmt->execute([$devHash, $userId]);

    Security::jsonResponse([
        'ok' => true,
        'user' => formatUserResponse($freshUser),
        'devices' => $devStmt->fetchAll(),
    ]);
}

if ($route === 'account/profile' && $method === 'POST') {
    $auth = requireAuth($pdo);
    $userId = (int) $auth['user_id'];
    $body = Security::readJsonBody();

    $fullName = mb_substr(trim((string) ($body['full_name'] ?? '')), 0, 120);
    $rawPhone = trim((string) ($body['phone'] ?? ''));
    $phone = $rawPhone !== '' ? Security::normalizeIranPhone($rawPhone) : '';
    $rawEmail = trim((string) ($body['email'] ?? ''));
    $email = $rawEmail !== '' ? Security::normalizeEmail($rawEmail) : '';
    $currentPassword = (string) ($body['current_password'] ?? '');
    $newPassword = (string) ($body['new_password'] ?? '');

    if ($fullName === '') {
        Security::jsonResponse(['ok' => false, 'error' => 'وارد کردن نام و نام خانوادگی الزامی است.'], 422);
    }
    if ($rawPhone !== '' && $phone === '') {
        Security::jsonResponse(['ok' => false, 'error' => 'شماره موبایل معتبر نیست (فرمت صحیح: 0912...).'], 422);
    }
    if ($rawEmail !== '' && $email === '') {
        Security::jsonResponse(['ok' => false, 'error' => 'فرمت ایمیل واردشده معتبر نیست.'], 422);
    }
    if ($newPassword !== '' && (mb_strlen($newPassword, 'UTF-8') < 6 || strlen($newPassword) > 128)) {
        Security::jsonResponse(['ok' => false, 'error' => 'رمز عبور جدید باید حداقل ۶ کاراکتر باشد.'], 422);
    }

    if ($phone !== '') {
        $chk = $pdo->prepare('SELECT id FROM users WHERE phone = ? AND id <> ? LIMIT 1');
        $chk->execute([$phone, $userId]);
        if ($chk->fetch()) {
            Security::jsonResponse(['ok' => false, 'error' => 'این شماره موبایل قبلاً به حساب دیگری متصل شده است.'], 409);
        }
    }
    if ($email !== '') {
        $chkE = $pdo->prepare('SELECT id FROM users WHERE email = ? AND id <> ? LIMIT 1');
        $chkE->execute([$email, $userId]);
        if ($chkE->fetch()) {
            Security::jsonResponse(['ok' => false, 'error' => 'این ایمیل قبلاً روی حساب دیگری ثبت شده است.'], 409);
        }
    }

    if ($newPassword !== '') {
        $pwStmt = $pdo->prepare('SELECT password_hash, password_set_at FROM users WHERE id = ? LIMIT 1');
        $pwStmt->execute([$userId]);
        $pwRow = $pwStmt->fetch();
        $hasExistingPw = $pwRow && !empty($pwRow['password_set_at']) && trim((string) ($pwRow['password_hash'] ?? '')) !== '';
        if ($hasExistingPw && ($currentPassword === '' || !Security::verifyPassword($currentPassword, (string) $pwRow['password_hash']))) {
            Security::jsonResponse(['ok' => false, 'error' => 'رمز عبور فعلی نادرست است.', 'code' => 'INVALID_CURRENT_PASSWORD'], 401);
        }
        $pdo->prepare(
            'UPDATE users
             SET full_name = ?,
                 phone = COALESCE(NULLIF(?, ""), phone),
                 email = COALESCE(NULLIF(?, ""), email),
                 password_hash = ?,
                 password_set_at = UTC_TIMESTAMP()
             WHERE id = ?'
        )->execute([$fullName, $phone, $email, Security::hashPassword($newPassword), $userId]);
    } else {
        $pdo->prepare(
            'UPDATE users
             SET full_name = ?,
                 phone = COALESCE(NULLIF(?, ""), phone),
                 email = COALESCE(NULLIF(?, ""), email)
             WHERE id = ?'
        )->execute([$fullName, $phone, $email, $userId]);
    }

    $freshStmt = $pdo->prepare('SELECT id, google_sub, bazaar_account_id, email, phone, sim1_phone, sim2_phone, full_name, avatar_url, auth_provider, app_market, is_guest, guest_code, upgraded_at FROM users WHERE id = ? LIMIT 1');
    $freshStmt->execute([$userId]);
    $fresh = $freshStmt->fetch();

    Security::jsonResponse([
        'ok' => true,
        'message' => 'مشخصات حساب کاربری به‌روزرسانی شد.',
        'user' => formatUserResponse($fresh),
    ]);
}

if ($route === 'subscription/status' && $method === 'GET') {
    $auth = optionalAuth($pdo);
    $authUserId = $auth ? (int) $auth['user_id'] : null;
    $devHash = trim((string) ($_GET['deviceHash'] ?? ($auth['device_hash'] ?? '')));
    $reqHardwareId = trim((string) ($_GET['hardwareId'] ?? ($_GET['hardware_id'] ?? '')));
    $guestCode = trim((string) ($_GET['guestCode'] ?? ''));
    if ($devHash === '') {
        Security::jsonResponse(['ok' => false, 'error' => 'شناسه دستگاه ارسال نشده است.'], 422);
    }

    $linkedUids = resolveLinkedUserIds($pdo, $authUserId, $devHash, $guestCode, $reqHardwareId);
    $effectiveUid = $authUserId ?: ($linkedUids[0] ?? null);
    $entitlement = EntitlementService::buildSignedEntitlementForDevice($pdo, $devHash, $effectiveUid, $reqHardwareId, $authUserId);

    if ($effectiveUid !== null) {
        $subsStmt = $pdo->prepare(
            'SELECT id, plan_code, source, bazaar_sku, status, auto_renewing, starts_at, expires_at
             FROM subscriptions WHERE device_hash = ? OR user_id = ? ORDER BY expires_at DESC LIMIT 10'
        );
        $subsStmt->execute([$devHash, $effectiveUid]);
    } else {
        $subsStmt = $pdo->prepare(
            'SELECT id, plan_code, source, bazaar_sku, status, auto_renewing, starts_at, expires_at
             FROM subscriptions WHERE device_hash = ? ORDER BY expires_at DESC LIMIT 10'
        );
        $subsStmt->execute([$devHash]);
    }

    Security::jsonResponse([
        'ok' => true,
        'entitlement' => $entitlement,
        'history' => $subsStmt->fetchAll(),
    ]);
}

if ($route === 'devices/revoke' && $method === 'POST') {
    $auth = requireAuth($pdo);
    $body = Security::readJsonBody();
    $deviceId = (int) ($body['device_id'] ?? 0);
    if ($deviceId <= 0) {
        Security::jsonResponse(['ok' => false, 'error' => 'شناسه دستگاه نامعتبر است.'], 422);
    }
    $pdo->prepare('UPDATE user_devices SET is_revoked = 1 WHERE id = ? AND user_id = ?')
        ->execute([$deviceId, $auth['user_id']]);
    $pdo->prepare('UPDATE user_tokens SET revoked_at = UTC_TIMESTAMP() WHERE device_id = ? AND user_id = ?')
        ->execute([$deviceId, $auth['user_id']]);
    Security::jsonResponse(['ok' => true]);
}

function logBazaarPurchaseAttempt(PDO $pdo, array $data): void
{
    try {
        $tokenHash = (string) ($data['purchase_token_hash'] ?? '');

        // یک رسید خرید = یک ردیف: تلاش‌های مجدد (خطای موقت بازار، تنظیم‌نشدن توکن و…)
        // همان ردیف قبلی را به‌روز می‌کنند تا فهرست «خریدهای کافه‌بازار» با پنل خود
        // کافه‌بازار هم‌خوان بماند و به‌دلیل تلاش‌های ناموفق ردیف تکراری نسازد.
        if ($tokenHash !== '') {
            $chk = $pdo->prepare('SELECT id FROM bazaar_purchases WHERE purchase_token_hash = ? ORDER BY id DESC LIMIT 1');
            $chk->execute([$tokenHash]);
            $existingId = $chk->fetchColumn();
            if ($existingId) {
                $upd = $pdo->prepare(
                    'UPDATE bazaar_purchases
                     SET user_id = COALESCE(user_id, ?),
                         subscription_id = COALESCE(subscription_id, ?),
                         app_market = ?,
                         plan_code = COALESCE(NULLIF(?, ""), plan_code),
                         bazaar_sku = COALESCE(NULLIF(?, ""), bazaar_sku),
                         order_id = COALESCE(NULLIF(?, ""), order_id),
                         purchase_token_preview = COALESCE(NULLIF(?, ""), purchase_token_preview),
                         purchase_token_enc = COALESCE(NULLIF(?, ""), purchase_token_enc),
                         developer_payload = COALESCE(NULLIF(?, ""), developer_payload),
                         amount_toman = CASE WHEN ? > 0 THEN ? ELSE amount_toman END,
                         verification_status = ?,
                         bazaar_http_code = ?,
                         bazaar_response_json = ?,
                         device_hash = COALESCE(?, device_hash),
                         updated_at = UTC_TIMESTAMP()
                     WHERE id = ?'
                );
                $upd->execute([
                    $data['user_id'] ?? null,
                    $data['subscription_id'] ?? null,
                    EntitlementService::normalizeAppMarket((string) ($data['app_market'] ?? 'bazaar')),
                    (string) ($data['plan_code'] ?? ''),
                    (string) ($data['bazaar_sku'] ?? ''),
                    $data['order_id'] ?? null,
                    $data['purchase_token_preview'] ?? null,
                    $data['purchase_token_enc'] ?? null,
                    $data['developer_payload'] ?? null,
                    (int) ($data['amount_toman'] ?? 0),
                    (int) ($data['amount_toman'] ?? 0),
                    (string) ($data['verification_status'] ?? 'bazaar_api_error'),
                    $data['bazaar_http_code'] ?? null,
                    $data['bazaar_response_json'] ?? null,
                    $data['device_hash'] ?? null,
                    (int) $existingId,
                ]);
                return;
            }
        }

        $stmt = $pdo->prepare(
            'INSERT INTO bazaar_purchases
             (user_id, subscription_id, app_market, plan_code, bazaar_sku, order_id, purchase_token_hash,
              purchase_token_preview, purchase_token_enc, developer_payload, amount_toman,
              verification_status, bazaar_http_code, bazaar_response_json, auto_renewing,
              initiation_at, valid_until_at, device_hash, client_ip)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
        );
        $stmt->execute([
            $data['user_id'] ?? null,
            $data['subscription_id'] ?? null,
            EntitlementService::normalizeAppMarket((string) ($data['app_market'] ?? 'bazaar')),
            (string) ($data['plan_code'] ?? ''),
            (string) ($data['bazaar_sku'] ?? ''),
            $data['order_id'] ?? null,
            (string) ($data['purchase_token_hash'] ?? ''),
            $data['purchase_token_preview'] ?? null,
            $data['purchase_token_enc'] ?? null,
            $data['developer_payload'] ?? null,
            (int) ($data['amount_toman'] ?? 0),
            (string) ($data['verification_status'] ?? 'bazaar_api_error'),
            $data['bazaar_http_code'] ?? null,
            $data['bazaar_response_json'] ?? null,
            (int) ($data['auto_renewing'] ?? 0),
            $data['initiation_at'] ?? null,
            $data['valid_until_at'] ?? null,
            $data['device_hash'] ?? null,
            $data['client_ip'] ?? Security::clientIp(),
        ]);
    } catch (\Throwable) {
        // Do not mask primary verification response
    }
}

/**
 * ساخت توکن «تخفیف پویا» کافه‌بازار (HS256 JWT) — طبق مستندات رسمی تخفیف پویا:
 * payload = { price (ریال), package_name, sku, exp, nonce }
 * قیمت باید به «ریال» باشد و از قیمت ثبت‌شدهٔ محصول در پیشخان بیشتر نشود؛
 * توکن یک‌بارمصرف است (بازار replay را رد می‌کند) و عمر کوتاه دارد.
 *
 * @return array{token:string,price_toman:int,expires_at:int,nonce:string}
 */
function buildBazaarDynamicDiscountJwt(
    string $secret,
    string $packageName,
    string $sku,
    int $priceToman,
    int $ttlSeconds = 600
): array {
    $b64url = static fn (string $raw): string => rtrim(strtr(base64_encode($raw), '+/', '-_'), '=');
    $expiresAt = time() + max(60, min(3600, $ttlSeconds));
    $nonce = bin2hex(random_bytes(16));
    $header = $b64url('{"alg":"HS256","typ":"JWT"}');
    $payload = $b64url((string) json_encode([
        'price' => (int) ($priceToman * 10), // تومان → ریال
        'package_name' => $packageName,
        'sku' => $sku,
        'exp' => $expiresAt,
        'nonce' => $nonce,
    ], JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE));
    $signature = $b64url((string) hash_hmac('sha256', $header . '.' . $payload, $secret, true));
    return [
        'token' => $header . '.' . $payload . '.' . $signature,
        'price_toman' => $priceToman,
        'expires_at' => $expiresAt,
        'nonce' => $nonce,
    ];
}

if ($route === 'subscription/verify-bazaar' && $method === 'POST') {
    $auth = optionalAuth($pdo);
    $optionalUserId = $auth ? (int) $auth['user_id'] : null;
    $verifyAuthUserId = $auth ? (int) $auth['user_id'] : 0;

    $body = Security::readJsonBody();
    $planCode = trim((string) ($body['plan_code'] ?? ''));
    $bazaarSku = trim((string) ($body['bazaar_sku'] ?? ''));
    $purchaseToken = trim((string) ($body['purchase_token'] ?? ''));
    $orderId = mb_substr(trim((string) ($body['order_id'] ?? '')), 0, 120);
    $devHash = trim((string) ($body['device_hash'] ?? ($auth['device_hash'] ?? '')));
    $hardwareId = trim((string) ($body['hardware_id'] ?? ''));
    $devPayload = mb_substr(trim((string) ($body['developer_payload'] ?? '')), 0, 250);
    $appMarket = EntitlementService::normalizeAppMarket((string) ($body['app_market'] ?? ($body['appMarket'] ?? ($auth['app_market'] ?? 'bazaar'))));

    if ($devHash === '') {
        Security::jsonResponse(['ok' => false, 'error' => 'شناسه دستگاه ارسال نشده است.'], 422);
    }
    if ($bazaarSku === '' || $purchaseToken === '') {
        $marketLabel = EntitlementService::marketLabelFa($appMarket);
        Security::jsonResponse(['ok' => false, 'error' => "اطلاعات خرید {$marketLabel} ناقص است."], 422);
    }
    if ($optionalUserId === null) {
        $linked = resolveLinkedUserIds($pdo, null, $devHash, null, $hardwareId);
        if (!empty($linked)) {
            $optionalUserId = (int) $linked[0];
        }
    }

    Security::enforceRateLimit($pdo, 'bazaar_verify_' . $devHash, 25, 300);

    $tokenHash = hash('sha256', $purchaseToken);
    $preview = mb_substr($purchaseToken, 0, 12) . '...' . mb_substr($purchaseToken, -6);
    $encryptedToken = Security::encryptToken($purchaseToken);

    // امنیت: خریدهای لغو/حذف‌شده از پنل هرگز نباید با «بازیابی خرید» دوباره زنده شوند.
    $blockedStmt = $pdo->prepare('SELECT id FROM blocked_purchase_tokens WHERE purchase_token_hash = ? LIMIT 1');
    $blockedStmt->execute([$tokenHash]);
    if ($blockedStmt->fetch()) {
        Security::jsonResponse([
            'ok' => false,
            'error' => 'این رسید خرید قبلاً لغو یا بازپرداخت شده است.',
            'code' => 'PURCHASE_TOKEN_REPLAY_BLOCKED',
        ], 409);
    }

    // امنیت: کاربر مسدودشده یا دستگاه باطل‌شده نباید بتواند خرید جدید/بازیابی کند.
    if ($optionalUserId !== null) {
        $vBanStmt = $pdo->prepare('SELECT status, ban_reason FROM users WHERE id = ? LIMIT 1');
        $vBanStmt->execute([$optionalUserId]);
        $vBanRow = $vBanStmt->fetch();
        if ($vBanRow && (string) $vBanRow['status'] !== 'active') {
            $vReason = trim((string) ($vBanRow['ban_reason'] ?? ''));
            Security::jsonResponse([
                'ok' => false,
                'code' => 'ACCOUNT_BANNED',
                'error' => 'شما توسط مدیر مسدود شده‌اید' . ($vReason !== '' ? ': ' . $vReason : '.') . ' لطفاً برای بررسی و رفع مسدودی با پشتیبانی در ارتباط باشید.',
            ], 403);
        }
    }
    if ($devHash !== '') {
        $vDevStmt = $pdo->prepare(
            "SELECT SUM(CASE WHEN is_revoked = 0 THEN 1 ELSE 0 END) AS active_cnt, SUM(CASE WHEN is_revoked = 1 THEN 1 ELSE 0 END) AS revoked_cnt
             FROM user_devices WHERE device_hash = ?"
        );
        $vDevStmt->execute([$devHash]);
        $vDevRow = $vDevStmt->fetch();
        if ($vDevRow && (int) $vDevRow['active_cnt'] === 0 && (int) $vDevRow['revoked_cnt'] > 0) {
            Security::jsonResponse([
                'ok' => false,
                'code' => 'DEVICE_REVOKED',
                'error' => 'دسترسی این دستگاه توسط مدیر یا صاحب حساب مسدود شده است.',
            ], 403);
        }
    }

    // Strictly validate SKU against active plans or user/device/global discount overrides
    $resolvedPlans = EntitlementService::resolvePersonalizedPlans($pdo, $optionalUserId, $devHash, $appMarket);
    $matchedPlan = null;
    foreach ($resolvedPlans as $rp) {
        if ($rp['bazaar_sku'] === $bazaarSku || ($planCode !== '' && $rp['code'] === $planCode && $rp['bazaar_sku'] === $bazaarSku)) {
            $matchedPlan = $rp;
            break;
        }
    }
    if (!$matchedPlan) {
        $basePlanStmt = $pdo->prepare('SELECT code, bazaar_sku, final_price_toman, duration_days FROM subscription_plans WHERE bazaar_sku = ? ORDER BY is_active DESC, id DESC LIMIT 1');
        $basePlanStmt->execute([$bazaarSku]);
        $baseRow = $basePlanStmt->fetch();
        if ($baseRow) {
            $matchedPlan = [
                'code' => (string) $baseRow['code'],
                'final_price_toman' => (int) $baseRow['final_price_toman'],
                'duration_days' => (int) $baseRow['duration_days'],
            ];
        }
    }
    if (!$matchedPlan) {
        $histPlanStmt = $pdo->prepare(
            "SELECT s.plan_code, COALESCE(sp.final_price_toman, 0) AS final_price_toman, COALESCE(sp.duration_days, 30) AS duration_days
             FROM subscriptions s
             LEFT JOIN subscription_plans sp ON sp.code = s.plan_code
             WHERE s.bazaar_sku = ? AND s.status <> 'revoked'
             ORDER BY s.id DESC
             LIMIT 1"
        );
        $histPlanStmt->execute([$bazaarSku]);
        $histRow = $histPlanStmt->fetch();
        if ($histRow) {
            $matchedPlan = [
                'code' => (string) ($histRow['plan_code'] ?: ($planCode !== '' ? $planCode : $bazaarSku)),
                'final_price_toman' => (int) $histRow['final_price_toman'],
                'duration_days' => max(1, (int) $histRow['duration_days']),
            ];
        }
    }

    if (!$matchedPlan) {
        logBazaarPurchaseAttempt($pdo, [
            'user_id' => $optionalUserId,
            'app_market' => $appMarket,
            'plan_code' => $planCode ?: $bazaarSku,
            'bazaar_sku' => $bazaarSku,
            'order_id' => $orderId ?: null,
            'purchase_token_hash' => $tokenHash,
            'purchase_token_preview' => $preview,
            'purchase_token_enc' => $encryptedToken ?: null,
            'developer_payload' => $devPayload ?: null,
            'verification_status' => 'sku_mismatch',
            'device_hash' => $devHash,
        ]);
        Security::jsonResponse([
            'ok' => false,
            'error' => 'پلن انتخاب‌شده در حال حاضر معتبر نیست.',
            'code' => 'SKU_MISMATCH',
        ], 422);
    }

    $resolvedPlanCode = (string) $matchedPlan['code'];
    $amountToman = (int) ($matchedPlan['final_price_toman'] ?? 0);

    $dupStmt = $pdo->prepare('SELECT id, user_id, device_hash, status FROM subscriptions WHERE purchase_token_hash = ? LIMIT 1');
    $dupStmt->execute([$tokenHash]);
    $existingSub = $dupStmt->fetch();
    if ($existingSub && ($existingSub['status'] ?? '') === 'revoked') {
        logBazaarPurchaseAttempt($pdo, [
            'user_id' => $optionalUserId,
            'subscription_id' => (int) $existingSub['id'],
            'app_market' => $appMarket,
            'plan_code' => $resolvedPlanCode,
            'bazaar_sku' => $bazaarSku,
            'order_id' => $orderId ?: null,
            'purchase_token_hash' => $tokenHash,
            'purchase_token_preview' => $preview,
            'purchase_token_enc' => $encryptedToken ?: null,
            'developer_payload' => $devPayload ?: null,
            'amount_toman' => $amountToman,
            'verification_status' => 'refunded_revoked',
            'device_hash' => $devHash,
        ]);
        Security::jsonResponse([
            'ok' => false,
            'error' => 'این رسید خرید قبلاً لغو یا بازپرداخت شده است.',
            'code' => 'PURCHASE_TOKEN_REPLAY_BLOCKED',
        ], 409);
    }

    // ثبت ردیف «در انتظار تایید» پیش از استعلام بازار: حتی اگر API بازار قطع/خطا دهد
    // یا پاسخ به اپ نرسد، خرید در دفتر پنل دیده می‌شود و کرون بعداً دوباره استعلام می‌کند.
    try {
        $pendChk = $pdo->prepare('SELECT id FROM bazaar_purchases WHERE purchase_token_hash = ? LIMIT 1');
        $pendChk->execute([$tokenHash]);
        if (!$pendChk->fetchColumn()) {
            logBazaarPurchaseAttempt($pdo, [
                'user_id' => $verifyAuthUserId > 0 ? $verifyAuthUserId : $optionalUserId,
                'app_market' => $appMarket,
                'plan_code' => $resolvedPlanCode,
                'bazaar_sku' => $bazaarSku,
                'order_id' => $orderId ?: null,
                'purchase_token_hash' => $tokenHash,
                'purchase_token_preview' => $preview,
                'purchase_token_enc' => $encryptedToken ?: null,
                'developer_payload' => $devPayload ?: null,
                'amount_toman' => $amountToman,
                'verification_status' => 'pending_verification',
                'device_hash' => $devHash,
            ]);
        }
    } catch (\Throwable) {
        // ثبت ردیف نباید جریان تایید را متوقف کند
    }

    // Authoritative store verification (Cafe Bazaar or Myket Developer API v2, strictly server-side)
    $fallbackDurationDays = max(1, (int) ($matchedPlan['duration_days'] ?? 30));
    $verify = ($appMarket === 'myket')
        ? MyketClient::validateSubscriptionPurchase($pdo, $bazaarSku, $purchaseToken, $fallbackDurationDays)
        : BazaarClient::validateSubscriptionPurchase($pdo, $bazaarSku, $purchaseToken, $fallbackDurationDays);
    $rawJson = isset($verify['raw']) && is_array($verify['raw'])
        ? mb_substr((string) json_encode($verify['raw'], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES), 0, 4000)
        : (!empty($verify['raw_body']) ? mb_substr((string) $verify['raw_body'], 0, 4000) : null);
    $httpCode = isset($verify['http_code']) ? (int) $verify['http_code'] : ($verify['ok'] ? 200 : null);

    if (!$verify['ok']) {
        $failStatus = in_array(($verify['code'] ?? ''), ['BAZAAR_INVALID_PURCHASE', 'BAZAAR_NOT_FOUND', 'MYKET_INVALID_PURCHASE', 'MYKET_NOT_FOUND'], true)
            ? 'invalid_receipt'
            : 'bazaar_api_error';
        logBazaarPurchaseAttempt($pdo, [
            'user_id' => $optionalUserId,
            'app_market' => $appMarket,
            'plan_code' => $resolvedPlanCode,
            'bazaar_sku' => $bazaarSku,
            'order_id' => $orderId ?: null,
            'purchase_token_hash' => $tokenHash,
            'purchase_token_preview' => $preview,
            'purchase_token_enc' => $encryptedToken ?: null,
            'developer_payload' => $devPayload ?: null,
            'amount_toman' => $amountToman,
            'verification_status' => $failStatus,
            'bazaar_http_code' => $httpCode,
            'bazaar_response_json' => $rawJson ?: mb_substr((string) ($verify['error'] ?? ''), 0, 1000),
            'device_hash' => $devHash,
        ]);
        $verifyCode = (string) ($verify['code'] ?? ($appMarket === 'myket' ? 'MYKET_VERIFICATION_FAILED' : 'BAZAAR_VERIFICATION_FAILED'));
        $marketFa = EntitlementService::marketLabelFa($appMarket);
        $publicVerifyError = match ($verifyCode) {
            'BAZAAR_INVALID_PURCHASE', 'BAZAAR_NOT_FOUND', 'MYKET_INVALID_PURCHASE', 'MYKET_NOT_FOUND' => "اطلاعات این خرید در {$marketFa} معتبر شناخته نشد.",
            'BAZAAR_FORBIDDEN', 'BAZAAR_AUTH_FAILED', 'BAZAAR_NOT_CONFIGURED', 'BAZAAR_NETWORK_ERROR', 'BAZAAR_UPSTREAM_ERROR',
            'MYKET_FORBIDDEN', 'MYKET_NOT_CONFIGURED', 'MYKET_NETWORK_ERROR', 'MYKET_UPSTREAM_ERROR' => 'رسید خرید ثبت شد، اما تایید نهایی در حال حاضر با اختلال موقت روبه‌رو شده است. لطفاً دقایقی دیگر دوباره تلاش کنید.',
            default => 'در حال حاضر امکان تایید خرید وجود ندارد. لطفاً دقایقی دیگر دوباره تلاش کنید.',
        };
        Security::jsonResponse([
            'ok' => false,
            'error' => $publicVerifyError,
            'code' => $verifyCode,
        ], 422);
    }

    $validUntilMs = (int) $verify['valid_until_ms'];
    $initiationMs = (int) $verify['initiation_ms'];
    $autoRenewing = !empty($verify['auto_renewing']) ? 1 : 0;
    $isActive = !empty($verify['is_active']);

    $startsAtSql = gmdate('Y-m-d H:i:s', (int) floor($initiationMs / 1000));
    $expiresAtSql = gmdate('Y-m-d H:i:s', (int) floor($validUntilMs / 1000));
    $status = $isActive ? 'active' : 'expired';
    $ownedByOtherAccount = false;

    if ($existingSub) {
        $subId = (int) $existingSub['id'];

        // ---- مالکیت اشتراک: خرید دنبال «حساب» می‌رود، نه فقط دستگاه ----
        // اگر کاربرِ وارد‌شده (توکن معتبر) رسیدِ خرید مهمان/بدون‌صاحب را تایید کند،
        // مالکیت آن به حسابش منتقل می‌شود تا با ورود به همان حساب روی گوشی جدید هم
        // اعمال شود. خریدِ متعلق به «حساب ثبت‌شده دیگری» هرگز به نام دیگری زده نمی‌شود.
        $subOwnerId = ($existingSub['user_id'] !== null) ? (int) $existingSub['user_id'] : null;
        $subOwnerIsGuest = false;
        if ($subOwnerId !== null) {
            $ogStmt = $pdo->prepare('SELECT is_guest FROM users WHERE id = ? LIMIT 1');
            $ogStmt->execute([$subOwnerId]);
            $subOwnerIsGuest = ((int) $ogStmt->fetchColumn() === 1);
        }
        $ownedByOtherAccount = false;
        if ($verifyAuthUserId > 0 && ($subOwnerId === null || $subOwnerIsGuest || $subOwnerId === $verifyAuthUserId)) {
            // تایید با حساب واردشده: مالکیت (در صورت بی‌صاحب/مهمان‌بودن) به او منتقل و دستگاه همین‌جا بسته می‌شود
            $upd = $pdo->prepare(
                'UPDATE subscriptions
                 SET user_id = ?, device_hash = ?, app_market = ?, status = ?, auto_renewing = ?, expires_at = ?,
                     order_id = COALESCE(NULLIF(?, ""), order_id),
                     last_verified_at = UTC_TIMESTAMP()
                 WHERE id = ?'
            );
            $upd->execute([$verifyAuthUserId, $devHash, $appMarket, $status, $autoRenewing, $expiresAtSql, $orderId, $subId]);
        } elseif ($verifyAuthUserId > 0 && $subOwnerId !== null && $subOwnerId !== $verifyAuthUserId) {
            // رسید خرید متعلق به حساب ثبت‌شده دیگری است: مالک و اتصال دستگاه او دست نمی‌خورد؛
            // فقط وضعیت و اعتبار از بازار تازه می‌شود.
            $ownedByOtherAccount = true;
            $upd = $pdo->prepare(
                "UPDATE subscriptions
                 SET status = ?, auto_renewing = ?, expires_at = ?, last_verified_at = UTC_TIMESTAMP()
                 WHERE id = ?"
            );
            $upd->execute([$status, $autoRenewing, $expiresAtSql, $subId]);
        } else {
            // تایید در حالت مهمان: مثل قبل، نخستین کاربر وصل‌شده مالک می‌شود
            $upd = $pdo->prepare(
                'UPDATE subscriptions
                 SET user_id = COALESCE(user_id, ?), device_hash = ?, app_market = ?, status = ?, auto_renewing = ?, expires_at = ?,
                     order_id = COALESCE(NULLIF(?, ""), order_id),
                     last_verified_at = UTC_TIMESTAMP()
                 WHERE id = ?'
            );
            $upd->execute([$optionalUserId, $devHash, $appMarket, $status, $autoRenewing, $expiresAtSql, $orderId, $subId]);
        }
    } else {
        $ins = $pdo->prepare(
            'INSERT INTO subscriptions
             (user_id, device_hash, plan_code, source, app_market, bazaar_sku, purchase_token_hash, purchase_token_preview, order_id, status, auto_renewing, starts_at, expires_at, last_verified_at, note)
             VALUES (?, ?, ?, "bazaar", ?, ?, ?, ?, ?, ?, ?, ?, ?, UTC_TIMESTAMP(), ?)'
        );
        $ins->execute([
            $verifyAuthUserId > 0 ? $verifyAuthUserId : $optionalUserId,
            $devHash,
            $resolvedPlanCode,
            $appMarket,
            $bazaarSku,
            $tokenHash,
            $preview,
            $orderId ?: null,
            $status,
            $autoRenewing,
            $startsAtSql,
            $expiresAtSql,
            'خرید تاییدشده از ' . EntitlementService::marketLabelFa($appMarket),
        ]);
        $subId = (int) $pdo->lastInsertId();
    }

    $verStatus = $isActive ? 'verified_active' : 'verified_expired';
    $existPurchase = $pdo->prepare('SELECT id, user_id FROM bazaar_purchases WHERE purchase_token_hash = ? ORDER BY id DESC LIMIT 1');
    $existPurchase->execute([$tokenHash]);
    $prevPurchaseRow = $existPurchase->fetch();
    $prevPurchaseId = $prevPurchaseRow ? (int) $prevPurchaseRow['id'] : 0;
    if ($prevPurchaseId) {
        // مالکیت ردیف خرید هم‌ارز با اشتراک: خرید بی‌صاحب/مهمان به نام تاییدکننده وارد‌شده ثبت می‌شود؛
        // خرید حساب ثبت‌شده دیگر تغییر مالک نمی‌دهد.
        $purchaseOwnerId = ($prevPurchaseRow['user_id'] !== null) ? (int) $prevPurchaseRow['user_id'] : null;
        $purchaseOwnerIsGuest = false;
        if ($purchaseOwnerId !== null) {
            $pgStmt = $pdo->prepare('SELECT is_guest FROM users WHERE id = ? LIMIT 1');
            $pgStmt->execute([$purchaseOwnerId]);
            $purchaseOwnerIsGuest = ((int) $pgStmt->fetchColumn() === 1);
        }
        $claimPurchase = $verifyAuthUserId > 0
            && ($purchaseOwnerId === null || $purchaseOwnerIsGuest || $purchaseOwnerId === $verifyAuthUserId);
        $keepOtherOwnerPurchase = $verifyAuthUserId > 0
            && $purchaseOwnerId !== null && !$purchaseOwnerIsGuest && $purchaseOwnerId !== $verifyAuthUserId;
        if ($claimPurchase) {
            // مالکیت به تاییدکننده وارد‌شده منتقل و دستگاه همین‌جا ثبت می‌شود
            $pdo->prepare(
                'UPDATE bazaar_purchases
                 SET user_id = ?, subscription_id = ?, app_market = ?, device_hash = ?, order_id = COALESCE(NULLIF(?, ""), order_id),
                     purchase_token_enc = COALESCE(NULLIF(?, ""), purchase_token_enc),
                     verification_status = ?, bazaar_http_code = ?, bazaar_response_json = ?, auto_renewing = ?,
                     initiation_at = ?, valid_until_at = ?, updated_at = UTC_TIMESTAMP()
                 WHERE id = ?'
            )->execute([
                $verifyAuthUserId,
                $subId,
                $appMarket,
                $devHash,
                $orderId,
                $encryptedToken,
                $verStatus,
                $httpCode ?? 200,
                $rawJson,
                $autoRenewing,
                $startsAtSql,
                $expiresAtSql,
                $prevPurchaseId,
            ]);
        } elseif ($keepOtherOwnerPurchase) {
            // مالک و دستگاهِ خریدِ حساب دیگر دست نمی‌خورد؛ فقط وضعیت استعلام تازه می‌شود
            $pdo->prepare(
                'UPDATE bazaar_purchases
                 SET subscription_id = ?, app_market = ?, order_id = COALESCE(NULLIF(?, ""), order_id),
                     purchase_token_enc = COALESCE(NULLIF(?, ""), purchase_token_enc),
                     verification_status = ?, bazaar_http_code = ?, bazaar_response_json = ?, auto_renewing = ?,
                     initiation_at = ?, valid_until_at = ?, updated_at = UTC_TIMESTAMP()
                 WHERE id = ?'
            )->execute([
                $subId,
                $appMarket,
                $orderId,
                $encryptedToken,
                $verStatus,
                $httpCode ?? 200,
                $rawJson,
                $autoRenewing,
                $startsAtSql,
                $expiresAtSql,
                $prevPurchaseId,
            ]);
        } else {
            // تایید در حالت مهمان: مثل قبل، نخستین کاربر وصل‌شده مالک می‌شود
            $pdo->prepare(
                'UPDATE bazaar_purchases
                 SET user_id = COALESCE(user_id, ?), subscription_id = ?, app_market = ?, device_hash = ?, order_id = COALESCE(NULLIF(?, ""), order_id),
                     purchase_token_enc = COALESCE(NULLIF(?, ""), purchase_token_enc),
                     verification_status = ?, bazaar_http_code = ?, bazaar_response_json = ?, auto_renewing = ?,
                     initiation_at = ?, valid_until_at = ?, updated_at = UTC_TIMESTAMP()
                 WHERE id = ?'
            )->execute([
                $optionalUserId,
                $subId,
                $appMarket,
                $devHash,
                $orderId,
                $encryptedToken,
                $verStatus,
                $httpCode ?? 200,
                $rawJson,
                $autoRenewing,
                $startsAtSql,
                $expiresAtSql,
                $prevPurchaseId,
            ]);
        }
    } else {
        logBazaarPurchaseAttempt($pdo, [
            'user_id' => $verifyAuthUserId > 0 ? $verifyAuthUserId : $optionalUserId,
            'subscription_id' => $subId,
            'app_market' => $appMarket,
            'plan_code' => $resolvedPlanCode,
            'bazaar_sku' => $bazaarSku,
            'order_id' => $orderId ?: null,
            'purchase_token_hash' => $tokenHash,
            'purchase_token_preview' => $preview,
            'purchase_token_enc' => $encryptedToken ?: null,
            'developer_payload' => $devPayload ?: null,
            'amount_toman' => $amountToman,
            'verification_status' => $verStatus,
            'bazaar_http_code' => $httpCode ?? 200,
            'bazaar_response_json' => $rawJson,
            'auto_renewing' => $autoRenewing,
            'initiation_at' => $startsAtSql,
            'valid_until_at' => $expiresAtSql,
            'device_hash' => $devHash,
        ]);
    }

    $deviceEntitlement = EntitlementService::buildSignedEntitlementForDevice($pdo, $devHash, $optionalUserId, $hardwareId, $verifyAuthUserId);

    if (!$isActive) {
        Security::jsonResponse([
            'ok' => false,
            'error' => 'تاریخ اعتبار این اشتراک در کافه‌بازار به پایان رسیده است.',
            'code' => 'SUBSCRIPTION_EXPIRED',
            'entitlement' => $deviceEntitlement,
        ], 402);
    }

    Security::jsonResponse([
        'ok' => true,
        'message' => $ownedByOtherAccount
            ? 'این خرید متعلق به حساب کاربری دیگری است و روی این حساب اعمال نمی‌شود.'
            : 'اشتراک ویژه شما با موفقیت تایید و فعال شد.',
        'owned_by_other_account' => $ownedByOtherAccount,
        'entitlement' => $deviceEntitlement,
    ]);
}

/*
 * گزارش تلاش ناموفق/لغوشدهٔ خرید از سمت اپ (v2.0.23).
 * کافه‌بازار سرویس عمومی «فهرست همهٔ پرداخت‌ها» ندارد (مسیرهای گزارش مالی 404
 * می‌دهند)، بنابراین تنها راه دیده‌شدن خریدهای ناموفق در دفتر خریدهای پنل، گزارش
 * خودِ اپ در لحظهٔ شکست/انصراف است. این گزارش فقط آماری/حسابی است و هیچ اشتراکی
 * فعال نمی‌کند؛ بدون توکن خرید است و با کلید یکتا (دستگاه+SKU+وضعیت+ساعت) از
 * تکرار جلوگیری می‌شود.
 */
if ($route === 'subscription/report-bazaar-attempt' && $method === 'POST') {
    $auth = optionalAuth($pdo);
    $optionalUserId = $auth ? (int) $auth['user_id'] : null;

    $body = Security::readJsonBody();
    $attemptStatus = strtolower(trim((string) ($body['attempt_status'] ?? ($body['attemptStatus'] ?? ''))));
    if (!in_array($attemptStatus, ['failed', 'canceled'], true)) {
        Security::jsonResponse(['ok' => false, 'error' => 'وضعیت تلاش نامعتبر است.'], 422);
    }
    $bazaarSku = mb_substr(trim((string) ($body['bazaar_sku'] ?? '')), 0, 96);
    $planCode = mb_substr(trim((string) ($body['plan_code'] ?? '')), 0, 32);
    $devHash = trim((string) ($body['device_hash'] ?? ($auth['device_hash'] ?? '')));
    $hardwareId = trim((string) ($body['hardware_id'] ?? ''));
    $orderId = mb_substr(trim((string) ($body['order_id'] ?? '')), 0, 120);
    $errorMessage = mb_substr(trim((string) ($body['error_message'] ?? '')), 0, 300);
    $appMarket = EntitlementService::normalizeAppMarket((string) ($body['app_market'] ?? ($body['appMarket'] ?? 'bazaar')));

    if ($devHash === '' || $bazaarSku === '') {
        Security::jsonResponse(['ok' => false, 'error' => 'اطلاعات تلاش خرید ناقص است.'], 422);
    }
    if ($optionalUserId === null) {
        $linked = resolveLinkedUserIds($pdo, null, $devHash, null, $hardwareId);
        if (!empty($linked)) {
            $optionalUserId = (int) $linked[0];
        }
    }

    // ضدانگل: حداکثر ۱۲ گزارش در ۱۰ دقیقه برای هر دستگاه
    Security::enforceRateLimit($pdo, 'bazaar_attempt_' . $devHash, 12, 600);

    // کلید یکتا: دستگاه + SKU + وضعیت + ساعت جاری → هر ساعت حداکثر یک ردیف
    $reportKey = hash('sha256', implode('|', ['attempt', $devHash, $bazaarSku, $attemptStatus, gmdate('Y-m-d H')]));

    $amountToman = 0;
    try {
        $planStmt = $pdo->prepare('SELECT code, final_price_toman FROM subscription_plans WHERE bazaar_sku = ? ORDER BY is_active DESC, id ASC LIMIT 1');
        $planStmt->execute([$bazaarSku]);
        $planRow = $planStmt->fetch();
        if ($planRow) {
            $amountToman = (int) $planRow['final_price_toman'];
            if ($planCode === '') {
                $planCode = (string) $planRow['code'];
            }
        }
    } catch (\Throwable) {
        // پلن شناخته نشد — مبلغ صفر ثبت می‌شود
    }

    $marker = json_encode(
        [
            'app_reported_attempt' => true,
            'status' => $attemptStatus,
            'error' => $errorMessage,
            'order_id' => $orderId,
            'reported_at' => gmdate('c'),
        ],
        JSON_UNESCAPED_UNICODE
    );

    $verStatus = $attemptStatus === 'failed' ? 'app_reported_failed' : 'app_reported_canceled';
    $tokenHash = hash('sha256', 'attempt|' . $reportKey);

    try {
        $findStmt = $pdo->prepare('SELECT id FROM bazaar_purchases WHERE report_key = ? LIMIT 1');
        $findStmt->execute([$reportKey]);
        $existingId = $findStmt->fetchColumn();
        if ($existingId) {
            // همین تلاش در همین ساعت گزارش شده — فقط جزئیات خطا تازه می‌شود
            $pdo->prepare('UPDATE bazaar_purchases SET bazaar_response_json = ?, updated_at = UTC_TIMESTAMP() WHERE id = ?')
                ->execute([$marker, (int) $existingId]);
        } else {
            $pdo->prepare(
                'INSERT INTO bazaar_purchases
                 (user_id, subscription_id, app_market, plan_code, bazaar_sku, order_id, purchase_token_hash,
                  amount_toman, verification_status, bazaar_payment_status, bazaar_http_code, bazaar_response_json,
                  report_key, initiation_at, created_at, device_hash)
                 VALUES (?, NULL, ?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, ?, UTC_TIMESTAMP(), UTC_TIMESTAMP(), ?)'
            )->execute([
                $optionalUserId,
                $appMarket,
                $planCode !== '' ? $planCode : 'custom',
                $bazaarSku,
                $orderId ?: null,
                $tokenHash,
                $amountToman,
                $verStatus,
                $attemptStatus,
                $marker,
                $reportKey,
                $devHash,
            ]);
        }
    } catch (\Throwable) {
        // گزارش آماری است؛ خطای ثبت نباید اپ را بشکند
        Security::jsonResponse(['ok' => true, 'recorded' => false]);
    }

    Security::jsonResponse(['ok' => true, 'recorded' => true]);
}

/*
 * توکن «تخفیف پویا» برای یک پلن تخفیف‌دار (کافه‌بازار، طبق مستندات رسمی تخفیف پویا).
 * اپ پیش از بازکردن درگاه پرداخت این نقطه پایانی را صدا می‌زند و توکن امضاشده را در
 * PurchaseRequest (dynamicPriceToken) به بازار می‌دهد تا قیمتِ واقعی پرداختی همان
 * قیمت تخفیف‌خوردهٔ پنل باشد (نه قیمت کاملِ ثبت‌شده در پیشخان بازار).
 */
if ($route === 'subscription/dynamic-discount' && $method === 'POST') {
    $auth = optionalAuth($pdo);
    $optionalUserId = $auth ? (int) $auth['user_id'] : null;

    $body = Security::readJsonBody();
    $bazaarSku = mb_substr(trim((string) ($body['bazaar_sku'] ?? ($body['bazaarSku'] ?? ''))), 0, 96);
    $planCode = mb_substr(trim((string) ($body['plan_code'] ?? ($body['planCode'] ?? ''))), 0, 32);
    $devHash = trim((string) ($body['device_hash'] ?? ($auth['device_hash'] ?? '')));
    $hardwareId = trim((string) ($body['hardware_id'] ?? ''));
    $appMarket = EntitlementService::normalizeAppMarket((string) ($body['app_market'] ?? ($body['appMarket'] ?? 'bazaar')));

    if ($devHash === '' || ($bazaarSku === '' && $planCode === '')) {
        Security::jsonResponse(['ok' => false, 'code' => 'BAD_REQUEST', 'error' => 'شناسه دستگاه و پلن ارسال نشده است.'], 422);
    }

    // ضدانگل: حداکثر ۲۰ توکن در ۱۰ دقیقه برای هر دستگاه
    Security::enforceRateLimit($pdo, 'bazaar_dyn_discount_' . $devHash, 20, 600);

    if ($optionalUserId === null) {
        $linked = resolveLinkedUserIds($pdo, null, $devHash, null, $hardwareId);
        if (!empty($linked)) {
            $optionalUserId = (int) $linked[0];
        }
    }

    // پلن (با تخفیف‌های شخصی‌سازی‌شدهٔ کاربر/دستگاه — مثل کدهای تخفیف اختصاصی)
    $resolvedPlans = EntitlementService::resolvePersonalizedPlans($pdo, $optionalUserId, $devHash, $appMarket);
    $plan = null;
    foreach ($resolvedPlans as $rp) {
        if ($bazaarSku !== '' && (string) $rp['bazaar_sku'] === $bazaarSku) {
            $plan = $rp;
            break;
        }
        if ($bazaarSku === '' && $planCode !== '' && (string) $rp['code'] === $planCode) {
            $plan = $rp;
            break;
        }
    }
    if ($plan === null) {
        try {
            if ($bazaarSku !== '') {
                $stmt = $pdo->prepare('SELECT code, bazaar_sku, base_price_toman, final_price_toman, duration_days FROM subscription_plans WHERE bazaar_sku = ? AND is_active = 1 LIMIT 1');
                $stmt->execute([$bazaarSku]);
            } else {
                $stmt = $pdo->prepare('SELECT code, bazaar_sku, base_price_toman, final_price_toman, duration_days FROM subscription_plans WHERE code = ? AND is_active = 1 LIMIT 1');
                $stmt->execute([$planCode]);
            }
            $row = $stmt->fetch();
            if ($row) {
                $plan = [
                    'code' => (string) $row['code'],
                    'bazaar_sku' => (string) $row['bazaar_sku'],
                    'base_price_toman' => (int) $row['base_price_toman'],
                    'final_price_toman' => (int) $row['final_price_toman'],
                    'duration_days' => (int) $row['duration_days'],
                ];
            }
        } catch (\Throwable) {
            $plan = null;
        }
    }
    if ($plan === null) {
        Security::jsonResponse(['ok' => false, 'code' => 'PLAN_NOT_FOUND', 'error' => 'پلن موردنظر یافت نشد.'], 404);
    }

    $sku = trim((string) ($plan['bazaar_sku'] ?? ''));
    $base = (int) ($plan['base_price_toman'] ?? 0);
    $final = (int) ($plan['final_price_toman'] ?? 0);

    if ($sku === '') {
        Security::jsonResponse(['ok' => false, 'code' => 'NO_SKU', 'error' => 'تخفیف این پلن در حال حاضر قابل اعمال نیست.'], 422);
    }
    if ($appMarket !== 'bazaar') {
        Security::jsonResponse([
            'ok' => true,
            'has_discount' => false,
            'price_toman' => $final > 0 ? $final : max($final, $base),
        ]);
    }
    if ($final <= 0 || $base <= 0 || $final >= $base) {
        // پلن تخفیف ندارد — خرید با قیمت عادی ادامه می‌یابد
        Security::jsonResponse([
            'ok' => true,
            'has_discount' => false,
            'price_toman' => max($final, $base),
        ]);
    }

    $secret = trim(Database::getSetting($pdo, 'bazaar_dynamic_discount_key', Env::get('BAZAAR_DYNAMIC_DISCOUNT_KEY', '')));
    if ($secret === '') {
        Security::jsonResponse([
            'ok' => false,
            'code' => 'NOT_CONFIGURED',
            'error' => 'تخفیف این پلن در حال حاضر قابل اعمال نیست.',
        ], 503);
    }
    $packageName = trim(Database::getSetting($pdo, 'bazaar_package_name', Env::get('BAZAAR_PACKAGE_NAME', 'com.AMessage.apktak')));

    $jwt = buildBazaarDynamicDiscountJwt($secret, $packageName, $sku, $final, 600);

    Security::jsonResponse([
        'ok' => true,
        'has_discount' => true,
        'token' => $jwt['token'],
        'price_toman' => $jwt['price_toman'],
        'base_price_toman' => $base,
        'sku' => $sku,
        'expires_at' => $jwt['expires_at'],
    ]);
}

if ($route === 'subscription/redeem-promo' && $method === 'POST') {
    $auth = optionalAuth($pdo);
    $optionalUserId = $auth ? (int) $auth['user_id'] : null;
    $redeemAuthUserId = $auth ? (int) $auth['user_id'] : 0;

    $body = Security::readJsonBody();
    $code = Security::normalizePromoCode((string) ($body['promo_code'] ?? ''));
    $devHash = trim((string) ($body['device_hash'] ?? ($auth['device_hash'] ?? '')));
    $hardwareId = trim((string) ($body['hardware_id'] ?? ''));
    $guestCode = trim((string) ($body['guest_code'] ?? ''));
    $appMarket = EntitlementService::normalizeAppMarket((string) ($body['app_market'] ?? ($body['appMarket'] ?? ($auth['app_market'] ?? 'bazaar'))));

    if ($devHash === '') {
        Security::jsonResponse(['ok' => false, 'code' => 'MISSING_DEVICE_HASH', 'error' => 'شناسه دستگاه ارسال نشده است.'], 422);
    }
    if ($code === '') {
        Security::jsonResponse(['ok' => false, 'code' => 'EMPTY_PROMO_CODE', 'error' => 'کد تخفیف یا هدیه را وارد کنید.'], 422);
    }

    Security::enforceRateLimit($pdo, 'promo_' . $devHash, 20, 300);

    try {
        UpdaterService::ensureSchemaFresh($pdo);
    } catch (\Throwable) {
    }

    $linkedUserIds = resolveLinkedUserIds($pdo, $optionalUserId, $devHash, $guestCode, $hardwareId);
    if ($optionalUserId === null) {
        $audMeta = resolveUserAudienceMeta($pdo, null, $devHash, $hardwareId);
        $optionalUserId = $audMeta['user_id'] ?? ($linkedUserIds[0] ?? null);
        if ($optionalUserId !== null && !in_array($optionalUserId, $linkedUserIds, true)) {
            $linkedUserIds[] = (int) $optionalUserId;
        }
    }

    $pdo->beginTransaction();
    try {
        $stmt = $pdo->prepare('SELECT * FROM promo_codes WHERE UPPER(code) = ? LIMIT 1 FOR UPDATE');
        $stmt->execute([$code]);
        $promo = $stmt->fetch();
        if (!$promo) {
            $pdo->rollBack();
            Security::jsonResponse([
                'ok' => false,
                'code' => 'PROMO_NOT_FOUND',
                'error' => 'کد هدیه یا تخفیف واردشده نامعتبر است یا در سیستم وجود ندارد.',
            ], 404);
        }

        if ((int) ($promo['is_active'] ?? 0) !== 1) {
            $pdo->rollBack();
            Security::jsonResponse([
                'ok' => false,
                'code' => 'PROMO_INACTIVE',
                'error' => 'این کد هدیه غیرفعال شده و دیگر قابل استفاده نیست.',
            ], 410);
        }

        $promoTargetMarket = EntitlementService::normalizeAppMarket((string) ($promo['target_market'] ?? 'all'), true);
        if ($promoTargetMarket !== 'all' && $promoTargetMarket !== $appMarket) {
            $pdo->rollBack();
            Security::jsonResponse([
                'ok' => false,
                'code' => 'PROMO_WRONG_MARKET',
                'error' => 'این کد فقط برای نسخه ' . EntitlementService::marketLabelFa($promoTargetMarket) . ' تعریف شده است.',
            ], 403);
        }

        if (!empty($promo['expires_at']) && strtotime((string) $promo['expires_at'] . ' UTC') <= time()) {
            $pdo->rollBack();
            Security::jsonResponse([
                'ok' => false,
                'code' => 'PROMO_EXPIRED',
                'error' => 'مهلت استفاده از این کد هدیه به پایان رسیده (منقضی شده است).',
            ], 410);
        }

        $maxUses = max(1, (int) ($promo['max_uses'] ?? 1));
        if ((int) ($promo['used_count'] ?? 0) >= $maxUses) {
            $pdo->rollBack();
            Security::jsonResponse([
                'ok' => false,
                'code' => 'PROMO_EXHAUSTED',
                'error' => 'ظرفیت استفاده از این کد هدیه تکمیل شده (به اتمام رسیده است).',
            ], 409);
        }

        $targetUid = isset($promo['target_user_id']) ? (int) $promo['target_user_id'] : 0;
        // کد اختصاصی برای چند کاربر مشخص (ارسال گروهی از پنل)
        $targetUidList = array_values(array_filter(array_map('intval', explode(',', (string) ($promo['target_user_ids'] ?? '')))));
        $isTargetedUser = false;
        if ($targetUid > 0) {
            $isTargetedUser = in_array($targetUid, $linkedUserIds, true);
        }
        foreach ($targetUidList as $tuid) {
            if ($tuid > 0 && in_array($tuid, $linkedUserIds, true)) {
                $isTargetedUser = true;
                break;
            }
        }
        $hasUserTargeting = ($targetUid > 0 || $targetUidList !== []);
        if ($hasUserTargeting && !$isTargetedUser) {
            $pdo->rollBack();
            Security::jsonResponse([
                'ok' => false,
                'code' => 'PROMO_WRONG_USER',
                'error' => 'این کد هدیه اختصاصی برای کاربر دیگری صادر شده است.',
            ], 403);
        }

        $candidateTargetIds = array_values(array_unique(array_merge(
            $targetUid > 0 ? [$targetUid] : [],
            $targetUidList
        )));
        $matchedTargetUid = 0;
        foreach ($candidateTargetIds as $cid) {
            if ($cid > 0 && in_array($cid, $linkedUserIds, true)) {
                $matchedTargetUid = $cid;
                break;
            }
        }
        $redeemUserId = $matchedTargetUid > 0 ? $matchedTargetUid : ($optionalUserId ?: ($linkedUserIds[0] ?? null));

        if ($redeemUserId !== null && $redeemUserId > 0) {
            $usedCheck = $pdo->prepare('SELECT id FROM promo_redemptions WHERE promo_id = ? AND (device_hash = ? OR user_id = ?) LIMIT 1');
            $usedCheck->execute([$promo['id'], $devHash, $redeemUserId]);
        } else {
            $usedCheck = $pdo->prepare('SELECT id FROM promo_redemptions WHERE promo_id = ? AND device_hash = ? LIMIT 1');
            $usedCheck->execute([$promo['id'], $devHash]);
        }
        if ($usedCheck->fetch()) {
            $pdo->rollBack();
            Security::jsonResponse([
                'ok' => false,
                'code' => 'PROMO_ALREADY_USED',
                'error' => 'شما قبلاً از این کد روی این دستگاه یا حساب استفاده کرده‌اید.',
            ], 409);
        }

        $codeType = (string) ($promo['code_type'] ?? 'gift_days');
        $pdo->prepare('INSERT INTO promo_redemptions (promo_id, user_id, device_hash) VALUES (?, ?, ?)')->execute([$promo['id'], $redeemUserId, $devHash]);
        $pdo->prepare('UPDATE promo_codes SET used_count = used_count + 1 WHERE id = ?')->execute([$promo['id']]);

        if ($codeType === 'discount_percent') {
            $pct = max(1, min(95, (int) ($promo['discount_percent'] ?? 0)));
            $planCode = !empty($promo['discount_plan_code']) ? (string) $promo['discount_plan_code'] : null;
            $expSql = !empty($promo['expires_at'])
                ? (string) $promo['expires_at']
                : gmdate('Y-m-d H:i:s', time() + (30 * 86400));
            $badgeText = Security::toPersianDigits((string) $pct) . '٪ تخفیف با کد ' . $code;

            $pdo->prepare(
                'INSERT INTO user_plan_discounts (user_id, device_hash, plan_code, target_market, discount_percent, badge_text, note_fa, expires_at, is_active)
                 VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1)'
            )->execute([$redeemUserId, $devHash, $planCode, $promoTargetMarket, $pct, $badgeText, 'کد تخفیف ' . $code, $expSql]);

            $pdo->commit();

            $updatedPlans = EntitlementService::resolvePersonalizedPlans($pdo, $redeemUserId, $devHash, $appMarket);
            $entitlement = EntitlementService::buildSignedEntitlementForDevice($pdo, $devHash, $redeemUserId, $hardwareId, $redeemAuthUserId);
            $pctFa = Security::toPersianDigits((string) $pct);

            Security::jsonResponse([
                'ok' => true,
                'code_type' => 'discount_percent',
                'bonus_days' => 0,
                'discount_percent' => $pct,
                'discount_plan_code' => $planCode,
                'message' => "تخفیف {$pctFa}٪ با کد {$code} روی پلن‌های شما فعال شد.",
                'plans' => $updatedPlans,
                'entitlement' => $entitlement,
            ]);
        }

        $days = max(1, (int) $promo['bonus_days']);
        if ($redeemUserId !== null && $redeemUserId > 0) {
            $maxStmt = $pdo->prepare("SELECT expires_at FROM subscriptions WHERE (device_hash = ? OR user_id = ?) AND status = 'active' AND expires_at > UTC_TIMESTAMP() ORDER BY expires_at DESC LIMIT 1");
            $maxStmt->execute([$devHash, $redeemUserId]);
        } else {
            $maxStmt = $pdo->prepare("SELECT expires_at FROM subscriptions WHERE device_hash = ? AND status = 'active' AND expires_at > UTC_TIMESTAMP() ORDER BY expires_at DESC LIMIT 1");
            $maxStmt->execute([$devHash]);
        }
        $currentExp = $maxStmt->fetchColumn();
        $baseTs = $currentExp ? max(time(), (int) strtotime($currentExp . ' UTC')) : time();

        $startsSql = gmdate('Y-m-d H:i:s');
        $expiresSql = gmdate('Y-m-d H:i:s', $baseTs + ($days * 86400));

        $pdo->prepare(
            "INSERT INTO subscriptions (user_id, device_hash, plan_code, source, app_market, status, auto_renewing, starts_at, expires_at, note)
             VALUES (?, ?, ?, 'promo', ?, 'active', 0, ?, ?, ?)"
        )->execute([$redeemUserId, $devHash, 'promo_' . $code, $appMarket, $startsSql, $expiresSql, "کد هدیه {$code} ({$days} روز)"]);

        $pdo->commit();

        Security::jsonResponse([
            'ok' => true,
            'code_type' => 'gift_days',
            'bonus_days' => $days,
            'discount_percent' => 0,
            'discount_plan_code' => null,
            'message' => "{$days} روز اشتراک هدیه با موفقیت روی این دستگاه فعال شد.",
            'plans' => EntitlementService::resolvePersonalizedPlans($pdo, $redeemUserId, $devHash, $appMarket),
            'entitlement' => EntitlementService::buildSignedEntitlementForDevice($pdo, $devHash, $redeemUserId, $hardwareId, $redeemAuthUserId),
        ]);
    } catch (\Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        Security::jsonResponse(['ok' => false, 'error' => 'خطا در اعمال کد هدیه/تخفیف.'], 500);
    }
}

function normalizeSpamReportKind(mixed $rawKind, mixed $origCategory = null): string
{
    $rk = strtolower(trim((string) ($rawKind ?? '')));
    if (in_array($rk, ['suspicious_fraud', 'suspicious', 'fraud', 'scam', 'warning'], true)) {
        return 'suspicious_fraud';
    }
    $cat = strtoupper(trim((string) ($origCategory ?? '')));
    if (
        str_contains($cat, 'SUSPICIOUS') ||
        str_contains($cat, 'SCAM') ||
        str_contains($cat, 'FRAUD') ||
        str_contains($cat, 'WARNING') ||
        str_contains($cat, 'مشکوک') ||
        str_contains($cat, 'کلاهبرداری') ||
        str_contains($cat, 'هشدار')
    ) {
        return 'suspicious_fraud';
    }
    return 'ad_spam';
}

/**
 * Processes a single sender-only spam/ad or suspicious/fraud report safely with deduplication & optional instant Spam Bank sync.
 * Strict privacy: SMS message bodies are NEVER stored or required.
 */
function processSpamSenderItem(
    PDO $pdo,
    ?int $userId,
    array $item,
    bool $autoBankEnabled,
    int $threshold,
    array $activePrefixFormsByKind,
    bool $bumpVersionNow
): array {
    $sender = mb_substr(trim((string) ($item['sender'] ?? '')), 0, 120);
    $clientNorm = mb_substr(trim((string) ($item['normalizedSender'] ?? ($item['normalized_sender'] ?? ''))), 0, 120);
    if ($sender === '' && $clientNorm !== '') {
        $sender = $clientNorm;
    }
    $normalized = Security::normalizeSender($sender !== '' ? $sender : $clientNorm);
    $candidates = Security::senderCandidates($sender, $clientNorm);
    if ($normalized !== '' && !in_array($normalized, $candidates, true)) {
        array_unshift($candidates, $normalized);
    }
    $origCategory = mb_substr(trim((string) ($item['originalCategory'] ?? ($item['original_category'] ?? ''))), 0, 64);
    // متن پیامک برای بررسی مدیر (اختیاری؛ حداکثر ۶۰۰ کاراکتر ذخیره می‌شود)
    $sampleBody = mb_substr(trim((string) ($item['sampleBody'] ?? ($item['sample_body'] ?? ''))), 0, 600);
    $reportKind = normalizeSpamReportKind($item['report_kind'] ?? ($item['reportKind'] ?? ''), $origCategory);
    $isSuspicious = $reportKind === 'suspicious_fraud';
    $defaultReason = $isSuspicious ? 'گزارش سرشماره مشکوک و هشدار' : 'گزارش سرشماره تبلیغاتی';
    $reasonFa = mb_substr(trim((string) ($item['reportReasonFa'] ?? ($item['report_reason'] ?? $defaultReason))), 0, 190);
    $appVersion = mb_substr(trim((string) ($item['appVersion'] ?? ($item['app_version'] ?? ''))), 0, 32);
    $bankLabelFa = $isSuspicious ? 'بانک مشکوک و کلاهبرداری' : 'بانک اسپم و تبلیغات';

    if ($sender === '' || $normalized === '' || !$candidates) {
        return [
            'ok' => false,
            'outcome' => 'invalid',
            'report_kind' => $reportKind,
            'sender' => $sender,
            'report_id' => 0,
            'banked' => false,
            'duplicate' => false,
            'already_registered' => false,
            'auto_approved' => false,
            'status' => 'invalid',
            'message' => 'شناسه فرستنده ارسال نشده است.',
        ];
    }

    $ruleNormKey = Security::normalizeSpamRuleValue($normalized, 'BLACKLIST');
    $candPlaceholders = implode(',', array_fill(0, count($candidates), '?'));
    $alreadyRule = $pdo->prepare(
        "SELECT id, value, is_active FROM spam_rules
         WHERE rule_type = 'BLACKLIST' AND report_kind = ? AND is_active = 1 AND status = 'approved'
           AND (normalized_value = ? OR value IN ({$candPlaceholders}) OR normalized_value IN ({$candPlaceholders}))
         LIMIT 1"
    );
    $alreadyRule->execute(array_merge([$reportKind, $ruleNormKey], $candidates, $candidates));
    if ($alreadyRule->fetch()) {
        if ($sampleBody !== '') {
            $normSenderColTmp = "LOWER(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(TRIM(sender), ' ', ''), '-', ''), '(', ''), ')', ''), '.', ''))";
            $findRep = $pdo->prepare(
                "SELECT id FROM spam_reports
                 WHERE report_kind = ?
                   AND (normalized_sender IN ({$candPlaceholders}) OR sender IN ({$candPlaceholders}) OR {$normSenderColTmp} IN ({$candPlaceholders}))
                 ORDER BY id DESC LIMIT 1"
            );
            $findRep->execute(array_merge([$reportKind], $candidates, $candidates, $candidates));
            $matchRepId = (int) ($findRep->fetchColumn() ?: 0);
            if ($matchRepId > 0) {
                $pdo->prepare(
                    "UPDATE spam_reports
                     SET sample_body = CASE WHEN ? > CHAR_LENGTH(COALESCE(sample_body, '')) THEN ? ELSE sample_body END,
                         report_count = report_count + 1,
                         last_reported_at = UTC_TIMESTAMP()
                     WHERE id = ?"
                )->execute([mb_strlen($sampleBody, 'UTF-8'), $sampleBody, $matchRepId]);
            } else {
                $pdo->prepare(
                    "INSERT INTO spam_reports (reporter_user_id, sender, normalized_sender, original_category, report_kind, report_reason, sample_body, status, app_version, report_count)
                     VALUES (?, ?, ?, ?, ?, ?, ?, 'approved', ?, 1)"
                )->execute([$userId, $sender, $normalized, $origCategory, $reportKind, $reasonFa, $sampleBody, $appVersion]);
            }
        }
        return [
            'ok' => true,
            'outcome' => 'already',
            'report_kind' => $reportKind,
            'report_id' => 0,
            'status' => 'already_blocked',
            'banked' => false,
            'duplicate' => true,
            'already_registered' => true,
            'auto_approved' => false,
            'message' => "این سرشماره قبلاً در {$bankLabelFa} ثبت شده است.",
        ];
    }

    $activePrefixForms = $activePrefixFormsByKind[$reportKind] ?? ($activePrefixFormsByKind['ad_spam'] ?? []);
    foreach ($activePrefixForms as $pForm) {
        foreach ($candidates as $cand) {
            if (str_starts_with($cand, $pForm)) {
                return [
                    'ok' => true,
                    'outcome' => 'already',
                    'report_kind' => $reportKind,
                    'report_id' => 0,
                    'status' => 'already_blocked',
                    'banked' => false,
                    'duplicate' => true,
                    'already_registered' => true,
                    'auto_approved' => false,
                    'message' => "این سرشماره با پیش‌شماره‌های ثبت‌شده هم‌اکنون در {$bankLabelFa} قرار دارد.",
                ];
            }
        }
    }

    $normSenderCol = "LOWER(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(TRIM(sender), ' ', ''), '-', ''), '(', ''), ')', ''), '.', ''))";
    $existingStmt = $pdo->prepare(
        "SELECT id, status, normalized_sender, report_count
         FROM spam_reports
         WHERE report_kind = ?
           AND (normalized_sender IN ({$candPlaceholders})
             OR sender IN ({$candPlaceholders})
             OR {$normSenderCol} IN ({$candPlaceholders}))
         ORDER BY FIELD(status, 'approved', 'pending', 'rejected'), id DESC
         LIMIT 1"
    );
    $existingStmt->execute(array_merge([$reportKind], $candidates, $candidates, $candidates));
    $existingReport = $existingStmt->fetch();

    $ensureRuleNoDup = static function (string $targetNorm, string $noteText, bool $autoApprove = false) use ($pdo, $reportKind): void {
        $normVal = Security::normalizeSpamRuleValue($targetNorm, 'BLACKLIST');
        $chk = $pdo->prepare("SELECT id, status FROM spam_rules WHERE rule_type = 'BLACKLIST' AND report_kind = ? AND (normalized_value = ? OR value = ?) LIMIT 1");
        $chk->execute([$reportKind, $normVal, $targetNorm]);
        $existingRule = $chk->fetch();
        if ($existingRule) {
            if ($autoApprove) {
                $pdo->prepare("UPDATE spam_rules SET is_active = 1, status = 'approved', normalized_value = ? WHERE id = ?")
                    ->execute([$normVal, (int) $existingRule['id']]);
            } elseif ((string) ($existingRule['status'] ?? '') === '') {
                $pdo->prepare("UPDATE spam_rules SET normalized_value = ? WHERE id = ?")
                    ->execute([$normVal, (int) $existingRule['id']]);
            }
            return;
        }
        $targetStatus = $autoApprove ? 'approved' : 'pending';
        $targetActive = $autoApprove ? 1 : 0;
        try {
            $pdo->prepare(
                "INSERT INTO spam_rules (value, normalized_value, rule_type, report_kind, source, note, status, is_active)
                 VALUES (?, ?, 'BLACKLIST', ?, 'crowd', ?, ?, ?)"
            )->execute([$targetNorm, $normVal, $reportKind, $noteText, $targetStatus, $targetActive]);
        } catch (\PDOException $e) {
            if ((string) $e->getCode() === '23000') {
                if ($autoApprove) {
                    $pdo->prepare("UPDATE spam_rules SET is_active = 1, status = 'approved' WHERE rule_type = 'BLACKLIST' AND report_kind = ? AND normalized_value = ?")
                        ->execute([$reportKind, $normVal]);
                }
            } else {
                throw $e;
            }
        }
    };

    // همه قواعد جدید بانک قواعد ابتدا در وضعیت «در انتظار تایید مدیر» ثبت می‌شوند و تنها پس از تایید مدیر در اپ کاربران منتشر می‌گردند.
    $promoteToBank = static function (string $targetNorm, int $repId, string $noteText) use ($pdo, $ensureRuleNoDup, $reportKind, $sampleBody): bool {
        $dupStmt = $pdo->prepare(
            "SELECT id FROM spam_reports WHERE normalized_sender = ? AND report_kind = ? AND status = 'approved' AND id <> ? LIMIT 1"
        );
        $dupStmt->execute([$targetNorm, $reportKind, $repId]);
        $existingApprovedId = $dupStmt->fetchColumn();
        if ($existingApprovedId) {
            $cntStmt = $pdo->prepare('SELECT report_count FROM spam_reports WHERE id = ? LIMIT 1');
            $cntStmt->execute([$repId]);
            $addCount = max(1, (int) ($cntStmt->fetchColumn() ?: 1));
            $pdo->prepare(
                "UPDATE spam_reports SET report_count = report_count + ?, sample_body = CASE WHEN ? > CHAR_LENGTH(COALESCE(sample_body, '')) THEN ? ELSE sample_body END, last_reported_at = UTC_TIMESTAMP() WHERE id = ?"
            )->execute([$addCount, mb_strlen($sampleBody, 'UTF-8'), $sampleBody, (int) $existingApprovedId]);
            $pdo->prepare('DELETE FROM spam_reports WHERE id = ?')->execute([$repId]);
        } else {
            $pdo->prepare(
                "UPDATE spam_reports SET status = 'pending', normalized_sender = ?, last_reported_at = UTC_TIMESTAMP() WHERE id = ?"
            )->execute([$targetNorm, $repId]);
        }
        $ensureRuleNoDup($targetNorm, $noteText, false);
        return true;
    };

    $syncLabelFa = $isSuspicious ? 'مشکوک و هشدار' : 'تبلیغاتی';

    if ($existingReport) {
        $existingStatus = (string) ($existingReport['status'] ?? 'pending');
        $repId = (int) $existingReport['id'];
        $repNorm = (string) ($existingReport['normalized_sender'] ?: $normalized);

        if ($existingStatus === 'approved') {
            if ($sampleBody !== '') {
                $pdo->prepare(
                    "UPDATE spam_reports
                     SET sample_body = CASE WHEN ? > CHAR_LENGTH(COALESCE(sample_body, '')) THEN ? ELSE sample_body END,
                         report_count = report_count + 1,
                         last_reported_at = UTC_TIMESTAMP()
                     WHERE id = ?"
                )->execute([mb_strlen($sampleBody, 'UTF-8'), $sampleBody, $repId]);
            }
            $ensureRuleNoDup($repNorm, "همگام‌سازی سرشماره {$syncLabelFa} از اپ", true);
            return [
                'ok' => true,
                'outcome' => 'already',
                'report_kind' => $reportKind,
                'report_id' => $repId,
                'status' => 'already_blocked',
                'banked' => false,
                'duplicate' => true,
                'already_registered' => true,
                'auto_approved' => false,
                'message' => "این سرشماره قبلاً در {$bankLabelFa} ثبت شده است.",
            ];
        }
        if ($existingStatus === 'rejected') {
            return [
                'ok' => true,
                'outcome' => 'already',
                'report_kind' => $reportKind,
                'report_id' => $repId,
                'status' => 'already_reviewed',
                'banked' => false,
                'duplicate' => true,
                'already_registered' => true,
                'auto_approved' => false,
                'message' => 'این سرشماره قبلاً بررسی و در سیستم ثبت شده است.',
            ];
        }

        $newCount = (int) $existingReport['report_count'] + 1;
        $pdo->prepare(
            "UPDATE spam_reports SET report_count = ?, sample_body = CASE WHEN ? > CHAR_LENGTH(COALESCE(sample_body, '')) THEN ? ELSE sample_body END, last_reported_at = UTC_TIMESTAMP() WHERE id = ?"
        )->execute([$newCount, mb_strlen($sampleBody, 'UTF-8'), $sampleBody, $repId]);

        $shouldBank = $autoBankEnabled || ($threshold > 0 && $newCount >= $threshold);
        if ($shouldBank) {
            $promoteToBank($repNorm, $repId, $autoBankEnabled ? "ثبت خودکار سرشماره {$syncLabelFa} از اپلیکیشن" : "ارسال خودکار با {$newCount} گزارش مردمی");
            return [
                'ok' => true,
                'outcome' => 'pending',
                'report_kind' => $reportKind,
                'report_id' => $repId,
                'status' => 'pending',
                'banked' => false,
                'duplicate' => true,
                'already_registered' => true,
                'auto_approved' => false,
                'message' => "این سرشماره در صف تایید مدیر ({$bankLabelFa}) ثبت شد.",
            ];
        }

        return [
            'ok' => true,
            'outcome' => 'pending',
            'report_kind' => $reportKind,
            'report_id' => $repId,
            'status' => 'already_reported',
            'banked' => false,
            'duplicate' => true,
            'already_registered' => true,
            'auto_approved' => false,
            'message' => 'این سرشماره قبلاً ثبت شده و در صف بررسی مدیریت قرار دارد.',
        ];
    }

    // Insert brand-new sender-only report (race-safe)
    $reportId = 0;
    try {
        $ins = $pdo->prepare(
            "INSERT INTO spam_reports (user_id, sender, normalized_sender, sample_body, original_category, report_kind, report_reason, app_version, status, report_count)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'pending', 1)"
        );
        $ins->execute([$userId, $sender, $normalized, $sampleBody, $origCategory, $reportKind, $reasonFa, $appVersion]);
        $reportId = (int) $pdo->lastInsertId();
    } catch (\PDOException $e) {
        if ((string) $e->getCode() === '23000') {
            $retryStmt = $pdo->prepare(
                "SELECT id, status, normalized_sender, report_count
                 FROM spam_reports
                 WHERE report_kind = ? AND (normalized_sender IN ({$candPlaceholders}) OR sender IN ({$candPlaceholders}))
                 ORDER BY FIELD(status, 'approved', 'pending', 'rejected'), id DESC
                 LIMIT 1"
            );
            $retryStmt->execute(array_merge([$reportKind], $candidates, $candidates));
            $raceExisting = $retryStmt->fetch();
            if ($raceExisting) {
                $rId = (int) $raceExisting['id'];
                if ($autoBankEnabled && ($raceExisting['status'] ?? 'pending') === 'pending') {
                    $promoteToBank((string) ($raceExisting['normalized_sender'] ?: $normalized), $rId, "ثبت خودکار سرشماره {$syncLabelFa} از اپلیکیشن");
                    return [
                        'ok' => true,
                        'outcome' => 'pending',
                        'report_kind' => $reportKind,
                        'report_id' => $rId,
                        'status' => 'pending',
                        'banked' => false,
                        'duplicate' => true,
                        'already_registered' => true,
                        'auto_approved' => false,
                        'message' => "سرشماره در حالت در انتظار در {$bankLabelFa} ثبت شد.",
                    ];
                }
                return [
                    'ok' => true,
                    'outcome' => 'already',
                    'report_kind' => $reportKind,
                    'report_id' => $rId,
                    'status' => 'already_reported',
                    'banked' => false,
                    'duplicate' => true,
                    'already_registered' => true,
                    'auto_approved' => false,
                    'message' => 'این سرشماره قبلاً در سیستم ثبت شده است.',
                ];
            }
        }
        throw $e;
    }

    $shouldBank = $autoBankEnabled || ($threshold > 0 && $threshold <= 1);
    if ($shouldBank) {
        $promoteToBank($normalized, $reportId, $autoBankEnabled ? "ثبت خودکار سرشماره {$syncLabelFa} از اپلیکیشن" : 'ارسال خودکار با ۱ گزارش مردمی');
        return [
            'ok' => true,
            'outcome' => 'inserted',
            'report_kind' => $reportKind,
            'report_id' => $reportId,
            'status' => 'pending',
            'banked' => false,
            'duplicate' => false,
            'already_registered' => false,
            'auto_approved' => false,
            'message' => "سرشماره در صف در انتظار {$bankLabelFa} ثبت شد و پس از تایید مدیر منتشر می‌شود.",
        ];
    }

    return [
        'ok' => true,
        'outcome' => 'inserted',
        'report_kind' => $reportKind,
        'report_id' => $reportId,
        'status' => 'recorded',
        'banked' => false,
        'duplicate' => false,
        'already_registered' => false,
        'auto_approved' => false,
        'message' => 'سرشماره با موفقیت ثبت شد و در صف تایید قرار گرفت.',
    ];
}

function loadActivePrefixFormsByKind(PDO $pdo): array
{
    $forms = [
        'ad_spam' => [],
        'suspicious_fraud' => [],
    ];
    $prefixStmt = $pdo->query("SELECT value, COALESCE(report_kind, 'ad_spam') AS report_kind FROM spam_rules WHERE rule_type = 'PREFIX_BLOCK' AND is_active = 1 AND status = 'approved'");
    foreach ($prefixStmt->fetchAll() as $row) {
        $kind = (($row['report_kind'] ?? 'ad_spam') === 'suspicious_fraud') ? 'suspicious_fraud' : 'ad_spam';
        foreach (Security::prefixCandidates((string) ($row['value'] ?? '')) as $pForm) {
            $forms[$kind][$pForm] = true;
        }
    }
    return [
        'ad_spam' => array_keys($forms['ad_spam']),
        'suspicious_fraud' => array_keys($forms['suspicious_fraud']),
    ];
}

if ($route === 'spam/report' && $method === 'POST') {
    Security::enforceRateLimit($pdo, 'spam_report_' . Security::clientIp(), 120, 600);
    $auth = optionalAuth($pdo);
    $body = Security::readJsonBody();
    $userId = $auth ? (int) $auth['user_id'] : null;
    if ($userId === null && !empty($body['device_hash'])) {
        $dh = EntitlementService::normalizeDeviceHash((string) $body['device_hash']);
        if ($dh !== '') {
            try {
                $gStmt = $pdo->prepare('SELECT id FROM users WHERE guest_device_hash = ? LIMIT 1');
                $gStmt->execute([$dh]);
                $gid = $gStmt->fetchColumn();
                if ($gid) {
                    $userId = (int) $gid;
                }
            } catch (\Throwable) {
            }
        }
    }

    $runSingle = static function () use ($pdo, $userId, $body): array {
        $autoBank = Database::getSetting($pdo, 'auto_bank_reported_senders', '1') !== '0';
        $threshold = (int) Database::getSetting($pdo, 'auto_approve_spam_threshold', '0');
        $prefixForms = loadActivePrefixFormsByKind($pdo);
        return processSpamSenderItem($pdo, $userId, $body, $autoBank, $threshold, $prefixForms, true);
    };

    try {
        $res = $runSingle();
    } catch (\PDOException $e) {
        try {
            UpdaterService::applyPendingMigrations($pdo);
            $res = $runSingle();
        } catch (\Throwable $inner) {
            Security::jsonResponse(['ok' => false, 'error' => 'خطا در ثبت سرشماره در پایگاه داده سرور.'], 500);
        }
    }

    if (!$res['ok']) {
        Security::jsonResponse(['ok' => false, 'error' => $res['message']], 422);
    }

    Security::jsonResponse([
        'ok' => true,
        'report_id' => (int) $res['report_id'],
        'report_kind' => (string) ($res['report_kind'] ?? 'ad_spam'),
        'status' => $res['status'],
        'duplicate' => (bool) $res['duplicate'],
        'already_registered' => (bool) $res['already_registered'],
        'auto_approved' => (bool) $res['auto_approved'],
        'message' => $res['message'],
    ]);
}

if ($route === 'spam/report-senders' && $method === 'POST') {
    Security::enforceRateLimit($pdo, 'spam_batch_' . Security::clientIp(), 120, 600);
    $auth = optionalAuth($pdo);
    $body = Security::readJsonBody(262144);
    $userId = $auth ? (int) $auth['user_id'] : null;
    if ($userId === null && !empty($body['device_hash'])) {
        $dh = EntitlementService::normalizeDeviceHash((string) $body['device_hash']);
        if ($dh !== '') {
            try {
                $gStmt = $pdo->prepare('SELECT id FROM users WHERE guest_device_hash = ? LIMIT 1');
                $gStmt->execute([$dh]);
                $gid = $gStmt->fetchColumn();
                if ($gid) {
                    $userId = (int) $gid;
                }
            } catch (\Throwable) {
            }
        }
    }

    $rawSenders = $body['senders'] ?? [];
    if (!is_array($rawSenders) || !$rawSenders) {
        Security::jsonResponse(['ok' => false, 'error' => 'لیست سرشماره‌ها ارسال نشده است.'], 422);
    }
    $items = array_slice($rawSenders, 0, 50);

    $runBatch = static function () use ($pdo, $userId, $items): array {
        $autoBank = Database::getSetting($pdo, 'auto_bank_reported_senders', '1') !== '0';
        $threshold = (int) Database::getSetting($pdo, 'auto_approve_spam_threshold', '0');
        $prefixForms = loadActivePrefixFormsByKind($pdo);

        $inserted = 0;
        $already = 0;
        $banked = 0;

        foreach ($items as $entry) {
            $itemArr = is_array($entry) ? $entry : ['sender' => (string) $entry];
            $r = processSpamSenderItem($pdo, $userId, $itemArr, $autoBank, $threshold, $prefixForms, false);
            if (!$r['ok']) {
                continue;
            }
            if (!empty($r['banked'])) {
                $banked++;
            }
            if ($r['outcome'] === 'inserted' || $r['outcome'] === 'banked') {
                $inserted++;
            } elseif ($r['outcome'] === 'already') {
                $already++;
            }
        }

        $ver = ($banked > 0)
            ? Database::bumpBlocklistVersion($pdo)
            : (int) Database::getSetting($pdo, 'blocklist_version', '1');

        return [
            'ok' => true,
            'total' => count($items),
            'inserted_count' => $inserted,
            'already_count' => $already,
            'banked_count' => $banked,
            'blocklist_version' => $ver,
            'message' => $banked > 0
                ? "{$banked} سرشماره جدید به بانک سرور اضافه شد."
                : 'سرشماره‌ها با بانک سرور بررسی و همگام‌سازی شدند.',
        ];
    };

    try {
        $batchRes = $runBatch();
    } catch (\PDOException $e) {
        try {
            UpdaterService::applyPendingMigrations($pdo);
            $batchRes = $runBatch();
        } catch (\Throwable $inner) {
            Security::jsonResponse(['ok' => false, 'error' => 'خطا در ذخیره گروهی سرشماره‌ها روی سرور.'], 500);
        }
    }

    Security::jsonResponse($batchRes);
}

if ($route === 'spam/blocklist' && $method === 'GET') {
    $devHash = trim((string) ($_GET['deviceHash'] ?? ''));
    if ($devHash === '') {
        Security::jsonResponse(['ok' => false, 'error' => 'شناسه دستگاه ارسال نشده است.'], 422);
    }

    $currentVersion = (int) Database::getSetting($pdo, 'blocklist_version', '1');
    $syncIntervalHours = 24; // Daily refresh interval sent to Android clients.
    $sinceVersion = (int) ($_GET['since_version'] ?? 0);
    $page = max(1, (int) ($_GET['page'] ?? 1));
    $perPage = max(1, min(50, (int) ($_GET['per_page'] ?? 50)));

    $total = (int) $pdo->query("SELECT COUNT(*) FROM spam_rules WHERE is_active = 1 AND status = 'approved'")->fetchColumn();
    $totalPages = max(1, (int) ceil($total / $perPage));
    $upToDate = ($sinceVersion > 0 && $sinceVersion >= $currentVersion);

    $senders = [];
    $prefixes = [];
    $keywords = [];
    $suspiciousSenders = [];
    $suspiciousPrefixes = [];
    $suspiciousKeywords = [];
    $rulesMeta = [];
    $hasMore = false;

    if (!$upToDate && $page <= $totalPages) {
        $offset = ($page - 1) * $perPage;
        $stmt = $pdo->query("SELECT id, value, rule_type, COALESCE(report_kind, 'ad_spam') AS report_kind FROM spam_rules WHERE is_active = 1 AND status = 'approved' ORDER BY id DESC LIMIT {$perPage} OFFSET {$offset}");
        foreach ($stmt->fetchAll() as $row) {
            $kind = (($row['report_kind'] ?? 'ad_spam') === 'suspicious_fraud') ? 'suspicious_fraud' : 'ad_spam';
            $rulesMeta[] = [
                'id' => (int) $row['id'],
                'value' => (string) $row['value'],
                'rule_type' => (string) $row['rule_type'],
                'report_kind' => $kind,
            ];
            if ($kind === 'suspicious_fraud') {
                match ($row['rule_type']) {
                    'PREFIX_BLOCK' => $suspiciousPrefixes[] = $row['value'],
                    'KEYWORD_BLOCK' => $suspiciousKeywords[] = $row['value'],
                    default => $suspiciousSenders[] = $row['value'],
                };
            } else {
                match ($row['rule_type']) {
                    'PREFIX_BLOCK' => $prefixes[] = $row['value'],
                    'KEYWORD_BLOCK' => $keywords[] = $row['value'],
                    default => $senders[] = $row['value'],
                };
            }
        }
        $hasMore = $page < $totalPages;
    }

    // قواعد دسته‌بندی پیش‌شماره‌ها (تعریف مدیر): همیشه ارسال می‌شوند تا همه دستگاه‌ها دسته‌بندی‌ها را اعمال کنند
    $categoryRules = [];
    try {
        $catStmt = $pdo->query('SELECT prefix_value, category FROM sender_category_rules WHERE is_active = 1 ORDER BY CHAR_LENGTH(prefix_value) DESC LIMIT 300');
        foreach ($catStmt->fetchAll() as $cr) {
            $categoryRules[] = ['prefix' => (string) $cr['prefix_value'], 'category' => (string) $cr['category']];
        }
    } catch (Throwable $e) {
        $categoryRules = [];
    }

    Security::jsonResponse([
        'ok' => true,
        'version' => $currentVersion,
        'sync_interval_hours' => $syncIntervalHours,
        'up_to_date' => $upToDate,
        'page' => $page,
        'per_page' => $perPage,
        'total' => $total,
        'total_pages' => $totalPages,
        'has_more' => $hasMore,
        'senders' => $senders,
        'prefixes' => $prefixes,
        'keywords' => $keywords,
        'rules_meta' => $rulesMeta,
        'category_rules' => $categoryRules,
        'suspicious_senders' => $suspiciousSenders,
        'suspicious_prefixes' => $suspiciousPrefixes,
        'suspicious_keywords' => $suspiciousKeywords,
    ]);
}

if ($route === 'dialog/ack' && $method === 'POST') {
    $auth = optionalAuth($pdo);
    $uid = $auth ? (int) $auth['user_id'] : null;
    $body = Security::readJsonBody();
    $dialogId = (int) ($body['dialog_id'] ?? 0);
    $deviceHash = mb_substr(trim((string) ($body['device_hash'] ?? ($auth['device_hash'] ?? ''))), 0, 120);
    $hwId = EntitlementService::normalizeHardwareId((string) ($body['hardware_id'] ?? ''));
    if ($dialogId > 0) {
        $pdo->prepare('UPDATE remote_dialogs SET views_count = views_count + 1 WHERE id = ?')->execute([$dialogId]);
        if ($deviceHash !== '') {
            try {
                $pdo->prepare(
                    'INSERT INTO remote_dialog_deliveries (dialog_id, user_id, device_hash, hardware_id, delivered_at, dismissed_at)
                     VALUES (?, ?, ?, ?, UTC_TIMESTAMP(), UTC_TIMESTAMP())
                     ON DUPLICATE KEY UPDATE user_id = COALESCE(VALUES(user_id), user_id), hardware_id = COALESCE(VALUES(hardware_id), hardware_id), dismissed_at = COALESCE(dismissed_at, UTC_TIMESTAMP())'
                )->execute([$dialogId, $uid, $deviceHash, $hwId !== '' ? $hwId : null]);
            } catch (\Throwable) {
            }
        }
    }
    Security::jsonResponse(['ok' => true]);
}

if ($route === 'notifications' && $method === 'GET') {
    $versionCode = max(1, (int) ($_GET['versionCode'] ?? 1));
    $devHash = trim((string) ($_GET['deviceHash'] ?? ''));
    $reqHardwareId = trim((string) ($_GET['hardwareId'] ?? ($_GET['hardware_id'] ?? '')));
    $reqMarket = EntitlementService::normalizeAppMarket((string) ($_GET['appMarket'] ?? ($_GET['app_market'] ?? '')), true);
    $authStateInfo = inspectAuthState($pdo);
    $auth = $authStateInfo['auth'];
    $authUserId = $auth ? (int) $auth['user_id'] : null;
    $audMeta = resolveUserAudienceMeta($pdo, $authUserId, $devHash);
    $effectiveUid = $authUserId ?: $audMeta['user_id'];
    $effectiveMarket = $reqMarket !== 'all'
        ? $reqMarket
        : EntitlementService::normalizeAppMarket((string) ($audMeta['app_market'] ?? ($auth['app_market'] ?? 'all')), true);
    $isVip = false;
    if ($devHash !== '') {
        $ent = EntitlementService::buildSignedEntitlementForDevice($pdo, $devHash, $effectiveUid, $reqHardwareId, $authUserId);
        $isVip = !empty($ent['is_vip']);
    }
    $items = fetchNotificationsForClient(
        $pdo,
        $versionCode,
        $effectiveUid,
        $isVip,
        $devHash,
        $audMeta['is_guest'],
        $audMeta['created_at'],
        $effectiveMarket,
        $reqHardwareId
    );
    Security::jsonResponse([
        'ok' => true,
        'auth_state' => $authStateInfo['state'],
        'notifications' => $items,
    ]);
}

if ($route === 'notifications/ack' && $method === 'POST') {
    $auth = optionalAuth($pdo);
    $userId = $auth ? (int) $auth['user_id'] : null;
    $body = Security::readJsonBody();
    $deviceHash = mb_substr(trim((string) ($body['device_hash'] ?? $auth['device_hash'] ?? '')), 0, 120);
    $hwId = EntitlementService::normalizeHardwareId((string) ($body['hardware_id'] ?? ''));
    $deliveredIds = is_array($body['delivered_ids'] ?? null) ? $body['delivered_ids'] : [];
    $readIds = is_array($body['read_ids'] ?? null) ? $body['read_ids'] : [];

    if ($deviceHash !== '') {
        $delStmt = $pdo->prepare(
            'INSERT INTO app_notification_deliveries (notification_id, user_id, device_hash, hardware_id, delivered_at)
             VALUES (?, ?, ?, ?, UTC_TIMESTAMP())
             ON DUPLICATE KEY UPDATE user_id = COALESCE(VALUES(user_id), user_id), hardware_id = COALESCE(VALUES(hardware_id), hardware_id)'
        );
        foreach (array_slice($deliveredIds, 0, 50) as $nid) {
            $idInt = (int) $nid;
            if ($idInt > 0) {
                $delStmt->execute([$idInt, $userId, $deviceHash, $hwId !== '' ? $hwId : null]);
            }
        }

        $readStmt = $pdo->prepare(
            'INSERT INTO app_notification_deliveries (notification_id, user_id, device_hash, hardware_id, delivered_at, read_at)
             VALUES (?, ?, ?, ?, UTC_TIMESTAMP(), UTC_TIMESTAMP())
             ON DUPLICATE KEY UPDATE user_id = COALESCE(VALUES(user_id), user_id), hardware_id = COALESCE(VALUES(hardware_id), hardware_id), read_at = COALESCE(read_at, UTC_TIMESTAMP())'
        );
        foreach (array_slice($readIds, 0, 50) as $nid) {
            $idInt = (int) $nid;
            if ($idInt > 0) {
                $readStmt->execute([$idInt, $userId, $deviceHash, $hwId !== '' ? $hwId : null]);
            }
        }
    }
    Security::jsonResponse(['ok' => true]);
}

Security::jsonResponse(['ok' => false, 'error' => 'Endpoint not found', 'route' => $route], 404);
