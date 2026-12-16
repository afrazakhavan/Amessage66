<?php
declare(strict_types=1);

namespace SeparePanel;

use PDO;

final class EntitlementService
{
    public static function normalizeAppMarket(?string $raw, bool $allowAll = false): string
    {
        $clean = strtolower(trim((string) ($raw ?? '')));
        if ($clean === 'myket' || $clean === 'ir.mservices.market') {
            return 'myket';
        }
        if ($clean === 'bazaar' || $clean === 'cafebazaar' || $clean === 'cafe_bazaar' || $clean === 'com.farsitel.bazaar') {
            return 'bazaar';
        }
        if ($clean === 'direct' || $clean === 'website' || $clean === 'apk') {
            return 'direct';
        }
        if ($allowAll && ($clean === 'all' || $clean === 'both' || $clean === '')) {
            return 'all';
        }
        return $allowAll ? 'all' : 'bazaar';
    }

    public static function marketLabelFa(?string $market): string
    {
        return match (strtolower(trim((string) $market))) {
            'myket' => 'مایکت',
            'direct' => 'مستقیم',
            'all' => 'همه مارکت‌ها',
            default => 'کافه‌بازار',
        };
    }

    public static function registerOrTouchDevice(
        PDO $pdo,
        int $userId,
        string $deviceHash,
        string $deviceName,
        string $appVersion,
        ?string $hardwareId = null,
        string $appMarket = 'bazaar'
    ): array {
        $cleanHash = substr(preg_replace('/[^A-Za-z0-9_\-:]/', '', $deviceHash) ?? '', 0, 120);
        $cleanHw = self::normalizeHardwareId($hardwareId);
        $cleanMarket = self::normalizeAppMarket($appMarket);
        if ($cleanHash === '') {
            return ['ok' => false, 'error' => 'شناسه دستگاه معتبر ارسال نشده است.', 'code' => 'INVALID_DEVICE'];
        }

        $stmt = $pdo->prepare('SELECT id, is_revoked, hardware_id FROM user_devices WHERE user_id = ? AND device_hash = ? LIMIT 1');
        $stmt->execute([$userId, $cleanHash]);
        $existing = $stmt->fetch();

        if ($existing) {
            if ((int) $existing['is_revoked'] === 1) {
                return ['ok' => false, 'error' => 'دسترسی این دستگاه توسط مدیر یا صاحب حساب مسدود شده است.', 'code' => 'DEVICE_REVOKED'];
            }
            $upd = $pdo->prepare(
                "UPDATE user_devices
                 SET device_name = ?, app_version = ?, app_market = ?, hardware_id = COALESCE(NULLIF(?, ''), hardware_id), last_seen_at = UTC_TIMESTAMP()
                 WHERE id = ?"
            );
            $upd->execute([mb_substr($deviceName, 0, 120), mb_substr($appVersion, 0, 32), $cleanMarket, $cleanHw, $existing['id']]);
            return ['ok' => true, 'device_id' => (int) $existing['id'], 'device_hash' => $cleanHash];
        }

        // Reuse the same physical device slot if the user reinstalled or factory-reset the phone
        if ($cleanHw !== '') {
            $hwStmt = $pdo->prepare('SELECT id, is_revoked FROM user_devices WHERE user_id = ? AND hardware_id = ? ORDER BY last_seen_at DESC LIMIT 1');
            $hwStmt->execute([$userId, $cleanHw]);
            $hwRow = $hwStmt->fetch();
            if ($hwRow) {
                if ((int) $hwRow['is_revoked'] === 1) {
                    return ['ok' => false, 'error' => 'دسترسی این دستگاه توسط مدیر یا صاحب حساب مسدود شده است.', 'code' => 'DEVICE_REVOKED'];
                }
                $updHw = $pdo->prepare('UPDATE user_devices SET device_hash = ?, device_name = ?, app_version = ?, app_market = ?, last_seen_at = UTC_TIMESTAMP() WHERE id = ?');
                $updHw->execute([$cleanHash, mb_substr($deviceName, 0, 120), mb_substr($appVersion, 0, 32), $cleanMarket, $hwRow['id']]);
                return ['ok' => true, 'device_id' => (int) $hwRow['id'], 'device_hash' => $cleanHash];
            }
        }

        $maxDevices = max(1, (int) Database::getSetting($pdo, 'max_devices_per_user', '2'));
        $countStmt = $pdo->prepare('SELECT COUNT(*) FROM user_devices WHERE user_id = ? AND is_revoked = 0');
        $countStmt->execute([$userId]);
        $activeCount = (int) $countStmt->fetchColumn();

        if ($activeCount >= $maxDevices) {
            return [
                'ok' => false,
                'error' => "حداکثر {$maxDevices} دستگاه هم‌زمان برای این حساب مجاز است. لطفاً یکی از دستگاه‌های قبلی را قطع کنید.",
                'code' => 'DEVICE_LIMIT_REACHED',
            ];
        }

        $ins = $pdo->prepare(
            'INSERT INTO user_devices (user_id, device_hash, hardware_id, device_name, app_version, app_market, last_seen_at)
             VALUES (?, ?, ?, ?, ?, ?, UTC_TIMESTAMP())'
        );
        $ins->execute([$userId, $cleanHash, $cleanHw !== '' ? $cleanHw : null, mb_substr($deviceName, 0, 120), mb_substr($appVersion, 0, 32), $cleanMarket]);
        return ['ok' => true, 'device_id' => (int) $pdo->lastInsertId(), 'device_hash' => $cleanHash];
    }

    public static function normalizeDeviceHash(string $raw): string
    {
        return substr(preg_replace('/[^A-Za-z0-9_\-:]/', '', $raw) ?? '', 0, 120);
    }

    public static function normalizeHardwareId(?string $raw): string
    {
        if ($raw === null) {
            return '';
        }
        return substr(preg_replace('/[^A-Za-z0-9_\-:]/', '', trim($raw)) ?? '', 0, 120);
    }

    public static function normalizeGuestCodeCandidate(?string $raw): string
    {
        if ($raw === null) {
            return '';
        }
        $clean = strtoupper(trim((string) $raw));
        if ($clean === '') {
            return '';
        }
        if (preg_match('/^GST-[A-Z0-9\-]{6,32}$/', $clean)) {
            return substr($clean, 0, 40);
        }
        return '';
    }

    /**
     * @param mixed $rawPhones
     * @return list<string>
     */
    public static function normalizeSimPhonesList(mixed $rawPhones): array
    {
        if (is_string($rawPhones)) {
            $rawPhones = preg_split('/[\s,;]+/', $rawPhones) ?: [];
        }
        if (!is_array($rawPhones)) {
            return [];
        }
        $out = [];
        foreach ($rawPhones as $p) {
            $norm = Security::normalizeIranPhone((string) $p);
            if ($norm !== '' && !in_array($norm, $out, true)) {
                $out[] = $norm;
            }
        }
        sort($out, SORT_STRING);
        return array_slice($out, 0, 4);
    }

    /**
     * Generates a strictly unique, deterministic-first GST-XXXX-XXXX-XXXX code anchored to
     * device_hash + normalized SIM numbers (with cryptographic uniqueness guarantee on DB collisions).
     */
    public static function generateUniqueGuestCode(
        PDO $pdo,
        string $deviceHash,
        array $simPhones = [],
        ?string $preferredCandidate = null,
        ?string $fullName = null,
        ?string $sim1Phone = null,
        ?string $sim2Phone = null
    ): string {
        $pref = self::normalizeGuestCodeCandidate($preferredCandidate);
        if ($pref !== '') {
            $chk = $pdo->prepare('SELECT id FROM users WHERE guest_code = ? LIMIT 1');
            $chk->execute([$pref]);
            if (!$chk->fetch()) {
                return $pref;
            }
        }

        $alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
        $alphaLen = strlen($alphabet);
        $encodeBytes = static function (string $bytes) use ($alphabet, $alphaLen): string {
            $chars = [];
            for ($i = 0; $i < 12; $i++) {
                $idx = ord($bytes[$i]) % $alphaLen;
                $chars[] = $alphabet[$idx];
            }
            $raw = implode('', $chars);
            return 'GST-' . substr($raw, 0, 4) . '-' . substr($raw, 4, 4) . '-' . substr($raw, 8, 4);
        };

        $normName = mb_strtolower(preg_replace('/\s+/u', ' ', trim((string) ($fullName ?? ''))) ?? '', 'UTF-8');
        // Match Android normalizeGuestIdentityName: Arabic Yeh/Kaf must map to Persian forms
        $normName = strtr($normName, ["\u{064A}" => "\u{06CC}", "\u{0643}" => "\u{06A9}"]);

        $normS1 = Security::normalizeIranPhone((string) ($sim1Phone ?? ''));
        $normS2 = Security::normalizeIranPhone((string) ($sim2Phone ?? ''));

        if ($normS1 !== '' || $normS2 !== '') {
            $seedInput = 'AMESSAGE_SIM_NAME_V2|' . $normS1 . '|' . $normS2 . '|' . $normName;
        } else {
            // Match Android computeDeterministicGuestCodeFromInputs exactly: device-anchored, no name
            $seedInput = 'AMESSAGE_GUEST_V1|' . strtolower(trim($deviceHash)) . '|' . implode(',', $simPhones);
        }
        $detCode = $encodeBytes(hash('sha256', $seedInput, true));
        $chkDet = $pdo->prepare('SELECT id FROM users WHERE guest_code = ? LIMIT 1');
        $chkDet->execute([$detCode]);
        if (!$chkDet->fetch()) {
            return $detCode;
        }

        for ($attempt = 0; $attempt < 20; $attempt++) {
            $rndCode = $encodeBytes(random_bytes(16));
            $chkRnd = $pdo->prepare('SELECT id FROM users WHERE guest_code = ? LIMIT 1');
            $chkRnd->execute([$rndCode]);
            if (!$chkRnd->fetch()) {
                return $rndCode;
            }
        }

        return 'GST-' . strtoupper(bin2hex(random_bytes(6)));
    }

    /**
     * Resolves an existing user or (when $createIfMissing is true with verified SIM/name identity)
     * creates/updates a unique immutable guest identity anchored to SIM1 + SIM2 + Full Name.
     */
    public static function resolveOrCreateGuestUser(
        PDO $pdo,
        string $deviceHash,
        ?string $clientGuestCode = null,
        array $simPhones = [],
        string $deviceName = 'Android Device',
        string $appVersion = '1.0',
        ?int $authUserId = null,
        ?string $fullName = null,
        ?string $sim1Phone = null,
        ?string $sim2Phone = null,
        bool $createIfMissing = true,
        ?string $hardwareId = null,
        string $appMarket = 'bazaar'
    ): ?array {
        $cleanHash = self::normalizeDeviceHash($deviceHash);
        $cleanHw = self::normalizeHardwareId($hardwareId);
        $cleanMarket = self::normalizeAppMarket($appMarket);
        $cleanClientCode = self::normalizeGuestCodeCandidate($clientGuestCode);
        $normSim1 = Security::normalizeIranPhone((string) ($sim1Phone ?? ''));
        $normSim2 = Security::normalizeIranPhone((string) ($sim2Phone ?? ''));
        $mergedSims = $simPhones;
        if ($normSim1 !== '') {
            array_unshift($mergedSims, $normSim1);
        }
        if ($normSim2 !== '') {
            $mergedSims[] = $normSim2;
        }
        $cleanSims = self::normalizeSimPhonesList($mergedSims);
        if ($normSim1 === '' && $normSim2 === '') {
            if (isset($cleanSims[0])) {
                $normSim1 = $cleanSims[0];
            }
            if (isset($cleanSims[1])) {
                $normSim2 = $cleanSims[1];
            }
        }
        $cleanName = mb_substr(preg_replace('/\s+/u', ' ', trim((string) ($fullName ?? ''))) ?? '', 0, 120);
        if ($cleanName === 'کاربر مهمان') {
            $cleanName = '';
        }

        if ($authUserId !== null && $authUserId > 0) {
            $uStmt = $pdo->prepare('SELECT * FROM users WHERE id = ? LIMIT 1');
            $uStmt->execute([$authUserId]);
            $u = $uStmt->fetch();
            if ($u) {
                try {
                    $pdo->prepare(
                        "UPDATE users
                         SET sim1_phone = COALESCE(NULLIF(sim1_phone, ''), ?),
                             sim2_phone = COALESCE(NULLIF(sim2_phone, ''), ?),
                             hardware_id = COALESCE(NULLIF(hardware_id, ''), ?),
                             app_market = COALESCE(NULLIF(?, ''), app_market),
                             full_name = CASE WHEN (full_name IS NULL OR full_name = '' OR full_name = 'کاربر مهمان') AND ? <> '' THEN ? ELSE full_name END
                         WHERE id = ?"
                    )->execute([
                        $normSim1 !== '' ? $normSim1 : null,
                        $normSim2 !== '' ? $normSim2 : null,
                        $cleanHw !== '' ? $cleanHw : null,
                        $cleanMarket,
                        $cleanName,
                        $cleanName,
                        (int) $u['id'],
                    ]);
                } catch (\Throwable) {
                }
                if ($cleanHash !== '') {
                    self::registerOrTouchDevice($pdo, (int) $u['id'], $cleanHash, $deviceName ?: 'Android Device', $appVersion ?: '1.0', $cleanHw, $cleanMarket);
                }
                $uStmt->execute([$authUserId]);
                return $uStmt->fetch() ?: $u;
            }
        }

        if ($cleanHash === '' && $cleanHw === '' && $cleanClientCode === '' && $normSim1 === '' && $normSim2 === '') {
            return null;
        }

        $existing = null;

        // 1) Look up by immutable guest_code
        if ($cleanClientCode !== '') {
            $gcStmt = $pdo->prepare('SELECT * FROM users WHERE guest_code = ? LIMIT 1');
            $gcStmt->execute([$cleanClientCode]);
            $existing = $gcStmt->fetch() ?: null;
        }

        // 2) Look up by SIM 1 / SIM 2 / primary phone (same SIMs => same user across reinstalls)
        if (!$existing && ($normSim1 !== '' || $normSim2 !== '')) {
            $simClauses = [];
            $simParams = [];
            foreach (array_values(array_unique(array_filter([$normSim1, $normSim2]))) as $sp) {
                $simClauses[] = 'sim1_phone = ?';
                $simClauses[] = 'sim2_phone = ?';
                $simClauses[] = 'phone = ?';
                array_push($simParams, $sp, $sp, $sp);
            }
            if ($simClauses) {
                $sStmt = $pdo->prepare(
                    'SELECT * FROM users WHERE (' . implode(' OR ', $simClauses) . ') ORDER BY is_guest ASC, id ASC LIMIT 1'
                );
                $sStmt->execute($simParams);
                $existing = $sStmt->fetch() ?: null;
            }
        }

        // 3) Look up by persistent hardware_id on users (survives uninstall & factory reset)
        if (!$existing && $cleanHw !== '') {
            $hwStmt = $pdo->prepare('SELECT * FROM users WHERE hardware_id = ? ORDER BY is_guest ASC, id ASC LIMIT 1');
            $hwStmt->execute([$cleanHw]);
            $existing = $hwStmt->fetch() ?: null;
        }

        // 4) Look up by persistent hardware_id on user_devices
        if (!$existing && $cleanHw !== '') {
            $dhwStmt = $pdo->prepare(
                'SELECT u.* FROM user_devices d
                 INNER JOIN users u ON u.id = d.user_id
                 WHERE d.hardware_id = ? AND d.is_revoked = 0
                 ORDER BY d.last_seen_at DESC LIMIT 1'
            );
            $dhwStmt->execute([$cleanHw]);
            $existing = $dhwStmt->fetch() ?: null;
        }

        // 5) Look up by dedicated guest_device_hash
        if (!$existing && $cleanHash !== '') {
            $gStmt = $pdo->prepare('SELECT * FROM users WHERE guest_device_hash = ? LIMIT 1');
            $gStmt->execute([$cleanHash]);
            $existing = $gStmt->fetch() ?: null;
        }

        // 6) Fallback: check if device already bound to an active user in user_devices
        if (!$existing && $cleanHash !== '') {
            $dStmt = $pdo->prepare(
                'SELECT u.* FROM user_devices d
                 INNER JOIN users u ON u.id = d.user_id
                 WHERE d.device_hash = ? AND d.is_revoked = 0
                 ORDER BY d.last_seen_at DESC LIMIT 1'
            );
            $dStmt->execute([$cleanHash]);
            $existing = $dStmt->fetch() ?: null;
        }

        // Pick an unused SIM phone if available for users.phone
        $availableSimPhone = null;
        foreach ($cleanSims as $sp) {
            $pChk = $pdo->prepare('SELECT id FROM users WHERE phone = ? LIMIT 1');
            $pChk->execute([$sp]);
            if (!$pChk->fetch()) {
                $availableSimPhone = $sp;
                break;
            }
        }

        if ($existing) {
            $uid = (int) $existing['id'];
            $hasExistingGenericName = trim((string) ($existing['full_name'] ?? '')) === '' || trim((string) ($existing['full_name'] ?? '')) === 'کاربر مهمان';
            if ($cleanHash !== '' && empty($existing['guest_device_hash'])) {
                try {
                    $pdo->prepare("UPDATE users SET guest_device_hash = ? WHERE id = ? AND (guest_device_hash IS NULL OR guest_device_hash = '')")
                        ->execute([$cleanHash, $uid]);
                } catch (\Throwable) {
                }
            }
            if ($cleanHw !== '' && empty($existing['hardware_id'])) {
                try {
                    $pdo->prepare("UPDATE users SET hardware_id = ? WHERE id = ? AND (hardware_id IS NULL OR hardware_id = '')")
                        ->execute([$cleanHw, $uid]);
                } catch (\Throwable) {
                }
            }
            // Bind the app-generated unique code (کد یکتا) when the account has none; code stays immutable once set
            if ($cleanClientCode !== '' && (string) ($existing['guest_code'] ?? '') === '') {
                try {
                    $ccDup = $pdo->prepare('SELECT id FROM users WHERE guest_code = ? AND id <> ? LIMIT 1');
                    $ccDup->execute([$cleanClientCode, $uid]);
                    if (!$ccDup->fetch()) {
                        $pdo->prepare("UPDATE users SET guest_code = ? WHERE id = ? AND (guest_code IS NULL OR guest_code = '')")
                            ->execute([$cleanClientCode, $uid]);
                    }
                } catch (\Throwable) {
                }
            }
            if ($normSim1 !== '' || $normSim2 !== '') {
                try {
                    $pdo->prepare(
                        "UPDATE users
                         SET sim1_phone = CASE WHEN ? <> '' THEN ? ELSE sim1_phone END,
                             sim2_phone = CASE WHEN ? <> '' THEN ? ELSE sim2_phone END
                         WHERE id = ?"
                    )->execute([$normSim1, $normSim1, $normSim2, $normSim2, $uid]);
                } catch (\Throwable) {
                }
            }
            if ($cleanName !== '' && $hasExistingGenericName) {
                try {
                    $pdo->prepare('UPDATE users SET full_name = ? WHERE id = ?')->execute([$cleanName, $uid]);
                } catch (\Throwable) {
                }
            }
            if (empty($existing['phone']) && $availableSimPhone !== null) {
                try {
                    $pdo->prepare("UPDATE users SET phone = ? WHERE id = ? AND (phone IS NULL OR phone = '')")
                        ->execute([$availableSimPhone, $uid]);
                } catch (\Throwable) {
                }
            }
            if ($cleanMarket !== '' && ($existing['app_market'] ?? '') !== $cleanMarket) {
                try {
                    $pdo->prepare('UPDATE users SET app_market = ? WHERE id = ?')->execute([$cleanMarket, $uid]);
                } catch (\Throwable) {
                }
            }
            if ((int) ($existing['is_guest'] ?? 0) === 1) {
                $pdo->prepare('UPDATE users SET last_login_at = UTC_TIMESTAMP() WHERE id = ?')->execute([$uid]);
            }
            if ($cleanHash !== '') {
                self::registerOrTouchDevice($pdo, $uid, $cleanHash, $deviceName ?: 'Android Device', $appVersion ?: '1.0', $cleanHw, $cleanMarket);
            }
            $refetch = $pdo->prepare('SELECT * FROM users WHERE id = ? LIMIT 1');
            $refetch->execute([$uid]);
            return $refetch->fetch() ?: $existing;
        }

        if (!$createIfMissing || $cleanHash === '') {
            return null;
        }

        // 7) Create brand-new guest user inside transaction (race-safe)
        $pdo->beginTransaction();
        try {
            if ($cleanHw !== '') {
                $recheck = $pdo->prepare('SELECT * FROM users WHERE guest_device_hash = ? OR hardware_id = ? LIMIT 1 FOR UPDATE');
                $recheck->execute([$cleanHash, $cleanHw]);
            } else {
                $recheck = $pdo->prepare('SELECT * FROM users WHERE guest_device_hash = ? LIMIT 1 FOR UPDATE');
                $recheck->execute([$cleanHash]);
            }
            $locked = $recheck->fetch();
            if ($locked) {
                $pdo->commit();
                self::registerOrTouchDevice($pdo, (int) $locked['id'], $cleanHash, $deviceName ?: 'Android Device', $appVersion ?: '1.0', $cleanHw, $cleanMarket);
                return $locked;
            }

            $guestCode = self::generateUniqueGuestCode(
                $pdo,
                $cleanHash,
                $cleanSims,
                $cleanClientCode !== '' ? $cleanClientCode : null,
                $cleanName,
                $normSim1 !== '' ? $normSim1 : null,
                $normSim2 !== '' ? $normSim2 : null
            );
            $randomHash = Security::hashPassword(bin2hex(random_bytes(24)));
            $displayName = $cleanName !== '' ? $cleanName : 'کاربر مهمان';
            $pdo->prepare(
                "INSERT INTO users (phone, sim1_phone, sim2_phone, full_name, auth_provider, app_market, is_guest, guest_code, guest_device_hash, hardware_id, password_hash, last_login_at)
                 VALUES (?, ?, ?, ?, 'guest', ?, 1, ?, ?, ?, ?, UTC_TIMESTAMP())"
            )->execute([
                $availableSimPhone,
                $normSim1 !== '' ? $normSim1 : null,
                $normSim2 !== '' ? $normSim2 : null,
                $displayName,
                $cleanMarket,
                $guestCode,
                $cleanHash,
                $cleanHw !== '' ? $cleanHw : null,
                $randomHash,
            ]);
            $newUid = (int) $pdo->lastInsertId();
            $pdo->commit();
        } catch (\Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            $retryStmt = $pdo->prepare('SELECT * FROM users WHERE guest_device_hash = ? LIMIT 1');
            $retryStmt->execute([$cleanHash]);
            $retryRow = $retryStmt->fetch();
            if ($retryRow) {
                return $retryRow;
            }
            throw $e;
        }

        self::registerOrTouchDevice($pdo, $newUid, $cleanHash, $deviceName ?: 'Android Device', $appVersion ?: '1.0', $cleanHw, $cleanMarket);
        $finalStmt = $pdo->prepare('SELECT * FROM users WHERE id = ? LIMIT 1');
        $finalStmt->execute([$newUid]);
        return $finalStmt->fetch() ?: null;
    }


    /**
     * Registers a new account or logs into an existing account using Mobile Phone + Password (+ Full Name on registration).
     * Multiple phone accounts are allowed on the same physical device, while persistent hardware_id tracks
     * the first registered account so welcome gifts are only granted once per device.
     */
    public static function registerOrLoginWithPhoneAndName(
        PDO $pdo,
        string $phoneRaw,
        string $fullNameRaw,
        string $passwordRaw,
        string $mode,
        string $deviceHash,
        ?string $hardwareId = null,
        string $appMarket = 'bazaar',
        ?string $clientGuestCode = null,
        array $simPhones = [],
        ?string $sim1Phone = null,
        ?string $sim2Phone = null
    ): array {
        $phone = Security::normalizeIranPhone($phoneRaw);
        if ($phone === '') {
            return [
                'ok' => false,
                'http_code' => 422,
                'code' => 'INVALID_PHONE',
                'error' => 'شماره موبایل معتبر ایران وارد کنید (مثلاً 09123456789).',
            ];
        }

        $pwLen = mb_strlen($passwordRaw, 'UTF-8');
        if ($pwLen < 6 || strlen($passwordRaw) > 128) {
            return [
                'ok' => false,
                'http_code' => 422,
                'code' => 'INVALID_PASSWORD',
                'error' => 'رمز عبور باید حداقل ۶ کاراکتر باشد.',
            ];
        }

        $cleanMode = strtolower(trim($mode));
        if (!in_array($cleanMode, ['register', 'login', 'auto'], true)) {
            $cleanMode = 'auto';
        }

        $fullName = mb_substr(preg_replace('/\s+/u', ' ', trim($fullNameRaw)) ?? '', 0, 120);
        if ($cleanMode === 'register' && (mb_strlen($fullName) < 2 || $fullName === 'کاربر مهمان')) {
            return [
                'ok' => false,
                'http_code' => 422,
                'code' => 'INVALID_FULL_NAME',
                'error' => 'لطفاً نام و نام خانوادگی معتبر خود را وارد کنید (حداقل ۲ حرف).',
            ];
        }

        $cleanHash = self::normalizeDeviceHash($deviceHash);
        $cleanHw = self::normalizeHardwareId($hardwareId);
        $cleanMarket = self::normalizeAppMarket($appMarket);
        $cleanClientCode = self::normalizeGuestCodeCandidate($clientGuestCode);

        $normSim1 = Security::normalizeIranPhone((string) ($sim1Phone ?? ''));
        $normSim2 = Security::normalizeIranPhone((string) ($sim2Phone ?? ''));
        $mergedSims = $simPhones;
        if ($normSim1 !== '') {
            array_unshift($mergedSims, $normSim1);
        }
        if ($normSim2 !== '') {
            $mergedSims[] = $normSim2;
        }
        $cleanSims = self::normalizeSimPhonesList($mergedSims);
        if ($normSim1 === '' && $normSim2 === '') {
            if (isset($cleanSims[0])) {
                $normSim1 = $cleanSims[0];
            }
            if (isset($cleanSims[1])) {
                $normSim2 = $cleanSims[1];
            }
        }

        $pdo->beginTransaction();
        try {
            // 1) Security check: if this physical device belongs to a BANNED account, still block access.
            $bannedOwner = null;
            if ($cleanHw !== '') {
                $banHwStmt = $pdo->prepare(
                    "SELECT status, ban_reason FROM users
                     WHERE status <> 'active' AND (hardware_id = ? OR trial_hardware_id = ?)
                     ORDER BY id ASC LIMIT 1 FOR UPDATE"
                );
                $banHwStmt->execute([$cleanHw, $cleanHw]);
                $bannedOwner = $banHwStmt->fetch() ?: null;
            }
            if (!$bannedOwner && $cleanHash !== '') {
                $banDhStmt = $pdo->prepare(
                    "SELECT status, ban_reason FROM users
                     WHERE status <> 'active' AND (guest_device_hash = ? OR trial_device_hash = ?)
                     ORDER BY id ASC LIMIT 1 FOR UPDATE"
                );
                $banDhStmt->execute([$cleanHash, $cleanHash]);
                $bannedOwner = $banDhStmt->fetch() ?: null;
            }
            if ($bannedOwner) {
                $pdo->rollBack();
                $reason = trim((string) ($bannedOwner['ban_reason'] ?? ''));
                return [
                    'ok' => false,
                    'http_code' => 403,
                    'code' => 'ACCOUNT_BANNED',
                    'error' => 'این دستگاه یا حساب مسدود شده است' . ($reason !== '' ? ': ' . $reason : '.'),
                ];
            }

            // 2) Lookup by submitted mobile phone
            $pStmt = $pdo->prepare('SELECT * FROM users WHERE phone = ? LIMIT 1 FOR UPDATE');
            $pStmt->execute([$phone]);
            $existing = $pStmt->fetch() ?: null;

            // 3) Lookup any unclaimed guest row associated with this physical device
            $guest = null;
            if ($cleanHash !== '') {
                $gStmt = $pdo->prepare('SELECT * FROM users WHERE guest_device_hash = ? AND is_guest = 1 LIMIT 1 FOR UPDATE');
                $gStmt->execute([$cleanHash]);
                $guest = $gStmt->fetch() ?: null;
            }
            if (!$guest && $cleanHw !== '') {
                $ghStmt = $pdo->prepare('SELECT * FROM users WHERE hardware_id = ? AND is_guest = 1 LIMIT 1 FOR UPDATE');
                $ghStmt->execute([$cleanHw]);
                $guest = $ghStmt->fetch() ?: null;
            }
            if (!$guest && $cleanClientCode !== '') {
                $gcStmt = $pdo->prepare('SELECT * FROM users WHERE guest_code = ? AND is_guest = 1 LIMIT 1 FOR UPDATE');
                $gcStmt->execute([$cleanClientCode]);
                $guest = $gcStmt->fetch() ?: null;
            }

            $isNewRegistration = false;
            if ($existing) {
                if (($existing['status'] ?? 'active') !== 'active') {
                    $pdo->rollBack();
                    $reason = trim((string) ($existing['ban_reason'] ?? ''));
                    return [
                        'ok' => false,
                        'http_code' => 403,
                        'code' => 'ACCOUNT_BANNED',
                        'error' => 'حساب کاربری شما مسدود شده است' . ($reason !== '' ? ': ' . $reason : '.'),
                    ];
                }
                if ($cleanMode === 'register') {
                    $pdo->rollBack();
                    return [
                        'ok' => false,
                        'http_code' => 409,
                        'code' => 'PHONE_ALREADY_REGISTERED',
                        'error' => 'این شماره موبایل قبلاً ثبت‌نام شده است. لطفاً از بخش «ورود به حساب» با رمز عبور خود وارد شوید.',
                    ];
                }

                $userId = (int) $existing['id'];
                $hasPasswordSet = !empty($existing['password_set_at']) && trim((string) ($existing['password_hash'] ?? '')) !== '';
                $claimLegacyPasswordHash = null;

                if ($hasPasswordSet) {
                    if (!Security::verifyPassword($passwordRaw, (string) $existing['password_hash'])) {
                        $pdo->rollBack();
                        return [
                            'ok' => false,
                            'http_code' => 401,
                            'code' => 'INVALID_CREDENTIALS',
                            'error' => 'شماره موبایل یا رمز عبور نادرست است.',
                        ];
                    }
                } else {
                    // Legacy account created prior to password support: only the verified original device may set its initial password
                    $sameDeviceOwner = false;
                    if ($cleanHw !== '' && (($existing['hardware_id'] ?? '') === $cleanHw || ($existing['trial_hardware_id'] ?? '') === $cleanHw)) {
                        $sameDeviceOwner = true;
                    }
                    if (!$sameDeviceOwner && $cleanHash !== '' && (($existing['guest_device_hash'] ?? '') === $cleanHash || ($existing['trial_device_hash'] ?? '') === $cleanHash)) {
                        $sameDeviceOwner = true;
                    }
                    if (!$sameDeviceOwner && ($cleanHw !== '' || $cleanHash !== '')) {
                        $devCheckStmt = $pdo->prepare(
                            "SELECT id FROM user_devices
                             WHERE user_id = ? AND is_revoked = 0
                               AND ((? <> '' AND hardware_id = ?) OR (? <> '' AND device_hash = ?))
                             LIMIT 1"
                        );
                        $devCheckStmt->execute([$userId, $cleanHw, $cleanHw, $cleanHash, $cleanHash]);
                        if ($devCheckStmt->fetch()) {
                            $sameDeviceOwner = true;
                        }
                    }
                    if (!$sameDeviceOwner) {
                        $pdo->rollBack();
                        return [
                            'ok' => false,
                            'http_code' => 401,
                            'code' => 'INVALID_CREDENTIALS',
                            'error' => 'شماره موبایل یا رمز عبور نادرست است.',
                        ];
                    }
                    $claimLegacyPasswordHash = Security::hashPassword($passwordRaw);
                }

                $inheritedCode = (string) ($existing['guest_code'] ?? '');
                $inheritedDevHash = (string) ($existing['guest_device_hash'] ?? '');

                if ($guest && (int) $guest['id'] !== $userId) {
                    $guestId = (int) $guest['id'];
                    if (($guest['status'] ?? 'active') !== 'active') {
                        $pdo->rollBack();
                        $reason = trim((string) ($guest['ban_reason'] ?? ''));
                        return [
                            'ok' => false,
                            'http_code' => 403,
                            'code' => 'ACCOUNT_BANNED',
                            'error' => 'این دستگاه مسدود شده است' . ($reason !== '' ? ': ' . $reason : '.'),
                        ];
                    }

                    $pdo->prepare('UPDATE subscriptions SET user_id = ? WHERE user_id = ?')->execute([$userId, $guestId]);
                    $pdo->prepare('UPDATE bazaar_purchases SET user_id = ? WHERE user_id = ?')->execute([$userId, $guestId]);
                    $pdo->prepare('UPDATE spam_reports SET user_id = ? WHERE user_id = ?')->execute([$userId, $guestId]);
                    $pdo->prepare('UPDATE user_plan_discounts SET user_id = ? WHERE user_id = ?')->execute([$userId, $guestId]);
                    $pdo->prepare('UPDATE IGNORE app_notification_deliveries SET user_id = ? WHERE user_id = ?')->execute([$userId, $guestId]);
                    $pdo->prepare('DELETE FROM app_notification_deliveries WHERE user_id = ?')->execute([$guestId]);
                    $pdo->prepare('UPDATE IGNORE promo_redemptions SET user_id = ? WHERE user_id = ?')->execute([$userId, $guestId]);
                    $pdo->prepare('DELETE FROM promo_redemptions WHERE user_id = ?')->execute([$guestId]);
                    $pdo->prepare('UPDATE IGNORE user_devices SET user_id = ? WHERE user_id = ?')->execute([$userId, $guestId]);
                    $pdo->prepare('DELETE FROM user_devices WHERE user_id = ?')->execute([$guestId]);

                    if ($inheritedCode === '' && !empty($guest['guest_code'])) {
                        $gcDup = $pdo->prepare('SELECT id FROM users WHERE guest_code = ? AND id <> ? LIMIT 1');
                        $gcDup->execute([(string) $guest['guest_code'], $userId]);
                        if (!$gcDup->fetch()) {
                            $inheritedCode = (string) $guest['guest_code'];
                        }
                    }
                    if ($inheritedDevHash === '' && !empty($guest['guest_device_hash'])) {
                        $dhDup = $pdo->prepare('SELECT id FROM users WHERE guest_device_hash = ? AND id <> ? LIMIT 1');
                        $dhDup->execute([(string) $guest['guest_device_hash'], $userId]);
                        if (!$dhDup->fetch()) {
                            $inheritedDevHash = (string) $guest['guest_device_hash'];
                        }
                    }
                    $pdo->prepare('UPDATE users SET guest_code = NULL, guest_device_hash = NULL, phone = NULL WHERE id = ?')->execute([$guestId]);
                    $pdo->prepare('DELETE FROM users WHERE id = ?')->execute([$guestId]);
                }

                // Bind the app-generated unique code (کد یکتا) when the account has none; immutable once set
                if ($inheritedCode === '' && $cleanClientCode !== '') {
                    $ccDup = $pdo->prepare('SELECT id FROM users WHERE guest_code = ? AND id <> ? LIMIT 1');
                    $ccDup->execute([$cleanClientCode, $userId]);
                    if (!$ccDup->fetch()) {
                        $inheritedCode = $cleanClientCode;
                    }
                }

                if ($inheritedDevHash === '' && $cleanHash !== '') {
                    $dhChk = $pdo->prepare('SELECT id FROM users WHERE guest_device_hash = ? AND id <> ? LIMIT 1');
                    $dhChk->execute([$cleanHash, $userId]);
                    if (!$dhChk->fetch()) {
                        $inheritedDevHash = $cleanHash;
                    }
                }

                $curName = trim((string) ($existing['full_name'] ?? ''));
                $effectiveName = (mb_strlen($fullName) >= 2 && $fullName !== 'کاربر مهمان')
                    ? $fullName
                    : ($curName !== '' && $curName !== 'کاربر مهمان' ? $curName : 'کاربر سپر پیامک');

                if ($claimLegacyPasswordHash !== null) {
                    $pdo->prepare(
                        "UPDATE users
                         SET full_name = ?,
                             password_hash = ?,
                             password_set_at = UTC_TIMESTAMP(),
                             sim1_phone = CASE WHEN ? <> '' THEN ? ELSE sim1_phone END,
                             sim2_phone = CASE WHEN ? <> '' THEN ? ELSE sim2_phone END,
                             hardware_id = COALESCE(NULLIF(hardware_id, ''), ?),
                             app_market = ?,
                             auth_provider = CASE WHEN auth_provider IN ('guest', '') OR is_guest = 1 THEN 'phone' ELSE auth_provider END,
                             is_guest = 0,
                             guest_code = COALESCE(NULLIF(guest_code, ''), ?),
                             guest_device_hash = COALESCE(NULLIF(guest_device_hash, ''), ?),
                             phone_verified_at = COALESCE(phone_verified_at, UTC_TIMESTAMP()),
                             upgraded_at = COALESCE(upgraded_at, UTC_TIMESTAMP()),
                             last_login_at = UTC_TIMESTAMP()
                         WHERE id = ?"
                    )->execute([
                        $effectiveName,
                        $claimLegacyPasswordHash,
                        $normSim1,
                        $normSim1,
                        $normSim2,
                        $normSim2,
                        $cleanHw !== '' ? $cleanHw : null,
                        $cleanMarket,
                        $inheritedCode !== '' ? $inheritedCode : null,
                        $inheritedDevHash !== '' ? $inheritedDevHash : null,
                        $userId,
                    ]);
                } else {
                    $pdo->prepare(
                        "UPDATE users
                         SET full_name = ?,
                             sim1_phone = CASE WHEN ? <> '' THEN ? ELSE sim1_phone END,
                             sim2_phone = CASE WHEN ? <> '' THEN ? ELSE sim2_phone END,
                             hardware_id = COALESCE(NULLIF(hardware_id, ''), ?),
                             app_market = ?,
                             auth_provider = CASE WHEN auth_provider IN ('guest', '') OR is_guest = 1 THEN 'phone' ELSE auth_provider END,
                             is_guest = 0,
                             guest_code = COALESCE(NULLIF(guest_code, ''), ?),
                             guest_device_hash = COALESCE(NULLIF(guest_device_hash, ''), ?),
                             phone_verified_at = COALESCE(phone_verified_at, UTC_TIMESTAMP()),
                             upgraded_at = COALESCE(upgraded_at, UTC_TIMESTAMP()),
                             last_login_at = UTC_TIMESTAMP()
                         WHERE id = ?"
                    )->execute([
                        $effectiveName,
                        $normSim1,
                        $normSim1,
                        $normSim2,
                        $normSim2,
                        $cleanHw !== '' ? $cleanHw : null,
                        $cleanMarket,
                        $inheritedCode !== '' ? $inheritedCode : null,
                        $inheritedDevHash !== '' ? $inheritedDevHash : null,
                        $userId,
                    ]);
                }
            } elseif ($cleanMode === 'login') {
                $pdo->rollBack();
                return [
                    'ok' => false,
                    'http_code' => 404,
                    'code' => 'PHONE_NOT_FOUND',
                    'error' => 'حسابی با این شماره موبایل یافت نشد. برای ثبت‌نام از تب «ساخت حساب جدید» استفاده کنید.',
                ];
            } else {
                if (mb_strlen($fullName) < 2 || $fullName === 'کاربر مهمان') {
                    $pdo->rollBack();
                    return [
                        'ok' => false,
                        'http_code' => 422,
                        'code' => 'INVALID_FULL_NAME',
                        'error' => 'لطفاً نام و نام خانوادگی معتبر خود را وارد کنید (حداقل ۲ حرف).',
                    ];
                }
                $isNewRegistration = true;
                $pwHash = Security::hashPassword($passwordRaw);

                if ($guest) {
                    if (($guest['status'] ?? 'active') !== 'active') {
                        $pdo->rollBack();
                        $reason = trim((string) ($guest['ban_reason'] ?? ''));
                        return [
                            'ok' => false,
                            'http_code' => 403,
                            'code' => 'ACCOUNT_BANNED',
                            'error' => 'حساب مهمان شما مسدود شده است' . ($reason !== '' ? ': ' . $reason : '.'),
                        ];
                    }
                    $userId = (int) $guest['id'];
                    $keepCode = !empty($guest['guest_code']) ? (string) $guest['guest_code'] : null;
                    if ($keepCode === null && $cleanClientCode !== '') {
                        $kcDup = $pdo->prepare('SELECT id FROM users WHERE guest_code = ? AND id <> ? LIMIT 1');
                        $kcDup->execute([$cleanClientCode, $userId]);
                        if (!$kcDup->fetch()) {
                            $keepCode = $cleanClientCode;
                        }
                    }

                    $pdo->prepare(
                        "UPDATE users
                         SET phone = ?,
                             full_name = ?,
                             password_hash = ?,
                             password_set_at = UTC_TIMESTAMP(),
                             sim1_phone = CASE WHEN ? <> '' THEN ? ELSE sim1_phone END,
                             sim2_phone = CASE WHEN ? <> '' THEN ? ELSE sim2_phone END,
                             hardware_id = COALESCE(NULLIF(hardware_id, ''), ?),
                             app_market = ?,
                             auth_provider = 'phone',
                             is_guest = 0,
                             guest_code = COALESCE(NULLIF(guest_code, ''), ?),
                             phone_verified_at = UTC_TIMESTAMP(),
                             upgraded_at = COALESCE(upgraded_at, UTC_TIMESTAMP()),
                             last_login_at = UTC_TIMESTAMP()
                         WHERE id = ?"
                    )->execute([
                        $phone,
                        $fullName,
                        $pwHash,
                        $normSim1,
                        $normSim1,
                        $normSim2,
                        $normSim2,
                        $cleanHw !== '' ? $cleanHw : null,
                        $cleanMarket,
                        $keepCode,
                        $userId,
                    ]);
                } else {
                    // Registering an additional phone number on an already-known device: avoid UNIQUE key collisions on guest_code / guest_device_hash
                    $insertGuestCode = null;
                    if ($cleanClientCode !== '') {
                        $gcChk = $pdo->prepare('SELECT id FROM users WHERE guest_code = ? LIMIT 1');
                        $gcChk->execute([$cleanClientCode]);
                        if (!$gcChk->fetch()) {
                            $insertGuestCode = $cleanClientCode;
                        }
                    }
                    if ($insertGuestCode === null) {
                        // Ensure every new account always owns a deterministic unique code (کد یکتا)
                        $insertGuestCode = self::generateUniqueGuestCode(
                            $pdo,
                            $cleanHash,
                            $cleanSims,
                            null,
                            $fullName,
                            $normSim1 !== '' ? $normSim1 : null,
                            $normSim2 !== '' ? $normSim2 : null
                        );
                    }
                    $insertGuestDevHash = null;
                    if ($cleanHash !== '') {
                        $dhChk = $pdo->prepare('SELECT id FROM users WHERE guest_device_hash = ? LIMIT 1');
                        $dhChk->execute([$cleanHash]);
                        if (!$dhChk->fetch()) {
                            $insertGuestDevHash = $cleanHash;
                        }
                    }

                    $pdo->prepare(
                        "INSERT INTO users (phone, sim1_phone, sim2_phone, full_name, auth_provider, app_market, is_guest, guest_code, guest_device_hash, hardware_id, password_hash, password_set_at, phone_verified_at, upgraded_at, last_login_at)
                         VALUES (?, ?, ?, ?, 'phone', ?, 0, ?, ?, ?, ?, UTC_TIMESTAMP(), UTC_TIMESTAMP(), UTC_TIMESTAMP(), UTC_TIMESTAMP())"
                    )->execute([
                        $phone,
                        $normSim1 !== '' ? $normSim1 : null,
                        $normSim2 !== '' ? $normSim2 : null,
                        $fullName,
                        $cleanMarket,
                        $insertGuestCode,
                        $insertGuestDevHash,
                        $cleanHw !== '' ? $cleanHw : null,
                        $pwHash,
                    ]);
                    $userId = (int) $pdo->lastInsertId();
                }
            }

            // Compute whether this account is the first registered phone on this physical device
            $deviceAccountsCount = 1;
            $isFirstOnDevice = true;
            if ($cleanHw !== '') {
                $cntStmt = $pdo->prepare(
                    "SELECT COUNT(*) AS cnt, MIN(id) AS first_uid
                     FROM users
                     WHERE is_guest = 0 AND (hardware_id = ? OR trial_hardware_id = ?)"
                );
                $cntStmt->execute([$cleanHw, $cleanHw]);
                $cntRow = $cntStmt->fetch();
                if ($cntRow && (int) ($cntRow['cnt'] ?? 0) > 0) {
                    $deviceAccountsCount = (int) $cntRow['cnt'];
                    $firstUid = (int) ($cntRow['first_uid'] ?? $userId);
                    $isFirstOnDevice = ($firstUid === $userId);
                }
            } elseif ($cleanHash !== '') {
                $cntStmt = $pdo->prepare(
                    "SELECT COUNT(*) AS cnt, MIN(id) AS first_uid
                     FROM users
                     WHERE is_guest = 0 AND (guest_device_hash = ? OR trial_device_hash = ?)"
                );
                $cntStmt->execute([$cleanHash, $cleanHash]);
                $cntRow = $cntStmt->fetch();
                if ($cntRow && (int) ($cntRow['cnt'] ?? 0) > 0) {
                    $deviceAccountsCount = (int) $cntRow['cnt'];
                    $firstUid = (int) ($cntRow['first_uid'] ?? $userId);
                    $isFirstOnDevice = ($firstUid === $userId);
                }
            }

            // ---- تخصیص خریدهای بدون صاحبِ همین دستگاه به این حساب ----
            // خریدی که در حالت مهمان ثبت شده ولی هنوز صاحبی ندارد (user_id = NULL) با
            // ثبت‌نام/ورودِ روی همان دستگاه به این حساب منتقل می‌شود تا با ورود به
            // همان حساب روی هر گوشی دیگری هم اعمال شود (اشتراک دنبال حساب می‌رود).
            if ($cleanHash !== '') {
                try {
                    $pdo->prepare(
                        "UPDATE subscriptions SET user_id = ? WHERE device_hash = ? AND user_id IS NULL AND status <> 'revoked'"
                    )->execute([$userId, $cleanHash]);
                    $pdo->prepare(
                        'UPDATE bazaar_purchases SET user_id = ? WHERE device_hash = ? AND user_id IS NULL'
                    )->execute([$userId, $cleanHash]);
                } catch (\Throwable) {
                    // تخصیص اختیاری است و نباید ورود را شکست دهد
                }
            }

            $pdo->commit();
            return [
                'ok' => true,
                'user_id' => $userId,
                'is_new_registration' => $isNewRegistration,
                'is_first_on_device' => $isFirstOnDevice,
                'device_accounts_count' => $deviceAccountsCount,
            ];
        } catch (\Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            return [
                'ok' => false,
                'http_code' => 500,
                'code' => 'PHONE_USER_SAVE_ERROR',
                'error' => 'خطا در ثبت یا ورود با شماره موبایل روی سرور.',
            ];
        }
    }

    public static function grantWelcomeTrialIfEligible(
        PDO $pdo,
        int $userId,
        string $deviceHash,
        ?string $hardwareId = null,
        string $appMarket = 'bazaar'
    ): array {
        $trialDays = max(0, (int) Database::getSetting($pdo, 'welcome_trial_days', '7'));
        if ($trialDays <= 0) {
            return ['granted' => false, 'days' => 0, 'reason' => 'disabled', 'is_first_on_device' => true];
        }
        if (Database::getSetting($pdo, 'welcome_trial_enabled', '1') !== '1') {
            return ['granted' => false, 'days' => 0, 'reason' => 'disabled', 'is_first_on_device' => true];
        }
        $cleanHw = self::normalizeHardwareId($hardwareId);
        $cleanHash = self::normalizeDeviceHash($deviceHash);
        $cleanMarket = self::normalizeAppMarket($appMarket);

        // Determine if any earlier registered account (is_guest = 0) already exists on this unique device ID
        $isFirstOnDevice = true;
        if ($cleanHw !== '' || $cleanHash !== '') {
            $earlierStmt = $pdo->prepare(
                "SELECT id FROM users
                 WHERE is_guest = 0 AND id < ?
                   AND ((? <> '' AND (hardware_id = ? OR trial_hardware_id = ?))
                     OR (? <> '' AND (guest_device_hash = ? OR trial_device_hash = ?)))
                 LIMIT 1"
            );
            $earlierStmt->execute([$userId, $cleanHw, $cleanHw, $cleanHw, $cleanHash, $cleanHash, $cleanHash]);
            if ($earlierStmt->fetch()) {
                $isFirstOnDevice = false;
            }
        }

        $userStmt = $pdo->prepare('SELECT trial_claimed_at FROM users WHERE id = ? LIMIT 1');
        $userStmt->execute([$userId]);
        if ($userStmt->fetchColumn() !== null) {
            return ['granted' => false, 'days' => 0, 'reason' => 'user_already_claimed', 'is_first_on_device' => $isFirstOnDevice];
        }

        // Anti-abuse check: 1 trial per device fingerprint OR persistent hardware ID, AND only on the 1st registered number
        if ($cleanHw !== '') {
            $devCheck = $pdo->prepare('SELECT id FROM users WHERE trial_device_hash = ? OR trial_hardware_id = ? LIMIT 1');
            $devCheck->execute([$cleanHash, $cleanHw]);
        } else {
            $devCheck = $pdo->prepare('SELECT id FROM users WHERE trial_device_hash = ? LIMIT 1');
            $devCheck->execute([$cleanHash]);
        }
        if ($devCheck->fetch() || !$isFirstOnDevice) {
            return ['granted' => false, 'days' => 0, 'reason' => 'device_already_claimed', 'is_first_on_device' => false];
        }

        $nowSql = gmdate('Y-m-d H:i:s');
        $expSql = gmdate('Y-m-d H:i:s', time() + ($trialDays * 86400));

        $ins = $pdo->prepare(
            "INSERT INTO subscriptions (user_id, device_hash, plan_code, source, app_market, status, auto_renewing, starts_at, expires_at, note)
             VALUES (?, ?, 'welcome_trial', 'trial', ?, 'active', 0, ?, ?, ?)"
        );
        $ins->execute([$userId, $cleanHash, $cleanMarket, $nowSql, $expSql, "اشتراک هدیه اولین ثبت‌نام ({$trialDays} روزه)"]);

        $upd = $pdo->prepare('UPDATE users SET trial_claimed_at = ?, trial_device_hash = ?, trial_hardware_id = ? WHERE id = ?');
        $upd->execute([$nowSql, $cleanHash, $cleanHw !== '' ? $cleanHw : null, $userId]);

        return ['granted' => true, 'days' => $trialDays, 'expires_at' => $expSql, 'is_first_on_device' => true];
    }

    /**
     * هدیه کاربر مهمان: طبق تنظیمات پنل (guest_trial_enabled + guest_trial_days) یک‌بار برای
     * اولین ورود هر دستگاه به کاربرِ مهمان (بدون حساب) داده می‌شود. لنگر ضدسوءاستفاده همان
     * لنگر هدیه خوش‌آمدگویی است (trial_claimed_at/trial_device_hash/trial_hardware_id)، بنابراین
     * هر دستگاه فقط یکی از دو نوع هدیه را می‌گیرد: یا هدیه مهمان یا هدیه ثبت‌نام حساب.
     */
    public static function grantGuestTrialIfEligible(
        PDO $pdo,
        int $userId,
        string $deviceHash,
        ?string $hardwareId = null,
        string $appMarket = 'bazaar'
    ): array {
        $days = max(0, (int) Database::getSetting($pdo, 'guest_trial_days', '3'));
        if (Database::getSetting($pdo, 'guest_trial_enabled', '0') !== '1' || $days <= 0) {
            return ['granted' => false, 'days' => 0, 'reason' => 'disabled'];
        }

        $guestStmt = $pdo->prepare('SELECT is_guest, trial_claimed_at FROM users WHERE id = ? LIMIT 1');
        $guestStmt->execute([$userId]);
        $row = $guestStmt->fetch();
        if (!$row || (int) $row['is_guest'] !== 1) {
            return ['granted' => false, 'days' => 0, 'reason' => 'not_guest'];
        }
        if ($row['trial_claimed_at'] !== null) {
            return ['granted' => false, 'days' => 0, 'reason' => 'already_claimed'];
        }

        $cleanHw = self::normalizeHardwareId($hardwareId);
        $cleanHash = self::normalizeDeviceHash($deviceHash);
        $cleanMarket = self::normalizeAppMarket($appMarket);

        if ($cleanHw !== '') {
            $devCheck = $pdo->prepare('SELECT id FROM users WHERE trial_device_hash = ? OR trial_hardware_id = ? LIMIT 1');
            $devCheck->execute([$cleanHash, $cleanHw]);
        } else {
            $devCheck = $pdo->prepare('SELECT id FROM users WHERE trial_device_hash = ? LIMIT 1');
            $devCheck->execute([$cleanHash]);
        }
        if ($devCheck->fetch()) {
            return ['granted' => false, 'days' => 0, 'reason' => 'device_already_claimed'];
        }

        $nowSql = gmdate('Y-m-d H:i:s');
        $expSql = gmdate('Y-m-d H:i:s', time() + ($days * 86400));

        $ins = $pdo->prepare(
            "INSERT INTO subscriptions (user_id, device_hash, plan_code, source, app_market, status, auto_renewing, starts_at, expires_at, note)
             VALUES (?, ?, 'guest_trial', 'guest_trial', ?, 'active', 0, ?, ?, ?)"
        );
        $ins->execute([$userId, $cleanHash, $cleanMarket, $nowSql, $expSql, "هدیه اولین ورود کاربر مهمان ({$days} روزه)"]);

        $upd = $pdo->prepare('UPDATE users SET trial_claimed_at = ?, trial_device_hash = ?, trial_hardware_id = ? WHERE id = ?');
        $upd->execute([$nowSql, $cleanHash, $cleanHw !== '' ? $cleanHw : null, $userId]);

        return ['granted' => true, 'days' => $days, 'expires_at' => $expSql];
    }

    public static function buildSignedEntitlement(PDO $pdo, int $userId, string $deviceHash): array
    {
        // Auto-mark expired active subscriptions
        $pdo->prepare("UPDATE subscriptions SET status = 'expired' WHERE user_id = ? AND status = 'active' AND expires_at <= UTC_TIMESTAMP()")
            ->execute([$userId]);

        $userStatusStmt = $pdo->prepare('SELECT status FROM users WHERE id = ? LIMIT 1');
        $userStatusStmt->execute([$userId]);
        $userStatus = $userStatusStmt->fetchColumn();

        $active = null;
        $allActive = [];
        if ($userStatus === 'active') {
            $stmt = $pdo->prepare(
                "SELECT id, plan_code, source, bazaar_sku, auto_renewing, starts_at, expires_at
                 FROM subscriptions
                 WHERE user_id = ? AND status = 'active' AND expires_at > UTC_TIMESTAMP()
                 ORDER BY expires_at DESC"
            );
            $stmt->execute([$userId]);
            $allActive = $stmt->fetchAll();
            $active = $allActive[0] ?? null;
        }

        $serverTimeMs = (int) round(microtime(true) * 1000);
        $offlineGraceHours = max(12, (int) Database::getSetting($pdo, 'offline_grace_hours', '72'));

        if ($active) {
            $expiresAtMs = ((int) strtotime($active['expires_at'] . ' UTC')) * 1000;
            $remainingDays = max(1, (int) ceil(($expiresAtMs - $serverTimeMs) / 86400000));
            $isVip = true;
            $tier = in_array((string) $active['source'], ['trial', 'guest_trial'], true) ? 'TRIAL' : 'VIP';
            $planCode = (string) $active['plan_code'];
            $source = (string) $active['source'];
            $autoRenewing = (bool) $active['auto_renewing'];
        } else {
            $expiresAtMs = 0;
            $remainingDays = 0;
            $isVip = false;
            $tier = 'FREE';
            $planCode = 'free';
            $source = 'none';
            $autoRenewing = false;
        }

        $unsigned = [
            'user_id' => $userId,
            'device_hash' => $deviceHash,
            'tier' => $tier,
            'is_vip' => $isVip,
            'plan_code' => $planCode,
            'source' => $source,
            'auto_renewing' => $autoRenewing,
            'expires_at_ms' => $expiresAtMs,
            'remaining_days' => $remainingDays,
            'server_time_ms' => $serverTimeMs,
            'offline_grace_hours' => $offlineGraceHours,
        ];
        $unsigned['signature'] = Security::signPayload($unsigned);
        // تفکیک «اشتراک خریداری‌شده + روزهای هدیه» — بعد از امضا اضافه می‌شود تا
        // امضای نسخه‌های قبلی اپ (که فقط همین ۱۱ فیلد را امضا می‌کند) معتبر بماند.
        $breakdown = self::computeGiftBreakdown($allActive, $expiresAtMs, $serverTimeMs);
        $unsigned['paid_days'] = $breakdown['paid'];
        $unsigned['gift_days'] = $breakdown['gift'];
        return $unsigned;
    }

    /** منابع «هدیه»: روزهای رایگان — بقیه منابع (bazaar/myket/…) خرید واقعی حساب می‌شوند */
    private const GIFT_SOURCES = ['admin_grant', 'promo', 'trial', 'guest_trial'];

    /**
     * تفکیک اعتبار باقی‌مانده به «روز خریداری‌شده» و «روز هدیه»:
     * انتهای اشتراک مؤثر = دیرترین expires_at؛ اگر ردیف هدیه (هدیه مدیر/کد هدیه/هدیه ورود)
     * بعد از دیرترین خرید واقعی ادامه داشته باشد، آن روزهای اضافه «هدیه» گزارش می‌شوند.
     * مثال: خرید ۳۰ روزه + هدیه ۱۰ روزه مدیر → paid=30, gift=10.
     */
    private static function computeGiftBreakdown(array $activeRows, int $effectiveEndMs, int $serverTimeMs): array
    {
        if ($effectiveEndMs <= 0 || $effectiveEndMs <= $serverTimeMs || !$activeRows) {
            return ['paid' => 0, 'gift' => 0];
        }
        $totalDays = max(1, (int) ceil(($effectiveEndMs - $serverTimeMs) / 86400000));
        $paidEndMs = 0;
        $giftEndMs = 0;
        foreach ($activeRows as $row) {
            $endMs = ((int) strtotime((string) $row['expires_at'] . ' UTC')) * 1000;
            if ($endMs <= $serverTimeMs) {
                continue;
            }
            if (in_array((string) $row['source'], self::GIFT_SOURCES, true)) {
                if ($endMs > $giftEndMs) {
                    $giftEndMs = $endMs;
                }
            } elseif ($endMs > $paidEndMs) {
                $paidEndMs = $endMs;
            }
        }
        if ($paidEndMs <= 0) {
            // هیچ خرید واقعی‌ای در کار نیست — تمام اعتبار هدیه است
            return ['paid' => 0, 'gift' => $totalDays];
        }
        if ($giftEndMs > $paidEndMs) {
            $giftDays = (int) ceil(($giftEndMs - $paidEndMs) / 86400000);
            $giftDays = max(0, min($giftDays, $totalDays));
            return ['paid' => $totalDays - $giftDays, 'gift' => $giftDays];
        }
        return ['paid' => $totalDays, 'gift' => 0];
    }

    /**
     * Builds a signed entitlement strictly bound to device_hash so VIP subscriptions
     * work completely independently of user account login/logout state.
     *
     * Exception: the welcome gift (source = 'trial') is only valid while the token-authenticated
     * user that claimed it is logged in — once the user logs out, the gift stops working and
     * resumes when they log back in. Pass the authenticated user id via $authUserId.
     */
    public static function buildSignedEntitlementForDevice(PDO $pdo, string $deviceHash, ?int $userId = null, ?string $hardwareId = null, ?int $authUserId = null): array
    {
        $cleanHash = substr(preg_replace('/[^A-Za-z0-9_\-:]/', '', $deviceHash) ?? '', 0, 120);
        $cleanHw = self::normalizeHardwareId($hardwareId);
        $serverTimeMs = (int) round(microtime(true) * 1000);
        $offlineGraceHours = max(12, (int) Database::getSetting($pdo, 'offline_grace_hours', '72'));

        $uid = ($userId !== null && $userId > 0) ? $userId : null;
        if ($uid === null && $cleanHw !== '') {
            try {
                $hwStmt = $pdo->prepare('SELECT id FROM users WHERE hardware_id = ? ORDER BY is_guest ASC, id ASC LIMIT 1');
                $hwStmt->execute([$cleanHw]);
                $hid = $hwStmt->fetchColumn();
                if ($hid) {
                    $uid = (int) $hid;
                } else {
                    $dhwStmt = $pdo->prepare('SELECT user_id FROM user_devices WHERE hardware_id = ? AND is_revoked = 0 ORDER BY last_seen_at DESC LIMIT 1');
                    $dhwStmt->execute([$cleanHw]);
                    $hid2 = $dhwStmt->fetchColumn();
                    if ($hid2) {
                        $uid = (int) $hid2;
                    }
                }
            } catch (\Throwable) {
            }
        }
        if ($uid === null && $cleanHash !== '') {
            try {
                $gStmt = $pdo->prepare('SELECT id FROM users WHERE guest_device_hash = ? LIMIT 1');
                $gStmt->execute([$cleanHash]);
                $gid = $gStmt->fetchColumn();
                if ($gid) {
                    $uid = (int) $gid;
                }
            } catch (\Throwable) {
            }
        }

        // امنیت: کاربر مسدود/حذف‌شده هرگز اشتراک فعال ندارد — حتی اگر ردیف اشتراکش مانده باشد.
        if ($uid !== null) {
            $stStmt = $pdo->prepare('SELECT status FROM users WHERE id = ? LIMIT 1');
            $stStmt->execute([$uid]);
            $stRow = $stStmt->fetch();
            if (!$stRow || (string) $stRow['status'] !== 'active') {
                $uid = null;
            }
        }

        $active = null;
        $allActive = [];
        $deviceBlocked = false;
        if ($cleanHash !== '' || $uid !== null) {
            // امنیت: «لغو دسترسی دستگاه» باید همان لحظه اعمال شود؛ اگر همه‌ی ردیف‌های
            // این device_hash باطل شده باشند، این دستگاه هیچ اشتراکی نمی‌گیرد.
            if ($cleanHash !== '') {
                $revStmt = $pdo->prepare(
                    "SELECT
                         SUM(CASE WHEN is_revoked = 0 THEN 1 ELSE 0 END) AS active_cnt,
                         SUM(CASE WHEN is_revoked = 1 THEN 1 ELSE 0 END) AS revoked_cnt
                     FROM user_devices WHERE device_hash = ?"
                );
                $revStmt->execute([$cleanHash]);
                $revRow = $revStmt->fetch();
                if ($revRow && (int) $revRow['active_cnt'] === 0 && (int) $revRow['revoked_cnt'] > 0) {
                    $deviceBlocked = true;
                }
            }

            if (!$deviceBlocked) {
                $authUid = ($authUserId !== null && $authUserId > 0) ? (int) $authUserId : 0;
                $matchClauses = [];
                $matchParams = [];
                if ($authUid > 0) {
                    // حالت «ورود به حساب»: اشتراک خریداری‌شده دنبال حساب می‌رود، نه دستگاه.
                    // حساب دوم روی همان گوشی اشتراک حساب اول را به ارث نمی‌برد تا بتواند
                    // اشتراک مستقل خودش را بخرد؛ اشتراک حساب اول هم با ورود به همان حساب
                    // روی هر گوشی دیگری اعمال می‌شود.
                    $matchClauses[] = 's.user_id = ?';
                    $matchParams[] = $authUid;
                    if ($cleanHash !== '') {
                        // خریدهای بدون صاحب (خرید مهمان ثبت‌نشده) روی همین دستگاه هنوز
                        // برای کاربر وارد‌شده اعمال می‌شوند؛ این خریدها با اولین تایید
                        // یا ورود به حساب، مالکیت‌دار می‌شوند.
                        $matchClauses[] = '(s.device_hash = ? AND s.user_id IS NULL)';
                        $matchParams[] = $cleanHash;
                    }
                } else {
                    // حالت مهمان (بدون ورود): مثل قبل، اشتراک‌های همین دستگاه + کاربران مرتبط
                    if ($cleanHash !== '') {
                        $matchClauses[] = 's.device_hash = ?';
                        $matchParams[] = $cleanHash;
                    }
                    if ($uid !== null) {
                        $matchClauses[] = 's.user_id = ?';
                        $matchParams[] = $uid;
                    }
                }
                $deviceOrUser = '(' . implode(' OR ', $matchClauses) . ')';
                // هدیه ورود (welcome trial) فقط تا زمانی معتبر است که دارنده واقعی آن با توکن
                // وارد حسابش باشد؛ بدون ورود (authUserId = 0) این بند هیچ ردیفی را تطبیق نمی‌دهد.
                $whereMatch = "(({$deviceOrUser}) AND s.source <> 'trial') OR (s.source = 'trial' AND s.user_id = {$authUid})";
                $whereMatch = "({$whereMatch})";
                // UPDATE جدا از SELECT است چون این‌جا JOIN وجود ندارد و ستون‌های بدون
                // پیشوند هم در MySQL و هم SQLite معتبر هستند.
                $whereUpdate = str_replace(['s.', 'u.'], '', $whereMatch);
                $pdo->prepare("UPDATE subscriptions SET status = 'expired' WHERE {$whereUpdate} AND status = 'active' AND expires_at <= UTC_TIMESTAMP()")
                    ->execute($matchParams);

                $stmt = $pdo->prepare(
                    "SELECT s.id, s.plan_code, s.source, s.bazaar_sku, s.auto_renewing, s.starts_at, s.expires_at
                     FROM subscriptions s
                     LEFT JOIN users u ON u.id = s.user_id
                     WHERE {$whereMatch} AND s.status = 'active' AND s.expires_at > UTC_TIMESTAMP()
                       AND (u.id IS NULL OR u.status = 'active')
                     ORDER BY s.expires_at DESC"
                );
                $stmt->execute($matchParams);
                $allActive = $stmt->fetchAll();
                $active = $allActive[0] ?? null;
            }
        }
        if ($deviceBlocked) {
            $active = null;
            $allActive = [];
        }

        if ($active) {
            $expiresAtMs = ((int) strtotime($active['expires_at'] . ' UTC')) * 1000;
            $remainingDays = max(1, (int) ceil(($expiresAtMs - $serverTimeMs) / 86400000));
            $isVip = true;
            $tier = in_array((string) $active['source'], ['trial', 'guest_trial'], true) ? 'TRIAL' : 'VIP';
            $planCode = (string) $active['plan_code'];
            $source = (string) $active['source'];
            $autoRenewing = (bool) $active['auto_renewing'];
        } else {
            $expiresAtMs = 0;
            $remainingDays = 0;
            $isVip = false;
            $tier = 'FREE';
            $planCode = 'free';
            $source = 'none';
            $autoRenewing = false;
        }

        $unsigned = [
            'user_id' => $uid ?? 0,
            'device_hash' => $cleanHash,
            'tier' => $tier,
            'is_vip' => $isVip,
            'plan_code' => $planCode,
            'source' => $source,
            'auto_renewing' => $autoRenewing,
            'expires_at_ms' => $expiresAtMs,
            'remaining_days' => $remainingDays,
            'server_time_ms' => $serverTimeMs,
            'offline_grace_hours' => $offlineGraceHours,
        ];
        $unsigned['signature'] = Security::signPayload($unsigned);
        // تفکیک «روز خریداری‌شده + روز هدیه» (غیرامضاشده — فقط برای نمایش؛ وضعیت VIP از ۱۱ فیلد امضاشده می‌آید)
        $breakdown = self::computeGiftBreakdown($allActive, $expiresAtMs, $serverTimeMs);
        $unsigned['paid_days'] = $breakdown['paid'];
        $unsigned['gift_days'] = $breakdown['gift'];
        return $unsigned;
    }

    /**
     * Resolves active subscription plans with optional market filter and user-specific, device-specific, or global discount overrides.
     */
    public static function resolvePersonalizedPlans(PDO $pdo, ?int $userId, ?string $deviceHash = null, string $appMarket = 'all'): array
    {
        $cleanMarket = self::normalizeAppMarket($appMarket, true);
        if ($cleanMarket === 'all') {
            $plansStmt = $pdo->query(
                'SELECT code, title_fa, subtitle_fa, duration_days, bazaar_sku, base_price_toman,
                        discount_percent, final_price_toman, badge_text, features_json, target_market, is_featured
                 FROM subscription_plans
                 WHERE is_active = 1
                 ORDER BY sort_order ASC, id ASC'
            );
            $rawPlans = $plansStmt->fetchAll();
        } else {
            $plansStmt = $pdo->prepare(
                "SELECT code, title_fa, subtitle_fa, duration_days, bazaar_sku, base_price_toman,
                        discount_percent, final_price_toman, badge_text, features_json, target_market, is_featured
                 FROM subscription_plans
                 WHERE is_active = 1 AND (target_market = 'all' OR target_market = ?)
                 ORDER BY (target_market = ?) DESC, sort_order ASC, id ASC"
            );
            $plansStmt->execute([$cleanMarket, $cleanMarket]);
            $rawPlans = $plansStmt->fetchAll();
        }

        $cleanHash = $deviceHash !== null
            ? substr(preg_replace('/[^A-Za-z0-9_\-:]/', '', $deviceHash) ?? '', 0, 120)
            : '';

        $discounts = [];
        try {
            $orClauses = ["(user_id IS NULL AND (device_hash IS NULL OR device_hash = ''))"];
            $params = [];
            if ($userId !== null && $userId > 0) {
                $orClauses[] = 'user_id = ?';
                $params[] = $userId;
            }
            if ($cleanHash !== '') {
                $orClauses[] = 'device_hash = ?';
                $params[] = $cleanHash;
            }
            $marketFilterSql = '';
            if ($cleanMarket !== 'all') {
                $marketFilterSql = " AND (target_market = 'all' OR target_market = ?)";
                $params[] = $cleanMarket;
            }
            $whereAudience = '(' . implode(' OR ', $orClauses) . ')';
            $sql = "SELECT user_id, device_hash, plan_code, target_market, discount_percent, custom_bazaar_sku, badge_text
                    FROM user_plan_discounts
                    WHERE is_active = 1
                      AND (expires_at IS NULL OR expires_at > UTC_TIMESTAMP())
                      AND {$whereAudience}{$marketFilterSql}
                    ORDER BY ((user_id IS NOT NULL) OR (device_hash IS NOT NULL AND device_hash <> '')) DESC,
                             (plan_code IS NOT NULL AND plan_code <> '') DESC,
                             discount_percent DESC,
                             id DESC";
            $dStmt = $pdo->prepare($sql);
            $dStmt->execute($params);
            $discounts = $dStmt->fetchAll();
        } catch (\Throwable) {
            try {
                if ($userId !== null && $userId > 0) {
                    $dStmt = $pdo->prepare(
                        'SELECT user_id, plan_code, discount_percent, custom_bazaar_sku, badge_text
                         FROM user_plan_discounts
                         WHERE is_active = 1
                           AND (expires_at IS NULL OR expires_at > UTC_TIMESTAMP())
                           AND (user_id IS NULL OR user_id = ?)
                         ORDER BY (user_id IS NOT NULL) DESC, (plan_code IS NOT NULL) DESC, discount_percent DESC, id DESC'
                    );
                    $dStmt->execute([$userId]);
                    $discounts = $dStmt->fetchAll();
                } else {
                    $dStmt = $pdo->query(
                        'SELECT user_id, plan_code, discount_percent, custom_bazaar_sku, badge_text
                         FROM user_plan_discounts
                         WHERE is_active = 1
                           AND (expires_at IS NULL OR expires_at > UTC_TIMESTAMP())
                           AND user_id IS NULL
                         ORDER BY (plan_code IS NOT NULL) DESC, discount_percent DESC, id DESC'
                    );
                    $discounts = $dStmt->fetchAll();
                }
            } catch (\Throwable) {
                $discounts = [];
            }
        }

        $out = [];
        foreach ($rawPlans as $p) {
            $code = (string) $p['code'];
            $basePrice = (int) $p['base_price_toman'];
            $discountPct = (int) $p['discount_percent'];
            $finalPrice = (int) $p['final_price_toman'];
            $bazaarSku = (string) $p['bazaar_sku'];
            $badgeText = $p['badge_text'];

            // Find best matching discount override (user-specific & plan-specific prioritized)
            $matched = null;
            foreach ($discounts as $d) {
                if ($d['plan_code'] === null || $d['plan_code'] === '' || $d['plan_code'] === $code) {
                    $matched = $d;
                    break;
                }
            }

            if ($matched) {
                $overridePct = max(0, min(95, (int) $matched['discount_percent']));
                if ($overridePct > $discountPct || !empty($matched['custom_bazaar_sku'])) {
                    $discountPct = max($discountPct, $overridePct);
                    if ($basePrice > 0) {
                        $finalPrice = (int) round($basePrice * (100 - $discountPct) / 100);
                    }
                    if (!empty($matched['custom_bazaar_sku'])) {
                        $bazaarSku = (string) $matched['custom_bazaar_sku'];
                    }
                    if (!empty($matched['badge_text'])) {
                        $badgeText = (string) $matched['badge_text'];
                    } elseif ($discountPct > 0) {
                        $badgeText = $discountPct . '٪ تخفیف ویژه';
                    }
                }
            }

            if ($discountPct <= 0) {
                $discountPct = 0;
                $finalPrice = $basePrice;
                $badgeText = null;
            }

            $features = json_decode((string) $p['features_json'], true);
            $out[] = [
                'code' => $code,
                'title_fa' => $p['title_fa'],
                'subtitle_fa' => $p['subtitle_fa'] ?? '',
                'duration_days' => (int) $p['duration_days'],
                'bazaar_sku' => $bazaarSku,
                'base_price_toman' => $basePrice,
                'discount_percent' => $discountPct,
                'final_price_toman' => $finalPrice,
                'badge_text' => $badgeText ?: null,
                'features' => is_array($features) ? $features : [],
                'target_market' => (string) ($p['target_market'] ?? 'all'),
                'is_featured' => (bool) $p['is_featured'],
            ];
        }
        return $out;
    }

    /**
     * Adds (+days) or subtracts (-days) from a user's active subscription.
     *
     * v2.0.23: پایه تلنبار شدن هدیه، دیرترین انقضای «همه» اشتراک‌هایی است که موتور
     * entitlement برای این کاربر لحاظ می‌کند — نه فقط ردیف‌های user_id دار:
     *   ۱) اشتراک‌های مستقیم حساب (user_id)
     *   ۲) خریدهای بی‌صاحب (مهمان؛ user_id IS NULL) روی دستگاه‌های همین کاربر
     *      (user_devices) یا روی guest_device_hash او.
     * قبلاً فقط ۱ دیده می‌شد؛ در نتیجه هدیه‌ای که به کاربرِ دارای «خرید مهمان روی دستگاه»
     * داده می‌شد از «الان» شروع می‌شد، زیر انقضای خرید می‌ماند و عملاً هیچ اثری نداشت.
     */
    private static function activeSubMatchSqlForUser(string $selectCols): string
    {
        return "SELECT {$selectCols} FROM subscriptions s
             WHERE s.status = 'active' AND s.expires_at > UTC_TIMESTAMP()
               AND (
                     s.user_id = ?
                     OR (s.user_id IS NULL AND (
                           s.device_hash = (SELECT guest_device_hash FROM users WHERE id = ?)
                           OR s.device_hash IN (SELECT device_hash FROM user_devices WHERE user_id = ? AND is_revoked = 0)
                         ))
                   )";
    }

    public static function adjustUserSubscriptionDays(
        PDO $pdo,
        int $userId,
        int $deltaDays,
        string $note = '',
        string $planCode = 'admin_vip'
    ): array {
        if ($deltaDays === 0) {
            return ['ok' => false, 'changed' => false, 'message' => 'تعداد روز تغییر نباید صفر باشد.'];
        }

        if ($deltaDays > 0) {
            $mktStmt = $pdo->prepare('SELECT app_market FROM users WHERE id = ? LIMIT 1');
            $mktStmt->execute([$userId]);
            $userMarket = self::normalizeAppMarket((string) ($mktStmt->fetchColumn() ?: 'bazaar'));

            $maxStmt = $pdo->prepare(self::activeSubMatchSqlForUser('MAX(s.expires_at) AS max_exp'));
            $maxStmt->execute([$userId, $userId, $userId]);
            $currentExp = $maxStmt->fetchColumn();
            $baseTs = $currentExp ? max(time(), (int) strtotime($currentExp . ' UTC')) : time();
            $startsSql = gmdate('Y-m-d H:i:s');
            $expiresSql = gmdate('Y-m-d H:i:s', $baseTs + ($deltaDays * 86400));

            $pdo->prepare(
                "INSERT INTO subscriptions (user_id, plan_code, source, app_market, status, auto_renewing, starts_at, expires_at, note)
                 VALUES (?, ?, 'admin_grant', ?, 'active', 0, ?, ?, ?)"
            )->execute([
                $userId,
                $planCode !== '' ? $planCode : 'admin_vip',
                $userMarket,
                $startsSql,
                $expiresSql,
                $note !== '' ? $note : "افزایش {$deltaDays} روز توسط مدیر",
            ]);
            return ['ok' => true, 'changed' => true, 'expires_at' => $expiresSql];
        }

        // Negative delta: subtract days from active subscriptions
        $subDays = abs($deltaDays);
        $activeStmt = $pdo->prepare(self::activeSubMatchSqlForUser('s.id, s.expires_at') . ' ORDER BY s.expires_at DESC');
        $activeStmt->execute([$userId, $userId, $userId]);
        $rows = $activeStmt->fetchAll();
        if (!$rows) {
            return ['ok' => false, 'changed' => false, 'message' => 'کاربر اشتراک فعالی برای کسر روز ندارد.'];
        }

        $nowTs = time();
        $finalExpiresAt = null;
        foreach ($rows as $row) {
            $expTs = (int) strtotime($row['expires_at'] . ' UTC');
            $newTs = $expTs - ($subDays * 86400);
            if ($newTs <= $nowTs) {
                $pdo->prepare("UPDATE subscriptions SET status = 'expired', expires_at = UTC_TIMESTAMP(), note = CONCAT(COALESCE(note,''), ?) WHERE id = ?")
                    ->execute([" | کسر {$subDays} روز (منقضی شد)", $row['id']]);
                $finalExpiresAt = null;
            } else {
                $newSql = gmdate('Y-m-d H:i:s', $newTs);
                $pdo->prepare("UPDATE subscriptions SET expires_at = ?, note = CONCAT(COALESCE(note,''), ?) WHERE id = ?")
                    ->execute([$newSql, " | کسر {$subDays} روز", $row['id']]);
                $finalExpiresAt = $newSql;
            }
        }
        return ['ok' => true, 'changed' => true, 'subtracted_days' => $subDays, 'expires_at' => $finalExpiresAt];
    }
}
