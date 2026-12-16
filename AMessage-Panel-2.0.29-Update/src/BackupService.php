<?php
declare(strict_types=1);

namespace SeparePanel;

use PDO;
use RuntimeException;

final class BackupService
{
    public const SECTIONS = [
        'users' => [
            'label' => 'کاربران، دستگاه‌ها و توکن‌های ورود',
            'tables' => ['users', 'user_devices', 'user_tokens'],
        ],
        'subscriptions' => [
            'label' => 'پلن‌ها، اشتراک‌ها، کدهای هدیه، تخفیف‌ها و خریدهای کافه‌بازار',
            'tables' => [
                'subscription_plans',
                'subscriptions',
                'promo_codes',
                'promo_redemptions',
                'user_plan_discounts',
                'bazaar_purchases',
            ],
        ],
        'spam' => [
            'label' => 'بانک قواعد اسپم و گزارش‌های مردمی',
            'tables' => ['spam_rules', 'spam_reports'],
        ],
        'notifications' => [
            'label' => 'نوتیفیکیشن‌های اپ، آمار دریافت و دیالوگ‌های از راه دور',
            'tables' => ['app_notifications', 'app_notification_deliveries', 'remote_dialogs'],
        ],
        'settings' => [
            'label' => 'تنظیمات سیستم و درگاه‌ها',
            'tables' => ['app_settings'],
        ],
        'audit' => [
            'label' => 'مدیران پنل و گزارش ممیزی امنیتی',
            'tables' => ['admins', 'admin_audit_logs'],
        ],
    ];

    /**
     * Strict schema column allowlists per table to prevent SQL identifier injection during restore.
     */
    private const TABLE_COLUMNS = [
        'admins' => ['id', 'username', 'email', 'password_hash', 'role', 'is_active', 'last_login_at', 'created_at'],
        'app_settings' => ['setting_key', 'setting_value', 'updated_at'],
        'users' => [
            'id', 'bazaar_account_id', 'google_sub', 'email', 'phone', 'sim1_phone', 'sim2_phone',
            'full_name', 'avatar_url', 'auth_provider', 'app_market', 'is_guest', 'guest_code', 'guest_device_hash',
            'hardware_id', 'password_hash', 'password_set_at', 'email_verified_at', 'phone_verified_at', 'status', 'ban_reason',
            'trial_claimed_at', 'trial_device_hash', 'trial_hardware_id', 'last_login_at', 'upgraded_at',
            'created_at', 'updated_at',
        ],
        'user_devices' => ['id', 'user_id', 'device_hash', 'hardware_id', 'device_name', 'app_version', 'app_market', 'is_revoked', 'last_seen_at', 'created_at'],
        'user_tokens' => ['id', 'user_id', 'device_id', 'token_hash', 'expires_at', 'revoked_at', 'created_at'],
        'subscription_plans' => [
            'id', 'code', 'title_fa', 'subtitle_fa', 'duration_days', 'bazaar_sku',
            'base_price_toman', 'discount_percent', 'final_price_toman', 'badge_text',
            'features_json', 'target_market', 'is_featured', 'is_active', 'sort_order', 'updated_at',
        ],
        'promo_codes' => ['id', 'code', 'target_user_id', 'target_market', 'code_type', 'bonus_days', 'discount_percent', 'discount_plan_code', 'note_fa', 'max_uses', 'used_count', 'expires_at', 'is_active', 'created_at'],
        'promo_redemptions' => ['id', 'promo_id', 'user_id', 'device_hash', 'redeemed_at'],
        'subscriptions' => [
            'id', 'user_id', 'device_hash', 'plan_code', 'source', 'app_market', 'bazaar_sku', 'purchase_token_hash',
            'purchase_token_preview', 'order_id', 'status', 'auto_renewing', 'starts_at',
            'expires_at', 'last_verified_at', 'note', 'created_at', 'updated_at',
        ],
        'user_plan_discounts' => [
            'id', 'user_id', 'device_hash', 'plan_code', 'target_market', 'discount_percent', 'custom_bazaar_sku',
            'badge_text', 'note_fa', 'expires_at', 'is_active', 'created_by_admin_id', 'created_at',
        ],
        'bazaar_purchases' => [
            'id', 'user_id', 'subscription_id', 'plan_code', 'app_market', 'bazaar_sku', 'order_id',
            'purchase_token_hash', 'purchase_token_preview', 'purchase_token_enc', 'developer_payload',
            'amount_toman', 'verification_status', 'bazaar_http_code', 'bazaar_response_json',
            'auto_renewing', 'initiation_at', 'valid_until_at', 'device_hash', 'client_ip',
            'created_at', 'updated_at',
        ],
        'spam_rules' => ['id', 'value', 'normalized_value', 'rule_type', 'report_kind', 'source', 'note', 'status', 'is_active', 'created_at', 'updated_at'],
        'spam_reports' => [
            'id', 'user_id', 'sender', 'normalized_sender', 'sample_body',
            'original_category', 'report_kind', 'report_reason', 'app_version', 'status', 'report_count',
            'last_reported_at', 'created_at',
        ],
        'app_notifications' => [
            'id', 'title', 'body', 'notif_type', 'delivery_channel', 'show_push', 'show_dashboard', 'show_in_app', 'priority', 'sound_enabled', 'banner_style', 'dismissible',
            'target_scope', 'target_user_id', 'target_market', 'action_text', 'action_url', 'promo_code',
            'min_version_code', 'max_version_code', 'max_recipients', 'include_new_users',
            'is_active', 'expires_at', 'created_by_admin_id', 'created_at',
        ],
        'app_notification_deliveries' => ['id', 'notification_id', 'user_id', 'device_hash', 'delivered_at', 'read_at'],
        'remote_dialogs' => [
            'id', 'title', 'body', 'dialog_type', 'target_scope', 'target_user_id', 'target_market',
            'is_mandatory', 'dismissible', 'min_version_code', 'max_version_code', 'cta_text', 'cta_url', 'promo_code',
            'max_recipients', 'include_new_users', 'starts_at', 'ends_at', 'is_active', 'views_count', 'created_at', 'updated_at',
        ],
        'admin_audit_logs' => ['id', 'admin_id', 'action', 'target_type', 'target_id', 'details', 'ip_address', 'created_at'],
    ];

    public static function backupDir(): string
    {
        return dirname(__DIR__) . DIRECTORY_SEPARATOR . 'storage' . DIRECTORY_SEPARATOR . 'db_backups';
    }

    private static function ensureStorageSecured(): void
    {
        $dir = self::backupDir();
        if (!is_dir($dir) && !mkdir($dir, 0750, true) && !is_dir($dir)) {
            throw new RuntimeException('امکان ایجاد پوشه storage/db_backups وجود ندارد.');
        }
        $htStorage = dirname($dir) . DIRECTORY_SEPARATOR . '.htaccess';
        if (!is_file($htStorage)) {
            @file_put_contents($htStorage, "Options -Indexes\n<IfModule mod_authz_core.c>\nRequire all denied\n</IfModule>\n<IfModule !mod_authz_core.c>\nOrder allow,deny\nDeny from all\n</IfModule>\n");
        }
        $htLocal = $dir . DIRECTORY_SEPARATOR . '.htaccess';
        if (!is_file($htLocal)) {
            @file_put_contents($htLocal, "Options -Indexes\n<IfModule mod_authz_core.c>\nRequire all denied\n</IfModule>\n<IfModule !mod_authz_core.c>\nOrder allow,deny\nDeny from all\n</IfModule>\n");
        }
    }

    public static function createBackup(PDO $pdo, array $selectedSections, int $adminId, string $note = ''): array
    {
        self::ensureStorageSecured();

        $validSections = array_values(array_intersect(array_keys(self::SECTIONS), $selectedSections));
        if (!$validSections) {
            throw new RuntimeException('حداقل یک بخش را برای بکاپ‌گیری انتخاب کنید.');
        }

        $tablesData = [];
        $totalRows = 0;
        foreach ($validSections as $sec) {
            foreach (self::SECTIONS[$sec]['tables'] as $table) {
                if (!isset(self::TABLE_COLUMNS[$table])) {
                    continue;
                }
                try {
                    $rows = $pdo->query("SELECT * FROM `{$table}`")->fetchAll(PDO::FETCH_ASSOC);
                } catch (\Throwable) {
                    $rows = [];
                }
                $tablesData[$table] = $rows;
                $totalRows += count($rows);
            }
        }

        $ver = UpdaterService::getCurrentVersion();
        $dataJson = json_encode($tablesData, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        $checksum = hash('sha256', (string) $dataJson);

        $bundle = [
            'format' => 'separe_db_backup_v1',
            'panel_version' => $ver['version'],
            'panel_version_code' => $ver['version_code'],
            'created_at_utc' => gmdate('c'),
            'created_by_admin_id' => $adminId,
            'note' => mb_substr(trim($note), 0, 180),
            'sections' => $validSections,
            'total_rows' => $totalRows,
            'checksum_sha256' => $checksum,
            'data' => $tablesData,
        ];

        $tag = count($validSections) === count(self::SECTIONS) ? 'full' : implode('_', array_slice($validSections, 0, 3));
        $tagSafe = preg_replace('/[^a-zA-Z0-9_\-]/', '_', $tag) ?: 'part';
        $filename = 'dbbackup_' . $tagSafe . '_' . gmdate('Ymd_His') . '_' . bin2hex(random_bytes(3)) . '.json';
        $path = self::backupDir() . DIRECTORY_SEPARATOR . $filename;

        $encoded = json_encode($bundle, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_PRETTY_PRINT);
        if ($encoded === false || file_put_contents($path, $encoded) === false) {
            throw new RuntimeException('خطا در ذخیره فایل بکاپ روی هاست.');
        }

        Security::auditLog($pdo, $adminId, 'db_backup_create', 'db_backup', $filename, "sections=" . implode(',', $validSections) . ", rows={$totalRows}");

        return [
            'filename' => $filename,
            'sections' => $validSections,
            'total_rows' => $totalRows,
            'size_kb' => (int) ceil((filesize($path) ?: 0) / 1024),
        ];
    }

    public static function listBackups(): array
    {
        $dir = self::backupDir();
        if (!is_dir($dir)) {
            return [];
        }
        $files = glob($dir . DIRECTORY_SEPARATOR . 'dbbackup_*.json') ?: [];
        usort($files, static fn (string $a, string $b): int => filemtime($b) <=> filemtime($a));
        $out = [];
        foreach (array_slice($files, 0, 40) as $file) {
            $meta = ['sections' => [], 'total_rows' => 0, 'note' => '', 'created_at_utc' => gmdate('Y-m-d H:i:s', (int) (filemtime($file) ?: time()))];
            $head = file_get_contents($file, false, null, 0, 2097152);
            if (is_string($head)) {
                $decoded = json_decode($head, true);
                if (is_array($decoded)) {
                    $meta['sections'] = is_array($decoded['sections'] ?? null) ? $decoded['sections'] : [];
                    $meta['total_rows'] = (int) ($decoded['total_rows'] ?? 0);
                    $meta['note'] = (string) ($decoded['note'] ?? '');
                    if (!empty($decoded['created_at_utc'])) {
                        $meta['created_at_utc'] = (string) $decoded['created_at_utc'];
                    }
                }
            }
            $out[] = [
                'name' => basename($file),
                'size_kb' => (int) ceil((filesize($file) ?: 0) / 1024),
                'sections' => $meta['sections'],
                'total_rows' => $meta['total_rows'],
                'note' => $meta['note'],
                'created_utc' => $meta['created_at_utc'],
            ];
        }
        return $out;
    }

    public static function resolveSafeBackupPath(string $filename): string
    {
        if (!preg_match('/^dbbackup_[a-zA-Z0-9._\-]+\.json$/', $filename)) {
            throw new RuntimeException('نام فایل بکاپ نامعتبر است.');
        }
        $baseDir = realpath(self::backupDir());
        if ($baseDir === false) {
            throw new RuntimeException('پوشه بکاپ یافت نشد.');
        }
        $candidate = realpath($baseDir . DIRECTORY_SEPARATOR . $filename);
        if ($candidate === false || !is_file($candidate) || dirname($candidate) !== $baseDir) {
            throw new RuntimeException('فایل بکاپ انتخاب‌شده یافت نشد.');
        }
        return $candidate;
    }

    /**
     * متادیتای کامل یک فایل بکاپ (بدون بازیابی) برای نمایش در دیالوگ بازیابی:
     * بخش‌های موجود داخل فایل، تعداد ردیف هر جدول، نسخه پنل سازنده و امضا.
     */
    public static function readBackupMeta(string $filename): array
    {
        $path = self::resolveSafeBackupPath($filename);
        $raw = file_get_contents($path);
        if ($raw === false) {
            throw new RuntimeException('خطا در خواندن فایل بکاپ.');
        }
        $bundle = json_decode($raw, true);
        if (!is_array($bundle) || ($bundle['format'] ?? '') !== 'separe_db_backup_v1' || !is_array($bundle['data'] ?? null)) {
            throw new RuntimeException('ساختار فایل بکاپ معتبر نیست یا متعلق به این پنل نمی‌باشد.');
        }
        $expectedChecksum = (string) ($bundle['checksum_sha256'] ?? '');
        $recomputed = hash('sha256', (string) json_encode($bundle['data'], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES));
        $checksumOk = $expectedChecksum !== '' && hash_equals($expectedChecksum, $recomputed);

        $tableRowCounts = [];
        foreach ($bundle['data'] as $table => $rows) {
            if (is_array($rows)) {
                $tableRowCounts[$table] = count($rows);
            }
        }
        // بخش‌های موجود = بخش‌هایی که حداقل یک جدولشان در فایل هست
        $availableSections = [];
        foreach (self::SECTIONS as $secKey => $secMeta) {
            foreach ($secMeta['tables'] as $tbl) {
                if (array_key_exists($tbl, $bundle['data'])) {
                    $availableSections[$secKey] = true;
                    break;
                }
            }
        }
        return [
            'filename' => basename($path),
            'checksum_ok' => $checksumOk,
            'panel_version' => (string) ($bundle['panel_version'] ?? ''),
            'created_at_utc' => (string) ($bundle['created_at_utc'] ?? ''),
            'note' => (string) ($bundle['note'] ?? ''),
            'sections' => array_keys($availableSections),
            'total_rows' => (int) ($bundle['total_rows'] ?? array_sum($tableRowCounts)),
            'table_rows' => $tableRowCounts,
        ];
    }

    /**
     * فایل بکاپ JSON دانلودشده را وارد پنل می‌کند:
     * اعتبارسنجی ساختار + امضای SHA-256، ذخیره در storage/db_backups با نام استاندارد
     * و برگرداندن متادیتا — بدون بازیابی. بازیابی با دکمه «بازیابی» انجام می‌شود.
     */
    public static function importUploadedFile(string $tmpName, int $adminId): array
    {
        if ($tmpName === '' || !is_file($tmpName)) {
            throw new RuntimeException('فایل آپلودشده روی هاست یافت نشد. لطفاً دوباره تلاش کنید.');
        }
        $size = (int) filesize($tmpName);
        if ($size <= 0) {
            throw new RuntimeException('فایل آپلودشده خالی است.');
        }
        if ($size > 104857600) { // 100 MB
            throw new RuntimeException('حجم فایل بکاپ بیش از حد مجاز (۱۰۰ مگابایت) است.');
        }
        $raw = file_get_contents($tmpName);
        if ($raw === false) {
            throw new RuntimeException('خطا در خواندن فایل آپلودشده.');
        }
        $bundle = json_decode($raw, true);
        if (!is_array($bundle) || ($bundle['format'] ?? '') !== 'separe_db_backup_v1' || !is_array($bundle['data'] ?? null)) {
            throw new RuntimeException('این فایل یک بکاپ معتبر این پنل نیست (ساختار separe_db_backup_v1 یافت نشد).');
        }
        $expectedChecksum = (string) ($bundle['checksum_sha256'] ?? '');
        $recomputed = hash('sha256', (string) json_encode($bundle['data'], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES));
        if ($expectedChecksum === '' || !hash_equals($expectedChecksum, $recomputed)) {
            throw new RuntimeException('فایل بکاپ دستکاری شده یا ناقص دانلود شده است (عدم تطابق امضای SHA-256).');
        }

        self::ensureStorageSecured();
        $filename = 'dbbackup_imported_' . gmdate('Ymd_His') . '_' . bin2hex(random_bytes(3)) . '.json';
        $path = self::backupDir() . DIRECTORY_SEPARATOR . $filename;
        if (file_put_contents($path, $raw) === false) {
            throw new RuntimeException('خطا در ذخیره فایل بکاپ روی هاست (دسترسی نوشتن storage/db_backups را بررسی کنید).');
        }

        $tableRowCounts = [];
        foreach ($bundle['data'] as $table => $rows) {
            if (is_array($rows)) {
                $tableRowCounts[$table] = count($rows);
            }
        }
        $availableSections = [];
        foreach (self::SECTIONS as $secKey => $secMeta) {
            foreach ($secMeta['tables'] as $tbl) {
                if (array_key_exists($tbl, $bundle['data'])) {
                    $availableSections[$secKey] = true;
                    break;
                }
            }
        }

        return [
            'filename' => $filename,
            'checksum_ok' => true,
            'panel_version' => (string) ($bundle['panel_version'] ?? ''),
            'created_at_utc' => (string) ($bundle['created_at_utc'] ?? ''),
            'note' => (string) ($bundle['note'] ?? ''),
            'sections' => array_keys($availableSections),
            'total_rows' => (int) ($bundle['total_rows'] ?? array_sum($tableRowCounts)),
            'table_rows' => $tableRowCounts,
            'size_kb' => (int) ceil($size / 1024),
        ];
    }

    public static function deleteBackup(PDO $pdo, string $filename, int $adminId): void
    {
        $path = self::resolveSafeBackupPath($filename);
        if (!@unlink($path)) {
            throw new RuntimeException('امکان حذف فایل بکاپ وجود ندارد.');
        }
        Security::auditLog($pdo, $adminId, 'db_backup_delete', 'db_backup', $filename);
    }

    public static function restoreFromFile(
        PDO $pdo,
        string $filename,
        array $selectedSections,
        string $mode,
        int $adminId
    ): array {
        $path = self::resolveSafeBackupPath($filename);
        $raw = file_get_contents($path);
        if ($raw === false) {
            throw new RuntimeException('خطا در خواندن فایل بکاپ.');
        }
        return self::restoreFromJson($pdo, $raw, $selectedSections, $mode, $adminId, $filename);
    }

    public static function restoreFromJson(
        PDO $pdo,
        string $jsonRaw,
        array $selectedSections,
        string $mode,
        int $adminId,
        string $sourceLabel = 'uploaded_file'
    ): array {
        $bundle = json_decode($jsonRaw, true);
        if (!is_array($bundle) || ($bundle['format'] ?? '') !== 'separe_db_backup_v1' || !is_array($bundle['data'] ?? null)) {
            throw new RuntimeException('ساختار فایل بکاپ معتبر نیست یا متعلق به این پنل نمی‌باشد.');
        }

        $expectedChecksum = (string) ($bundle['checksum_sha256'] ?? '');
        $recomputed = hash('sha256', (string) json_encode($bundle['data'], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES));
        if ($expectedChecksum === '' || !hash_equals($expectedChecksum, $recomputed)) {
            throw new RuntimeException('فایل بکاپ دستکاری شده یا آسیب دیده است (عدم تطابق امضای SHA-256).');
        }

        $mode = $mode === 'replace' ? 'replace' : 'merge';
        $validSections = $selectedSections
            ? array_values(array_intersect(array_keys(self::SECTIONS), $selectedSections))
            : array_values(array_intersect(array_keys(self::SECTIONS), is_array($bundle['sections'] ?? null) ? $bundle['sections'] : []));

        if (!$validSections) {
            throw new RuntimeException('هیچ بخش معتبری برای بازیابی انتخاب نشده است.');
        }

        $tablesToRestore = [];
        foreach ($validSections as $sec) {
            foreach (self::SECTIONS[$sec]['tables'] as $tbl) {
                if (isset(self::TABLE_COLUMNS[$tbl]) && array_key_exists($tbl, $bundle['data']) && is_array($bundle['data'][$tbl])) {
                    $tablesToRestore[] = $tbl;
                }
            }
        }
        $tablesToRestore = array_values(array_unique($tablesToRestore));

        if (!$tablesToRestore) {
            throw new RuntimeException('داده قابل بازیابی برای بخش‌های انتخاب‌شده در فایل وجود ندارد.');
        }

        $restoredRows = 0;
        $restoredTables = 0;

        $pdo->exec('SET FOREIGN_KEY_CHECKS = 0');
        $pdo->beginTransaction();
        try {
            if ($mode === 'replace') {
                foreach (array_reverse($tablesToRestore) as $tbl) {
                    // Preserve the currently logged-in admin row safety if admins is empty later
                    $pdo->exec("DELETE FROM `{$tbl}`");
                }
            }

            foreach ($tablesToRestore as $tbl) {
                $rows = $bundle['data'][$tbl];
                if (!is_array($rows) || !$rows) {
                    continue;
                }
                $allowedCols = self::TABLE_COLUMNS[$tbl];
                $restoredTables++;

                foreach ($rows as $row) {
                    if (!is_array($row)) {
                        continue;
                    }
                    $cols = array_values(array_filter(array_keys($row), static fn ($c): bool => in_array($c, $allowedCols, true)));
                    if (!$cols) {
                        continue;
                    }
                    $colsSql = implode(', ', array_map(static fn (string $c): string => "`{$c}`", $cols));
                    $placeholders = implode(', ', array_fill(0, count($cols), '?'));
                    $updates = implode(', ', array_map(static fn (string $c): string => "`{$c}` = VALUES(`{$c}`)", $cols));
                    $sql = "INSERT INTO `{$tbl}` ({$colsSql}) VALUES ({$placeholders}) ON DUPLICATE KEY UPDATE {$updates}";
                    $stmt = $pdo->prepare($sql);
                    $vals = [];
                    foreach ($cols as $c) {
                        $vals[] = $row[$c];
                    }
                    $stmt->execute($vals);
                    $restoredRows++;
                }
            }

            $pdo->commit();
            $pdo->exec('SET FOREIGN_KEY_CHECKS = 1');
        } catch (\Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            $pdo->exec('SET FOREIGN_KEY_CHECKS = 1');
            throw new RuntimeException('خطا هنگام بازیابی دیتابیس: ' . $e->getMessage());
        }

        Security::auditLog(
            $pdo,
            $adminId,
            'db_backup_restore',
            'db_backup',
            $sourceLabel,
            "mode={$mode}, sections=" . implode(',', $validSections) . ", tables={$restoredTables}, rows={$restoredRows}"
        );

        return [
            'tables' => $restoredTables,
            'rows' => $restoredRows,
            'sections' => $validSections,
            'mode' => $mode,
        ];
    }
}
