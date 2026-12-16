<?php
declare(strict_types=1);

/*
 * Separe Payamak — Admin JSON API v2.0.2
 * Powers the SPA (assets/panel.js). Auth = PHP session (SEPARE_ADMIN_SID),
 * mutations require the X-CSRF-Token header.
 */

require_once dirname(__DIR__) . '/src/bootstrap.php';

use SeparePanel\BackupService;
use SeparePanel\BazaarClient;
use SeparePanel\Database;
use SeparePanel\EntitlementService;
use SeparePanel\Env;
use SeparePanel\MyketClient;
use SeparePanel\Security;
use SeparePanel\UpdaterService;

Security::startAdminSession();
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store, no-cache, must-revalidate');

function apiOk(array $data = []): never
{
    Security::jsonResponse(['ok' => true, 'data' => $data]);
}

function apiFail(string $error, int $status = 400, string $code = '', array $extra = []): never
{
    $payload = array_merge(['ok' => false, 'error' => $error], $extra);
    if ($code !== '') {
        $payload['code'] = $code;
    }
    Security::jsonResponse($payload, $status);
}

function qp(string $key, string $default = ''): string
{
    return trim((string) ($_GET[$key] ?? $default));
}

function bStr(array $body, string $key, string $default = ''): string
{
    $v = $body[$key] ?? $default;
    return is_scalar($v) ? trim((string) $v) : $default;
}

function bInt(array $body, string $key, int $default = 0): int
{
    $v = $body[$key] ?? $default;
    return is_scalar($v) ? (int) $v : $default;
}

function bBool(array $body, string $key, bool $default = false): bool
{
    $v = $body[$key] ?? $default;
    if (is_bool($v)) {
        return $v;
    }
    if (is_scalar($v)) {
        return in_array(strtolower((string) $v), ['1', 'true', 'yes', 'on'], true);
    }
    return $default;
}

function idsFromBody(array $body): array
{
    $raw = $body['ids'] ?? [];
    if (!is_array($raw)) {
        return [];
    }
    $ids = [];
    foreach ($raw as $v) {
        if (is_numeric($v)) {
            $ids[] = (int) $v;
        }
    }
    return array_values(array_unique($ids));
}

/**
 * دریافت و اعتبارسنجی شناسه کاربران هدف (ارسال به کاربران مشخص) —
 * فقط شناسه‌هایی که واقعاً در جدول users وجود دارند برمی‌گردند.
 */
function targetUserIdsFromBody(PDO $pdo, array $body, string $key = 'targetUserIds'): array
{
    $raw = $body[$key] ?? [];
    if (!is_array($raw)) {
        $raw = is_numeric($raw) ? [$raw] : [];
    }
    $ids = [];
    foreach ($raw as $v) {
        if (is_numeric($v)) {
            $iv = (int) $v;
            if ($iv > 0) {
                $ids[$iv] = true;
            }
        }
    }
    $ids = array_keys($ids);
    if (!$ids) {
        return [];
    }
    $ph = implode(',', array_fill(0, count($ids), '?'));
    $stmt = $pdo->prepare("SELECT id FROM users WHERE id IN ({$ph})");
    $stmt->execute($ids);
    return array_map(static fn ($r): int => (int) $r['id'], $stmt->fetchAll());
}

function targetUserIdsToCsv(array $ids): string
{
    return implode(',', array_map('strval', array_map('intval', $ids)));
}

function likeEscape(string $q): string
{
    return '%' . str_replace(['\\', '%', '_'], ['\\\\', '\\%', '\\_'], $q) . '%';
}

function requireCsrf(): void
{
    $token = (string) ($_SERVER['HTTP_X_CSRF_TOKEN'] ?? '');
    if ($token === '' || !Security::verifyCsrf($token)) {
        apiFail('توکن امنیتی (CSRF) نامعتبر است. صفحه را رفرش کنید.', 403, 'CSRF');
    }
}

function requireAdmin(PDO $pdo): array
{
    $adminId = (int) ($_SESSION['admin_id'] ?? 0);
    if ($adminId <= 0) {
        apiFail('نشست شما منقضی شده است. لطفاً دوباره وارد شوید.', 401, 'UNAUTHORIZED');
    }
    $timeoutMinutes = max(5, (int) Database::getSetting($pdo, 'admin_session_timeout_minutes', '720'));
    $lastActivity = (int) ($_SESSION['last_activity'] ?? 0);
    if ($lastActivity > 0 && (time() - $lastActivity) > ($timeoutMinutes * 60)) {
        $_SESSION = [];
        session_destroy();
        apiFail('نشست شما به دلیل طولانی‌نبودن فعالیت منقضی شد.', 401, 'UNAUTHORIZED');
    }
    $_SESSION['last_activity'] = time();

    $stmt = $pdo->prepare('SELECT id, username, email, role, is_active, last_login_at, created_at FROM admins WHERE id = ? LIMIT 1');
    $stmt->execute([$adminId]);
    $admin = $stmt->fetch();
    if (!$admin || (int) $admin['is_active'] !== 1) {
        apiFail('دسترسی این حساب مدیریت فعال نیست.', 403, 'FORBIDDEN');
    }
    return $admin;
}

function requireSuperAdmin(array $admin): void
{
    if (($admin['role'] ?? '') !== 'super_admin') {
        apiFail('این عملیات نیازمند دسترسی مدیر کل است.', 403, 'FORBIDDEN');
    }
}

function recordAdminSession(PDO $pdo, array $admin): void
{
    try {
        $timeoutMinutes = max(5, (int) Database::getSetting($pdo, 'admin_session_timeout_minutes', '720'));
        $pdo->prepare('DELETE FROM admin_sessions WHERE expires_at < UTC_TIMESTAMP()')->execute();
        $pdo->prepare(
            'INSERT INTO admin_sessions (session_id, admin_id, username, ip_address, user_agent, created_at, expires_at)
             VALUES (?, ?, ?, ?, ?, UTC_TIMESTAMP(), DATE_ADD(UTC_TIMESTAMP(), INTERVAL ? MINUTE))'
        )->execute([
            session_id(),
            (int) $admin['id'],
            (string) $admin['username'],
            Security::clientIp(),
            mb_substr((string) ($_SERVER['HTTP_USER_AGENT'] ?? ''), 0, 250),
            $timeoutMinutes,
        ]);
    } catch (\Throwable $e) {
        // admin_sessions table is optional — never block login
    }
}

function removeAdminSessionRow(PDO $pdo): void
{
    try {
        $pdo->prepare('DELETE FROM admin_sessions WHERE session_id = ?')->execute([session_id()]);
    } catch (\Throwable $e) {
    }
}

function paginationParams(int $defaultPerPage = 20): array
{
    $page = max(1, (int) qp('page', '1'));
    $perPage = $defaultPerPage;
    $offset = ($page - 1) * $perPage;
    return [$page, $perPage, $offset];
}

/**
 * همه‌ی device_hashهای متصل به کاربران درخواستی را برمی‌گرداند:
 * guest_device_hash خود کاربر + دستگاه‌های فعال ثبت‌شده در user_devices.
 * خروجی: [device_hash => [userId => true]]
 */
function userDeviceHashesFor(PDO $pdo, array $userIds): array
{
    $deviceOwners = [];
    $userIds = array_values(array_unique(array_filter(array_map('intval', $userIds), static fn (int $id): bool => $id > 0)));
    if (!$userIds) {
        return $deviceOwners;
    }
    $ph = implode(',', array_fill(0, count($userIds), '?'));
    try {
        $stmt = $pdo->prepare("SELECT id, guest_device_hash FROM users WHERE id IN ({$ph})");
        $stmt->execute($userIds);
        foreach ($stmt->fetchAll() as $row) {
            $hash = trim((string) ($row['guest_device_hash'] ?? ''));
            if ($hash !== '') {
                $deviceOwners[$hash][(int) $row['id']] = true;
            }
        }
    } catch (\Throwable $e) {
    }
    try {
        $devStmt = $pdo->prepare("SELECT user_id, device_hash FROM user_devices WHERE user_id IN ({$ph}) AND is_revoked = 0");
        $devStmt->execute($userIds);
        foreach ($devStmt->fetchAll() as $row) {
            $hash = trim((string) ($row['device_hash'] ?? ''));
            $uid = (int) $row['user_id'];
            if ($hash !== '' && in_array($uid, $userIds, true)) {
                $deviceOwners[$hash][$uid] = true;
            }
        }
    } catch (\Throwable $e) {
    }
    return $deviceOwners;
}

/**
 * وضعیت اشتراک فعال هر کاربر برای نمایش در فهرست/جزئیات —
 * هم‌ارز با منطق entitlement اپ: اشتراک وقتی متعلق به کاربر است که
 * یا به حسابش وصل باشد (user_id) یا به یکی از دستگاه‌های او (device_hash).
 * ردیف‌های خریدِ بدون حساب (user_id = NULL) قبلاً در پنل «رایگان» دیده می‌شدند
 * در حالی که اپ همان کاربر را VIP نشان می‌داد.
 */
function subscriptionKindsFor(PDO $pdo, array $userIds): array
{
    $map = [];
    $userIds = array_values(array_unique(array_filter(array_map('intval', $userIds), static fn (int $id): bool => $id > 0)));
    if (!$userIds) {
        return $map;
    }

    $deviceOwners = userDeviceHashesFor($pdo, $userIds);
    $allHashes = array_keys($deviceOwners);

    // هم‌ارز با منطق entitlement اپ: اشتراک کاربر = اشتراک حسابش + خریدهای بی‌صاحب دستگاه‌هایش.
    // اشتراک حساب دیگر (ثبت‌شده) فقط به‌دلیل اشتراک‌گذاری دستگاه، VIP حساب نمی‌شود.
    $ph = implode(',', array_fill(0, count($userIds), '?'));
    $clauses = ["s.user_id IN ({$ph})"];
    $params = $userIds;
    if ($allHashes) {
        $dph = implode(',', array_fill(0, count($allHashes), '?'));
        $clauses[] = "(s.device_hash IN ({$dph}) AND s.user_id IS NULL)";
        $params = array_merge($params, $allHashes);
    }

    try {
        $stmt = $pdo->prepare(
            "SELECT s.user_id, s.device_hash, s.plan_code, s.source, s.app_market, s.starts_at, s.expires_at
             FROM subscriptions s
             WHERE (" . implode(' OR ', $clauses) . ") AND s.status = 'active' AND s.expires_at > UTC_TIMESTAMP()"
        );
        $stmt->execute($params);
        $rows = $stmt->fetchAll();
    } catch (\Throwable $e) {
        $rows = [];
    }

    $best = [];
    // تفکیک روزهای خریداری‌شده/هدیه برای هر کاربر (v2.0.23):
    // paidEnd = دیرترین انقضای خرید واقعی (bazaar/myket/…)، giftEnd = دیرترین انقضای هدیه (admin_grant/promo/trial/guest_trial)
    $agg = [];
    $giftSources = ['admin_grant', 'promo', 'trial', 'guest_trial'];
    foreach ($rows as $row) {
        $rowUid = (int) ($row['user_id'] ?? 0);
        $hash = trim((string) ($row['device_hash'] ?? ''));
        $owners = [];
        if ($rowUid > 0 && in_array($rowUid, $userIds, true)) {
            $owners[$rowUid] = true;
        }
        if ($hash !== '' && isset($deviceOwners[$hash])) {
            foreach (array_keys($deviceOwners[$hash]) as $ouid) {
                $owners[$ouid] = true;
            }
        }
        if (!$owners) {
            continue;
        }
        $isTrial = in_array((string) $row['source'], ['trial', 'guest_trial'], true);
        $expiresAt = (string) $row['expires_at'];
        $isGiftRow = in_array((string) $row['source'], $giftSources, true);
        foreach (array_keys($owners) as $uid) {
            if (!isset($agg[$uid])) {
                $agg[$uid] = ['paidEnd' => '', 'giftEnd' => ''];
            }
            if ($isGiftRow) {
                if (strcmp($expiresAt, $agg[$uid]['giftEnd']) > 0) {
                    $agg[$uid]['giftEnd'] = $expiresAt;
                }
            } elseif (strcmp($expiresAt, $agg[$uid]['paidEnd']) > 0) {
                $agg[$uid]['paidEnd'] = $expiresAt;
            }
            $better = false;
            if (!isset($best[$uid])) {
                $better = true;
            } elseif ($isTrial !== $best[$uid]['isTrial']) {
                // اشتراک خریداری (غیر هدیه) همیشه بر هدیه اولویت دارد
                $better = !$isTrial;
            } else {
                $better = strcmp($expiresAt, $best[$uid]['expiresAt']) > 0;
            }
            if ($better) {
                $displaySource = ((string) $row['source'] === 'bazaar' && strtolower(trim((string) ($row['app_market'] ?? ''))) === 'myket')
                    ? 'myket'
                    : (string) $row['source'];
                $best[$uid] = [
                    'isTrial' => $isTrial,
                    'expiresAt' => $expiresAt,
                    'entry' => [
                        'kind' => $isTrial ? 'trial' : 'vip',
                        'source' => $displaySource,
                        'planCode' => (string) $row['plan_code'],
                        'startsAt' => (string) ($row['starts_at'] ?: ''),
                        'expiresAt' => $expiresAt,
                        // آیا این اشتراک از طریق دستگاه به کاربر وصل است (نه مستقیم به حسابش)؟
                        'viaDevice' => !($rowUid > 0 && $rowUid === $uid),
                    ],
                ];
            }
        }
    }
    $nowTs = time();
    foreach ($best as $uid => $b) {
        $entry = $b['entry'];
        // «X روز اشتراک + Y روز هدیه» — هم‌ارز با آنچه اپ از entitlement نمایش می‌دهد
        $endTs = (int) strtotime($b['expiresAt'] . ' UTC');
        $totalDays = max(1, (int) ceil(($endTs - $nowTs) / 86400));
        $paidTs = $agg[$uid]['paidEnd'] !== '' ? (int) strtotime($agg[$uid]['paidEnd'] . ' UTC') : 0;
        $giftTs = $agg[$uid]['giftEnd'] !== '' ? (int) strtotime($agg[$uid]['giftEnd'] . ' UTC') : 0;
        if ($paidTs <= 0) {
            $entry['remainingDays'] = $totalDays;
            $entry['giftDays'] = $totalDays;
            $entry['paidDays'] = 0;
        } elseif ($giftTs > $paidTs) {
            $giftDays = max(0, min((int) ceil(($giftTs - $paidTs) / 86400), $totalDays));
            $entry['remainingDays'] = $totalDays;
            $entry['giftDays'] = $giftDays;
            $entry['paidDays'] = $totalDays - $giftDays;
        } else {
            $entry['remainingDays'] = $totalDays;
            $entry['giftDays'] = 0;
            $entry['paidDays'] = $totalDays;
        }
        $map[$uid] = $entry;
    }
    return $map;
}

function generateUniqueGuestCode(PDO $pdo): string
{
    // همان فرمت اپ اندروید: GST-XXXX-XXXX-XXXX بدون کاراکترهای گیج‌کننده (0/O/1/I)
    $alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    $len = strlen($alphabet);
    $chk = $pdo->prepare('SELECT id FROM users WHERE guest_code = ? LIMIT 1');
    for ($attempt = 0; $attempt < 6; $attempt++) {
        $groups = [];
        for ($g = 0; $g < 3; $g++) {
            $grp = '';
            for ($i = 0; $i < 4; $i++) {
                $grp .= $alphabet[random_int(0, $len - 1)];
            }
            $groups[] = $grp;
        }
        $code = 'GST-' . implode('-', $groups);
        $chk->execute([$code]);
        if (!$chk->fetchColumn()) {
            return $code;
        }
    }
    return 'GST-' . strtoupper(bin2hex(random_bytes(6)));
}

/**
 * شرط SQL «کاربرِ جاری اشتراک فعال دارد» — هم‌ارز با entitlement اپ:
 * تطبیق از طریق حساب (user_id) یا خریدهای بی‌صاحب (user_id IS NULL) روی دستگاه‌های کاربر.
 * $sourceFilter: '' = هر اشتراک | 'paid' = فقط خرید | 'trial' = فقط هدیه
 */
function userActiveSubExistsSql(string $sourceFilter = ''): string
{
    $sourceSql = $sourceFilter === 'paid'
        ? " AND s.source NOT IN ('trial', 'guest_trial')"
        : ($sourceFilter === 'trial' ? " AND s.source IN ('trial', 'guest_trial')" : '');
    // هم‌ارز با منطق entitlement اپ: اشتراکِ کاربر یا به «حسابش» وصل است (user_id)
    // یا خریدِ بی‌صاحب (user_id IS NULL) روی یکی از دستگاه‌های اوست.
    // اشتراک خریداری‌شده حساب دیگری فقط چون روی همین دستگاه است، به این کاربر ربط ندارد.
    return "EXISTS(SELECT 1 FROM subscriptions s WHERE (s.user_id = users.id OR (s.user_id IS NULL AND s.device_hash IS NOT NULL AND s.device_hash <> '' AND (s.device_hash = users.guest_device_hash OR EXISTS(SELECT 1 FROM user_devices ud WHERE ud.device_hash = s.device_hash AND ud.user_id = users.id AND ud.is_revoked = 0)))) AND s.status = 'active' AND s.expires_at > UTC_TIMESTAMP(){$sourceSql})";
}

function userRowForApi(array $u, ?array $sub, int $devicesCount, int $revokedDevicesCount = 0, int $activeDevicesCount = 0): array
{
    return [
        'id' => (int) $u['id'],
        'fullName' => (string) ($u['full_name'] ?: ''),
        'phone' => (string) ($u['phone'] ?: ''),
        'email' => (string) ($u['email'] ?: ''),
        'authProvider' => (string) $u['auth_provider'],
        'appMarket' => (string) $u['app_market'],
        'isGuest' => (int) $u['is_guest'] === 1,
        'guestCode' => (string) ($u['guest_code'] ?: ''),
        'status' => (string) $u['status'],
        'banReason' => (string) ($u['ban_reason'] ?: ''),
        'createdAt' => (string) $u['created_at'],
        'lastLoginAt' => (string) ($u['last_login_at'] ?: ''),
        'subscription' => $sub ?? ['kind' => 'free', 'source' => '', 'planCode' => '', 'startsAt' => null, 'expiresAt' => null, 'remainingDays' => 0, 'giftDays' => 0, 'paidDays' => 0],
        'devicesCount' => $devicesCount,
        'activeDevicesCount' => $activeDevicesCount,
        'revokedDevicesCount' => $revokedDevicesCount,
        'devicesRevoked' => ($revokedDevicesCount > 0 && $activeDevicesCount === 0),
        'hasRevokedDevices' => $revokedDevicesCount > 0,
    ];
}

function promoteReportToBank(PDO $pdo, array $report, string $note = 'تایید گزارش مردمی توسط مدیر'): void
{
    $norm = (string) ($report['normalized_sender'] ?: $report['sender']);
    $kind = (string) ($report['report_kind'] ?: 'ad_spam');
    $ruleNorm = Security::normalizeSpamRuleValue($norm, 'BLACKLIST');
    if ($ruleNorm === '') {
        $ruleNorm = strtolower($norm);
    }
    $chk = $pdo->prepare(
        "SELECT id FROM spam_rules WHERE rule_type = 'BLACKLIST' AND report_kind = ? AND (normalized_value = ? OR value = ?) LIMIT 1"
    );
    $chk->execute([$kind, $ruleNorm, $norm]);
    $existingId = $chk->fetchColumn();
    if ($existingId) {
        $pdo->prepare("UPDATE spam_rules SET status = 'approved', is_active = 1, normalized_value = ?, updated_at = UTC_TIMESTAMP() WHERE id = ?")
            ->execute([$ruleNorm, (int) $existingId]);
        return;
    }
    try {
        $pdo->prepare(
            "INSERT INTO spam_rules (value, normalized_value, rule_type, report_kind, source, note, status, is_active)
             VALUES (?, ?, 'BLACKLIST', ?, 'crowd', ?, 'approved', 1)"
        )->execute([$norm, $ruleNorm, $kind, $note]);
    } catch (\PDOException $e) {
        if ((string) $e->getCode() === '23000') {
            $pdo->prepare(
                "UPDATE spam_rules SET status = 'approved', is_active = 1, updated_at = UTC_TIMESTAMP() WHERE rule_type = 'BLACKLIST' AND report_kind = ? AND normalized_value = ?"
            )->execute([$kind, $ruleNorm]);
        } else {
            throw $e;
        }
    }
}

function upsertSpamRule(
    PDO $pdo,
    string $value,
    string $ruleType,
    string $reportKind,
    string $note,
    string $source,
    string $status = 'pending',
    bool $isActive = false
): bool {
    if (!in_array($status, ['pending', 'approved', 'rejected'], true)) {
        $status = 'pending';
    }
    $activeFlag = ($status === 'approved' && $isActive) ? 1 : 0;
    $norm = Security::normalizeSpamRuleValue($value, $ruleType);
    $stored = $value;
    if ($ruleType === 'PREFIX_BLOCK') {
        $stored = rtrim($value, '%*') . '%';
    }
    try {
        $pdo->prepare(
            "INSERT INTO spam_rules (value, normalized_value, rule_type, report_kind, source, note, status, is_active)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
        )->execute([$stored, $norm, $ruleType, $reportKind, $source, $note, $status, $activeFlag]);
        return true;
    } catch (\PDOException $e) {
        if ((string) $e->getCode() === '23000') {
            if ($status === 'approved') {
                $pdo->prepare(
                    "UPDATE spam_rules SET status = 'approved', is_active = ?, note = CASE WHEN ? <> '' THEN ? ELSE note END, updated_at = UTC_TIMESTAMP() WHERE value = ? AND rule_type = ? AND report_kind = ?"
                )->execute([$activeFlag, $note, $note, $stored, $ruleType, $reportKind]);
            } elseif ($note !== '') {
                $pdo->prepare(
                    "UPDATE spam_rules SET note = CASE WHEN note = '' THEN ? ELSE note END WHERE value = ? AND rule_type = ? AND report_kind = ?"
                )->execute([$note, $stored, $ruleType, $reportKind]);
            }
        } else {
            throw $e;
        }
        return false;
    }
}

function blocklistPurchaseTokensByIds(PDO $pdo, array $purchaseIds, string $reason, ?int $adminId = null): int
{
    if (!$purchaseIds) {
        return 0;
    }
    $ph = implode(',', array_fill(0, count($purchaseIds), '?'));
    // ستون purchase_token در این جدول وجود ندارد (توکن فقط به‌صورت hash/preview/enc ذخیره می‌شود)
    $stmt = $pdo->prepare("SELECT purchase_token_hash FROM bazaar_purchases WHERE id IN ({$ph})");
    $stmt->execute($purchaseIds);
    $count = 0;
    $ins = $pdo->prepare('INSERT IGNORE INTO blocked_purchase_tokens (purchase_token_hash, reason, admin_id) VALUES (?, ?, ?)');
    foreach ($stmt->fetchAll() as $row) {
        $hash = (string) ($row['purchase_token_hash'] ?? '');
        if ($hash === '' || strlen($hash) !== 64) {
            continue;
        }
        try {
            $ins->execute([$hash, mb_substr($reason, 0, 190), $adminId]);
            $count++;
        } catch (Throwable) {
            // ردیف تکراری (INSERT IGNORE) نباید عملیات را بشکند
        }
    }
    return $count;
}

function blocklistAllUserPurchases(PDO $pdo, int $userId, string $reason, ?int $adminId = null): int
{
    $stmt = $pdo->prepare('SELECT id FROM bazaar_purchases WHERE user_id = ?');
    $stmt->execute([$userId]);
    $ids = [];
    foreach ($stmt->fetchAll() as $r) {
        $ids[] = (int) $r['id'];
    }
    return blocklistPurchaseTokensByIds($pdo, $ids, $reason, $adminId);
}

function deleteUserData(PDO $pdo, int $userId): void
{
    // حذف کاربر = حذف دائمی دسترسی: رسیدهای خریدش بن‌بست می‌شوند تا
    // «بازیابی خرید کافه‌بازار» نتواند اشتراک حذف‌شده را دوباره زنده کند.
    try {
        blocklistAllUserPurchases($pdo, $userId, 'حذف کاربر از پنل مدیریت');
    } catch (Throwable) {
        // نباید عملیات حذف کاربر را بشکند
    }

    foreach ([
        'DELETE FROM subscriptions WHERE user_id = ?',
        'DELETE FROM user_devices WHERE user_id = ?',
        'DELETE FROM user_tokens WHERE user_id = ?',
        'DELETE FROM promo_redemptions WHERE user_id = ?',
        'DELETE FROM app_notification_deliveries WHERE user_id = ?',
        'DELETE FROM user_plan_discounts WHERE user_id = ?',
    ] as $sql) {
        $pdo->prepare($sql)->execute([$userId]);
    }
    $pdo->prepare('UPDATE bazaar_purchases SET user_id = NULL WHERE user_id = ?')->execute([$userId]);
    $pdo->prepare('UPDATE app_notifications SET target_user_id = NULL WHERE target_user_id = ?')->execute([$userId]);
    $pdo->prepare('UPDATE remote_dialogs SET target_user_id = NULL WHERE target_user_id = ?')->execute([$userId]);
    $pdo->prepare('DELETE FROM users WHERE id = ?')->execute([$userId]);
}

function mapPlanRow(array $p): array
{
    $features = json_decode((string) ($p['features_json'] ?? '[]'), true);
    return [
        'id' => (int) $p['id'],
        'code' => (string) $p['code'],
        'titleFa' => (string) ($p['title_fa'] ?: ''),
        'subtitleFa' => (string) ($p['subtitle_fa'] ?: ''),
        'durationDays' => (int) $p['duration_days'],
        'bazaarSku' => (string) ($p['bazaar_sku'] ?: ''),
        'basePriceToman' => (int) $p['base_price_toman'],
        'discountPercent' => (int) $p['discount_percent'],
        'finalPriceToman' => (int) $p['final_price_toman'],
        'badgeText' => (string) ($p['badge_text'] ?: ''),
        'features' => is_array($features) ? array_values(array_map('strval', $features)) : [],
        'targetMarket' => (string) ($p['target_market'] ?: 'all'),
        'isFeatured' => (int) $p['is_featured'] === 1,
        'isActive' => (int) $p['is_active'] === 1,
        'sortOrder' => (int) ($p['sort_order'] ?? 0),
        'subscribersCount' => (int) ($p['subscribers_count'] ?? 0),
    ];
}

function mapPromoRow(array $r): array
{
    $targetIds = array_values(array_filter(array_map('intval', explode(',', (string) ($r['target_user_ids'] ?? '')))));
    return [
        'id' => (int) $r['id'],
        'code' => (string) $r['code'],
        'codeType' => (string) $r['code_type'],
        'bonusDays' => (int) ($r['bonus_days'] ?? 0),
        'discountPercent' => (int) ($r['discount_percent'] ?? 0),
        'discountPlanCode' => (string) ($r['discount_plan_code'] ?: ''),
        'noteFa' => (string) ($r['note_fa'] ?: ''),
        'maxUses' => (int) $r['max_uses'],
        'usedCount' => (int) $r['used_count'],
        'targetMarket' => (string) ($r['target_market'] ?: 'all'),
        'targetUserIds' => $targetIds,
        'targetUserCount' => count($targetIds),
        'expiresAt' => (string) ($r['expires_at'] ?? ''),
        'isActive' => (int) $r['is_active'] === 1,
        'createdAt' => (string) $r['created_at'],
        'usesLeft' => max(0, (int) $r['max_uses'] - (int) $r['used_count']),
    ];
}

function mapPurchaseRow(array $r): array
{
    return [
        'id' => (int) $r['id'],
        'userName' => (string) ($r['full_name'] ?: ''),
        'userPhone' => (string) ($r['phone'] ?: ''),
        'userGuestCode' => (string) ($r['guest_code'] ?: ''),
        'planCode' => (string) $r['plan_code'],
        'appMarket' => (string) ($r['app_market'] ?: ''),
        'bazaarSku' => (string) ($r['bazaar_sku'] ?: ''),
        'orderId' => (string) ($r['order_id'] ?: ''),
        'amountToman' => (int) $r['amount_toman'],
        'verificationStatus' => (string) $r['verification_status'],
        'bazaarPaymentStatus' => (string) ($r['bazaar_payment_status'] ?? ''),
        'reportLinked' => !empty($r['report_key']),
        'autoRenewing' => (int) ($r['auto_renewing'] ?? 0) === 1,
        'createdAt' => (string) $r['created_at'],
        'validUntilAt' => (string) ($r['valid_until_at'] ?? ''),
        // خریدار از طریق دستگاهِ او پیدا شده (رسید بدون حساب ثبت شده بود)
        'viaDevice' => (int) ($r['viaDevice'] ?? 0) === 1,
    ];
}

function mapSpamReportRow(array $r): array
{
    return [
        'id' => (int) $r['id'],
        'sender' => (string) $r['sender'],
        'sampleBody' => (string) ($r['sample_body'] ?: ''),
        'reportKind' => (string) ($r['report_kind'] ?: 'ad_spam'),
        'reportReason' => (string) ($r['report_reason'] ?: ''),
        'status' => (string) $r['status'],
        'reportCount' => (int) $r['report_count'],
        'lastReportedAt' => (string) ($r['last_reported_at'] ?: $r['created_at']),
        'createdAt' => (string) $r['created_at'],
        'reporterName' => (string) ($r['reporter_name'] ?: 'کاربر مهمان'),
    ];
}

function mapSpamRuleRow(array $r): array
{
    $status = (string) ($r['status'] ?? '');
    if (!in_array($status, ['pending', 'approved', 'rejected'], true)) {
        $status = (int) ($r['is_active'] ?? 0) === 1 ? 'approved' : 'pending';
    }
    return [
        'id' => (int) $r['id'],
        'value' => (string) $r['value'],
        'ruleType' => (string) $r['rule_type'],
        'reportKind' => (string) ($r['report_kind'] ?: 'ad_spam'),
        'source' => (string) ($r['source'] ?: 'admin'),
        'note' => (string) ($r['note'] ?: ''),
        'status' => $status,
        'isActive' => (int) $r['is_active'] === 1,
        'createdAt' => (string) $r['created_at'],
    ];
}

function mapBackupRow(array $b): array
{
    return [
        'id' => (string) $b['name'],
        'filename' => (string) $b['name'],
        'createdAt' => (string) $b['created_utc'],
        'sizeBytes' => (int) $b['size_kb'] * 1024,
        'note' => (string) ($b['note'] ?? ''),
        'usersCount' => (int) ($b['total_rows'] ?? 0),
        'sections' => is_array($b['sections'] ?? null) ? $b['sections'] : [],
    ];
}

function mapAdminRow(array $a): array
{
    return [
        'id' => (int) $a['id'],
        'username' => (string) $a['username'],
        'email' => (string) $a['email'],
        'role' => (string) $a['role'],
        'isActive' => (int) $a['is_active'] === 1,
        'lastLoginAt' => (string) ($a['last_login_at'] ?? ''),
        'createdAt' => (string) $a['created_at'],
        'auditCount' => (int) ($a['audit_count'] ?? 0),
    ];
}

function mapUpdateHistoryRow(array $r): array
{
    $changelog = [];
    if (!empty($r['changelog_json'])) {
        $dec = json_decode((string) $r['changelog_json'], true);
        if (is_array($dec)) {
            $changelog = array_values(array_filter(array_map('strval', $dec)));
        }
    }
    if (!$changelog && !empty($r['notes'])) {
        $changelog = array_values(array_filter(array_map('trim', explode('|', (string) $r['notes']))));
    }
    $canRollback = false;
    if (($r['status'] ?? '') === 'success' && !empty($r['backup_file'])) {
        $canRollback = is_file(UpdaterService::backupDir() . DIRECTORY_SEPARATOR . (string) $r['backup_file']);
    }
    return [
        'id' => (int) $r['id'],
        'fromVersion' => (string) $r['from_version'],
        'toVersion' => (string) $r['to_version'],
        'status' => (string) $r['status'],
        'filesUpdated' => (int) $r['files_updated'],
        'migrationsRun' => (int) ($r['migrations_run'] ?? 0),
        'notes' => (string) ($r['notes'] ?? ''),
        'changelog' => $changelog,
        'adminName' => (string) ($r['admin_name'] ?: 'سیستم'),
        'createdAt' => (string) $r['created_at'],
        'backupFile' => (string) ($r['backup_file'] ?? ''),
        'canRollback' => $canRollback,
    ];
}

try {
    $pdo = Database::pdo();
} catch (\Throwable $e) {
    apiFail('خطا در اتصال به پایگاه داده. اطلاعات .env یا وضعیت دیتابیس را بررسی کنید.', 500, 'DB_UNAVAILABLE');
}

try {
    UpdaterService::ensureSchemaFresh($pdo);
} catch (\Throwable $e) {
    // Non-fatal: schema sync retries on later requests.
}

$method = strtoupper($_SERVER['REQUEST_METHOD'] ?? 'GET');
$route = trim((string) ($_GET['route'] ?? ''), '/');
if ($route === '') {
    $uriPath = (string) parse_url($_SERVER['REQUEST_URI'] ?? '', PHP_URL_PATH);
    if (preg_match('#/admin/api\.php/(.*)$#', $uriPath, $m)) {
        $route = trim($m[1], '/');
    }
}
$parts = $route === '' ? [] : explode('/', $route);
$section = (string) ($parts[0] ?? '');
$sub = (string) ($parts[1] ?? '');
$body = [];
$contentType = strtolower((string) ($_SERVER['CONTENT_TYPE'] ?? $_SERVER['HTTP_CONTENT_TYPE'] ?? ''));
$isMultipart = str_contains($contentType, 'multipart/form-data');
if (in_array($method, ['POST', 'PATCH', 'PUT', 'DELETE'], true)) {
    if ($isMultipart) {
        // آپلود فایل (ZIP بروزرسانی / JSON بکاپ): فیلدهای فرم توسط PHP پردازش شده‌اند
        $body = is_array($_POST) ? $_POST : [];
    } else {
        $body = Security::readJsonBody(524288);
    }
}
$isMutation = in_array($method, ['POST', 'PATCH', 'PUT', 'DELETE'], true);

/* ------------------------------------------------------------------ */
/* Auth / setup / session                                              */
/* ------------------------------------------------------------------ */

if ($section === 'setup') {
    $adminCount = 0;
    try {
        $adminCount = (int) $pdo->query('SELECT COUNT(*) FROM admins')->fetchColumn();
    } catch (\Throwable $e) {
    }
    if ($method === 'GET') {
        apiOk(['needsSetup' => $adminCount === 0]);
    }
    if ($method === 'POST') {
        requireCsrf();
        if ($adminCount > 0) {
            apiFail('مدیر سیستم از قبل وجود دارد؛ برای ورود از فرم ورود استفاده کنید.', 409);
        }
        $username = preg_replace('/[^a-zA-Z0-9_.\-]/', '', bStr($body, 'username')) ?: '';
        $email = Security::normalizeEmail(bStr($body, 'email'));
        $password = bStr($body, 'password');
        if (mb_strlen($username) < 3 || $email === '' || mb_strlen($password) < 8) {
            apiFail('نام کاربری (حداقل ۳ کاراکتر)، ایمیل معتبر و رمز عبور حداقل ۸ کاراکتری الزامی است.');
        }
        $pdo->prepare(
            "INSERT INTO admins (username, email, password_hash, role, is_active) VALUES (?, ?, ?, 'super_admin', 1)"
        )->execute([$username, $email, Security::hashPassword($password)]);
        Security::auditLog($pdo, null, 'setup_create_admin', 'admin', $username);
        apiOk(['ok' => true]);
    }
    apiFail('متد مجاز نیست.', 405);
}

if ($section === 'session') {
    if ($method === 'GET') {
        $admin = requireAdmin($pdo);
        apiOk([
            'id' => (int) $admin['id'],
            'username' => (string) $admin['username'],
            'email' => (string) $admin['email'],
            'role' => (string) $admin['role'],
            'lastLoginAt' => (string) ($admin['last_login_at'] ?? ''),
            'createdAt' => (string) $admin['created_at'],
        ]);
    }
    if ($method === 'POST') {
        requireCsrf();
        $maxAttempts = max(3, (int) Database::getSetting($pdo, 'admin_login_max_attempts', '10'));
        Security::enforceRateLimit($pdo, 'admin_login_' . Security::clientIp(), $maxAttempts, 300);
        $username = bStr($body, 'username');
        $password = (string) ($body['password'] ?? '');
        if ($username === '' || $password === '') {
            apiFail('نام کاربری و رمز عبور الزامی است.');
        }
        $stmt = $pdo->prepare('SELECT id, username, email, role, password_hash, is_active, last_login_at, created_at FROM admins WHERE username = ? OR email = ? LIMIT 1');
        $stmt->execute([$username, $username]);
        $admin = $stmt->fetch();
        if (!$admin || !Security::verifyPassword($password, (string) $admin['password_hash'])) {
            Security::auditLog($pdo, null, 'admin_login_failed', 'admin', $username);
            apiFail('نام کاربری یا رمز عبور اشتباه است.', 401);
        }
        if ((int) $admin['is_active'] !== 1) {
            apiFail('این حساب مدیریت غیرفعال است.', 403);
        }
        session_regenerate_id(true);
        $_SESSION['admin_id'] = (int) $admin['id'];
        $_SESSION['admin_username'] = (string) $admin['username'];
        $_SESSION['admin_role'] = (string) $admin['role'];
        $_SESSION['last_activity'] = time();
        $pdo->prepare('UPDATE admins SET last_login_at = UTC_TIMESTAMP() WHERE id = ?')->execute([(int) $admin['id']]);
        recordAdminSession($pdo, $admin);
        Security::auditLog($pdo, (int) $admin['id'], 'admin_login', 'admin', (string) $admin['username']);
        apiOk([
            'id' => (int) $admin['id'],
            'username' => (string) $admin['username'],
            'email' => (string) $admin['email'],
            'role' => (string) $admin['role'],
            'lastLoginAt' => (string) ($admin['last_login_at'] ?? ''),
            'createdAt' => (string) $admin['created_at'],
        ]);
    }
    if ($method === 'DELETE') {
        $adminId = (int) ($_SESSION['admin_id'] ?? 0);
        if ($adminId > 0) {
            Security::auditLog($pdo, $adminId, 'admin_logout', 'admin', (string) ($_SESSION['admin_username'] ?? ''));
        }
        removeAdminSessionRow($pdo);
        $_SESSION = [];
        session_destroy();
        apiOk(['ok' => true]);
    }
    apiFail('متد مجاز نیست.', 405);
}

/* All remaining routes require a logged-in admin */
$admin = requireAdmin($pdo);
$adminId = (int) $admin['id'];
$isSuper = ($admin['role'] === 'super_admin');
if ($isMutation) {
    requireCsrf();
}

/* ------------------------------------------------------------------ */
/* Dashboard                                                            */
/* ------------------------------------------------------------------ */

if ($section === 'dashboard' && $method === 'GET') {
    $totalUsers = (int) $pdo->query('SELECT COUNT(*) FROM users')->fetchColumn();
    $todayUsers = (int) $pdo->query('SELECT COUNT(*) FROM users WHERE created_at >= CURDATE()')->fetchColumn();

    $splitStmt = $pdo->query(
        'SELECT
            COALESCE(SUM(CASE WHEN ' . userActiveSubExistsSql('paid') . ' THEN 1 ELSE 0 END), 0) vip,
            COALESCE(SUM(CASE WHEN ' . userActiveSubExistsSql('trial') . ' THEN 1 ELSE 0 END), 0) trial
         FROM users'
    );
    $split = $splitStmt->fetch() ?: ['vip' => 0, 'trial' => 0];
    $activeVip = (int) $split['vip'];
    $activeTrials = (int) $split['trial'];

    $revStmt = $pdo->query(
        "SELECT
            COALESCE(SUM(CASE WHEN verification_status = 'verified_active' THEN amount_toman ELSE 0 END), 0) total_rev,
            COALESCE(SUM(CASE WHEN verification_status = 'verified_active' AND created_at >= DATE_SUB(UTC_TIMESTAMP(), INTERVAL 30 DAY) THEN amount_toman ELSE 0 END), 0) rev30,
            COALESCE(SUM(CASE WHEN verification_status = 'verified_active' THEN 1 ELSE 0 END), 0) verified_active
         FROM bazaar_purchases"
    );
    $rev = $revStmt->fetch() ?: ['total_rev' => 0, 'rev30' => 0, 'verified_active' => 0];

    $marketSplit = ['bazaar' => 0, 'myket' => 0, 'direct' => 0];
    $mStmt = $pdo->query("SELECT app_market, COUNT(*) c FROM users GROUP BY app_market");
    foreach ($mStmt->fetchAll() as $row) {
        $mk = (string) $row['app_market'];
        if (array_key_exists($mk, $marketSplit)) {
            $marketSplit[$mk] = (int) $row['c'];
        }
    }

    $pendingReports = (int) $pdo->query("SELECT COUNT(*) FROM spam_reports WHERE status = 'pending'")->fetchColumn();
    $pendingRules = (int) $pdo->query("SELECT COUNT(*) FROM spam_rules WHERE COALESCE(status, 'pending') = 'pending'")->fetchColumn();
    $pendingSpam = $pendingReports + $pendingRules;
    $activeRules = (int) $pdo->query("SELECT COUNT(*) FROM spam_rules WHERE is_active = 1 AND COALESCE(status, 'approved') = 'approved'")->fetchColumn();
    $activeNotifs = (int) $pdo->query('SELECT COUNT(*) FROM app_notifications WHERE is_active = 1')->fetchColumn();
    $blocklistVersion = (int) Database::getSetting($pdo, 'blocklist_version', '1');
    $trialDays = (int) Database::getSetting($pdo, 'welcome_trial_days', '7');
    $bazaarReady = BazaarClient::isConfigured($pdo);
    $myketReady = MyketClient::isConfigured($pdo);

    $usersByDay = [];
    $uStmt = $pdo->query("SELECT DATE(created_at) d, COUNT(*) c FROM users WHERE created_at >= DATE_SUB(UTC_TIMESTAMP(), INTERVAL 6 DAY) GROUP BY DATE(created_at)");
    foreach ($uStmt->fetchAll() as $row) {
        $usersByDay[(string) $row['d']] = (int) $row['c'];
    }
    $purchasesByDay = [];
    $pStmt = $pdo->query("SELECT DATE(created_at) d, COUNT(*) c FROM bazaar_purchases WHERE created_at >= DATE_SUB(UTC_TIMESTAMP(), INTERVAL 6 DAY) GROUP BY DATE(created_at)");
    foreach ($pStmt->fetchAll() as $row) {
        $purchasesByDay[(string) $row['d']] = (int) $row['c'];
    }
    $chart = [];
    $dayNames = ['یکشنبه', 'دوشنبه', 'سه‌شنبه', 'چهارشنبه', 'پنجشنبه', 'جمعه', 'شنبه'];
    for ($i = 6; $i >= 0; $i--) {
        $ts = time() - ($i * 86400);
        $dateKey = gmdate('Y-m-d', $ts);
        $chart[] = [
            'date' => $dateKey,
            'label' => $dayNames[(int) gmdate('w', $ts)],
            'users' => $usersByDay[$dateKey] ?? 0,
            'purchases' => $purchasesByDay[$dateKey] ?? 0,
        ];
    }

    $recentUsers = [];
    $ruStmt = $pdo->query('SELECT id, full_name, phone, auth_provider, app_market, created_at FROM users ORDER BY id DESC LIMIT 6');
    foreach ($ruStmt->fetchAll() as $u) {
        $recentUsers[] = [
            'id' => (int) $u['id'],
            'fullName' => (string) ($u['full_name'] ?: ''),
            'phone' => (string) ($u['phone'] ?: ''),
            'authProvider' => (string) $u['auth_provider'],
            'appMarket' => (string) $u['app_market'],
            'createdAt' => (string) $u['created_at'],
        ];
    }

    $recentPurchases = [];
    $rpStmt = $pdo->query(
        'SELECT p.id, p.app_market, p.bazaar_sku, p.amount_toman, p.verification_status, p.created_at, u.full_name, u.phone
         FROM bazaar_purchases p LEFT JOIN users u ON u.id = p.user_id ORDER BY p.id DESC LIMIT 5'
    );
    foreach ($rpStmt->fetchAll() as $r) {
        $recentPurchases[] = [
            'id' => (int) $r['id'],
            'appMarket' => (string) ($r['app_market'] ?: 'bazaar'),
            'bazaarSku' => (string) $r['bazaar_sku'],
            'amountToman' => (int) $r['amount_toman'],
            'verificationStatus' => (string) $r['verification_status'],
            'createdAt' => (string) $r['created_at'],
            'userName' => (string) ($r['full_name'] ?: ''),
            'userPhone' => (string) ($r['phone'] ?: ''),
        ];
    }

    $pendingList = [];
    $psStmt = $pdo->query("SELECT id, sender, report_count, last_reported_at FROM spam_reports WHERE status = 'pending' ORDER BY report_count DESC, id DESC LIMIT 5");
    foreach ($psStmt->fetchAll() as $r) {
        $pendingList[] = [
            'id' => (int) $r['id'],
            'sender' => (string) $r['sender'],
            'reportCount' => (int) $r['report_count'],
            'lastReportedAt' => (string) ($r['last_reported_at'] ?: ''),
        ];
    }

    $freeUsers = max(0, $totalUsers - $activeVip - $activeTrials);
    apiOk([
        'stats' => [
            'totalUsers' => $totalUsers,
            'todayUsers' => $todayUsers,
            'activeVip' => $activeVip,
            'activeTrials' => $activeTrials,
            'revenue30Days' => (int) $rev['rev30'],
            'revenueTotal' => (int) $rev['total_rev'],
            'verifiedPurchases' => (int) $rev['verified_active'],
            'pendingSpam' => $pendingSpam,
            'pendingReports' => $pendingReports,
            'pendingRules' => $pendingRules,
            'activeRules' => $activeRules,
            'activeNotifs' => $activeNotifs,
            'vipConversion' => $totalUsers > 0 ? round(($activeVip / $totalUsers) * 100, 1) : 0.0,
            'marketSplit' => $marketSplit,
            'userSplit' => ['vip' => $activeVip, 'trial' => $activeTrials, 'free' => $freeUsers],
            'blocklistVersion' => $blocklistVersion,
            'trialDays' => $trialDays,
            'bazaarReady' => $bazaarReady,
            'myketReady' => $myketReady,
        ],
        'chart' => $chart,
        'recentUsers' => $recentUsers,
        'recentPurchases' => $recentPurchases,
        'pendingSpam' => $pendingList,
    ]);
}

/* ------------------------------------------------------------------ */
/* Users                                                               */
/* ------------------------------------------------------------------ */

if ($section === 'users') {
    if ($method === 'GET' && $sub === '') {
        $tab = qp('tab', 'all');
        $market = qp('market', '');
        $q = qp('q', '');
        [$page, $perPage, $offset] = paginationParams(20);

        $where = [];
        $params = [];
        if ($tab === 'vip') {
            $where[] = userActiveSubExistsSql('paid');
        } elseif ($tab === 'trial') {
            $where[] = userActiveSubExistsSql('trial');
        } elseif ($tab === 'free') {
            $where[] = 'NOT ' . userActiveSubExistsSql('');
        } elseif ($tab === 'guest') {
            $where[] = 'is_guest = 1';
        } elseif ($tab === 'banned') {
            $where[] = "status = 'banned'";
        }
        if ($market !== '') {
            $where[] = 'app_market = ?';
            $params[] = $market;
        }
        if ($q !== '') {
            $where[] = '(full_name LIKE ? OR phone LIKE ? OR email LIKE ? OR guest_code LIKE ?)';
            $like = likeEscape($q);
            array_push($params, $like, $like, $like, $like);
        }
        $whereSql = $where ? (' WHERE ' . implode(' AND ', $where)) : '';

        $countStmt = $pdo->prepare("SELECT COUNT(*) FROM users{$whereSql}");
        $countStmt->execute($params);
        $total = (int) $countStmt->fetchColumn();

        $statsStmt = $pdo->query(
            "SELECT COUNT(*) total,
                COALESCE(SUM(CASE WHEN status = 'banned' THEN 1 ELSE 0 END), 0) banned,
                COALESCE(SUM(CASE WHEN is_guest = 1 THEN 1 ELSE 0 END), 0) guests,
                COALESCE(SUM(CASE WHEN " . userActiveSubExistsSql('paid') . " THEN 1 ELSE 0 END), 0) vip,
                COALESCE(SUM(CASE WHEN " . userActiveSubExistsSql('trial') . " THEN 1 ELSE 0 END), 0) trial
             FROM users"
        );
        $st = $statsStmt->fetch();
        $totalAll = (int) $st['total'];
        $vipN = (int) $st['vip'];
        $trialN = (int) $st['trial'];

        $listStmt = $pdo->prepare(
            "SELECT users.*,
                (SELECT COUNT(*) FROM user_devices d WHERE d.user_id = users.id) devices_count,
                (SELECT COUNT(*) FROM user_devices d WHERE d.user_id = users.id AND d.is_revoked = 1) revoked_devices_count,
                (SELECT COUNT(*) FROM user_devices d WHERE d.user_id = users.id AND d.is_revoked = 0) active_devices_count
             FROM users{$whereSql} ORDER BY users.id DESC LIMIT {$perPage} OFFSET {$offset}"
        );
        $listStmt->execute($params);
        $rows = $listStmt->fetchAll();
        $ids = array_map(static fn (array $r): int => (int) $r['id'], $rows);
        $subs = subscriptionKindsFor($pdo, $ids);
        $users = [];
        foreach ($rows as $u) {
            $users[] = userRowForApi(
                $u,
                $subs[(int) $u['id']] ?? null,
                (int) $u['devices_count'],
                (int) ($u['revoked_devices_count'] ?? 0),
                (int) ($u['active_devices_count'] ?? 0)
            );
        }

        apiOk([
            'users' => $users,
            'total' => $total,
            'page' => $page,
            'pageSize' => $perPage,
            'totalPages' => max(1, (int) ceil($total / $perPage)),
            'tabStats' => [
                'all' => $totalAll,
                'vip' => $vipN,
                'trial' => $trialN,
                'free' => max(0, $totalAll - $vipN - $trialN),
                'guest' => (int) $st['guests'],
                'banned' => (int) $st['banned'],
            ],
        ]);
    }

    if ($method === 'POST' && $sub === '') {
        $fullName = mb_substr(bStr($body, 'fullName'), 0, 120);
        $phone = Security::normalizeIranPhone(bStr($body, 'phone'));
        $appMarket = bStr($body, 'appMarket', 'bazaar');
        if (!in_array($appMarket, ['bazaar', 'myket', 'direct'], true)) {
            $appMarket = 'bazaar';
        }
        if ($fullName === '') {
            apiFail('نام کامل الزامی است.');
        }
        if (bStr($body, 'phone') !== '' && $phone === '') {
            apiFail('شماره موبایل معتبر نیست (فرمت ۰۹xxxxxxxxx).');
        }
        if ($phone !== '') {
            $chk = $pdo->prepare('SELECT id FROM users WHERE phone = ? LIMIT 1');
            $chk->execute([$phone]);
            if ($chk->fetchColumn()) {
                apiFail('این شماره موبایل قبلاً ثبت شده است.');
            }
        }
        // رمز عبور اختیاری: با شماره موبایل، کاربر می‌تواند از اپ با «ورود» وارد شود
        $password = (string) ($body['password'] ?? '');
        if ($phone !== '' && $password !== '' && (mb_strlen($password, 'UTF-8') < 6 || strlen($password) > 128)) {
            apiFail('رمز عبور باید حداقل ۶ کاراکتر باشد.');
        }
        if ($phone === '' && $password !== '') {
            apiFail('برای تعیین رمز عبور، شماره موبایل الزامی است (ورود با شماره و رمز انجام می‌شود).');
        }
        $email = Security::normalizeEmail(bStr($body, 'email'));
        if (bStr($body, 'email') !== '' && $email === '') {
            apiFail('ایمیل معتبر نیست.');
        }
        if ($email !== '') {
            $chkEmail = $pdo->prepare('SELECT id FROM users WHERE email = ? LIMIT 1');
            $chkEmail->execute([$email]);
            if ($chkEmail->fetchColumn()) {
                apiFail('این ایمیل قبلاً ثبت شده است.');
            }
        }
        if ($password !== '') {
            $pdo->prepare(
                "INSERT INTO users (full_name, phone, email, app_market, auth_provider, is_guest, guest_code, status, password_hash, password_set_at) VALUES (?, ?, ?, ?, ?, ?, ?, 'active', ?, UTC_TIMESTAMP())"
            )->execute([$fullName, $phone, ($email !== '' ? $email : null), $appMarket, 'phone', 0, generateUniqueGuestCode($pdo), Security::hashPassword($password)]);
        } else {
            $pdo->prepare(
                "INSERT INTO users (full_name, phone, email, app_market, auth_provider, is_guest, guest_code, status) VALUES (?, ?, ?, ?, ?, ?, ?, 'active')"
            )->execute([$fullName, ($phone !== '' ? $phone : null), ($email !== '' ? $email : null), $appMarket, ($phone !== '' ? 'phone' : 'guest'), ($phone !== '' ? 0 : 1), generateUniqueGuestCode($pdo)]);
        }
        $newId = (int) $pdo->lastInsertId();
        Security::auditLog($pdo, $adminId, 'create_user', 'user', (string) $newId, $fullName);
        apiOk(['id' => $newId]);
    }

    if ($method === 'PATCH' && $sub === '') {
        $action = bStr($body, 'action');
        $ids = idsFromBody($body);
        if (!$ids) {
            apiFail('هیچ کاربری انتخاب نشده است.');
        }
        $ph = implode(',', array_fill(0, count($ids), '?'));
        switch ($action) {
            case 'ban':
                $reason = mb_substr(bStr($body, 'reason'), 0, 255) ?: 'مسدودسازی از پنل مدیریت';
                $pdo->prepare("UPDATE users SET status = 'banned', ban_reason = ? WHERE id IN ({$ph})")->execute(array_merge([$reason], $ids));
                $pdo->prepare("UPDATE user_tokens SET revoked_at = UTC_TIMESTAMP() WHERE user_id IN ({$ph}) AND revoked_at IS NULL")->execute($ids);
                break;
            case 'unban':
                $pdo->prepare("UPDATE users SET status = 'active', ban_reason = '' WHERE id IN ({$ph})")->execute($ids);
                break;
            case 'grant_vip':
                $days = bInt($body, 'days', 30);
                if ($days < 1 || $days > 3650) {
                    apiFail('مدت اشتراک باید بین ۱ تا ۳۶۵۰ روز باشد.');
                }
                $ins = $pdo->prepare(
                    "INSERT INTO subscriptions (user_id, plan_code, source, status, starts_at, expires_at, note)
                     VALUES (?, 'admin_vip', 'admin_grant', 'active', UTC_TIMESTAMP(), DATE_ADD(UTC_TIMESTAMP(), INTERVAL ? DAY), 'اعطای VIP از پنل مدیریت')"
                );
                foreach ($ids as $uid) {
                    $ins->execute([$uid, $days]);
                }
                break;
            case 'adjust_days':
                // افزایش یا کاهش روزهای اشتراک فعال کاربر (مثلاً +۵ یا -۳ روز)
                $delta = bInt($body, 'days', 0);
                if ($delta === 0 || abs($delta) > 3650) {
                    apiFail('تعداد روز باید بین ۱ تا ۳۶۵۰ (مثبت یا منفی) باشد.');
                }
                $note = mb_substr(bStr($body, 'note'), 0, 190);
                $results = [];
                $failed = [];
                $adjIns = null;
                foreach ($ids as $uid) {
                    $res = EntitlementService::adjustUserSubscriptionDays($pdo, (int) $uid, $delta, $note);
                    if (!empty($res['ok'])) {
                        $results[] = [
                            'userId' => (int) $uid,
                            'expiresAt' => (string) ($res['expires_at'] ?? ($res['subtracted_days'] ?? '')),
                        ];
                        // ثبت در سابقه تغییرات تا یادداشت مدیر بعداً در پروفایل کاربر دیده شود
                        try {
                            if ($adjIns === null) {
                                $adjIns = $pdo->prepare('INSERT INTO subscription_adjustments (user_id, admin_id, delta_days, note) VALUES (?, ?, ?, ?)');
                            }
                            $adjIns->execute([(int) $uid, $adminId, $delta, $note]);
                        } catch (Throwable) {
                            // جدول هنوز ساخته نشده باشد، ثبت نباید عملیات اصلی را بشکند
                        }
                    } else {
                        $failed[] = ['userId' => (int) $uid, 'message' => (string) ($res['message'] ?? 'خطا در تغییر روزهای اشتراک.')];
                    }
                }
                Security::auditLog($pdo, $adminId, 'adjust_sub_days', 'user', implode(',', $ids), ($delta > 0 ? '+' : '') . $delta . ' روز');
                apiOk([
                    'updated' => count($results),
                    'deltaDays' => $delta,
                    'results' => $results,
                    'failed' => $failed,
                ]);
            case 'revoke_devices':
                $pdo->prepare("UPDATE user_devices SET is_revoked = 1 WHERE user_id IN ({$ph})")->execute($ids);
                $pdo->prepare("UPDATE user_tokens SET revoked_at = UTC_TIMESTAMP() WHERE user_id IN ({$ph}) AND revoked_at IS NULL")->execute($ids);
                break;
            case 'delete':
                foreach ($ids as $uid) {
                    deleteUserData($pdo, $uid);
                }
                break;
            default:
                apiFail('عملیات نامعتبر است.');
        }
        Security::auditLog($pdo, $adminId, 'bulk_user_' . $action, 'user', implode(',', $ids));
        apiOk(['updated' => count($ids)]);
    }

    if ($sub !== '' && ctype_digit($sub)) {
        $userId = (int) $sub;
        if ($method === 'GET') {
            $stmt = $pdo->prepare(
                'SELECT users.*,
                    (SELECT COUNT(*) FROM user_devices d WHERE d.user_id = users.id) devices_count,
                    (SELECT COUNT(*) FROM user_devices d WHERE d.user_id = users.id AND d.is_revoked = 1) revoked_devices_count,
                    (SELECT COUNT(*) FROM user_devices d WHERE d.user_id = users.id AND d.is_revoked = 0) active_devices_count
                 FROM users WHERE id = ? LIMIT 1'
            );
            $stmt->execute([$userId]);
            $u = $stmt->fetch();
            if (!$u) {
                apiFail('کاربر یافت نشد.', 404);
            }
            $subs = subscriptionKindsFor($pdo, [$userId]);
            $devicesStmt = $pdo->prepare('SELECT id, device_name, app_version, app_market, is_revoked, last_seen_at, created_at FROM user_devices WHERE user_id = ? ORDER BY id DESC LIMIT 20');
            $devicesStmt->execute([$userId]);
            $devices = [];
            foreach ($devicesStmt->fetchAll() as $d) {
                $devices[] = [
                    'id' => (int) $d['id'],
                    'deviceName' => (string) ($d['device_name'] ?: 'دستگاه بدون نام'),
                    'appVersion' => (string) ($d['app_version'] ?: ''),
                    'appMarket' => (string) $d['app_market'],
                    'isRevoked' => (int) $d['is_revoked'] === 1,
                    'lastSeenAt' => (string) ($d['last_seen_at'] ?: ''),
                ];
            }
            // اشتراک‌ها: مستقیم به حساب کاربر + اشتراک‌های وصل به دستگاه‌های او
            // (خرید مهمان بدون ثبت‌نام، user_id = NULL و فقط device_hash دارد)
            $deviceOwners = userDeviceHashesFor($pdo, [$userId]);
            $userHashes = array_keys($deviceOwners);
            $subsWhere = ['user_id = ?'];
            $subsParams = [$userId];
            if ($userHashes) {
                $dph = implode(',', array_fill(0, count($userHashes), '?'));
                $subsWhere[] = "device_hash IN ({$dph})";
                $subsParams = array_merge($subsParams, $userHashes);
            }
            $subsListStmt = $pdo->prepare(
                'SELECT id, user_id, device_hash, plan_code, source, app_market, status, starts_at, expires_at, COALESCE(note, \'\') AS note FROM subscriptions WHERE ('
                . implode(' OR ', $subsWhere) . ') ORDER BY id DESC LIMIT 20'
            );
            $subsListStmt->execute($subsParams);
            $subsList = [];
            foreach ($subsListStmt->fetchAll() as $s) {
                $displaySubSource = ((string) $s['source'] === 'bazaar' && strtolower(trim((string) ($s['app_market'] ?? ''))) === 'myket')
                    ? 'myket'
                    : (string) $s['source'];
                $subsList[] = [
                    'id' => (int) $s['id'],
                    'planCode' => (string) $s['plan_code'],
                    'source' => $displaySubSource,
                    'appMarket' => (string) ($s['app_market'] ?: 'bazaar'),
                    'status' => (string) $s['status'],
                    'startsAt' => (string) ($s['starts_at'] ?? ''),
                    'expiresAt' => (string) ($s['expires_at'] ?? ''),
                    'note' => (string) ($s['note'] ?? ''),
                    'viaDevice' => !((int) ($s['user_id'] ?? 0) === $userId),
                ];
            }
            // سابقه تغییر روزهای اشتراک توسط مدیر (با یادداشت) — برای پاسخ به «این اشتراک را چرا دادم؟»
            $adjustments = [];
            try {
                $adjStmt = $pdo->prepare(
                    'SELECT a.id, a.delta_days, a.note, a.created_at, COALESCE(ad.username, "پنل") AS admin_username
                     FROM subscription_adjustments a LEFT JOIN admins ad ON ad.id = a.admin_id
                     WHERE a.user_id = ? ORDER BY a.id DESC LIMIT 20'
                );
                $adjStmt->execute([$userId]);
                foreach ($adjStmt->fetchAll() as $a) {
                    $adjustments[] = [
                        'id' => (int) $a['id'],
                        'deltaDays' => (int) $a['delta_days'],
                        'note' => (string) ($a['note'] ?? ''),
                        'adminUsername' => (string) $a['admin_username'],
                        'createdAt' => (string) $a['created_at'],
                    ];
                }
            } catch (Throwable) {
                $adjustments = [];
            }
            // خریدها: مستقیم به حساب + خریدهای ثبت‌شده روی دستگاه‌های کاربر
            $purWhere = ['user_id = ?'];
            $purParams = [$userId];
            if ($userHashes) {
                $dph = implode(',', array_fill(0, count($userHashes), '?'));
                $purWhere[] = "device_hash IN ({$dph})";
                $purParams = array_merge($purParams, $userHashes);
            }
            $purStmt = $pdo->prepare(
                'SELECT id, user_id, device_hash, app_market, bazaar_sku, amount_toman, verification_status, created_at FROM bazaar_purchases WHERE ('
                . implode(' OR ', $purWhere) . ') ORDER BY id DESC LIMIT 20'
            );
            $purStmt->execute($purParams);
            $purchases = [];
            foreach ($purStmt->fetchAll() as $p) {
                $purchases[] = [
                    'id' => (int) $p['id'],
                    'appMarket' => (string) ($p['app_market'] ?: 'bazaar'),
                    'bazaarSku' => (string) $p['bazaar_sku'],
                    'amountToman' => (int) $p['amount_toman'],
                    'verificationStatus' => (string) $p['verification_status'],
                    'createdAt' => (string) $p['created_at'],
                    'viaDevice' => !((int) ($p['user_id'] ?? 0) === $userId),
                ];
            }
            apiOk([
                'user' => userRowForApi(
                    $u,
                    $subs[$userId] ?? null,
                    (int) $u['devices_count'],
                    (int) ($u['revoked_devices_count'] ?? 0),
                    (int) ($u['active_devices_count'] ?? 0)
                ),
                'devices' => $devices,
                'subscriptions' => $subsList,
                'adjustments' => $adjustments,
                'purchases' => $purchases,
            ]);
        }
        if ($method === 'PATCH') {
            $stmt = $pdo->prepare('SELECT id FROM users WHERE id = ? LIMIT 1');
            $stmt->execute([$userId]);
            if (!$stmt->fetchColumn()) {
                apiFail('کاربر یافت نشد.', 404);
            }
            $fullName = bStr($body, 'fullName');
            if ($fullName !== '') {
                $pdo->prepare('UPDATE users SET full_name = ? WHERE id = ?')->execute([mb_substr($fullName, 0, 120), $userId]);
            }
            $phone = bStr($body, 'phone');
            if ($phone !== '') {
                $norm = Security::normalizeIranPhone($phone);
                if ($norm === '') {
                    apiFail('شماره موبایل معتبر نیست.');
                }
                $chk = $pdo->prepare('SELECT id FROM users WHERE phone = ? AND id <> ? LIMIT 1');
                $chk->execute([$norm, $userId]);
                if ($chk->fetchColumn()) {
                    apiFail('این شماره موبایل برای کاربر دیگری ثبت شده است.');
                }
                $pdo->prepare('UPDATE users SET phone = ? WHERE id = ?')->execute([$norm, $userId]);
            }
            $market = bStr($body, 'appMarket');
            if (in_array($market, ['bazaar', 'myket', 'direct'], true)) {
                $pdo->prepare('UPDATE users SET app_market = ? WHERE id = ?')->execute([$market, $userId]);
            }
            $status = bStr($body, 'status');
            if ($status === 'active' || $status === 'banned') {
                $reason = mb_substr(bStr($body, 'banReason'), 0, 255);
                $pdo->prepare('UPDATE users SET status = ?, ban_reason = ? WHERE id = ?')->execute([$status, ($status === 'banned' ? ($reason ?: 'مسدودسازی از پنل مدیریت') : ''), $userId]);
                if ($status === 'banned') {
                    $pdo->prepare('UPDATE user_tokens SET revoked_at = UTC_TIMESTAMP() WHERE user_id = ? AND revoked_at IS NULL')->execute([$userId]);
                }
            }
            Security::auditLog($pdo, $adminId, 'update_user', 'user', (string) $userId);
            apiOk(['ok' => true]);
        }
        if ($method === 'DELETE') {
            deleteUserData($pdo, $userId);
            Security::auditLog($pdo, $adminId, 'delete_user', 'user', (string) $userId);
            apiOk(['ok' => true]);
        }
    }
    apiFail('درخواست نامعتبر است.', 404);
}

/* ------------------------------------------------------------------ */
/* Plans + Bazaar credentials                                          */
/* ------------------------------------------------------------------ */

if ($section === 'plans') {
    if (!$isSuper && in_array($method, ['GET', 'POST', 'PUT', 'PATCH', 'DELETE'], true)) {
        requireSuperAdmin($admin);
    }
    if ($method === 'GET') {
        $rows = $pdo->query(
            "SELECT p.*, (SELECT COUNT(*) FROM subscriptions s WHERE s.plan_code = p.code AND s.status = 'active' AND s.expires_at > UTC_TIMESTAMP()) subscribers_count
             FROM subscription_plans p ORDER BY p.sort_order, p.id"
        )->fetchAll();
        $plans = array_map('mapPlanRow', $rows);
        $bazaarKeys = [
            'bazaar_pishkhan_secret' => ['key' => 'pishkhanSecret', 'env' => 'BAZAAR_PISHKHAN_API_SECRET', 'cred' => true],
            'bazaar_client_id' => ['key' => 'clientId', 'env' => 'BAZAAR_CLIENT_ID', 'cred' => true],
            'bazaar_client_secret' => ['key' => 'clientSecret', 'env' => 'BAZAAR_CLIENT_SECRET', 'cred' => true],
            'bazaar_refresh_token' => ['key' => 'refreshToken', 'env' => 'BAZAAR_REFRESH_TOKEN', 'cred' => true],
            'bazaar_dev_redirect_uri' => ['key' => 'redirectUrl', 'env' => null, 'cred' => false],
            'bazaar_package_name' => ['key' => 'packageName', 'env' => 'BAZAAR_PACKAGE_NAME', 'cred' => false],
            'bazaar_dynamic_discount_key' => ['key' => 'dynamicDiscountKey', 'env' => null, 'cred' => true],
        ];
        $bazaar = [];
        foreach ($bazaarKeys as $setting => $meta) {
            $rawVal = (string) Database::getSetting($pdo, $setting, $meta['env'] !== null ? Env::get($meta['env'], '') : '');
            $val = $meta['cred'] ? BazaarClient::sanitizeCredential($rawVal) : trim($rawVal);
            $bazaar[$meta['key']] = $val;
        }
        if ($bazaar['packageName'] === '') {
            $bazaar['packageName'] = Env::get('BAZAAR_PACKAGE_NAME', 'com.AMessage.apktak');
        }
        $bazaar['redirectUrl'] = BazaarClient::normalizeRedirectUri($bazaar['redirectUrl']);
        // آمادهٔ کار: یا توکن پیشخان (روش جدید رسمی) یا کلیدهای کامل OAuth (روش قدیمی)
        $bazaar['configured'] = ($bazaar['pishkhanSecret'] !== '') ||
            ($bazaar['clientId'] !== '' && $bazaar['clientSecret'] !== '' && $bazaar['refreshToken'] !== '');
        $myket = [
            'accessToken' => MyketClient::getAccessToken($pdo),
            'packageName' => MyketClient::resolvePackageName($pdo),
            'configured' => MyketClient::isConfigured($pdo),
        ];
        apiOk(['plans' => $plans, 'bazaar' => $bazaar, 'myket' => $myket]);
    }
    if ($method === 'PUT') {
        if (isset($body['bazaar']) && is_array($body['bazaar'])) {
            $bz = $body['bazaar'];
            $credKeys = ['pishkhanSecret', 'clientId', 'clientSecret', 'refreshToken', 'dynamicDiscountKey'];
            $map = [
                'pishkhanSecret' => 'bazaar_pishkhan_secret',
                'clientId' => 'bazaar_client_id',
                'clientSecret' => 'bazaar_client_secret',
                'refreshToken' => 'bazaar_refresh_token',
                'redirectUrl' => 'bazaar_dev_redirect_uri',
                'packageName' => 'bazaar_package_name',
                'dynamicDiscountKey' => 'bazaar_dynamic_discount_key',
            ];
            foreach ($map as $key => $setting) {
                if (array_key_exists($key, $bz)) {
                    $raw = (string) $bz[$key];
                    if (in_array($key, $credKeys, true)) {
                        $val = BazaarClient::sanitizeCredential($raw);
                    } elseif ($key === 'redirectUrl') {
                        $val = trim($raw) !== '' ? BazaarClient::normalizeRedirectUri($raw) : '';
                    } else {
                        $val = trim($raw);
                    }
                    Database::setSetting($pdo, $setting, mb_substr($val, 0, 500));
                }
            }
            Database::setSetting($pdo, 'bazaar_access_token', '');
            Security::auditLog($pdo, $adminId, 'save_bazaar_config', 'settings', 'bazaar');
        }
        if (isset($body['plans']) && is_array($body['plans'])) {
            foreach ($body['plans'] as $p) {
                if (!is_array($p) || empty($p['code'])) {
                    continue;
                }
                $base = max(0, (int) ($p['basePriceToman'] ?? 0));
                $disc = max(0, min(100, (int) ($p['discountPercent'] ?? 0)));
                $features = (isset($p['features']) && is_array($p['features'])) ? array_values(array_map('strval', $p['features'])) : [];
                $pdo->prepare(
                    'UPDATE subscription_plans SET title_fa = ?, subtitle_fa = ?, duration_days = ?, bazaar_sku = ?,
                        base_price_toman = ?, discount_percent = ?, final_price_toman = ?, badge_text = ?,
                        features_json = ?, target_market = ?, is_featured = ?, is_active = ?, sort_order = ?, updated_at = UTC_TIMESTAMP()
                     WHERE code = ?'
                )->execute([
                    mb_substr((string) ($p['titleFa'] ?? ''), 0, 120),
                    mb_substr((string) ($p['subtitleFa'] ?? ''), 0, 190),
                    max(1, (int) ($p['durationDays'] ?? 30)),
                    mb_substr((string) ($p['bazaarSku'] ?? ''), 0, 96),
                    $base,
                    $disc,
                    (int) round($base * (100 - $disc) / 100),
                    mb_substr((string) ($p['badgeText'] ?? ''), 0, 64),
                    json_encode($features, JSON_UNESCAPED_UNICODE) ?: '[]',
                    in_array(($p['targetMarket'] ?? 'all'), ['all', 'bazaar', 'myket', 'direct'], true) ? (string) ($p['targetMarket'] ?? 'all') : 'all',
                    !empty($p['isFeatured']) ? 1 : 0,
                    !empty($p['isActive']) ? 1 : 0,
                    (int) ($p['sortOrder'] ?? 0),
                    (string) $p['code'],
                ]);
            }
            Security::auditLog($pdo, $adminId, 'save_all_plans', 'plans', 'bulk');
        }
        apiOk(['ok' => true]);
    }
    if ($method === 'POST') {
        $code = strtolower(bStr($body, 'code'));
        if (!preg_match('/^[a-z0-9_-]{2,32}$/', $code)) {
            apiFail('کد پلن فقط می‌تواند شامل حروف کوچک لاتین، عدد، خط تیره و زیرخط باشد (۲ تا ۳۲ کاراکتر).');
        }
        $chk = $pdo->prepare('SELECT id FROM subscription_plans WHERE code = ? LIMIT 1');
        $chk->execute([$code]);
        if ($chk->fetchColumn()) {
            apiFail('این کد پلن قبلاً ثبت شده است.');
        }
        $base = max(0, bInt($body, 'basePriceToman'));
        $disc = max(0, min(100, bInt($body, 'discountPercent')));
        $targetMarket = in_array(bStr($body, 'targetMarket', 'all'), ['all', 'bazaar', 'myket', 'direct'], true)
            ? bStr($body, 'targetMarket', 'all')
            : 'all';
        $pdo->prepare(
            "INSERT INTO subscription_plans (code, title_fa, subtitle_fa, duration_days, bazaar_sku, base_price_toman, discount_percent, final_price_toman, badge_text, features_json, target_market, is_featured, is_active, sort_order)
             VALUES (?, ?, '', ?, ?, ?, ?, ?, '', '[]', ?, 0, 1, 99)"
        )->execute([
            $code,
            mb_substr(bStr($body, 'titleFa'), 0, 120) ?: $code,
            max(1, bInt($body, 'durationDays', 30)),
            mb_substr(bStr($body, 'bazaarSku'), 0, 96),
            $base,
            $disc,
            (int) round($base * (100 - $disc) / 100),
            $targetMarket,
        ]);
        Security::auditLog($pdo, $adminId, 'create_plan', 'plan', $code);
        apiOk(['id' => (int) $pdo->lastInsertId()]);
    }
    if ($method === 'PATCH') {
        $ids = idsFromBody($body);
        if (!$ids) {
            apiFail('پلنی انتخاب نشده است.');
        }
        $active = !empty($body['isActive']) ? 1 : 0;
        $ph = implode(',', array_fill(0, count($ids), '?'));
        $pdo->prepare("UPDATE subscription_plans SET is_active = ?, updated_at = UTC_TIMESTAMP() WHERE id IN ({$ph})")->execute(array_merge([$active], $ids));
        Security::auditLog($pdo, $adminId, 'bulk_toggle_plans', 'plans', implode(',', $ids));
        apiOk(['updated' => count($ids)]);
    }
    if ($method === 'DELETE') {
        $ids = idsFromBody($body);
        if (!$ids) {
            $single = (int) qp('id');
            if ($single > 0) {
                $ids = [$single];
            }
        }
        if (!$ids) {
            apiFail('پلنی انتخاب نشده است.');
        }
        $ph = implode(',', array_fill(0, count($ids), '?'));
        $pdo->prepare("DELETE FROM subscription_plans WHERE id IN ({$ph})")->execute($ids);
        Security::auditLog($pdo, $adminId, 'delete_plans', 'plans', implode(',', $ids));
        apiOk(['deleted' => count($ids)]);
    }
}

/* ------------------------------------------------------------------ */
/* Bazaar DevAPI — وضعیت، دریافت خودکار Refresh Token و تست اتصال        */
/* ------------------------------------------------------------------ */

if ($section === 'bazaar') {
    requireSuperAdmin($admin);
    if ($method === 'GET') {
        $defaultRedirect = BazaarClient::defaultDevRedirectUrl();
        $redirectUrl = BazaarClient::normalizeRedirectUri((string) Database::getSetting($pdo, 'bazaar_dev_redirect_uri', ''));
        $clientId = BazaarClient::sanitizeCredential((string) Database::getSetting($pdo, 'bazaar_client_id', Env::get('BAZAAR_CLIENT_ID', '')));
        apiOk([
            'status' => BazaarClient::getCredentialStatus($pdo),
            'redirectUrl' => $redirectUrl,
            'defaultRedirectUrl' => $defaultRedirect,
            'authorizeUrl' => ($clientId !== '') ? BazaarClient::buildDeveloperAuthorizeUrl($clientId, $redirectUrl) : '',
            'authorizeFinancialUrl' => ($clientId !== '') ? BazaarClient::buildDeveloperAuthorizeUrl($clientId, $redirectUrl, 'financial') : '',
            // روش توصیه‌شده رسمی (از آذر ۱۴۰۳): توکن پیشخان بدون انقضا — بدون OAuth
            'recommendedPishkhan' => true,
        ]);
    }
    if ($method === 'POST') {
        $action = bStr($body, 'action');
        if ($action === 'save_config') {
            if (array_key_exists('pishkhanSecret', $body)) {
                Database::setSetting($pdo, 'bazaar_pishkhan_secret', mb_substr(BazaarClient::sanitizeCredential((string) $body['pishkhanSecret']), 0, 500));
            }
            if (array_key_exists('packageName', $body)) {
                $pkg = trim((string) $body['packageName']);
                if ($pkg !== '') {
                    Database::setSetting($pdo, 'bazaar_package_name', mb_substr($pkg, 0, 160));
                }
            }
            if (array_key_exists('dynamicDiscountKey', $body)) {
                Database::setSetting($pdo, 'bazaar_dynamic_discount_key', mb_substr(BazaarClient::sanitizeCredential((string) $body['dynamicDiscountKey']), 0, 500));
            }
            Database::setSetting($pdo, 'bazaar_access_token', '');
            Security::auditLog($pdo, $adminId, 'save_bazaar_config', 'settings', 'bazaar');
            apiOk([
                'message' => 'تنظیمات کافه‌بازار ذخیره شد.',
                'status' => BazaarClient::getCredentialStatus($pdo),
            ]);
        }
        if ($action === 'save_oauth') {
            $clientId = array_key_exists('clientId', $body)
                ? BazaarClient::sanitizeCredential((string) $body['clientId'])
                : BazaarClient::sanitizeCredential((string) Database::getSetting($pdo, 'bazaar_client_id', Env::get('BAZAAR_CLIENT_ID', '')));
            $redirectUrl = array_key_exists('redirectUrl', $body)
                ? BazaarClient::normalizeRedirectUri((string) $body['redirectUrl'])
                : BazaarClient::normalizeRedirectUri((string) Database::getSetting($pdo, 'bazaar_dev_redirect_uri', ''));
            Database::setSetting($pdo, 'bazaar_client_id', mb_substr($clientId, 0, 500));
            if (array_key_exists('clientSecret', $body)) {
                $clientSecret = BazaarClient::sanitizeCredential((string) $body['clientSecret']);
                Database::setSetting($pdo, 'bazaar_client_secret', mb_substr($clientSecret, 0, 500));
            }
            Database::setSetting($pdo, 'bazaar_dev_redirect_uri', mb_substr($redirectUrl, 0, 500));
            Database::setSetting($pdo, 'bazaar_access_token', '');
            Security::auditLog($pdo, $adminId, 'save_bazaar_oauth', 'settings', 'bazaar');
            $defaultRedirect = BazaarClient::defaultDevRedirectUrl();
            apiOk([
                'message' => 'تنظیمات OAuth2 کافه‌بازار ذخیره شد.',
                'status' => BazaarClient::getCredentialStatus($pdo),
                'redirectUrl' => $redirectUrl,
                'defaultRedirectUrl' => $defaultRedirect,
                'authorizeUrl' => ($clientId !== '') ? BazaarClient::buildDeveloperAuthorizeUrl($clientId, $redirectUrl) : '',
                'authorizeFinancialUrl' => ($clientId !== '') ? BazaarClient::buildDeveloperAuthorizeUrl($clientId, $redirectUrl, 'financial') : '',
            ]);
        }
        if ($action === 'exchange_code') {
            $code = trim(bStr($body, 'code'));
            $redirectUrl = BazaarClient::normalizeRedirectUri(bStr($body, 'redirectUrl'));
            // اولویت با کلیدهای ارسالی از فرم (بدون نیاز به ذخیره قبلی)؛ فاصله‌ها و کاراکترهای نامرئی حذف می‌شوند
            $clientIdOverride = BazaarClient::sanitizeCredential(bStr($body, 'clientId'));
            $clientSecretOverride = BazaarClient::sanitizeCredential(bStr($body, 'clientSecret'));
            $res = BazaarClient::exchangeDeveloperAuthCode(
                $pdo,
                $code,
                $redirectUrl,
                $clientIdOverride !== '' ? $clientIdOverride : null,
                $clientSecretOverride !== '' ? $clientSecretOverride : null
            );
            // کلیدها و Redirect URI تاییدشده را هم ذخیره کن تا فرم اصلی همگام بماند
            if (!empty($res['ok'])) {
                if ($clientIdOverride !== '') {
                    Database::setSetting($pdo, 'bazaar_client_id', mb_substr($clientIdOverride, 0, 500));
                }
                if ($clientSecretOverride !== '') {
                    Database::setSetting($pdo, 'bazaar_client_secret', mb_substr($clientSecretOverride, 0, 500));
                }
                Database::setSetting($pdo, 'bazaar_dev_redirect_uri', mb_substr($redirectUrl, 0, 500));
            }
            Security::auditLog($pdo, $adminId, 'bazaar_exchange_code', 'settings', 'bazaar', $res['ok'] ? 'موفق' : ('ناموفق: ' . mb_substr((string) ($res['error'] ?? ''), 0, 120)));
            if (empty($res['ok'])) {
                $errCode = (string) ($res['error_code'] ?? '');
                $effectiveClientId = ($clientIdOverride !== '')
                    ? $clientIdOverride
                    : BazaarClient::sanitizeCredential((string) Database::getSetting($pdo, 'bazaar_client_id', Env::get('BAZAAR_CLIENT_ID', '')));
                $sentSummary = ' — مقادیر ارسالی: Client ID=' . ($effectiveClientId !== '' ? $effectiveClientId : '(خالی)') . '، Redirect URI=' . $redirectUrl;
                $extra = '';
                if ($errCode === 'invalid_client') {
                    $extra = ' چک‌لیست invalid_client: (۱) Client ID و Client Secret باید از «پیشخان بازار ← تنظیمات ← API توسعه‌دهندگان (کلاینت‌ها)» باشند نه «API پیشخان بازار» یا «ورود با بازار»؛ (۲) اگر خطای «کلاینت آی دی معتبر نیست» دیدید یعنی Client ID به این کلاینت در پیشخان تعلق ندارد یا اشتباه کپی شده؛ (۳) Client Secret کادر Secret همان کلاینتی است که ID آن را وارد کرده‌ید.';
                } elseif ($errCode === 'invalid_grant') {
                    $extra = ' چک‌لیست invalid_grant: (۱) کد تازه بگیرید (هر کد فقط چند دقیقه و یک‌بار مصرف است)؛ (۲) Redirect URI ارسالی باید عیناً (حتی یک کاراکتر) همان باشد که روی کلاینت در پنل کافه‌بازار ثبت شده — http/https و www و /index.php?page=plans هم فرق دارند.';
                }
                apiFail(
                    (string) ($res['error'] ?? 'تبدیل کد کافه‌بازار ناموفق بود.') . $sentSummary . $extra,
                    400,
                    'BAZAAR_EXCHANGE_FAILED',
                    ['debug' => $res['debug'] ?? ['redirect_uri' => $redirectUrl, 'client_id' => $effectiveClientId, 'bazaar_error' => $errCode]]
                );
            }
            apiOk([
                'hasRefreshToken' => !empty($res['has_refresh_token']),
                'hasAccessToken' => !empty($res['has_access_token']),
                'message' => !empty($res['has_refresh_token'])
                    ? 'Refresh Token کافه‌بازار به‌صورت خودکار دریافت و ذخیره شد.'
                    : 'ورود موفق بود اما Refresh Token در پاسخ نبود؛ از نو در پنل توسعه‌دهنده تایید بدهید.',
            ]);
        }
        if ($action === 'test') {
            // تست هوشمند: هر روش تنظیم‌شده (پیشخان یا OAuth) را عمیق تست می‌کند
            $res = BazaarClient::testConnection($pdo);
            Security::auditLog(
                $pdo,
                $adminId,
                'bazaar_test_connection',
                'settings',
                'bazaar',
                ($res['ok'] ? 'موفق (' : 'ناموفق (') . (string) ($res['method'] ?? 'none') . ')' . (empty($res['ok']) ? ': ' . mb_substr((string) ($res['error'] ?? ''), 0, 120) : '')
            );
            if (empty($res['ok'])) {
                apiFail(
                    (string) ($res['error'] ?? 'تست اتصال به کافه‌بازار ناموفق بود.'),
                    400,
                    'BAZAAR_TEST_FAILED',
                    ['debug' => ['method' => (string) ($res['method'] ?? 'none'), 'status' => $res['status'] ?? null]]
                );
            }
            $status = is_array($res['status'] ?? null) ? $res['status'] : BazaarClient::getCredentialStatus($pdo);
            apiOk([
                'message' => (string) ($res['message'] ?? 'اتصال به کافه‌بازار موفق است.'),
                'method' => (string) ($res['method'] ?? ''),
                'accessTokenExpiresAt' => (int) ($status['access_token_expires_at'] ?? 0),
                'status' => $status,
            ]);
        }
        apiFail('عملیات نامعتبر است.', 400);
    }
    apiFail('متد مجاز نیست.', 405);
}

/* ------------------------------------------------------------------ */
/* Myket Developer API v2 — وضعیت، ذخیره کلید دسترسی و تست اتصال     */
/* ------------------------------------------------------------------ */

if ($section === 'myket') {
    requireSuperAdmin($admin);
    if ($method === 'GET') {
        apiOk([
            'status' => MyketClient::getCredentialStatus($pdo),
        ]);
    }
    if ($method === 'POST') {
        $action = bStr($body, 'action');
        if ($action === 'save_config') {
            if (array_key_exists('accessToken', $body)) {
                Database::setSetting($pdo, 'myket_access_token', mb_substr(MyketClient::sanitizeCredential((string) $body['accessToken']), 0, 500));
            }
            if (array_key_exists('packageName', $body)) {
                $pkg = trim((string) $body['packageName']);
                if ($pkg !== '') {
                    Database::setSetting($pdo, 'myket_package_name', mb_substr($pkg, 0, 160));
                }
            }
            Security::auditLog($pdo, $adminId, 'save_myket_config', 'settings', 'myket');
            apiOk([
                'message' => 'تنظیمات مایکت ذخیره شد.',
                'status' => MyketClient::getCredentialStatus($pdo),
            ]);
        }
        if ($action === 'test') {
            $res = MyketClient::testConnection($pdo);
            Security::auditLog(
                $pdo,
                $adminId,
                'myket_test_connection',
                'settings',
                'myket',
                !empty($res['ok']) ? 'موفق' : ('ناموفق: ' . mb_substr((string) ($res['error'] ?? ''), 0, 120))
            );
            if (empty($res['ok'])) {
                apiFail(
                    (string) ($res['error'] ?? 'تست اتصال به مایکت ناموفق بود.'),
                    400,
                    'MYKET_TEST_FAILED',
                    ['debug' => ['status' => $res['status'] ?? null]]
                );
            }
            $status = is_array($res['status'] ?? null) ? $res['status'] : MyketClient::getCredentialStatus($pdo);
            apiOk([
                'message' => (string) ($res['message'] ?? 'اتصال به مایکت موفق است.'),
                'status' => $status,
            ]);
        }
        apiFail('عملیات نامعتبر است.', 400);
    }
    apiFail('متد مجاز نیست.', 405);
}

/* ------------------------------------------------------------------ */
/* Discounts (promo codes)                                             */
/* ------------------------------------------------------------------ */

if ($section === 'discounts') {
    requireSuperAdmin($admin);
    if ($method === 'GET') {
        [$page, $perPage, $offset] = paginationParams(20);
        $where = [];
        $params = [];
        $q = qp('q');
        if ($q !== '') {
            $where[] = 'code LIKE ?';
            $params[] = likeEscape($q);
        }
        $market = qp('market');
        if ($market !== '') {
            $where[] = 'target_market = ?';
            $params[] = $market;
        }
        $whereSql = $where ? (' WHERE ' . implode(' AND ', $where)) : '';
        $countStmt = $pdo->prepare("SELECT COUNT(*) FROM promo_codes{$whereSql}");
        $countStmt->execute($params);
        $total = (int) $countStmt->fetchColumn();
        $listStmt = $pdo->prepare("SELECT * FROM promo_codes{$whereSql} ORDER BY id DESC LIMIT {$perPage} OFFSET {$offset}");
        $listStmt->execute($params);
        $stats = $pdo->query(
            "SELECT
                COALESCE(SUM(is_active = 1), 0) active,
                COALESCE(SUM(code_type = 'gift_days'), 0) gift,
                COALESCE(SUM(code_type = 'discount_percent'), 0) discount,
                COALESCE(SUM(used_count), 0) redemptions
             FROM promo_codes"
        )->fetch();
        apiOk([
            'promos' => array_map('mapPromoRow', $listStmt->fetchAll()),
            'total' => $total,
            'page' => $page,
            'totalPages' => max(1, (int) ceil($total / $perPage)),
            'stats' => [
                'active' => (int) $stats['active'],
                'giftCodes' => (int) $stats['gift'],
                'discountCodes' => (int) $stats['discount'],
                'totalRedemptions' => (int) $stats['redemptions'],
            ],
        ]);
    }
    if ($method === 'POST') {
        $codeMode = bStr($body, 'codeMode', 'manual') === 'auto' ? 'auto' : 'manual';
        if ($codeMode === 'auto' && trim(bStr($body, 'code')) === '') {
            // حالت خودکار: کد یکتا با الگوی امن (بدون کاراکترهای مشابه) تولید می‌شود
            $alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
            $code = 'SP' . substr(str_shuffle(str_repeat($alphabet, 6)), 0, 8);
            $chk = $pdo->prepare('SELECT id FROM promo_codes WHERE code = ? LIMIT 1');
            for ($try = 0; $try < 8; $try++) {
                $chk->execute([$code]);
                if (!$chk->fetchColumn()) {
                    break;
                }
                $code = 'SP' . substr(str_shuffle(str_repeat($alphabet, 6)), 0, 8);
            }
        } else {
            $code = Security::normalizePromoCode(bStr($body, 'code'));
        }
        if (mb_strlen($code) < 3) {
            apiFail('کد تخفیف باید حداقل ۳ کاراکتر باشد.');
        }
        $chk = $pdo->prepare('SELECT id FROM promo_codes WHERE code = ? LIMIT 1');
        $chk->execute([$code]);
        if ($chk->fetchColumn()) {
            apiFail('این کد قبلاً ثبت شده است.');
        }
        $codeType = bStr($body, 'codeType') === 'discount_percent' ? 'discount_percent' : 'gift_days';
        $bonusDays = max(0, min(3650, bInt($body, 'bonusDays', 7)));
        $discPercent = max(0, min(100, bInt($body, 'discountPercent')));
        if ($codeType === 'gift_days' && $bonusDays < 1) {
            apiFail('تعداد روز هدیه باید حداقل ۱ باشد.');
        }
        if ($codeType === 'discount_percent' && $discPercent < 1) {
            apiFail('درصد تخفیف باید حداقل ۱ باشد.');
        }
        $expiresAt = bStr($body, 'expiresAt');
        $market = bStr($body, 'targetMarket', 'all');
        if (!in_array($market, ['all', 'bazaar', 'myket', 'direct'], true)) {
            $market = 'all';
        }
        // کد اختصاصی برای کاربران مشخص
        $targetUserIds = targetUserIdsFromBody($pdo, $body);
        $targetUserId = $targetUserIds ? (int) $targetUserIds[0] : null;
        $targetUserIdsCsv = $targetUserIds ? targetUserIdsToCsv($targetUserIds) : null;
        $pdo->prepare(
            'INSERT INTO promo_codes (code, target_user_id, target_user_ids, target_market, code_type, bonus_days, discount_percent, discount_plan_code, note_fa, max_uses, is_active, expires_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?)'
        )->execute([
            $code,
            $targetUserId,
            $targetUserIdsCsv,
            $market,
            $codeType,
            $bonusDays,
            $discPercent,
            mb_substr(bStr($body, 'discountPlanCode'), 0, 32),
            mb_substr(bStr($body, 'noteFa'), 0, 190),
            max(1, bInt($body, 'maxUses', 100)),
            ($expiresAt !== '' ? $expiresAt : null),
        ]);
        Security::auditLog($pdo, $adminId, 'create_promo', 'promo', $code);
        apiOk(['id' => (int) $pdo->lastInsertId(), 'code' => $code]);
    }
    if ($method === 'PATCH') {
        $ids = idsFromBody($body);
        $singleId = (int) qp('id');
        if (!$ids && $singleId > 0 && (isset($body['maxUses']) || isset($body['noteFa']) || isset($body['expiresAt']))) {
            $ok = true;
            if (isset($body['maxUses'])) {
                $pdo->prepare('UPDATE promo_codes SET max_uses = ? WHERE id = ?')->execute([max(1, bInt($body, 'maxUses', 100)), $singleId]);
            }
            if (isset($body['noteFa'])) {
                $pdo->prepare('UPDATE promo_codes SET note_fa = ? WHERE id = ?')->execute([mb_substr(bStr($body, 'noteFa'), 0, 190), $singleId]);
            }
            if (isset($body['expiresAt'])) {
                $exp = bStr($body, 'expiresAt');
                $pdo->prepare('UPDATE promo_codes SET expires_at = ? WHERE id = ?')->execute([($exp !== '' ? $exp : null), $singleId]);
            }
            Security::auditLog($pdo, $adminId, 'update_promo', 'promo', (string) $singleId);
            apiOk(['ok' => $ok]);
        }
        if (!$ids) {
            apiFail('کدی انتخاب نشده است.');
        }
        $active = !empty($body['isActive']) ? 1 : 0;
        $ph = implode(',', array_fill(0, count($ids), '?'));
        $pdo->prepare("UPDATE promo_codes SET is_active = ? WHERE id IN ({$ph})")->execute(array_merge([$active], $ids));
        Security::auditLog($pdo, $adminId, 'bulk_toggle_promos', 'promo', implode(',', $ids));
        apiOk(['updated' => count($ids)]);
    }
    if ($method === 'DELETE') {
        $ids = idsFromBody($body);
        if (!$ids) {
            apiFail('کدی انتخاب نشده است.');
        }
        $ph = implode(',', array_fill(0, count($ids), '?'));
        $pdo->prepare("DELETE FROM promo_codes WHERE id IN ({$ph})")->execute($ids);
        Security::auditLog($pdo, $adminId, 'bulk_delete_promos', 'promo', implode(',', $ids));
        apiOk(['ok' => true]);
    }
}

/* ------------------------------------------------------------------ */
/* Purchases (Bazaar ledger)                                           */
/* ------------------------------------------------------------------ */

if ($section === 'purchases') {
    if ($method === 'GET' && qp('mode') === 'blocked') {
        [$bPage, $bPerPage, $bOffset] = paginationParams(20);
        $bq = qp('q');
        $bWhere = [];
        $bParams = [];
        if ($bq !== '') {
            $like = likeEscape($bq);
            $bWhere[] = '(bpt.purchase_token_hash LIKE ? OR bpt.reason LIKE ? OR bp.order_id LIKE ? OR bp.bazaar_sku LIKE ? OR bp.purchase_token_preview LIKE ? OR bp.app_market LIKE ? OR s.order_id LIKE ? OR s.bazaar_sku LIKE ? OR s.purchase_token_preview LIKE ? OR s.app_market LIKE ? OR u.full_name LIKE ? OR u.phone LIKE ? OR u.guest_code LIKE ? OR u2.full_name LIKE ? OR u2.phone LIKE ? OR u2.guest_code LIKE ? OR a.username LIKE ?)';
            array_push($bParams, $like, $like, $like, $like, $like, $like, $like, $like, $like, $like, $like, $like, $like, $like, $like, $like, $like);
        }
        $bWhereSql = $bWhere ? (' WHERE ' . implode(' AND ', $bWhere)) : '';
        $joins = 'FROM blocked_purchase_tokens bpt
                  LEFT JOIN bazaar_purchases bp ON bp.purchase_token_hash = bpt.purchase_token_hash
                  LEFT JOIN users u ON u.id = bp.user_id
                  LEFT JOIN subscriptions s ON s.purchase_token_hash = bpt.purchase_token_hash
                  LEFT JOIN users u2 ON u2.id = s.user_id
                  LEFT JOIN admins a ON a.id = bpt.admin_id';
        $bTotalStmt = $pdo->prepare("SELECT COUNT(DISTINCT bpt.id) {$joins}{$bWhereSql}");
        $bTotalStmt->execute($bParams);
        $bTotal = (int) $bTotalStmt->fetchColumn();

        $bRowsStmt = $pdo->prepare(
            "SELECT bpt.id AS block_id,
                    bpt.purchase_token_hash,
                    bpt.reason,
                    bpt.admin_id,
                    bpt.created_at AS blocked_at,
                    MAX(a.username) AS admin_username,
                    MAX(bp.id) AS purchase_id,
                    MAX(bp.app_market) AS bp_market,
                    MAX(bp.plan_code) AS bp_plan_code,
                    MAX(bp.bazaar_sku) AS bp_sku,
                    MAX(bp.order_id) AS bp_order_id,
                    MAX(bp.purchase_token_preview) AS bp_preview,
                    MAX(bp.amount_toman) AS amount_toman,
                    MAX(bp.verification_status) AS verification_status,
                    MAX(bp.device_hash) AS bp_device_hash,
                    MAX(u.full_name) AS bp_user_name,
                    MAX(u.phone) AS bp_user_phone,
                    MAX(u.guest_code) AS bp_guest_code,
                    MAX(s.id) AS subscription_id,
                    MAX(s.app_market) AS sub_market,
                    MAX(s.plan_code) AS sub_plan_code,
                    MAX(s.bazaar_sku) AS sub_sku,
                    MAX(s.order_id) AS sub_order_id,
                    MAX(s.purchase_token_preview) AS sub_preview,
                    MAX(s.device_hash) AS sub_device_hash,
                    MAX(s.status) AS sub_status,
                    MAX(u2.full_name) AS sub_user_name,
                    MAX(u2.phone) AS sub_user_phone,
                    MAX(u2.guest_code) AS sub_guest_code
             {$joins}{$bWhereSql}
             GROUP BY bpt.id, bpt.purchase_token_hash, bpt.reason, bpt.admin_id, bpt.created_at
             ORDER BY bpt.id DESC
             LIMIT {$bPerPage} OFFSET {$bOffset}"
        );
        $bRowsStmt->execute($bParams);
        $bRows = $bRowsStmt->fetchAll();

        // اگر خرید/اشتراک فاقد user_id بود، مالک دستگاه مهمان را پیدا می‌کنیم
        $blkUnlinked = [];
        foreach ($bRows as $br) {
            $hasUser = !empty($br['bp_user_name']) || !empty($br['bp_user_phone']) || !empty($br['bp_guest_code'])
                || !empty($br['sub_user_name']) || !empty($br['sub_user_phone']) || !empty($br['sub_guest_code']);
            if (!$hasUser) {
                $dh = trim((string) (($br['bp_device_hash'] ?: $br['sub_device_hash']) ?? ''));
                if ($dh !== '') {
                    $blkUnlinked[$dh] = true;
                }
            }
        }
        $blkOwnerByHash = [];
        if ($blkUnlinked) {
            $hashes = array_keys($blkUnlinked);
            $hph = implode(',', array_fill(0, count($hashes), '?'));
            try {
                $gStmt = $pdo->prepare("SELECT full_name, phone, guest_code, guest_device_hash FROM users WHERE guest_device_hash IN ({$hph})");
                $gStmt->execute($hashes);
                foreach ($gStmt->fetchAll() as $gr) {
                    $blkOwnerByHash[(string) $gr['guest_device_hash']] = $gr;
                }
                $dStmt = $pdo->prepare(
                    "SELECT u.full_name, u.phone, u.guest_code, ud.device_hash
                     FROM user_devices ud INNER JOIN users u ON u.id = ud.user_id
                     WHERE ud.device_hash IN ({$hph}) AND ud.is_revoked = 0"
                );
                $dStmt->execute($hashes);
                foreach ($dStmt->fetchAll() as $dr) {
                    $blkOwnerByHash[(string) $dr['device_hash']] ??= $dr;
                }
            } catch (\Throwable) {
            }
        }

        $blockedItems = [];
        foreach ($bRows as $br) {
            $hash = (string) ($br['purchase_token_hash'] ?? '');
            $preview = trim((string) (($br['bp_preview'] ?: $br['sub_preview']) ?? ''));
            if ($preview === '' && $hash !== '') {
                $preview = substr($hash, 0, 10) . '…' . substr($hash, -6);
            }
            $userName = trim((string) (($br['bp_user_name'] ?: $br['sub_user_name']) ?? ''));
            $userPhone = trim((string) (($br['bp_user_phone'] ?: $br['sub_user_phone']) ?? ''));
            $userGuestCode = trim((string) (($br['bp_guest_code'] ?: $br['sub_guest_code']) ?? ''));
            $viaDevice = false;
            if ($userName === '' && $userPhone === '' && $userGuestCode === '') {
                $dh = trim((string) (($br['bp_device_hash'] ?: $br['sub_device_hash']) ?? ''));
                if ($dh !== '' && isset($blkOwnerByHash[$dh])) {
                    $owner = $blkOwnerByHash[$dh];
                    $userName = trim((string) ($owner['full_name'] ?? ''));
                    $userPhone = trim((string) ($owner['phone'] ?? ''));
                    $userGuestCode = trim((string) ($owner['guest_code'] ?? ''));
                    $viaDevice = true;
                }
            }
            $blockedItems[] = [
                'id' => (int) $br['block_id'],
                'tokenHash' => $hash,
                'tokenPreview' => $preview,
                'reason' => trim((string) ($br['reason'] ?? '')) ?: 'لغو یا حذف خرید از پنل',
                'adminUsername' => trim((string) ($br['admin_username'] ?? '')) ?: 'سیستم',
                'blockedAt' => (string) ($br['blocked_at'] ?? ''),
                'purchaseId' => $br['purchase_id'] !== null ? (int) $br['purchase_id'] : null,
                'purchaseDeleted' => $br['purchase_id'] === null,
                'subscriptionId' => $br['subscription_id'] !== null ? (int) $br['subscription_id'] : null,
                'appMarket' => trim((string) (($br['bp_market'] ?: $br['sub_market']) ?? '')),
                'planCode' => trim((string) (($br['bp_plan_code'] ?: $br['sub_plan_code']) ?? '')),
                'bazaarSku' => trim((string) (($br['bp_sku'] ?: $br['sub_sku']) ?? '')),
                'orderId' => trim((string) (($br['bp_order_id'] ?: $br['sub_order_id']) ?? '')),
                'amountToman' => (int) ($br['amount_toman'] ?? 0),
                'verificationStatus' => (string) ($br['verification_status'] ?? ''),
                'subStatus' => (string) ($br['sub_status'] ?? ''),
                'userName' => $userName,
                'userPhone' => $userPhone,
                'userGuestCode' => $userGuestCode,
                'viaDevice' => $viaDevice,
            ];
        }
        apiOk([
            'items' => $blockedItems,
            'total' => $bTotal,
            'page' => $bPage,
            'totalPages' => max(1, (int) ceil($bTotal / $bPerPage)),
        ]);
    }
    if ($method === 'GET') {
        [$page, $perPage, $offset] = paginationParams(20);
        $where = [];
        $params = [];
        $q = qp('q');
        if ($q !== '') {
            $where[] = '(p.order_id LIKE ? OR p.bazaar_sku LIKE ? OR u.full_name LIKE ? OR u.phone LIKE ?)';
            $like = likeEscape($q);
            array_push($params, $like, $like, $like, $like);
        }
        $status = qp('status');
        if ($status !== '') {
            $where[] = 'p.verification_status = ?';
            $params[] = $status;
        }
        $market = qp('market');
        if ($market !== '') {
            $where[] = 'p.app_market = ?';
            $params[] = $market;
        }
        $whereSql = $where ? (' WHERE ' . implode(' AND ', $where)) : '';
        $countStmt = $pdo->prepare("SELECT COUNT(*) FROM bazaar_purchases p LEFT JOIN users u ON u.id = p.user_id{$whereSql}");
        $countStmt->execute($params);
        $total = (int) $countStmt->fetchColumn();
        $listStmt = $pdo->prepare(
            "SELECT p.*, u.full_name, u.phone, u.guest_code FROM bazaar_purchases p LEFT JOIN users u ON u.id = p.user_id{$whereSql}
             ORDER BY p.created_at DESC, p.id DESC LIMIT {$perPage} OFFSET {$offset}"
        );
        $listStmt->execute($params);
        $purchaseRows = $listStmt->fetchAll();

        // خریدهای بدون حساب (user_id = NULL) خریدار خود را از طریق دستگاه پیدا می‌کنند —
        // کاربر مهمانی که همان دستگاه را مالک است (guest_device_hash یا user_devices فعال).
        $unlinkedHashes = [];
        foreach ($purchaseRows as $pr) {
            if (empty($pr['user_id'])) {
                $dh = trim((string) ($pr['device_hash'] ?? ''));
                if ($dh !== '') {
                    $unlinkedHashes[$dh] = true;
                }
            }
        }
        if ($unlinkedHashes) {
            $hashes = array_keys($unlinkedHashes);
            $hph = implode(',', array_fill(0, count($hashes), '?'));
            $ownerByHash = [];
            try {
                $gStmt = $pdo->prepare("SELECT id, full_name, phone, guest_code, guest_device_hash FROM users WHERE guest_device_hash IN ({$hph})");
                $gStmt->execute($hashes);
                foreach ($gStmt->fetchAll() as $gr) {
                    $ownerByHash[(string) $gr['guest_device_hash']] = $gr;
                }
                $dStmt = $pdo->prepare(
                    "SELECT u.id, u.full_name, u.phone, u.guest_code, ud.device_hash
                     FROM user_devices ud INNER JOIN users u ON u.id = ud.user_id
                     WHERE ud.device_hash IN ({$hph}) AND ud.is_revoked = 0"
                );
                $dStmt->execute($hashes);
                foreach ($dStmt->fetchAll() as $dr) {
                    $ownerByHash[(string) $dr['device_hash']] ??= $dr;
                }
            } catch (\Throwable $e) {
            }
            foreach ($purchaseRows as $idx => $pr) {
                if (empty($pr['user_id'])) {
                    $dh = trim((string) ($pr['device_hash'] ?? ''));
                    $owner = $ownerByHash[$dh] ?? null;
                    if ($owner) {
                        $purchaseRows[$idx]['full_name'] = $owner['full_name'];
                        $purchaseRows[$idx]['phone'] = $owner['phone'];
                        $purchaseRows[$idx]['guest_code'] = $owner['guest_code'];
                        $purchaseRows[$idx]['viaDevice'] = true;
                    }
                }
            }
        }

        $statusCounts = [
            'verified_active' => 0,
            'verified_expired' => 0,
            'invalid_receipt' => 0,
            'replay_blocked' => 0,
            'bazaar_api_error' => 0,
            'pending_verification' => 0,
            'refunded_revoked' => 0,
            'sku_mismatch' => 0,
            'bazaar_successful' => 0,
            'bazaar_failed' => 0,
            'bazaar_canceled' => 0,
            'bazaar_refunded' => 0,
            'bazaar_pending' => 0,
            'bazaar_other' => 0,
            // گزارش تلاش خرید از خود اپ (بازار گزارش جمعی ندارد)
            'app_reported_failed' => 0,
            'app_reported_canceled' => 0,
        ];
        $totalRevenue = 0;
        $failed = 0;
        $scStmt = $pdo->query('SELECT verification_status, COUNT(*) c, COALESCE(SUM(amount_toman), 0) s FROM bazaar_purchases GROUP BY verification_status');
        foreach ($scStmt->fetchAll() as $r) {
            $st3 = (string) $r['verification_status'];
            if (array_key_exists($st3, $statusCounts)) {
                $statusCounts[$st3] = (int) $r['c'];
            }
            if ($st3 === 'verified_active' || $st3 === 'bazaar_successful') {
                $totalRevenue += (int) $r['s'];
            }
            if (!in_array($st3, ['verified_active', 'verified_expired', 'bazaar_successful', 'pending_verification'], true)) {
                $failed += (int) $r['c'];
            }
        }
        // شمارش وضعیت پرداخت‌های دریافتی از «گزارش‌های مالی» کافه‌بازار (موفق/ناموفق/…)
        $reportStatusCounts = ['successful' => 0, 'failed' => 0, 'canceled' => 0, 'refunded' => 0, 'pending' => 0, 'other' => 0];
        $reportTotal = 0;
        $bazaarRevenue = 0;
        try {
            $rStmt = $pdo->query(
                "SELECT COALESCE(NULLIF(LOWER(TRIM(bazaar_payment_status)), ''), 'none') AS ps,
                        COUNT(*) c, COALESCE(SUM(amount_toman), 0) s
                 FROM bazaar_purchases WHERE bazaar_payment_status IS NOT NULL AND bazaar_payment_status <> '' GROUP BY ps"
            );
            foreach ($rStmt->fetchAll() as $rr) {
                $ps = BazaarClient::mapPaymentStatus((string) $rr['ps']);
                if (!array_key_exists($ps, $reportStatusCounts)) {
                    $ps = 'other';
                }
                $reportStatusCounts[$ps] += (int) $rr['c'];
                $reportTotal += (int) $rr['c'];
                if ($ps === 'successful') {
                    $bazaarRevenue += (int) $rr['s'];
                }
            }
        } catch (\Throwable) {
        }
        $rev30 = (int) $pdo->query(
            "SELECT COALESCE(SUM(amount_toman), 0) FROM bazaar_purchases WHERE verification_status IN ('verified_active', 'bazaar_successful') AND created_at >= DATE_SUB(UTC_TIMESTAMP(), INTERVAL 30 DAY)"
        )->fetchColumn();
        apiOk([
            'purchases' => array_map('mapPurchaseRow', $purchaseRows),
            'total' => $total,
            'page' => $page,
            'totalPages' => max(1, (int) ceil($total / $perPage)),
            'stats' => [
                'totalRevenue' => $totalRevenue,
                'revenue30' => $rev30,
                'verifiedActive' => $statusCounts['verified_active'],
                'failedCount' => $failed,
                'statusCounts' => $statusCounts,
                'reportTotal' => $reportTotal,
                'reportStatusCounts' => $reportStatusCounts,
                'bazaarRevenue' => $bazaarRevenue,
            ],
            'bazaar' => [
                'configured' => BazaarClient::isConfigured($pdo),
                'packageName' => Database::getSetting($pdo, 'bazaar_package_name', 'com.AMessage.apktak'),
                'lastSyncAt' => Database::getSetting($pdo, 'bazaar_last_sync_at', ''),
                'lastReportSyncAt' => Database::getSetting($pdo, 'bazaar_report_sync_at', ''),
                // توکن‌های بن‌بست‌شده (لغو/حذف خرید) — شامل ردیف‌هایی که خریدشان حذف شده است
                'blockedTokens' => (int) $pdo->query('SELECT COUNT(*) FROM blocked_purchase_tokens')->fetchColumn(),
            ],
            'myket' => [
                'configured' => MyketClient::isConfigured($pdo),
                'packageName' => MyketClient::resolvePackageName($pdo),
                'lastSyncAt' => Database::getSetting($pdo, 'myket_last_sync_at', ''),
            ],
        ]);
    }
    if ($method === 'POST' && in_array((string) ($body['action'] ?? ''), ['refresh_bazaar', 'refresh_markets'], true)) {
        // همگام‌سازی کامل با هر دو مارکت (کافه‌بازار و مایکت — منبع حقیقت):
        // ۱) گزارش مالی و استعلام تک‌تک رسیدهای کافه‌بازار (در صورت تنظیم)
        // ۲) استعلام تک‌تک رسیدهای مایکت (در صورت تنظیم)
        // ۳) بازسازی رکوردهای جاافتاده (اشتراک بدون ردیف خرید)
        $bazaarReady = BazaarClient::isConfigured($pdo);
        $myketReady = MyketClient::isConfigured($pdo);
        if (!$bazaarReady && !$myketReady) {
            apiFail('اتصال کافه‌بازار یا مایکت تنظیم نشده است. از بخش «پلن‌ها و مارکت‌ها» کلید اتصال بازار یا مایکت را ثبت و با «تست اتصال» درستی آن را بررسی کنید.', 422, 'MARKET_NOT_CONFIGURED');
        }

        $report = [
            'ok' => true, 'error' => '', 'code' => '',
            'fetched' => 0, 'imported' => 0, 'updated' => 0, 'matched' => 0,
            'successful' => 0, 'failed' => 0, 'canceled' => 0, 'refunded' => 0, 'pending' => 0, 'other' => 0,
        ];
        $reportUnavailable = false;
        $summary = [
            'ok' => true, 'checked' => 0, 'verified_active' => 0, 'verified_expired' => 0,
            'invalid' => 0, 'errors' => 0, 'last_error' => '', 'skipped' => 0, 'remaining' => 0,
        ];

        if ($bazaarReady) {
            $report = BazaarClient::syncBazaarPaymentReports($pdo);
            if (!empty($report['ok'])) {
                Database::setSetting($pdo, 'bazaar_report_sync_at', gmdate('Y-m-d H:i:s'));
            }
            $reportUnavailable = (
                empty($report['ok']) &&
                ((string) ($report['code'] ?? '') === 'BAZAAR_REPORTS_UNAVAILABLE')
            );

            $summary = BazaarClient::refreshPurchaseStatuses($pdo, 60, 22.0, false);
            if (!$myketReady) {
                if (empty($summary['ok']) && empty($report['ok']) && !$reportUnavailable) {
                    $err = (string) ($report['error'] ?? ($summary['error'] ?? 'استعلام از کافه‌بازار انجام نشد.'));
                    apiFail($err, 502, (string) ($summary['code'] ?? ($report['code'] ?? 'BAZAAR_ERROR')));
                }
                if (empty($summary['ok']) && $reportUnavailable) {
                    apiFail((string) $summary['error'], 502, (string) ($summary['code'] ?? 'BAZAAR_ERROR'));
                }
                if ((int) ($summary['checked'] ?? 0) > 0 && (int) ($summary['errors'] ?? 0) === (int) $summary['checked'] && empty($report['ok'])) {
                    $errMsg = (string) ($summary['last_error'] ?: 'استعلام همهٔ رسیدهای کافه‌بازار ناموفق بود. لطفاً اتصال کافه‌بازار را در بخش پلن‌ها تست کنید.');
                    apiFail($errMsg, 502, 'BAZAAR_VERIFICATION_FAILED');
                }
            }
            Database::setSetting($pdo, 'bazaar_last_sync_at', gmdate('Y-m-d H:i:s'));
        }

        $myketSummary = [
            'ok' => true, 'checked' => 0, 'verified_active' => 0, 'verified_expired' => 0,
            'invalid' => 0, 'errors' => 0, 'last_error' => '', 'skipped' => 0, 'remaining' => 0,
        ];
        if ($myketReady) {
            $myketSummary = MyketClient::refreshPurchaseStatuses($pdo, 60, 22.0, false);
            if (!$bazaarReady && (int) ($myketSummary['checked'] ?? 0) > 0 && (int) ($myketSummary['errors'] ?? 0) === (int) $myketSummary['checked']) {
                $errMsg = (string) ($myketSummary['last_error'] ?: 'استعلام همهٔ رسیدهای مایکت ناموفق بود. لطفاً اتصال مایکت را در بخش پلن‌ها تست کنید.');
                apiFail($errMsg, 502, 'MYKET_VERIFICATION_FAILED');
            }
            Database::setSetting($pdo, 'myket_last_sync_at', gmdate('Y-m-d H:i:s'));
        }

        // ترمیم: اشتراک‌های بازار/مایکت که رکورد خرید ندارند (نسخه‌های قدیمی/بکاپ) —
        // ردیف خرید از خود اشتراک بازسازی می‌شود تا «کاربر اشتراک دارد ولی خریدی ثبت نیست» پیش نیاید.
        $reconstructed = 0;
        try {
            $missingStmt = $pdo->query(
                "SELECT s.id AS sub_id, s.user_id, s.device_hash, s.plan_code, s.app_market, s.bazaar_sku,
                        s.purchase_token_hash, s.purchase_token_preview, s.order_id, s.status, s.auto_renewing,
                        s.starts_at, s.expires_at, s.last_verified_at
                 FROM subscriptions s
                 LEFT JOIN bazaar_purchases bp ON bp.purchase_token_hash = s.purchase_token_hash
                 WHERE s.source = 'bazaar'
                   AND s.purchase_token_hash IS NOT NULL AND s.purchase_token_hash <> ''
                   AND bp.id IS NULL
                 ORDER BY s.id ASC
                 LIMIT 300"
            );
            $amountStmt = $pdo->prepare('SELECT final_price_toman FROM subscription_plans WHERE bazaar_sku = ? ORDER BY is_active DESC, id ASC LIMIT 1');
            $insPurchase = $pdo->prepare(
                'INSERT INTO bazaar_purchases
                 (user_id, subscription_id, app_market, plan_code, bazaar_sku, order_id, purchase_token_hash,
                  purchase_token_preview, amount_toman, verification_status, bazaar_response_json, auto_renewing,
                  initiation_at, valid_until_at, device_hash)
                 VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
            );
            foreach ($missingStmt->fetchAll() as $ms) {
                $subStatus = (string) $ms['status'];
                $notExpired = $ms['expires_at'] && strtotime((string) $ms['expires_at'] . ' UTC') > time();
                if ($subStatus === 'active' && $notExpired) {
                    $verStatus = 'verified_active';
                } elseif ($subStatus === 'revoked') {
                    $verStatus = 'refunded_revoked';
                } elseif ($subStatus === 'canceled') {
                    $verStatus = 'invalid_receipt';
                } else {
                    $verStatus = 'verified_expired';
                }
                $amountStmt->execute([(string) $ms['bazaar_sku']]);
                $amount = (int) ($amountStmt->fetchColumn() ?: 0);
                $marker = json_encode(
                    ['reconstructed_from_subscription' => true, 'sub_status' => $subStatus, 'sub_id' => (int) $ms['sub_id']],
                    JSON_UNESCAPED_UNICODE
                );
                try {
                    $insPurchase->execute([
                        $ms['user_id'],
                        (int) $ms['sub_id'],
                        (string) ($ms['app_market'] ?: 'bazaar'),
                        (string) $ms['plan_code'],
                        (string) ($ms['bazaar_sku'] ?: ''),
                        $ms['order_id'],
                        (string) $ms['purchase_token_hash'],
                        $ms['purchase_token_preview'],
                        $amount,
                        $verStatus,
                        $marker,
                        (int) $ms['auto_renewing'],
                        $ms['starts_at'],
                        $ms['expires_at'],
                        $ms['device_hash'],
                    ]);
                    $reconstructed++;
                } catch (\Throwable) {
                }
            }
        } catch (\Throwable $e) {
        }

        $totalChecked = (int) ($summary['checked'] ?? 0) + (int) ($myketSummary['checked'] ?? 0);
        $totalActive = (int) ($summary['verified_active'] ?? 0) + (int) ($myketSummary['verified_active'] ?? 0);
        $totalExpired = (int) ($summary['verified_expired'] ?? 0) + (int) ($myketSummary['verified_expired'] ?? 0);
        $totalInvalid = (int) ($summary['invalid'] ?? 0) + (int) ($myketSummary['invalid'] ?? 0);
        $totalErrors = (int) ($summary['errors'] ?? 0) + (int) ($myketSummary['errors'] ?? 0);
        $totalSkipped = (int) ($summary['skipped'] ?? 0) + (int) ($myketSummary['skipped'] ?? 0);
        $totalRemaining = (int) ($summary['remaining'] ?? 0) + (int) ($myketSummary['remaining'] ?? 0);
        $combinedLastError = trim((string) ($summary['last_error'] ?? '')) !== ''
            ? (string) $summary['last_error']
            : (string) ($myketSummary['last_error'] ?? '');

        Security::auditLog(
            $pdo,
            $adminId,
            'refresh_bazaar_purchases',
            'purchase',
            'markets_sync',
            json_encode([
                'bazaar_checked' => (int) ($summary['checked'] ?? 0),
                'myket_checked' => (int) ($myketSummary['checked'] ?? 0),
                'active' => $totalActive,
                'expired' => $totalExpired,
                'invalid' => $totalInvalid,
                'errors' => $totalErrors,
                'reconstructed' => $reconstructed,
            ], JSON_UNESCAPED_UNICODE)
        );
        apiOk([
            'bazaarConfigured' => $bazaarReady,
            'myketConfigured' => $myketReady,
            'report' => [
                'ok' => !empty($report['ok']),
                'error' => (string) ($report['error'] ?? ''),
                'code' => (string) ($report['code'] ?? ''),
                'fetched' => (int) ($report['fetched'] ?? 0),
                'imported' => (int) ($report['imported'] ?? 0),
                'updated' => (int) ($report['updated'] ?? 0),
                'matched' => (int) ($report['matched'] ?? 0),
                'successful' => (int) ($report['successful'] ?? 0),
                'failed' => (int) ($report['failed'] ?? 0),
                'canceled' => (int) ($report['canceled'] ?? 0),
                'refunded' => (int) ($report['refunded'] ?? 0),
                'pending' => (int) ($report['pending'] ?? 0),
                'other' => (int) ($report['other'] ?? 0),
            ],
            'bazaar' => [
                'checked' => (int) ($summary['checked'] ?? 0),
                'verifiedActive' => (int) ($summary['verified_active'] ?? 0),
                'verifiedExpired' => (int) ($summary['verified_expired'] ?? 0),
                'invalid' => (int) ($summary['invalid'] ?? 0),
                'errors' => (int) ($summary['errors'] ?? 0),
                'lastError' => (string) ($summary['last_error'] ?? ''),
            ],
            'myket' => [
                'checked' => (int) ($myketSummary['checked'] ?? 0),
                'verifiedActive' => (int) ($myketSummary['verified_active'] ?? 0),
                'verifiedExpired' => (int) ($myketSummary['verified_expired'] ?? 0),
                'invalid' => (int) ($myketSummary['invalid'] ?? 0),
                'errors' => (int) ($myketSummary['errors'] ?? 0),
                'lastError' => (string) ($myketSummary['last_error'] ?? ''),
                'remaining' => (int) ($myketSummary['remaining'] ?? 0),
            ],
            'checked' => $totalChecked,
            'verifiedActive' => $totalActive,
            'verifiedExpired' => $totalExpired,
            'invalid' => $totalInvalid,
            'errors' => $totalErrors,
            'lastError' => $combinedLastError,
            'skipped' => $totalSkipped,
            'remaining' => $totalRemaining,
            'reconstructed' => $reconstructed,
            'syncedAt' => gmdate('Y-m-d H:i:s'),
            'report_unavailable' => $reportUnavailable,
            'report_notice' => $reportUnavailable
                ? 'سرویس «گزارش جمعی پرداخت‌ها» در API کافه‌بازار فعال نیست (404 — محدودیت سمت بازار). وضعیت خریدها مستقیماً از طریق استعلام رسمی رسیدها به‌روزرسانی شد.'
                : null,
        ]);
    }
    if ($method === 'DELETE') {
        $ids = idsFromBody($body);
        if (!$ids) {
            apiFail('خریدی انتخاب نشده است.');
        }
        $ph = implode(',', array_fill(0, count($ids), '?'));
        // حذف خرید = بن‌بست دائمی رسید + لغو اشتراک وصل به آن (بازیابی بعدی ممکن نیست)
        blocklistPurchaseTokensByIds($pdo, $ids, 'حذف خرید از پنل مدیریت', $adminId);
        $pdo->prepare(
            "UPDATE subscriptions SET status = 'revoked' WHERE status <> 'revoked' AND purchase_token_hash IN (SELECT purchase_token_hash FROM bazaar_purchases WHERE id IN ({$ph}))"
        )->execute($ids);
        $pdo->prepare("DELETE FROM bazaar_purchases WHERE id IN ({$ph})")->execute($ids);
        Security::auditLog($pdo, $adminId, 'delete_purchases', 'purchase', implode(',', $ids));
        apiOk(['deleted' => count($ids)]);
    }
    if ($method === 'POST' && (string) ($body['action'] ?? '') === 'revoke') {
        $ids = idsFromBody($body);
        if (!$ids) {
            apiFail('خریدی انتخاب نشده است.');
        }
        $ph = implode(',', array_fill(0, count($ids), '?'));
        // لغو خرید (بدون حذف ردیف): رسید بن‌بست + اشتراکش فوراً باطل می‌شود؛
        // کاربر اپ همان لحظه VIP را از دست می‌دهد و بازیابی دوباره مسدود است.
        $blocked = blocklistPurchaseTokensByIds($pdo, $ids, 'لغو خرید از پنل مدیریت', $adminId);
        $pdo->prepare(
            "UPDATE subscriptions SET status = 'revoked' WHERE status <> 'revoked' AND purchase_token_hash IN (SELECT purchase_token_hash FROM bazaar_purchases WHERE id IN ({$ph}))"
        )->execute($ids);
        $pdo->prepare(
            "UPDATE bazaar_purchases SET verification_status = 'refunded_revoked' WHERE id IN ({$ph})"
        )->execute($ids);
        Security::auditLog($pdo, $adminId, 'revoke_purchases', 'purchase', implode(',', $ids));
        apiOk(['revoked' => count($ids), 'blockedTokens' => $blocked]);
    }

    if ($method === 'POST' && (string) ($body['action'] ?? '') === 'unblock') {
        // رفع مسدودی رسیدهای انتخاب‌شده: بن‌بست توکن برداشته می‌شود، وضعیت به «نیازمند استعلام»
        // برمی‌گردد و اشتراکِ revoked به expired تغییر می‌کند تا استعلام بعدی از خود کافه‌بازار
        // (منبع حقیقت) وضعیت واقعی را برگرداند و کاربر بتواند دوباره «بازیابی خرید» بزند.
        $ids = idsFromBody($body);
        if (!$ids) {
            apiFail('خریدی انتخاب نشده است.');
        }
        $ph = implode(',', array_fill(0, count($ids), '?'));
        $hashStmt = $pdo->prepare("SELECT id, purchase_token_hash FROM bazaar_purchases WHERE id IN ({$ph})");
        $hashStmt->execute($ids);
        $hashes = [];
        foreach ($hashStmt->fetchAll() as $hr) {
            $h = trim((string) ($hr['purchase_token_hash'] ?? ''));
            if ($h !== '') {
                $hashes[$h] = true;
            }
        }
        $removed = 0;
        if ($hashes) {
            $hph = implode(',', array_fill(0, count($hashes), '?'));
            $del = $pdo->prepare("DELETE FROM blocked_purchase_tokens WHERE purchase_token_hash IN ({$hph})");
            $del->execute(array_keys($hashes));
            $removed = $del->rowCount();
            $pdo->prepare(
                "UPDATE bazaar_purchases SET verification_status = 'bazaar_api_error', updated_at = UTC_TIMESTAMP()
                 WHERE id IN ({$ph}) AND verification_status IN ('refunded_revoked', 'replay_blocked')"
            )->execute($ids);
            $pdo->prepare(
                "UPDATE subscriptions SET status = 'expired' WHERE status = 'revoked' AND purchase_token_hash IN ({$hph})"
            )->execute(array_keys($hashes));
        }
        Security::auditLog($pdo, $adminId, 'unblock_purchases', 'purchase', implode(',', $ids), "توکن‌های آزادشده: {$removed}");
        apiOk(['unblocked' => count($hashes), 'removedBlocks' => $removed]);
    }

    if ($method === 'POST' && (string) ($body['action'] ?? '') === 'unblock_blocked') {
        // رفع مسدودی انتخابی از فهرست توکن‌های بن‌بست‌شده (با شناسه جدول blocked_purchase_tokens) —
        // حتی اگر ردیف خرید یا کاربر قبلاً حذف شده باشد، این اکشن آن توکن‌های انتخاب‌شده را آزاد می‌کند.
        $rawIds = is_array($body['blockIds'] ?? null) ? $body['blockIds'] : ($body['ids'] ?? []);
        $blockIds = [];
        if (is_array($rawIds)) {
            foreach ($rawIds as $val) {
                if (is_numeric($val)) {
                    $iv = (int) $val;
                    if ($iv > 0) {
                        $blockIds[$iv] = true;
                    }
                }
            }
        }
        $blockIds = array_keys($blockIds);
        if (!$blockIds) {
            apiFail('هیچ توکن بن‌بست‌شده‌ای انتخاب نشده است.');
        }
        $bph = implode(',', array_fill(0, count($blockIds), '?'));
        $stmt = $pdo->prepare("SELECT id, purchase_token_hash FROM blocked_purchase_tokens WHERE id IN ({$bph})");
        $stmt->execute($blockIds);
        $foundIds = [];
        $hashes = [];
        foreach ($stmt->fetchAll() as $row) {
            $foundIds[] = (int) $row['id'];
            $h = trim((string) ($row['purchase_token_hash'] ?? ''));
            if ($h !== '') {
                $hashes[$h] = true;
            }
        }
        if (!$foundIds) {
            apiFail('توکن مسدودی با شناسه انتخاب‌شده یافت نشد.', 404);
        }
        $fph = implode(',', array_fill(0, count($foundIds), '?'));
        $del = $pdo->prepare("DELETE FROM blocked_purchase_tokens WHERE id IN ({$fph})");
        $del->execute($foundIds);
        $removed = $del->rowCount();
        if ($hashes) {
            $hashList = array_keys($hashes);
            $hph = implode(',', array_fill(0, count($hashList), '?'));
            $pdo->prepare(
                "UPDATE bazaar_purchases SET verification_status = 'bazaar_api_error', updated_at = UTC_TIMESTAMP()
                 WHERE purchase_token_hash IN ({$hph}) AND verification_status IN ('refunded_revoked', 'replay_blocked')"
            )->execute($hashList);
            $pdo->prepare(
                "UPDATE subscriptions SET status = 'expired' WHERE status = 'revoked' AND purchase_token_hash IN ({$hph})"
            )->execute($hashList);
        }
        Security::auditLog($pdo, $adminId, 'unblock_blocked_tokens', 'purchase', implode(',', $foundIds), "توکن‌های آزادشده: {$removed}");
        apiOk(['unblocked' => $removed, 'removedBlocks' => $removed]);
    }

    if ($method === 'POST' && (string) ($body['action'] ?? '') === 'unblock_all') {
        // رفع مسدودی همه توکن‌های بن‌بست‌شده — از جمله توکن‌هایی که ردیف خریدشان حذف شده
        // (در جدول blocked_purchase_tokens مانده‌اند ولی در فهرست خریدها دیده نمی‌شوند).
        $cnt = (int) $pdo->query('SELECT COUNT(*) FROM blocked_purchase_tokens')->fetchColumn();
        if ($cnt <= 0) {
            apiFail('هیچ توکن مسدودی ثبت نشده است.');
        }
        $pdo->exec('DELETE FROM blocked_purchase_tokens');
        $pdo->exec(
            "UPDATE bazaar_purchases SET verification_status = 'bazaar_api_error', updated_at = UTC_TIMESTAMP()
             WHERE verification_status IN ('refunded_revoked', 'replay_blocked')"
        );
        $pdo->exec("UPDATE subscriptions SET status = 'expired' WHERE status = 'revoked'");
        Security::auditLog($pdo, $adminId, 'unblock_all_purchases', 'purchase', (string) $cnt);
        apiOk(['unblocked' => $cnt, 'removedBlocks' => $cnt]);
    }
}

/* ------------------------------------------------------------------ */
/* Notifications + remote dialogs                                       */
/* ------------------------------------------------------------------ */

if ($section === 'notifications') {
    if ($method === 'GET') {
        $notifRows = $pdo->query('SELECT * FROM app_notifications ORDER BY id DESC LIMIT 200')->fetchAll();
        // ترمیم خودکار دیالوگ‌های قدیمی که با max_version_code=0 ساخته شده بودند و هرگز تحویل نمی‌شدند
        $healed = $pdo->exec('UPDATE remote_dialogs SET max_version_code = 999999 WHERE is_active = 1 AND max_version_code = 0');
        if ($healed > 0) {
            Security::auditLog($pdo, $adminId, 'heal_dialog_max_version', 'dialog', 'auto', "ترمیم {$healed} دیالوگ");
        }
        $dialogRows = $pdo->query('SELECT * FROM remote_dialogs ORDER BY id DESC LIMIT 200')->fetchAll();
        $notifications = [];
        foreach ($notifRows as $r) {
            $targetIds = array_values(array_filter(array_map('intval', explode(',', (string) ($r['target_user_ids'] ?? '')))));
            $ch = (string) ($r['delivery_channel'] ?? 'both');
            $showPush = array_key_exists('show_push', $r) && $r['show_push'] !== null ? ((int) $r['show_push'] === 1) : ($ch !== 'in_app');
            $showDashboard = array_key_exists('show_dashboard', $r) && $r['show_dashboard'] !== null ? ((int) $r['show_dashboard'] === 1) : ($ch !== 'push');
            $showInApp = array_key_exists('show_in_app', $r) && $r['show_in_app'] !== null ? ((int) $r['show_in_app'] === 1) : ($ch !== 'push');
            $notifications[] = [
                'id' => (int) $r['id'],
                'title' => (string) $r['title'],
                'body' => (string) $r['body'],
                'notifType' => (string) ($r['notif_type'] ?: 'info'),
                'deliveryChannel' => $ch,
                'showPush' => $showPush,
                'showDashboard' => $showDashboard,
                'showInApp' => $showInApp,
                'targetScope' => (string) ($r['target_scope'] ?: 'all'),
                'targetUserIds' => $targetIds,
                'targetUserCount' => count($targetIds),
                'targetMarket' => (string) ($r['target_market'] ?: 'all'),
                'actionText' => (string) ($r['action_text'] ?: ''),
                'actionUrl' => (string) ($r['action_url'] ?: ''),
                'promoCode' => (string) ($r['promo_code'] ?: ''),
                'expiresAt' => isset($r['expires_at']) ? (string) ($r['expires_at'] ?: '') : '',
                'isActive' => (int) $r['is_active'] === 1,
                'createdByAdmin' => (string) ($r['created_by_admin_id'] ?: ''),
                'createdAt' => (string) $r['created_at'],
            ];
        }
        $dialogs = [];
        foreach ($dialogRows as $r) {
            $targetIds = array_values(array_filter(array_map('intval', explode(',', (string) ($r['target_user_ids'] ?? '')))));
            $dialogs[] = [
                'id' => (int) $r['id'],
                'title' => (string) $r['title'],
                'body' => (string) $r['body'],
                'dialogType' => (string) ($r['dialog_type'] ?: 'info'),
                'targetScope' => (string) ($r['target_scope'] ?: 'all'),
                'targetUserIds' => $targetIds,
                'targetUserCount' => count($targetIds),
                'targetMarket' => (string) ($r['target_market'] ?: 'all'),
                'isMandatory' => (int) $r['is_mandatory'] === 1,
                'ctaText' => (string) ($r['cta_text'] ?: ''),
                'ctaUrl' => (string) ($r['cta_url'] ?: ''),
                'promoCode' => (string) ($r['promo_code'] ?: ''),
                'minVersionCode' => (int) ($r['min_version_code'] ?? 0),
                'maxVersionCode' => (int) ($r['max_version_code'] ?? 0),
                'endsAt' => isset($r['ends_at']) ? (string) ($r['ends_at'] ?: '') : '',
                'isActive' => (int) $r['is_active'] === 1,
                'viewsCount' => (int) ($r['views_count'] ?? 0),
                'createdAt' => (string) $r['created_at'],
            ];
        }
        apiOk([
            'notifications' => $notifications,
            'dialogs' => $dialogs,
            'notifStats' => [
                'active' => count(array_filter($notifications, static fn (array $n): bool => $n['isActive'])),
                'total' => count($notifications),
            ],
            'dialogStats' => [
                'active' => count(array_filter($dialogs, static fn (array $d): bool => $d['isActive'])),
                'total' => count($dialogs),
            ],
        ]);
    }
    if ($method === 'POST') {
        $type = bStr($body, 'type', 'notif');
        $title = mb_substr(bStr($body, 'title'), 0, 190);
        $bodyText = mb_substr(bStr($body, 'body'), 0, 4000);
        if ($title === '' || $bodyText === '') {
            apiFail('عنوان و متن الزامی است.');
        }
        $scope = bStr($body, 'targetScope', 'all');
        if (!in_array($scope, ['all', 'vip', 'trial', 'free', 'guest', 'user'], true)) {
            $scope = 'all';
        }
        $market = bStr($body, 'targetMarket', 'all');
        if (!in_array($market, ['all', 'bazaar', 'myket', 'direct'], true)) {
            $market = 'all';
        }
        // ارسال به کاربران مشخص: لیست شناسه کاربران هدف دریافت و اعتبارسنجی می‌شود
        $targetUserIds = targetUserIdsFromBody($pdo, $body);
        if ($scope === 'user' && !$targetUserIds) {
            apiFail('برای ارسال به کاربر مشخص، حداقل یک کاربر از لیست انتخاب کنید.');
        }
        $targetUserId = $targetUserIds ? (int) $targetUserIds[0] : null;
        $targetUserIdsCsv = $targetUserIds ? targetUserIdsToCsv($targetUserIds) : '';

        // ===== نسخه 2.0.13: عملکرد دکمه (باز شدن صفحه/دیالوگ خاص در اپ) =====
        $actionText = mb_substr(bStr($body, 'actionText'), 0, 80);
        $actionUrl = '';
        $actionTarget = bStr($body, 'actionTarget', 'none');
        $customActionUrl = trim(bStr($body, 'customActionUrl'));
        $targetMap = [
            'none' => '',
            'gift' => 'app://gift',
            'subscription' => 'app://subscription',
            'inbox' => 'app://inbox',
            'blocked' => 'app://blocked',
            'reports' => 'app://reports',
            'settings' => 'app://settings',
            'account' => 'app://account',
            'themes' => 'app://themes',
            'rules' => 'app://rules',
            'notifications' => 'app://notifications',
            'about' => 'app://about',
        ];
        if (array_key_exists($actionTarget, $targetMap)) {
            $actionUrl = $targetMap[$actionTarget];
        } elseif ($actionTarget === 'custom' && $customActionUrl !== '') {
            if (preg_match('#^https://#i', $customActionUrl)) {
                $actionUrl = mb_substr($customActionUrl, 0, 500);
            } else {
                apiFail('لینک سفارشی دکمه فقط می‌تواند https:// باشد (برای مسیرهای داخل برنامه از فهرست انتخاب کنید).');
            }
        }

        // ===== نسخه 2.0.13: کد هدیه همراه پیام — همان لحظه ساخته و به پیام الصاق می‌شود =====
        $promoCode = mb_substr(bStr($body, 'promoCode'), 0, 48);
        $giftDays = bInt($body, 'giftDays', 0);
        $giftMaxUses = bInt($body, 'giftMaxUses', 1000);
        if ($giftDays > 0) {
            if ($giftDays < 1 || $giftDays > 3650) {
                apiFail('تعداد روز کد هدیه باید بین ۱ تا ۳۶۵۰ باشد.');
            }
            // تولید کد یکتا با همان الگوی امن بخش تخفیف‌ها
            $alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
            $giftCode = 'SP' . substr(str_shuffle(str_repeat($alphabet, 6)), 0, 8);
            $giftChk = $pdo->prepare('SELECT id FROM promo_codes WHERE code = ? LIMIT 1');
            for ($try = 0; $try < 8; $try++) {
                $giftChk->execute([$giftCode]);
                if (!$giftChk->fetchColumn()) {
                    break;
                }
                $giftCode = 'SP' . substr(str_shuffle(str_repeat($alphabet, 6)), 0, 8);
            }
            $pdo->prepare(
                'INSERT INTO promo_codes (code, target_user_id, target_user_ids, target_market, code_type, bonus_days, discount_percent, discount_plan_code, note_fa, max_uses, is_active, expires_at)
                 VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?)'
            )->execute([
                $giftCode,
                $targetUserId,
                $targetUserIdsCsv !== '' ? $targetUserIdsCsv : null,
                $market,
                'gift_days',
                $giftDays,
                0,
                '',
                mb_substr("هدیه همراه پیام: {$title}", 0, 190),
                max(1, $giftMaxUses),
                null,
            ]);
            $promoCode = $giftCode;
            if (!str_contains($bodyText, $giftCode)) {
                $bodyText = $bodyText . "\n🎁 کد هدیه شما: {$giftCode}";
            }
            if ($actionUrl === '' || $actionUrl === 'app://gift') {
                // کد هدیه همیشه همراه لینک دیالوگ ثبت کد می‌آید تا در اپ پیش‌پرشده باشد
                $actionUrl = 'app://gift?code=' . rawurlencode($giftCode);
            }
            if ($actionText === '') {
                $actionText = 'ثبت کد هدیه';
            }
            Security::auditLog($pdo, $adminId, 'create_gift_with_message', 'promo_code', $giftCode, "{$giftDays} روز");
        }

        // ===== نسخه 2.0.13: مدت اعتبار پیام (TTL) — بعد از این مدت دیگر برای کسی ارسال/نمایش نمی‌شود =====
        $ttlHours = bInt($body, 'ttlHours', 0);
        $ttlUntilSql = ($ttlHours > 0) ? gmdate('Y-m-d H:i:s', time() + ($ttlHours * 3600)) : null;

        if ($type === 'dialog') {
            // نسخه ۰ یعنی «همه نسخه‌ها»؛ بدون این پیش‌فرض، max_version_code=0 می‌شد
            // و دیالوگ هرگز به هیچ نسخه‌ای از اپ تحویل داده نمی‌شد (باگ دریافت‌نشدن دیالوگ‌ها).
            $minVc = bInt($body, 'minVersionCode', 1);
            $minVc = ($minVc > 0) ? $minVc : 1;
            $maxVc = bInt($body, 'maxVersionCode', 999999);
            $maxVc = ($maxVc > 0) ? $maxVc : 999999;
            $pdo->prepare(
                "INSERT INTO remote_dialogs (title, body, dialog_type, target_scope, target_user_id, target_user_ids, target_market, is_mandatory, dismissible, cta_text, cta_url, promo_code, min_version_code, max_version_code, is_active, include_new_users, max_recipients, ends_at)
                 VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?, ?, ?, ?, 1, 1, 0, ?)"
            )->execute([
                $title,
                $bodyText,
                in_array(bStr($body, 'dialogType', 'info'), ['info', 'warning', 'update'], true) ? bStr($body, 'dialogType', 'info') : 'info',
                $scope,
                $targetUserId,
                $targetUserIdsCsv !== '' ? $targetUserIdsCsv : null,
                $market,
                !empty($body['isMandatory']) ? 1 : 0,
                bStr($body, 'ctaText') !== '' ? mb_substr(bStr($body, 'ctaText'), 0, 64) : ($actionText !== '' ? $actionText : null),
                bStr($body, 'ctaUrl') !== '' ? mb_substr(bStr($body, 'ctaUrl'), 0, 512) : ($actionUrl !== '' ? $actionUrl : null),
                ($promoCode !== '' ? $promoCode : null),
                $minVc,
                $maxVc,
                $ttlUntilSql,
            ]);
            $newId = (int) $pdo->lastInsertId();
            Security::auditLog($pdo, $adminId, 'create_dialog', 'dialog', (string) $newId, $title);
            apiOk(['id' => $newId]);
        }
        $notifType = bStr($body, 'notifType', 'info');
        if (!in_array($notifType, ['info', 'offer', 'alert', 'update', 'vip_gift'], true)) {
            $notifType = 'info';
        }
        $hasDisplayFlags = array_key_exists('showPush', $body) || array_key_exists('showDashboard', $body) || array_key_exists('showInApp', $body);
        if ($hasDisplayFlags) {
            $showPush = bBool($body, 'showPush', false);
            $showDashboard = bBool($body, 'showDashboard', false);
            $showInApp = bBool($body, 'showInApp', false);
        } else {
            $dcFallback = bStr($body, 'deliveryChannel', 'both');
            if (!in_array($dcFallback, ['push', 'in_app', 'both'], true)) {
                $dcFallback = 'both';
            }
            $showPush = $dcFallback !== 'in_app';
            $showDashboard = $dcFallback !== 'push';
            $showInApp = $dcFallback !== 'push';
        }
        if (!$showPush && !$showDashboard && !$showInApp) {
            apiFail('حداقل یکی از محل‌های نمایش اعلان را انتخاب کنید.', 422);
        }
        $deliveryChannel = ($showPush && ($showDashboard || $showInApp))
            ? 'both'
            : ($showPush ? 'push' : 'in_app');
        $pdo->prepare(
            "INSERT INTO app_notifications (title, body, notif_type, delivery_channel, show_push, show_dashboard, show_in_app, priority, target_scope, target_user_id, target_user_ids, target_market, action_text, action_url, promo_code, is_active, include_new_users, max_recipients, created_by_admin_id, expires_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, 'high', ?, ?, ?, ?, ?, ?, ?, 1, 1, 0, ?, ?)"
        )->execute([
            $title,
            $bodyText,
            $notifType,
            $deliveryChannel,
            $showPush ? 1 : 0,
            $showDashboard ? 1 : 0,
            $showInApp ? 1 : 0,
            $scope,
            $targetUserId,
            $targetUserIdsCsv !== '' ? $targetUserIdsCsv : null,
            $market,
            bStr($body, 'actionText') !== '' ? mb_substr(bStr($body, 'actionText'), 0, 64) : ($actionText !== '' ? $actionText : null),
            bStr($body, 'actionUrl') !== '' ? mb_substr(bStr($body, 'actionUrl'), 0, 512) : ($actionUrl !== '' ? $actionUrl : null),
            ($promoCode !== '' ? $promoCode : null),
            $adminId,
            $ttlUntilSql,
        ]);
        $newId = (int) $pdo->lastInsertId();
        Security::auditLog($pdo, $adminId, 'create_app_notification', 'notification', (string) $newId, $title);
        apiOk(['id' => $newId]);
    }
    if ($method === 'PATCH') {
        $ids = idsFromBody($body);
        $type = bStr($body, 'type', 'notif') === 'dialog' ? 'dialog' : 'notif';
        $singleId = (int) qp('id');
        if (!$ids && $singleId > 0) {
            $title = bStr($body, 'title');
            $bodyText = bStr($body, 'body');
            $active = bBool($body, 'isActive');
            $set = [];
            $params = [];
            if ($title !== '') {
                $set[] = 'title = ?';
                $params[] = mb_substr($title, 0, 190);
            }
            if ($bodyText !== '') {
                $set[] = 'body = ?';
                $params[] = mb_substr($bodyText, 0, 4000);
            }
            if (isset($body['isActive'])) {
                $set[] = 'is_active = ?';
                $params[] = $active ? 1 : 0;
            }
            if ($type === 'notif' && (array_key_exists('showPush', $body) || array_key_exists('showDashboard', $body) || array_key_exists('showInApp', $body))) {
                $curStmt = $pdo->prepare('SELECT delivery_channel, show_push, show_dashboard, show_in_app FROM app_notifications WHERE id = ? LIMIT 1');
                $curStmt->execute([$singleId]);
                $cur = $curStmt->fetch();
                if (!$cur) {
                    apiFail('اعلان یافت نشد.', 404);
                }
                $curCh = (string) ($cur['delivery_channel'] ?? 'both');
                $curPush = isset($cur['show_push']) ? ((int) $cur['show_push'] === 1) : ($curCh !== 'in_app');
                $curDash = isset($cur['show_dashboard']) ? ((int) $cur['show_dashboard'] === 1) : ($curCh !== 'push');
                $curInApp = isset($cur['show_in_app']) ? ((int) $cur['show_in_app'] === 1) : ($curCh !== 'push');
                $showPush = array_key_exists('showPush', $body) ? bBool($body, 'showPush', $curPush) : $curPush;
                $showDashboard = array_key_exists('showDashboard', $body) ? bBool($body, 'showDashboard', $curDash) : $curDash;
                $showInApp = array_key_exists('showInApp', $body) ? bBool($body, 'showInApp', $curInApp) : $curInApp;
                if (!$showPush && !$showDashboard && !$showInApp) {
                    apiFail('حداقل یکی از محل‌های نمایش اعلان را انتخاب کنید.', 422);
                }
                $deliveryChannel = ($showPush && ($showDashboard || $showInApp))
                    ? 'both'
                    : ($showPush ? 'push' : 'in_app');
                $set[] = 'show_push = ?';
                $params[] = $showPush ? 1 : 0;
                $set[] = 'show_dashboard = ?';
                $params[] = $showDashboard ? 1 : 0;
                $set[] = 'show_in_app = ?';
                $params[] = $showInApp ? 1 : 0;
                $set[] = 'delivery_channel = ?';
                $params[] = $deliveryChannel;
            }
            if (!$set) {
                apiFail('چیزی برای بروزرسانی ارسال نشده است.');
            }
            $params[] = $singleId;
            $table = $type === 'dialog' ? 'remote_dialogs' : 'app_notifications';
            $pdo->prepare("UPDATE {$table} SET " . implode(', ', $set) . ' WHERE id = ?')->execute($params);
            Security::auditLog($pdo, $adminId, 'update_' . ($type === 'dialog' ? 'dialog' : 'notification'), $type, (string) $singleId);
            apiOk(['ok' => true]);
        }
        if (!$ids) {
            apiFail('موردی انتخاب نشده است.');
        }
        $action = bStr($body, 'action');
        $active = $action === 'activate' ? 1 : 0;
        $table = $type === 'dialog' ? 'remote_dialogs' : 'app_notifications';
        $ph = implode(',', array_fill(0, count($ids), '?'));
        $pdo->prepare("UPDATE {$table} SET is_active = ? WHERE id IN ({$ph})")->execute(array_merge([$active], $ids));
        Security::auditLog($pdo, $adminId, 'bulk_toggle_' . ($type === 'dialog' ? 'dialogs' : 'notifications'), $type, implode(',', $ids));
        apiOk(['updated' => count($ids)]);
    }
    if ($method === 'DELETE') {
        $ids = idsFromBody($body);
        if (!$ids) {
            apiFail('موردی انتخاب نشده است.');
        }
        $type = bStr($body, 'type', 'notif') === 'dialog' ? 'dialog' : 'notif';
        $table = $type === 'dialog' ? 'remote_dialogs' : 'app_notifications';
        $ph = implode(',', array_fill(0, count($ids), '?'));
        if ($type === 'dialog') {
            $pdo->prepare("DELETE FROM remote_dialog_deliveries WHERE dialog_id IN ({$ph})")->execute($ids);
        } else {
            $pdo->prepare("DELETE FROM app_notification_deliveries WHERE notification_id IN ({$ph})")->execute($ids);
        }
        $pdo->prepare("DELETE FROM {$table} WHERE id IN ({$ph})")->execute($ids);
        Security::auditLog($pdo, $adminId, 'bulk_delete_' . ($type === 'dialog' ? 'dialogs' : 'notifications'), $type, implode(',', $ids));
        apiOk(['ok' => true]);
    }
}

/* ------------------------------------------------------------------ */
/* Spam bank: crowd reports + rules                                     */
/* ------------------------------------------------------------------ */

if ($section === 'spam') {
    if ($method === 'GET') {
        [$page, $perPage, $offset] = paginationParams(50);
        $repWhere = [];
        $repParams = [];
        $status = qp('status');
        if (in_array($status, ['pending', 'approved', 'rejected'], true)) {
            $repWhere[] = 'r.status = ?';
            $repParams[] = $status;
        }
        $kind = qp('kind');
        if (in_array($kind, ['ad_spam', 'suspicious_fraud'], true)) {
            $repWhere[] = 'r.report_kind = ?';
            $repParams[] = $kind;
        }
        $q = qp('q');
        if ($q !== '') {
            $repWhere[] = '(r.sender LIKE ? OR r.report_reason LIKE ? OR r.sample_body LIKE ?)';
            $like = likeEscape($q);
            array_push($repParams, $like, $like, $like);
        }
        $whereSql = $repWhere ? (' WHERE ' . implode(' AND ', $repWhere)) : '';
        $countStmt = $pdo->prepare("SELECT COUNT(*) FROM spam_reports r{$whereSql}");
        $countStmt->execute($repParams);
        $repTotal = (int) $countStmt->fetchColumn();
        $repStmt = $pdo->prepare(
            "SELECT r.*, COALESCE(u.full_name, '') reporter_name FROM spam_reports r LEFT JOIN users u ON u.id = r.user_id{$whereSql}
             ORDER BY FIELD(r.status, 'pending', 'approved', 'rejected'), r.report_count DESC, r.id DESC
             LIMIT {$perPage} OFFSET {$offset}"
        );
        $repStmt->execute($repParams);

        $ruleWhere = [];
        $ruleParams = [];
        $ruleStatus = qp('ruleStatus');
        if (in_array($ruleStatus, ['pending', 'approved', 'rejected'], true)) {
            $ruleWhere[] = "COALESCE(status, 'pending') = ?";
            $ruleParams[] = $ruleStatus;
        }
        if (in_array($kind, ['ad_spam', 'suspicious_fraud'], true)) {
            $ruleWhere[] = 'report_kind = ?';
            $ruleParams[] = $kind;
        }
        if ($q !== '') {
            $ruleWhere[] = '(value LIKE ? OR note LIKE ?)';
            $like = likeEscape($q);
            array_push($ruleParams, $like, $like);
        }
        $ruleWhereSql = $ruleWhere ? (' WHERE ' . implode(' AND ', $ruleWhere)) : '';
        $ruleCountStmt = $pdo->prepare("SELECT COUNT(*) FROM spam_rules{$ruleWhereSql}");
        $ruleCountStmt->execute($ruleParams);
        $ruleTotal = (int) $ruleCountStmt->fetchColumn();
        $ruleStmt = $pdo->prepare(
            "SELECT * FROM spam_rules{$ruleWhereSql}
             ORDER BY FIELD(COALESCE(status, 'pending'), 'pending', 'approved', 'rejected'), id DESC
             LIMIT {$perPage} OFFSET {$offset}"
        );
        $ruleStmt->execute($ruleParams);

        $repStatsStmt = $pdo->query(
            "SELECT
                COALESCE(SUM(status = 'pending'), 0) pending,
                COALESCE(SUM(status = 'approved'), 0) approved,
                COALESCE(SUM(status = 'rejected'), 0) rejected
             FROM spam_reports"
        );
        $repStats = $repStatsStmt->fetch();
        $ruleStatsStmt = $pdo->query(
            "SELECT
                COALESCE(SUM(COALESCE(status, 'pending') = 'pending'), 0) pending,
                COALESCE(SUM(COALESCE(status, 'pending') = 'approved'), 0) approved,
                COALESCE(SUM(COALESCE(status, 'pending') = 'rejected'), 0) rejected,
                COALESCE(SUM(is_active = 1 AND COALESCE(status, 'approved') = 'approved'), 0) active,
                COALESCE(SUM(is_active = 1 AND COALESCE(status, 'approved') = 'approved' AND rule_type = 'PREFIX_BLOCK'), 0) prefixes,
                COALESCE(SUM(is_active = 1 AND COALESCE(status, 'approved') = 'approved' AND rule_type = 'KEYWORD_BLOCK'), 0) keywords
             FROM spam_rules"
        );
        $ruleStats = $ruleStatsStmt->fetch();

        // قواعد دسته‌بندی پیش‌شماره‌ها (بانکی/قبض/خدماتی...) — تعریف‌شده توسط مدیر
        $catRules = [];
        try {
            $catStmt = $pdo->query('SELECT id, prefix_value, category, label_fa, is_active, created_at FROM sender_category_rules ORDER BY id DESC LIMIT 500');
            foreach ($catStmt->fetchAll() as $cr) {
                $catRules[] = [
                    'id' => (int) $cr['id'],
                    'prefix' => (string) $cr['prefix_value'],
                    'category' => (string) $cr['category'],
                    'labelFa' => (string) ($cr['label_fa'] ?? ''),
                    'isActive' => (int) $cr['is_active'] === 1,
                    'createdAt' => (string) $cr['created_at'],
                ];
            }
        } catch (Throwable) {
            $catRules = [];
        }
        apiOk([
            'reports' => array_map('mapSpamReportRow', $repStmt->fetchAll()),
            'reportTotal' => $repTotal,
            'reportPage' => $page,
            'reportTotalPages' => max(1, (int) ceil($repTotal / $perPage)),
            'rules' => array_map('mapSpamRuleRow', $ruleStmt->fetchAll()),
            'ruleTotal' => $ruleTotal,
            'rulePage' => $page,
            'ruleTotalPages' => max(1, (int) ceil($ruleTotal / $perPage)),
            'categoryRules' => $catRules,
            'reportStats' => [
                'pending' => (int) $repStats['pending'],
                'approved' => (int) $repStats['approved'],
                'rejected' => (int) $repStats['rejected'],
            ],
            'ruleStats' => [
                'pending' => (int) ($ruleStats['pending'] ?? 0),
                'approved' => (int) ($ruleStats['approved'] ?? 0),
                'rejected' => (int) ($ruleStats['rejected'] ?? 0),
                'active' => (int) $ruleStats['active'],
                'prefixes' => (int) $ruleStats['prefixes'],
                'keywords' => (int) $ruleStats['keywords'],
            ],
        ]);
    }

    if ($method === 'POST') {
        $type = bStr($body, 'type', 'rule');
        if ($type === 'bulk_import') {
            $lines = $body['lines'] ?? [];
            if (!is_array($lines) || !$lines) {
                apiFail('هیچ خطی برای درون‌ریزی ارسال نشده است.');
            }
            $ruleType = bStr($body, 'ruleType', 'BLACKLIST');
            if (!in_array($ruleType, ['BLACKLIST', 'PREFIX_BLOCK', 'KEYWORD_BLOCK'], true)) {
                $ruleType = 'BLACKLIST';
            }
            $reportKind = bStr($body, 'reportKind') === 'suspicious_fraud' ? 'suspicious_fraud' : 'ad_spam';
            $ruleStatus = bStr($body, 'status', 'pending');
            if (!in_array($ruleStatus, ['pending', 'approved', 'rejected'], true)) {
                $ruleStatus = 'pending';
            }
            $ruleActive = isset($body['isActive']) ? bBool($body, 'isActive', $ruleStatus === 'approved') : ($ruleStatus === 'approved');
            $added = 0;
            $duplicates = 0;
            foreach (array_slice($lines, 0, 2000) as $line) {
                $value = trim((string) (is_scalar($line) ? $line : ''));
                if ($value === '' || str_starts_with($value, '#')) {
                    continue;
                }
                if (upsertSpamRule($pdo, mb_substr($value, 0, 120), $ruleType, $reportKind, 'درون‌ریزی گروهی', 'manual_import', $ruleStatus, $ruleActive)) {
                    $added++;
                } else {
                    $duplicates++;
                }
            }
            if ($added > 0 && $ruleStatus === 'approved' && $ruleActive) {
                Database::bumpBlocklistVersion($pdo);
            }
            Security::auditLog($pdo, $adminId, 'bulk_import_spam', 'spam_rules', $ruleType, "status={$ruleStatus}, added={$added}, dup={$duplicates}");
            apiOk(['added' => $added, 'duplicates' => $duplicates, 'status' => $ruleStatus]);
        }
        if ($type === 'category_rule') {
            // دسته‌بندی شماره یا نام فرستنده: مثلاً «ENBank»، «+9876» یا «9876» → بانکی/قبض/خدماتی
            $prefix = mb_substr(trim(bStr($body, 'prefix')), 0, 60);
            $category = strtoupper(bStr($body, 'category', 'BANK_IMPORTANT'));
            $allowedSenderCategories = ['CONTACTS', 'NON_CONTACTS', 'BANK_IMPORTANT', 'OTP_SECURITY', 'BILLS', 'SERVICE_BILL', 'SUSPICIOUS', 'AD_SPAM', 'PERSONAL'];
            if (!in_array($category, $allowedSenderCategories, true)) {
                apiFail('دسته‌بندی انتخاب‌شده معتبر نیست.');
            }
            $compactPrefix = preg_replace('/\s+/u', '', $prefix) ?? '';
            if ($compactPrefix === '' || mb_strlen($compactPrefix, 'UTF-8') < 2 || mb_strlen($prefix, 'UTF-8') > 40 || !preg_match('/^[\p{L}\p{N}+*#._\-\s]{2,40}$/u', $prefix)) {
                apiFail('شماره یا نام فرستنده باید ۲ تا ۴۰ کاراکتر معتبر (حروف، اعداد یا + * #) باشد.');
            }
            $norm = Security::normalizeSender($prefix);
            if ($norm === '') {
                $norm = mb_strtolower($compactPrefix, 'UTF-8');
            }
            $chk = $pdo->prepare('SELECT id FROM sender_category_rules WHERE normalized_prefix = ? LIMIT 1');
            $chk->execute([$norm]);
            if ($chk->fetchColumn()) {
                apiFail('برای این شماره یا نام فرستنده قبلاً دسته‌بندی ثبت شده است؛ همان را ویرایش کنید.');
            }
            $pdo->prepare('INSERT INTO sender_category_rules (prefix_value, normalized_prefix, category, label_fa) VALUES (?, ?, ?, ?)')
                ->execute([$prefix, $norm, $category, mb_substr(bStr($body, 'labelFa'), 0, 120)]);
            Database::bumpBlocklistVersion($pdo);
            Security::auditLog($pdo, $adminId, 'add_sender_category_rule', 'sender_category_rule', $prefix, $category);
            apiOk(['id' => (int) $pdo->lastInsertId()]);
        }
        $value = mb_substr(bStr($body, 'value'), 0, 120);
        $ruleType = bStr($body, 'ruleType', 'BLACKLIST');
        $reportKind = bStr($body, 'reportKind') === 'suspicious_fraud' ? 'suspicious_fraud' : 'ad_spam';
        $note = mb_substr(bStr($body, 'note'), 0, 190);
        $ruleStatus = bStr($body, 'status', 'pending');
        if (!in_array($ruleStatus, ['pending', 'approved', 'rejected'], true)) {
            $ruleStatus = 'pending';
        }
        $ruleActive = isset($body['isActive']) ? bBool($body, 'isActive', $ruleStatus === 'approved') : ($ruleStatus === 'approved');
        if ($value === '' || !in_array($ruleType, ['BLACKLIST', 'PREFIX_BLOCK', 'KEYWORD_BLOCK'], true)) {
            apiFail('مقدار و نوع قاعده معتبر الزامی است.');
        }
        $created = upsertSpamRule($pdo, $value, $ruleType, $reportKind, $note, 'admin', $ruleStatus, $ruleActive);
        if ($ruleStatus === 'approved' && $ruleActive) {
            Database::bumpBlocklistVersion($pdo);
        }
        Security::auditLog($pdo, $adminId, 'add_spam_rule', 'spam_rule', $value, $ruleStatus);
        apiOk(['created' => $created, 'status' => $ruleStatus]);
    }

    if ($method === 'PATCH') {
        $type = bStr($body, 'type', 'report');
        $ids = idsFromBody($body);
        if ($type === 'report_edit') {
            $editId = ctype_digit($sub) ? (int) $sub : (int) qp('id');
            if ($editId <= 0) {
                apiFail('شناسه گزارش نامعتبر است.');
            }
            $stmt = $pdo->prepare('SELECT * FROM spam_reports WHERE id = ? LIMIT 1');
            $stmt->execute([$editId]);
            $report = $stmt->fetch();
            if (!$report) {
                apiFail('گزارش یافت نشد.', 404);
            }
            $sender = mb_substr(bStr($body, 'sender'), 0, 120);
            $newSender = $sender !== '' ? $sender : (string) $report['sender'];
            $norm = $sender !== '' ? (Security::normalizeSender($sender) ?: $sender) : (string) $report['normalized_sender'];
            $newKindRaw = bStr($body, 'reportKind');
            $effectiveKind = in_array($newKindRaw, ['ad_spam', 'suspicious_fraud'], true)
                ? $newKindRaw
                : (string) ($report['report_kind'] ?: 'ad_spam');
            $newStatusRaw = bStr($body, 'status');
            $effectiveStatus = in_array($newStatusRaw, ['pending', 'approved', 'rejected'], true)
                ? $newStatusRaw
                : (string) $report['status'];

            $dupStmt = $pdo->prepare(
                'SELECT id, report_count, sample_body FROM spam_reports WHERE normalized_sender = ? AND status = ? AND report_kind = ? AND id <> ? LIMIT 1'
            );
            $dupStmt->execute([$norm, $effectiveStatus, $effectiveKind, $editId]);
            $dup = $dupStmt->fetch();
            $targetId = $editId;
            if ($dup) {
                $targetId = (int) $dup['id'];
                $mergedCount = (int) ($dup['report_count'] ?? 1) + max(1, (int) ($report['report_count'] ?? 1));
                $curSample = trim((string) ($report['sample_body'] ?? ''));
                $dupSample = trim((string) ($dup['sample_body'] ?? ''));
                $bestSample = mb_strlen($curSample, 'UTF-8') >= mb_strlen($dupSample, 'UTF-8') ? $curSample : $dupSample;
                $pdo->prepare(
                    'UPDATE spam_reports SET sender = ?, report_count = ?, sample_body = ?, last_reported_at = UTC_TIMESTAMP() WHERE id = ?'
                )->execute([$newSender, $mergedCount, $bestSample, $targetId]);
                $pdo->prepare('DELETE FROM spam_reports WHERE id = ?')->execute([$editId]);
            } else {
                $pdo->prepare(
                    'UPDATE spam_reports SET sender = ?, normalized_sender = ?, report_kind = ?, status = ?, last_reported_at = UTC_TIMESTAMP() WHERE id = ?'
                )->execute([$newSender, $norm, $effectiveKind, $effectiveStatus, $editId]);
            }
            if ($effectiveStatus === 'approved') {
                $fresh = $pdo->prepare('SELECT * FROM spam_reports WHERE id = ? LIMIT 1');
                $fresh->execute([$targetId]);
                $freshRow = $fresh->fetch();
                if ($freshRow) {
                    promoteReportToBank($pdo, $freshRow);
                }
                Database::bumpBlocklistVersion($pdo);
            }
            Security::auditLog($pdo, $adminId, 'moderate_report', 'spam_report', (string) $editId, 'edit');
            apiOk(['ok' => true]);
        }
        if ($type === 'category_rule_toggle') {
            if (!$ids) {
                apiFail('قاعده‌ای انتخاب نشده است.');
            }
            $active = !empty($body['isActive']) ? 1 : 0;
            $ph = implode(',', array_fill(0, count($ids), '?'));
            $pdo->prepare("UPDATE sender_category_rules SET is_active = ?, updated_at = UTC_TIMESTAMP() WHERE id IN ({$ph})")->execute(array_merge([$active], $ids));
            Database::bumpBlocklistVersion($pdo);
            Security::auditLog($pdo, $adminId, 'toggle_sender_category_rule', 'sender_category_rule', implode(',', $ids));
            apiOk(['updated' => count($ids)]);
        }
        if ($type === 'category_rule_edit') {
            $editId = ctype_digit($sub) ? (int) $sub : (int) qp('id');
            if ($editId <= 0) {
                apiFail('شناسه قاعده نامعتبر است.');
            }
            $stmt = $pdo->prepare('SELECT * FROM sender_category_rules WHERE id = ? LIMIT 1');
            $stmt->execute([$editId]);
            $rule = $stmt->fetch();
            if (!$rule) {
                apiFail('قاعده دسته‌بندی یافت نشد.', 404);
            }
            $prefix = mb_substr(trim(bStr($body, 'prefix')), 0, 60);
            if ($prefix !== '') {
                $compactPrefix = preg_replace('/\s+/u', '', $prefix) ?? '';
                if ($compactPrefix === '' || mb_strlen($compactPrefix, 'UTF-8') < 2 || mb_strlen($prefix, 'UTF-8') > 40 || !preg_match('/^[\p{L}\p{N}+*#._\-\s]{2,40}$/u', $prefix)) {
                    apiFail('شماره یا نام فرستنده باید ۲ تا ۴۰ کاراکتر معتبر (حروف، اعداد یا + * #) باشد.');
                }
            }
            $newPrefix = $prefix !== '' ? $prefix : (string) $rule['prefix_value'];
            $category = strtoupper(bStr($body, 'category'));
            $allowedSenderCategories = ['CONTACTS', 'NON_CONTACTS', 'BANK_IMPORTANT', 'OTP_SECURITY', 'BILLS', 'SERVICE_BILL', 'SUSPICIOUS', 'AD_SPAM', 'PERSONAL'];
            if ($category !== '' && !in_array($category, $allowedSenderCategories, true)) {
                apiFail('دسته‌بندی انتخاب‌شده معتبر نیست.');
            }
            $newCategory = $category !== '' ? $category : (string) $rule['category'];
            $compactNew = preg_replace('/\s+/u', '', $newPrefix) ?? '';
            $newNorm = $newPrefix !== (string) $rule['prefix_value'] ? (Security::normalizeSender($newPrefix) ?: mb_strtolower($compactNew, 'UTF-8')) : (string) $rule['normalized_prefix'];
            if ($newNorm !== (string) $rule['normalized_prefix']) {
                $chk = $pdo->prepare('SELECT id FROM sender_category_rules WHERE normalized_prefix = ? AND id <> ? LIMIT 1');
                $chk->execute([$newNorm, $editId]);
                if ($chk->fetchColumn()) {
                    apiFail('برای این شماره یا نام فرستنده قاعده دیگری ثبت شده است.');
                }
            }
            $labelFa = mb_substr(bStr($body, 'labelFa'), 0, 120);
            $pdo->prepare('UPDATE sender_category_rules SET prefix_value = ?, normalized_prefix = ?, category = ?, label_fa = ?, is_active = ?, updated_at = UTC_TIMESTAMP() WHERE id = ?')
                ->execute([
                    $newPrefix,
                    $newNorm,
                    $newCategory,
                    $labelFa !== '' ? $labelFa : (string) ($rule['label_fa'] ?? ''),
                    !empty($body['isActive']) ? 1 : (int) $rule['is_active'],
                    $editId,
                ]);
            Database::bumpBlocklistVersion($pdo);
            Security::auditLog($pdo, $adminId, 'edit_sender_category_rule', 'sender_category_rule', (string) $editId, $newPrefix . ' → ' . $newCategory);
            apiOk(['ok' => true]);
        }
        if ($type === 'rule_moderate') {
            if (!$ids) {
                apiFail('قاعده‌ای انتخاب نشده است.');
            }
            $action = bStr($body, 'action');
            if (!in_array($action, ['approve', 'reject', 'reopen'], true)) {
                apiFail('عملیات نامعتبر است.');
            }
            $ph = implode(',', array_fill(0, count($ids), '?'));
            if ($action === 'approve') {
                $pdo->prepare("UPDATE spam_rules SET status = 'approved', is_active = 1, updated_at = UTC_TIMESTAMP() WHERE id IN ({$ph})")->execute($ids);
            } elseif ($action === 'reject') {
                $pdo->prepare("UPDATE spam_rules SET status = 'rejected', is_active = 0, updated_at = UTC_TIMESTAMP() WHERE id IN ({$ph})")->execute($ids);
            } else {
                $pdo->prepare("UPDATE spam_rules SET status = 'pending', is_active = 0, updated_at = UTC_TIMESTAMP() WHERE id IN ({$ph})")->execute($ids);
            }
            Database::bumpBlocklistVersion($pdo);
            Security::auditLog($pdo, $adminId, 'moderate_spam_rule', 'spam_rule', implode(',', $ids), $action);
            apiOk(['updated' => count($ids)]);
        }
        if ($type === 'rule_toggle') {
            if (!$ids) {
                apiFail('قاعده‌ای انتخاب نشده است.');
            }
            $active = !empty($body['isActive']) ? 1 : 0;
            $ph = implode(',', array_fill(0, count($ids), '?'));
            if ($active === 1) {
                $chkStmt = $pdo->prepare("SELECT COUNT(*) FROM spam_rules WHERE id IN ({$ph}) AND COALESCE(status, 'pending') = 'approved'");
                $chkStmt->execute($ids);
                if ((int) $chkStmt->fetchColumn() === 0) {
                    apiFail('ابتدا قاعده را تایید کنید؛ فقط قواعد تاییدشده برای کاربران فعال می‌شوند.', 422);
                }
                $pdo->prepare("UPDATE spam_rules SET is_active = 1, updated_at = UTC_TIMESTAMP() WHERE id IN ({$ph}) AND COALESCE(status, 'pending') = 'approved'")->execute($ids);
            } else {
                $pdo->prepare("UPDATE spam_rules SET is_active = 0, updated_at = UTC_TIMESTAMP() WHERE id IN ({$ph})")->execute($ids);
            }
            Database::bumpBlocklistVersion($pdo);
            Security::auditLog($pdo, $adminId, 'toggle_spam_rule', 'spam_rule', implode(',', $ids));
            apiOk(['updated' => count($ids)]);
        }
        if ($type === 'rule_edit') {
            $editId = ctype_digit($sub) ? (int) $sub : (int) qp('id');
            if ($editId <= 0) {
                apiFail('شناسه قاعده نامعتبر است.');
            }
            $curStmt = $pdo->prepare('SELECT * FROM spam_rules WHERE id = ? LIMIT 1');
            $curStmt->execute([$editId]);
            $curRule = $curStmt->fetch();
            if (!$curRule) {
                apiFail('قاعده یافت نشد.', 404);
            }
            $value = mb_substr(bStr($body, 'value'), 0, 120);
            $ruleType = bStr($body, 'ruleType', (string) ($curRule['rule_type'] ?: 'BLACKLIST'));
            if (!in_array($ruleType, ['BLACKLIST', 'PREFIX_BLOCK', 'KEYWORD_BLOCK'], true)) {
                $ruleType = (string) ($curRule['rule_type'] ?: 'BLACKLIST');
            }
            $reportKind = bStr($body, 'reportKind', (string) ($curRule['report_kind'] ?: 'ad_spam'));
            $reportKind = $reportKind === 'suspicious_fraud' ? 'suspicious_fraud' : 'ad_spam';
            $curStatus = (string) ($curRule['status'] ?? 'pending');
            if (!in_array($curStatus, ['pending', 'approved', 'rejected'], true)) {
                $curStatus = ((int) ($curRule['is_active'] ?? 0) === 1) ? 'approved' : 'pending';
            }
            $reqStatus = bStr($body, 'status', $curStatus);
            $effectiveStatus = in_array($reqStatus, ['pending', 'approved', 'rejected'], true) ? $reqStatus : $curStatus;
            $reqActive = isset($body['isActive']) ? bBool($body, 'isActive') : ((int) ($curRule['is_active'] ?? 0) === 1);
            $effectiveActive = ($effectiveStatus === 'approved' && $reqActive) ? 1 : 0;
            $noteVal = array_key_exists('note', $body) ? mb_substr(bStr($body, 'note'), 0, 190) : (string) ($curRule['note'] ?? '');

            try {
                if ($value !== '') {
                    $norm = Security::normalizeSpamRuleValue($value, $ruleType);
                    $stored = ($ruleType === 'PREFIX_BLOCK') ? rtrim($value, '%*') . '%' : $value;
                    $pdo->prepare('UPDATE spam_rules SET value = ?, normalized_value = ?, rule_type = ?, report_kind = ?, note = ?, status = ?, is_active = ?, updated_at = UTC_TIMESTAMP() WHERE id = ?')
                        ->execute([$stored, $norm, $ruleType, $reportKind, $noteVal, $effectiveStatus, $effectiveActive, $editId]);
                } else {
                    $pdo->prepare('UPDATE spam_rules SET report_kind = ?, note = ?, status = ?, is_active = ?, updated_at = UTC_TIMESTAMP() WHERE id = ?')
                        ->execute([$reportKind, $noteVal, $effectiveStatus, $effectiveActive, $editId]);
                }
            } catch (\PDOException $e) {
                if ((string) $e->getCode() === '23000') {
                    apiFail('قاعده تکراری با همین مقدار، نوع و دسته از قبل وجود دارد.', 409);
                }
                throw $e;
            }
            Database::bumpBlocklistVersion($pdo);
            Security::auditLog($pdo, $adminId, 'update_spam_rule', 'spam_rule', (string) $editId, $effectiveStatus);
            apiOk(['ok' => true]);
        }
        if ($type === 'report') {
            $action = bStr($body, 'action');
            if (!$ids) {
                apiFail('گزارشی انتخاب نشده است.');
            }
            $ph = implode(',', array_fill(0, count($ids), '?'));
            switch ($action) {
                case 'approve':
                    $requestedKind = bStr($body, 'reportKind');
                    $hasRequestedKind = in_array($requestedKind, ['ad_spam', 'suspicious_fraud'], true);
                    $fetchStmt = $pdo->prepare("SELECT * FROM spam_reports WHERE id IN ({$ph})");
                    $fetchStmt->execute($ids);
                    $banked = 0;
                    foreach ($fetchStmt->fetchAll() as $report) {
                        $rid = (int) $report['id'];
                        $effectiveKind = $hasRequestedKind ? $requestedKind : ((string) ($report['report_kind'] ?: 'ad_spam'));
                        $normSender = (string) ($report['normalized_sender'] ?: Security::normalizeSender((string) $report['sender']));
                        $dupStmt = $pdo->prepare(
                            "SELECT id, report_count, sample_body FROM spam_reports WHERE normalized_sender = ? AND status = 'approved' AND report_kind = ? AND id <> ? LIMIT 1"
                        );
                        $dupStmt->execute([$normSender, $effectiveKind, $rid]);
                        $dup = $dupStmt->fetch();
                        $targetId = $rid;
                        if ($dup) {
                            $targetId = (int) $dup['id'];
                            $mergedCount = (int) ($dup['report_count'] ?? 1) + max(1, (int) ($report['report_count'] ?? 1));
                            $curSample = trim((string) ($report['sample_body'] ?? ''));
                            $dupSample = trim((string) ($dup['sample_body'] ?? ''));
                            $bestSample = mb_strlen($curSample, 'UTF-8') >= mb_strlen($dupSample, 'UTF-8') ? $curSample : $dupSample;
                            $pdo->prepare(
                                'UPDATE spam_reports SET report_count = ?, sample_body = ?, last_reported_at = UTC_TIMESTAMP() WHERE id = ?'
                            )->execute([$mergedCount, $bestSample, $targetId]);
                            $pdo->prepare('DELETE FROM spam_reports WHERE id = ?')->execute([$rid]);
                        } elseif ($report['status'] !== 'approved' || $effectiveKind !== (string) $report['report_kind']) {
                            $pdo->prepare(
                                "UPDATE spam_reports SET status = 'approved', report_kind = ?, last_reported_at = UTC_TIMESTAMP() WHERE id = ?"
                            )->execute([$effectiveKind, $rid]);
                        }
                        $fresh = $pdo->prepare('SELECT * FROM spam_reports WHERE id = ? LIMIT 1');
                        $fresh->execute([$targetId]);
                        $promoteRow = $fresh->fetch() ?: array_merge($report, ['report_kind' => $effectiveKind]);
                        promoteReportToBank($pdo, $promoteRow);
                        $banked++;
                    }
                    if ($banked > 0) {
                        Database::bumpBlocklistVersion($pdo);
                    }
                    break;
                case 'reject':
                    $pdo->prepare("UPDATE spam_reports SET status = 'rejected' WHERE id IN ({$ph})")->execute($ids);
                    break;
                case 'reopen':
                    $pdo->prepare("UPDATE spam_reports SET status = 'pending' WHERE id IN ({$ph})")->execute($ids);
                    break;
                case 'switch_kind':
                    $newKind = bStr($body, 'reportKind') === 'suspicious_fraud' ? 'suspicious_fraud' : 'ad_spam';
                    $pdo->prepare("UPDATE spam_reports SET report_kind = ? WHERE id IN ({$ph})")->execute(array_merge([$newKind], $ids));
                    break;
                default:
                    apiFail('عملیات نامعتبر است.');
            }
            Security::auditLog($pdo, $adminId, 'moderate_report', 'spam_report', implode(',', $ids), $action);
            apiOk(['updated' => count($ids)]);
        }
        apiFail('نوع عملیات نامعتبر است.');
    }

    if ($method === 'DELETE') {
        $ids = idsFromBody($body);
        if (!$ids) {
            apiFail('موردی انتخاب نشده است.');
        }
        $type = bStr($body, 'type', 'rules');
        $ph = implode(',', array_fill(0, count($ids), '?'));
        if ($type === 'report') {
            $pdo->prepare("DELETE FROM spam_reports WHERE id IN ({$ph})")->execute($ids);
            Security::auditLog($pdo, $adminId, 'delete_spam_reports', 'spam_report', implode(',', $ids));
        } elseif (bStr($body, 'ruleType') === 'category_rule' || qp('ruleType') === 'category_rule') {
            $pdo->prepare("DELETE FROM sender_category_rules WHERE id IN ({$ph})")->execute($ids);
            Database::bumpBlocklistVersion($pdo);
            Security::auditLog($pdo, $adminId, 'delete_sender_category_rules', 'sender_category_rule', implode(',', $ids));
        } else {
            $pdo->prepare("DELETE FROM spam_rules WHERE id IN ({$ph})")->execute($ids);
            Database::bumpBlocklistVersion($pdo);
            Security::auditLog($pdo, $adminId, 'bulk_delete_spam_rules', 'spam_rule', implode(',', $ids));
        }
        apiOk(['ok' => true]);
    }
}

/* ------------------------------------------------------------------ */
/* DB backups (JSON)                                                   */
/* ------------------------------------------------------------------ */

if ($section === 'backups') {
    requireSuperAdmin($admin);
    if ($method === 'GET' && $sub === 'download') {
        // دانلود فایل بکاپ روی سیستم مدیر — پوشه storage از وب مسدود است،
        // پس فایل از طریق همین نقطه‌ی احراز هویت‌شده استریم می‌شود.
        $filename = qp('filename');
        try {
            $path = BackupService::resolveSafeBackupPath($filename);
        } catch (\Throwable $e) {
            apiFail($e->getMessage(), 404);
        }
        Security::auditLog($pdo, $adminId, 'db_backup_download', 'db_backup', basename($path));
        while (ob_get_level() > 0) { ob_end_clean(); }
        header('Content-Type: application/json; charset=utf-8');
        header('Content-Disposition: attachment; filename="' . basename($path) . '"');
        header('Content-Length: ' . (string) filesize($path));
        header('X-Content-Type-Options: nosniff');
        header('Cache-Control: no-store');
        readfile($path);
        exit;
    }
    if ($method === 'GET' && $sub === 'meta') {
        // متادیتای فایل بکاپ برای دیالوگ بازیابی (بدون بازگردانی داده)
        $filename = qp('filename');
        if ($filename === '') {
            apiFail('فایل بکاپ انتخاب نشده است.');
        }
        try {
            apiOk(BackupService::readBackupMeta($filename));
        } catch (\Throwable $e) {
            apiFail($e->getMessage(), 422);
        }
    }
    if ($method === 'GET') {
        $rows = array_map('mapBackupRow', BackupService::listBackups());
        $ver = UpdaterService::getCurrentVersion();
        $dbSizeBytes = 0;
        try {
            $sizeStmt = $pdo->prepare('SELECT COALESCE(SUM(data_length + index_length), 0) FROM information_schema.tables WHERE table_schema = DATABASE()');
            $sizeStmt->execute();
            $dbSizeBytes = (int) $sizeStmt->fetchColumn();
        } catch (\Throwable $e) {
        }
        // فهرست بخش‌های قابل بکاپ برای چک‌باکس‌های رابط کاربری
        $availableSections = [];
        foreach (BackupService::SECTIONS as $secKey => $secMeta) {
            $availableSections[] = [
                'key' => $secKey,
                'label' => $secMeta['label'],
                'tables' => $secMeta['tables'],
            ];
        }
        apiOk([
            'backups' => $rows,
            'currentVersion' => (string) $ver['version'],
            'dbSizeBytes' => $dbSizeBytes,
            'availableSections' => $availableSections,
        ]);
    }
    if ($method === 'POST' && $sub === 'restore') {
        $filename = bStr($body, 'filename');
        $mode = bStr($body, 'mode') === 'replace' ? 'replace' : 'merge';
        $sectionsRaw = $body['sections'] ?? [];
        $sections = is_array($sectionsRaw) ? array_values(array_filter($sectionsRaw, 'is_string')) : [];
        if ($filename === '') {
            apiFail('فایل بکاپ انتخاب نشده است.');
        }
        if (!$sections) {
            apiFail('حداقل یک بخش برای بازیابی انتخاب کنید.');
        }
        try {
            $result = BackupService::restoreFromFile($pdo, $filename, $sections, $mode, $adminId);
        } catch (\Throwable $e) {
            apiFail($e->getMessage(), 422);
        }
        apiOk([
            'ok' => true,
            'tables' => (int) $result['tables'],
            'rows' => (int) $result['rows'],
            'sections' => $result['sections'],
            'mode' => $result['mode'],
        ]);
    }
    if ($method === 'POST' && $sub === 'upload') {
        // واردکردن فایل بکاپ JSON (مثلاً دانلودشده روی سیستم مدیر یا از هاست دیگر)
        $f = $_FILES['file'] ?? null;
        if (!is_array($f) || isset($f['error']) && is_array($f['error'])) {
            apiFail('فایلی دریافت نشد.');
        }
        if ((int) ($f['error'] ?? UPLOAD_ERR_NO_FILE) !== UPLOAD_ERR_OK) {
            apiFail('خطا در آپلود فایل بکاپ (کد ' . (int) ($f['error'] ?? 0) . ').');
        }
        try {
            $meta = BackupService::importUploadedFile((string) $f['tmp_name'], $adminId);
        } catch (\Throwable $e) {
            apiFail($e->getMessage(), 422);
        }
        Security::auditLog($pdo, $adminId, 'db_backup_import', 'db_backup', $meta['filename'], 'sections=' . implode(',', $meta['sections']) . ', rows=' . $meta['total_rows']);
        apiOk($meta);
    }
    if ($method === 'POST') {
        $note = mb_substr(bStr($body, 'note'), 0, 180);
        $sectionsRaw = $body['sections'] ?? [];
        $sections = is_array($sectionsRaw)
            ? array_values(array_filter($sectionsRaw, 'is_string'))
            : array_keys(BackupService::SECTIONS);
        if (!$sections) {
            $sections = array_keys(BackupService::SECTIONS);
        }
        try {
            $result = BackupService::createBackup($pdo, $sections, $adminId, $note);
        } catch (\Throwable $e) {
            apiFail($e->getMessage(), 422);
        }
        apiOk([
            'id' => $result['filename'],
            'filename' => $result['filename'],
            'createdAt' => gmdate('Y-m-d H:i:s'),
            'sizeBytes' => $result['size_kb'] * 1024,
            'note' => $note,
            'usersCount' => $result['total_rows'],
            'sections' => $result['sections'],
        ]);
    }
    if ($method === 'DELETE') {
        $ids = $body['ids'] ?? [];
        if (!is_array($ids) || !$ids) {
            apiFail('بکاپی انتخاب نشده است.');
        }
        foreach ($ids as $name) {
            if (is_string($name) && $name !== '') {
                BackupService::deleteBackup($pdo, $name, $adminId);
            }
        }
        apiOk(['ok' => true]);
    }
}

/* ------------------------------------------------------------------ */
/* Security: admins, sessions, policy                                   */
/* ------------------------------------------------------------------ */

if ($section === 'security') {
    if ($method === 'GET') {
        $rows = $pdo->query(
            'SELECT a.*, (SELECT COUNT(*) FROM admin_audit_logs l WHERE l.admin_id = a.id) audit_count FROM admins a ORDER BY a.id'
        )->fetchAll();
        $sessions = [];
        try {
            $pdo->prepare('DELETE FROM admin_sessions WHERE expires_at < UTC_TIMESTAMP()')->execute();
            $sessStmt = $pdo->prepare('SELECT id, session_id, username, ip_address, user_agent, created_at, expires_at FROM admin_sessions WHERE expires_at > UTC_TIMESTAMP() ORDER BY created_at DESC LIMIT 30');
            $sessStmt->execute();
            foreach ($sessStmt->fetchAll() as $s) {
                $sessions[] = [
                    'id' => (int) $s['id'],
                    'username' => (string) $s['username'],
                    'ip' => (string) $s['ip_address'],
                    'userAgent' => (string) $s['user_agent'],
                    'createdAt' => (string) $s['created_at'],
                    'expiresAt' => (string) $s['expires_at'],
                    'current' => hash_equals((string) $s['session_id'], session_id()),
                ];
            }
        } catch (\Throwable $e) {
        }
        apiOk([
            'admins' => array_map('mapAdminRow', $rows),
            'sessions' => $sessions,
            'settings' => [
                'sessionTimeoutMinutes' => (int) Database::getSetting($pdo, 'admin_session_timeout_minutes', '720'),
                'loginMaxAttempts' => (int) Database::getSetting($pdo, 'admin_login_max_attempts', '10'),
            ],
        ]);
    }
    if ($method === 'POST') {
        $action = bStr($body, 'action');
        if ($action === 'create_admin') {
            requireSuperAdmin($admin);
            $username = bStr($body, 'username');
            $email = Security::normalizeEmail(bStr($body, 'email'));
            $password = (string) ($body['password'] ?? '');
            $role = bStr($body, 'role') === 'moderator' ? 'moderator' : 'super_admin';
            if (!preg_match('/^[a-zA-Z0-9_.\-]{3,64}$/', $username)) {
                apiFail('نام کاربری فقط شامل حروف لاتین، عدد، نقطه، خط تیره و زیرخط (۳ تا ۶۴ کاراکتر) باشد.');
            }
            if ($email === '' || mb_strlen($password) < 8) {
                apiFail('ایمیل معتبر و رمز عبور حداقل ۸ کاراکتری الزامی است.');
            }
            $chk = $pdo->prepare('SELECT id FROM admins WHERE username = ? OR email = ? LIMIT 1');
            $chk->execute([$username, $email]);
            if ($chk->fetchColumn()) {
                apiFail('این نام کاربری یا ایمیل قبلاً ثبت شده است.');
            }
            $pdo->prepare("INSERT INTO admins (username, email, password_hash, role, is_active) VALUES (?, ?, ?, ?, 1)")
                ->execute([$username, $email, Security::hashPassword($password), $role]);
            $newId = (int) $pdo->lastInsertId();
            Security::auditLog($pdo, $adminId, 'create_admin_user', 'admin', $username);
            apiOk(['id' => $newId]);
        }
        if ($action === 'change_password') {
            $current = (string) ($body['currentPassword'] ?? '');
            $new = (string) ($body['newPassword'] ?? '');
            if (mb_strlen($new) < 8) {
                apiFail('رمز عبور جدید باید حداقل ۸ کاراکتر باشد.');
            }
            $stmt = $pdo->prepare('SELECT password_hash FROM admins WHERE id = ? LIMIT 1');
            $stmt->execute([$adminId]);
            $hash = (string) $stmt->fetchColumn();
            if (!Security::verifyPassword($current, $hash)) {
                apiFail('رمز عبور فعلی اشتباه است.', 403);
            }
            $pdo->prepare('UPDATE admins SET password_hash = ? WHERE id = ?')->execute([Security::hashPassword($new), $adminId]);
            Security::auditLog($pdo, $adminId, 'update_own_security', 'admin', (string) $adminId);
            apiOk(['ok' => true]);
        }
        if ($action === 'update_settings') {
            requireSuperAdmin($admin);
            $timeout = max(5, min(10080, bInt($body, 'sessionTimeoutMinutes', 720)));
            $attempts = max(3, min(100, bInt($body, 'loginMaxAttempts', 10)));
            Database::setSetting($pdo, 'admin_session_timeout_minutes', (string) $timeout);
            Database::setSetting($pdo, 'admin_login_max_attempts', (string) $attempts);
            Security::auditLog($pdo, $adminId, 'save_security_policy', 'settings', 'security');
            apiOk(['ok' => true]);
        }
        apiFail('عملیات نامعتبر است.');
    }
    if ($method === 'PATCH') {
        requireSuperAdmin($admin);
        $ids = idsFromBody($body);
        if (!$ids) {
            apiFail('مدیری انتخاب نشده است.');
        }
        if (in_array($adminId, $ids, true)) {
            apiFail('نمی‌توانید وضعیت حساب خودتان را تغییر دهید.');
        }
        $active = !empty($body['isActive']) ? 1 : 0;
        if ($active === 0) {
            $chk = $pdo->prepare("SELECT COUNT(*) FROM admins WHERE role = 'super_admin' AND is_active = 1 AND id NOT IN (" . implode(',', array_fill(0, count($ids), '?')) . ')');
            $chk->execute($ids);
            if ((int) $chk->fetchColumn() < 1) {
                apiFail('حداقل یک مدیر کل فعال باید همیشه باقی بماند.');
            }
        }
        $ph = implode(',', array_fill(0, count($ids), '?'));
        $pdo->prepare("UPDATE admins SET is_active = ? WHERE id IN ({$ph})")->execute(array_merge([$active], $ids));
        Security::auditLog($pdo, $adminId, 'toggle_admin_active', 'admin', implode(',', $ids));
        apiOk(['updated' => count($ids)]);
    }
    if ($method === 'DELETE') {
        requireSuperAdmin($admin);
        $ids = idsFromBody($body);
        if (!$ids) {
            apiFail('مدیری انتخاب نشده است.');
        }
        if (in_array($adminId, $ids, true)) {
            apiFail('نمی‌توانید حساب خودتان را حذف کنید.');
        }
        $ph = implode(',', array_fill(0, count($ids), '?'));
        $chk = $pdo->prepare("SELECT COUNT(*) FROM admins WHERE role = 'super_admin' AND id NOT IN ({$ph})");
        $chk->execute($ids);
        if ((int) $chk->fetchColumn() < 1) {
            apiFail('حداقل یک مدیر کل باید همیشه باقی بماند.');
        }
        $pdo->prepare("DELETE FROM admins WHERE id IN ({$ph})")->execute($ids);
        Security::auditLog($pdo, $adminId, 'delete_admin_user', 'admin', implode(',', $ids));
        apiOk(['deleted' => count($ids)]);
    }
}

/* ------------------------------------------------------------------ */
/* Settings + audit log                                                 */
/* ------------------------------------------------------------------ */

function detectedBackendBaseUrl(): string
{
    $isHttps = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off')
        || (strtolower((string) ($_SERVER['HTTP_X_FORWARDED_PROTO'] ?? '')) === 'https')
        || ((int) ($_SERVER['SERVER_PORT'] ?? 0) === 443);
    $scheme = $isHttps ? 'https' : 'http';
    $host = trim((string) ($_SERVER['HTTP_HOST'] ?? ''));
    $scriptDir = rtrim(str_replace('\\', '/', dirname((string) ($_SERVER['SCRIPT_NAME'] ?? '/'))), '/');
    $scriptDir = preg_replace('#/(admin|api)$#', '', $scriptDir) ?? '';
    if ($scriptDir === '.' || $scriptDir === '/') {
        $scriptDir = '';
    }
    $detected = ($host !== '') ? ($scheme . '://' . $host . $scriptDir) : '';
    $envUrl = rtrim(trim(Env::get('APP_URL', '')), '/');
    $base = $envUrl !== '' ? $envUrl : $detected;
    if ($base !== '' && $detected !== '' && str_starts_with($detected, 'https://') && str_starts_with($base, 'http://')) {
        $envHost = (string) parse_url($base, PHP_URL_HOST);
        $detHost = (string) parse_url($detected, PHP_URL_HOST);
        if ($envHost !== '' && strcasecmp($envHost, $detHost) === 0) {
            $base = 'https://' . substr($base, 7);
        }
    }
    if ($base === '') {
        return '';
    }
    if (preg_match('#/api/v1$#', $base)) {
        return $base;
    }
    return $base . '/api/v1';
}

if ($section === 'settings') {
    if ($method === 'GET') {
        $keys = ['welcome_trial_enabled', 'welcome_trial_days', 'guest_trial_enabled', 'guest_trial_days', 'max_devices_per_user', 'offline_grace_hours', 'auto_approve_spam_threshold', 'spam_sync_interval_hours', 'support_email', 'auto_bank_reported_senders'];
        $settings = [];
        foreach ($keys as $k) {
            $settings[$k] = Database::getSetting($pdo, $k, '');
        }
        $logs = $pdo->query(
            'SELECT l.*, COALESCE(a.username, "سیستم") admin_name FROM admin_audit_logs l LEFT JOIN admins a ON a.id = l.admin_id ORDER BY l.id DESC LIMIT 50'
        )->fetchAll();
        $auditLogs = [];
        foreach ($logs as $l) {
            $auditLogs[] = [
                'id' => (int) $l['id'],
                'adminName' => (string) $l['admin_name'],
                'action' => (string) $l['action'],
                'targetType' => (string) ($l['target_type'] ?? ''),
                'details' => (string) ($l['details'] ?? ''),
                'ipAddress' => (string) ($l['ip_address'] ?? ''),
                'createdAt' => (string) $l['created_at'],
            ];
        }
        $isSuper = (($admin['role'] ?? '') === 'super_admin');
        apiOk([
            'settings' => $settings,
            'blocklistVersion' => (int) Database::getSetting($pdo, 'blocklist_version', '1'),
            'androidConfig' => [
                'backendBaseUrl' => detectedBackendBaseUrl(),
                'canViewSecrets' => $isSuper,
                'backendHmacSecret' => $isSuper ? Security::effectiveHmacSecret() : '',
                'hmacSource' => $isSuper ? Security::hmacSecretSource() : '',
            ],
            'auditLogs' => $auditLogs,
        ]);
    }
    if ($method === 'PUT') {
        requireSuperAdmin($admin);
        $in = $body['settings'] ?? [];
        if (!is_array($in)) {
            apiFail('داده تنظیمات ارسال نشده است.');
        }
        $intRules = [
            'welcome_trial_days' => [0, 365],
            'guest_trial_days' => [0, 365],
            'max_devices_per_user' => [1, 10],
            'offline_grace_hours' => [1, 2160],
            'auto_approve_spam_threshold' => [0, 100],
            'spam_sync_interval_hours' => [1, 168],
        ];
        foreach ($intRules as $key => [$min, $max]) {
            if (array_key_exists($key, $in)) {
                $val = max($min, min($max, (int) $in[$key]));
                Database::setSetting($pdo, $key, (string) $val);
            }
        }
        if (array_key_exists('support_email', $in)) {
            $email = Security::normalizeEmail((string) $in['support_email']);
            Database::setSetting($pdo, 'support_email', $email);
        }
        if (array_key_exists('auto_bank_reported_senders', $in)) {
            $val = !empty($in['auto_bank_reported_senders']) ? '1' : '0';
            Database::setSetting($pdo, 'auto_bank_reported_senders', $val);
        }
        if (array_key_exists('welcome_trial_enabled', $in)) {
            $val = !empty($in['welcome_trial_enabled']) ? '1' : '0';
            Database::setSetting($pdo, 'welcome_trial_enabled', $val);
        }
        if (array_key_exists('guest_trial_enabled', $in)) {
            $val = !empty($in['guest_trial_enabled']) ? '1' : '0';
            Database::setSetting($pdo, 'guest_trial_enabled', $val);
        }
        Security::auditLog($pdo, $adminId, 'save_general_settings', 'settings', 'general');
        apiOk(['ok' => true]);
    }
}

/* ------------------------------------------------------------------ */
/* System: version, history, counts                                    */
/* ------------------------------------------------------------------ */

if ($section === 'system') {
    requireSuperAdmin($admin);
    if ($method === 'GET') {
        $ver = UpdaterService::getCurrentVersion();
        $historyRows = $pdo->query(
            'SELECT u.*, a.username admin_name FROM panel_updates u LEFT JOIN admins a ON a.id = u.admin_id ORDER BY u.id DESC LIMIT 40'
        )->fetchAll();
        $counts = [
            'users' => (int) $pdo->query('SELECT COUNT(*) FROM users')->fetchColumn(),
            'subscriptions' => (int) $pdo->query("SELECT COUNT(*) FROM subscriptions WHERE status = 'active' AND expires_at > UTC_TIMESTAMP()")->fetchColumn(),
            'reports' => (int) $pdo->query("SELECT COUNT(*) FROM spam_reports WHERE status = 'pending'")->fetchColumn(),
            'rules' => (int) $pdo->query("SELECT COUNT(*) FROM spam_rules WHERE is_active = 1 AND COALESCE(status, 'approved') = 'approved'")->fetchColumn(),
            'notifications' => (int) $pdo->query('SELECT COUNT(*) FROM app_notifications WHERE is_active = 1')->fetchColumn(),
        ];
        apiOk([
            'version' => (string) $ver['version'],
            'versionCode' => (int) $ver['version_code'],
            'releasedAt' => (string) ($ver['released_at'] ?? ''),
            'history' => array_map('mapUpdateHistoryRow', $historyRows),
            'counts' => $counts,
            'releaseHistory' => UpdaterService::getReleaseHistory($pdo),
        ]);
    }
    if ($method === 'DELETE') {
        $ids = idsFromBody($body);
        if (!$ids) {
            apiFail('رکوردی انتخاب نشده است.');
        }
        $ph = implode(',', array_fill(0, count($ids), '?'));
        $fetchStmt = $pdo->prepare("SELECT id, backup_file FROM panel_updates WHERE id IN ({$ph})");
        $fetchStmt->execute($ids);
        foreach ($fetchStmt->fetchAll() as $row) {
            $backupFile = (string) ($row['backup_file'] ?? '');
            if ($backupFile !== '' && preg_match('/^backup_[a-zA-Z0-9._\-]+\.zip$/', $backupFile)) {
                try {
                    UpdaterService::deleteBackup($pdo, $backupFile, $adminId);
                } catch (\Throwable $e) {
                    // Backup file may already be gone — continue
                }
            }
        }
        $pdo->prepare("DELETE FROM panel_updates WHERE id IN ({$ph})")->execute($ids);
        Security::auditLog($pdo, $adminId, 'bulk_delete_update_backups', 'panel_updates', implode(',', $ids));
        apiOk(['deleted' => count($ids)]);
    }
    if ($method === 'POST' && $sub === 'update') {
        $action = bStr($body, 'action');
        $force = (($_POST['force'] ?? '') === '1' || bStr($body, 'force') === '1');
        if ($action === 'rollback') {
            $historyId = bInt($body, 'historyId');
            if ($historyId <= 0) {
                apiFail('رکورد به‌روزرسانی نامعتبر است.');
            }
            $stmt = $pdo->prepare('SELECT backup_file FROM panel_updates WHERE id = ? LIMIT 1');
            $stmt->execute([$historyId]);
            $backupFile = (string) $stmt->fetchColumn();
            if ($backupFile === '') {
                apiFail('فایل بکاپی برای این رکورد ثبت نشده است.');
            }
            $result = UpdaterService::rollbackBackup($pdo, $backupFile, $adminId);
            apiOk([
                'toVersion' => (string) ($result['version']['version'] ?? ''),
                'restoredFiles' => (int) ($result['restored_files'] ?? 0),
            ]);
        }
        if ($action === 'create_backup') {
            $file = UpdaterService::createBackupSnapshot('manual');
            Security::auditLog($pdo, $adminId, 'panel_manual_backup', 'panel', $file);
            apiOk(['backupFile' => $file]);
        }
        if ($action === 'validate' && !empty($_FILES['file'])) {
            // مرحله ۱: بررسی سلامت بسته — بدون نصب. نتیجه + توکن بسته برگردانده می‌شود.
            $f = $_FILES['file'];
            if (is_array($f['error'])) {
                apiFail('فایل نامعتبر است.');
            }
            $uploadErrors = [
                UPLOAD_ERR_INI_SIZE => 'حجم فایل از سقف آپلود PHP (upload_max_filesize) روی هاست بیشتر است. از MultiPHP INI Editor سی‌پنل مقدار آن را افزایش دهید.',
                UPLOAD_ERR_FORM_SIZE => 'حجم فایل از سقف مجاز فرم بیشتر است.',
                UPLOAD_ERR_PARTIAL => 'فایل فقط به‌صورت ناقص آپلود شد؛ لطفاً دوباره تلاش کنید.',
                UPLOAD_ERR_NO_FILE => 'فایلی برای آپلود دریافت نشد.',
                UPLOAD_ERR_NO_TMP_DIR => 'پوشه موقت PHP روی هاست یافت نشد؛ با پشتیبانی هاست تماس بگیرید.',
                UPLOAD_ERR_CANT_WRITE => 'PHP نتوانست فایل آپلودی را روی دیسک بنویسد؛ دسترسی پوشه‌ها را بررسی کنید.',
                UPLOAD_ERR_EXTENSION => 'یک افزونه PHP فرآیند آپلود فایل را متوقف کرد.',
            ];
            if ((int) $f['error'] !== UPLOAD_ERR_OK) {
                $code = (int) $f['error'];
                apiFail($uploadErrors[$code] ?? ('خطا در آپلود فایل (کد ' . $code . ').'));
            }
            if ((int) $f['size'] > 52428800) {
                apiFail('حجم فایل بروزرسانی بیش از حد مجاز (۵۰ مگابایت) است.');
            }
            $tmpName = (string) $f['tmp_name'];
            if ($tmpName === '' || (!is_uploaded_file($tmpName) && !is_file($tmpName))) {
                apiFail('فایل آپلودی معتبر نیست.');
            }
            try {
                $stored = UpdaterService::storeUploadedPackage($tmpName);
            } catch (\Throwable $e) {
                apiFail($e->getMessage(), 500);
            }
            try {
                $report = UpdaterService::validateUpdatePackage($stored, $force);
            } catch (\Throwable $e) {
                @unlink($stored);
                apiFail($e->getMessage(), 422);
            }
            @unlink($stored);
            Security::auditLog(
                $pdo,
                $adminId,
                'panel_update_validate',
                'panel',
                (string) $report['to']['version'],
                'ok=' . ($report['ok'] ? 1 : 0) . ', files=' . $report['files_count']
            );
            apiOk($report);
        }
        if ($action === 'install') {
            // مرحله ۲: نصب بسته‌ای که پس از آپلود، سلامت آن به‌صورت خودکار تایید شده است.
            $token = bStr($body, 'token');
            if ($token === '') {
                apiFail('شناسه بسته ارسال نشده است. لطفاً فایل ZIP بروزرسانی را دوباره انتخاب کنید تا سلامت بسته بررسی شود.');
            }
            try {
                $result = UpdaterService::applyStagedUpdate($pdo, $token, $adminId, $force);
            } catch (\Throwable $e) {
                apiFail($e->getMessage(), 500);
            }
            apiOk([
                'fromVersion' => (string) $result['from']['version'],
                'toVersion' => (string) $result['to']['version'],
                'filesUpdated' => (int) $result['files_updated'],
                'migrationsRun' => (int) $result['migrations_run'],
                'backupFile' => (string) $result['backup_file'],
                'changelog' => is_array($result['to']['changelog'] ?? null) ? $result['to']['changelog'] : [],
            ]);
        }
        if (!empty($_FILES['file'])) {
            // مسیر قدیمی (سازگاری): آپلود مستقیم و نصب بی‌درنگ — رابط کاربری جدید
            // همیشه از جریان دو مرحله‌ای (بررسی سلامت ← نصب) استفاده می‌کند.
            $f = $_FILES['file'];
            if (is_array($f['error'])) {
                apiFail('فایل نامعتبر است.');
            }
            $uploadErrors = [
                UPLOAD_ERR_INI_SIZE => 'حجم فایل از سقف آپلود PHP (upload_max_filesize) روی هاست بیشتر است. از MultiPHP INI Editor سی‌پنل مقدار آن را افزایش دهید.',
                UPLOAD_ERR_FORM_SIZE => 'حجم فایل از سقف مجاز فرم بیشتر است.',
                UPLOAD_ERR_PARTIAL => 'فایل فقط به‌صورت ناقص آپلود شد؛ لطفاً دوباره تلاش کنید.',
                UPLOAD_ERR_NO_FILE => 'فایلی برای آپلود دریافت نشد.',
                UPLOAD_ERR_NO_TMP_DIR => 'پوشه موقت PHP روی هاست یافت نشد؛ با پشتیبانی هاست تماس بگیرید.',
                UPLOAD_ERR_CANT_WRITE => 'PHP نتوانست فایل آپلودی را روی دیسک بنویسد؛ دسترسی پوشه‌ها را بررسی کنید.',
                UPLOAD_ERR_EXTENSION => 'یک افزونه PHP فرآیند آپلود فایل را متوقف کرد.',
            ];
            if ((int) $f['error'] !== UPLOAD_ERR_OK) {
                $code = (int) $f['error'];
                apiFail($uploadErrors[$code] ?? ('خطا در آپلود فایل (کد ' . $code . ').'));
            }
            if ((int) $f['size'] > 52428800) {
                apiFail('حجم فایل بروزرسانی بیش از حد مجاز (۵۰ مگابایت) است.');
            }
            $tmpName = (string) $f['tmp_name'];
            if ($tmpName === '' || (!is_uploaded_file($tmpName) && !is_file($tmpName))) {
                apiFail('فایل آپلودی معتبر نیست.');
            }
            try {
                $stored = UpdaterService::storeUploadedPackage($tmpName);
            } catch (\Throwable $e) {
                apiFail($e->getMessage(), 500);
            }
            $force = (($_POST['force'] ?? '') === '1' || bStr($body, 'force') === '1');
            try {
                if (!$force) {
                    $info = UpdaterService::inspectPackage($stored);
                    if ($info['is_older'] || $info['is_same']) {
                        @unlink($stored);
                        apiFail('این بسته هم‌نسخه یا قدیمی‌تر از نسخه نصب‌شده است. برای نصب، گزینه «نصب اجباری» را فعال کنید.');
                    }
                }
                $result = UpdaterService::applyUpdatePackage($pdo, $stored, $adminId, true);
                @unlink($stored);
                apiOk([
                    'fromVersion' => (string) $result['from']['version'],
                    'toVersion' => (string) $result['to']['version'],
                    'filesUpdated' => (int) $result['files_updated'],
                    'migrationsRun' => (int) $result['migrations_run'],
                    'backupFile' => (string) $result['backup_file'],
                    'changelog' => is_array($result['to']['changelog'] ?? null) ? $result['to']['changelog'] : [],
                ]);
            } catch (\Throwable $e) {
                @unlink($stored);
                apiFail($e->getMessage(), 500);
            }
        }
        apiFail('درخواست بروزرسانی نامعتبر است.');
    }
    apiFail('درخواست نامعتبر است.', 404);
}

apiFail('مسیر موردنظر یافت نشد.', 404);
