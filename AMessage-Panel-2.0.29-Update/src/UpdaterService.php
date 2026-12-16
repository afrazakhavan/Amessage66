<?php
declare(strict_types=1);

namespace SeparePanel;

use PDO;
use PDOStatement;
use RuntimeException;
use ZipArchive;

final class UpdaterService
{
    private const MAX_ZIP_BYTES = 52_428_800; // 50 MB
    private const MAX_ENTRIES = 8000;
    private const MAX_UNCOMPRESSED_BYTES = 104_857_600; // 100 MB
    private const UPDATE_JOURNAL_NAME = '.update-in-progress.json';

    /**
     * Paths relative to panel root that are never overwritten by updates/rollbacks.
     */
    private const PROTECTED_PREFIXES = [
        '.env',
        'install.lock',
        'storage/',
        '.well-known/',
        '.git/',
    ];

    public static function rootDir(): string
    {
        return rtrim((string) realpath(dirname(__DIR__)), DIRECTORY_SEPARATOR);
    }

    public static function backupDir(): string
    {
        return self::rootDir() . DIRECTORY_SEPARATOR . 'storage' . DIRECTORY_SEPARATOR . 'backups';
    }

    /**
     * Web-access protection file content used inside the storage tree.
     */
    private static function denyAllHtaccess(): string
    {
        return "Options -Indexes\n<IfModule mod_authz_core.c>\nRequire all denied\n</IfModule>\n<IfModule !mod_authz_core.c>\nOrder allow,deny\nDeny from all\n</IfModule>\n";
    }

    /**
     * Make sure storage/ and storage/backups/ exist (mode 755) and are protected
     * from direct web access. Some shared cPanel setups lose empty directories
     * during ZIP extraction, so both directories are (re)created on demand.
     */
    public static function ensureStorageDirs(): void
    {
        $root = self::rootDir();
        $storage = $root . DIRECTORY_SEPARATOR . 'storage';
        $backups = $storage . DIRECTORY_SEPARATOR . 'backups';
        foreach ([$storage, $backups] as $dir) {
            if (!is_dir($dir)) {
                if (!@mkdir($dir, 0755, true) && !is_dir($dir)) {
                    // The panel root itself must stay writable; storage usually
                    // shares its permissions. If creation still fails the
                    // writable-directory probe in storeUploadedPackage() reports it.
                    continue;
                }
                @chmod($dir, 0755);
            } elseif (!is_writable($dir)) {
                @chmod($dir, 0755);
            }
            clearstatcache(true, $dir);
        }
        if (is_dir($storage) && !is_file($storage . DIRECTORY_SEPARATOR . '.htaccess')) {
            @file_put_contents($storage . DIRECTORY_SEPARATOR . '.htaccess', self::denyAllHtaccess());
        }
        if (is_dir($backups) && !is_file($backups . DIRECTORY_SEPARATOR . '.htaccess')) {
            @file_put_contents($backups . DIRECTORY_SEPARATOR . '.htaccess', self::denyAllHtaccess());
        }
        clearstatcache();
    }

    /**
     * Persist an uploaded update ZIP onto the host before it is inspected and
     * applied. Robust against the common cPanel failures:
     *  - storage/backups missing (empty dirs vanish from ZIP packages)
     *  - storage/ present but not writable (permissions 750/owner mismatch)
     *  - move_uploaded_file() blocked by open_basedir or disable_functions
     * Falls back to storage/, then the system temp directory, and always
     * returns an actionable Persian message when every option fails.
     */
    public static function storeUploadedPackage(string $tmpName): string
    {
        if ($tmpName === '' || !is_file($tmpName)) {
            throw new RuntimeException('فایل آپلودی روی هاست یافت نشد. لطفاً دوباره تلاش کنید.');
        }

        self::ensureStorageDirs();

        $root = self::rootDir();
        $candidates = [
            $root . DIRECTORY_SEPARATOR . 'storage' . DIRECTORY_SEPARATOR . 'backups',
            $root . DIRECTORY_SEPARATOR . 'storage',
        ];

        $failures = [];
        foreach ($candidates as $dir) {
            clearstatcache(true, $dir);
            if (!is_dir($dir) || !is_writable($dir)) {
                $failures[] = "پوشه {$dir} ساخته یا نوشته نشد";
                continue;
            }
            $target = $dir . DIRECTORY_SEPARATOR . 'upload_' . bin2hex(random_bytes(4)) . '.zip';
            if (@move_uploaded_file($tmpName, $target)) {
                return $target;
            }
            // Some hardened hosts disable/break move_uploaded_file(); a plain
            // copy of the uploaded temp file is a safe equivalent fallback.
            if (@copy($tmpName, $target)) {
                @unlink($tmpName);
                return $target;
            }
            @unlink($target);
            $failures[] = "نوشتن در پوشه {$dir} ممکن نشد";
        }

        $sysTmp = (string) sys_get_temp_dir();
        if ($sysTmp !== '' && is_dir($sysTmp) && is_writable($sysTmp)) {
            $target = rtrim($sysTmp, DIRECTORY_SEPARATOR) . DIRECTORY_SEPARATOR . 'amessage_update_' . bin2hex(random_bytes(4)) . '.zip';
            if (@move_uploaded_file($tmpName, $target) || @copy($tmpName, $target)) {
                @unlink($tmpName);
                return $target;
            }
            @unlink($target);
        }

        throw new RuntimeException(
            'ذخیره فایل آپلودی روی هاست ممکن نشد (' . implode('؛ ', $failures) . '). ' .
            'لطفاً از فایل منیجر cPanel در محل نصب پنل، پوشه storage و زیرپوشه backups را با دسترسی 755 بسازید و دوباره تلاش کنید.'
        );
    }

    public static function getCurrentVersion(): array
    {
        $path = self::rootDir() . DIRECTORY_SEPARATOR . 'version.json';
        if (is_file($path)) {
            $raw = file_get_contents($path);
            $data = is_string($raw) ? json_decode($raw, true) : null;
            if (is_array($data)) {
                return [
                    'panel_name' => (string) ($data['panel_name'] ?? 'Separe Payamak cPanel Admin'),
                    'version' => (string) ($data['version'] ?? '1.0.0'),
                    'version_code' => (int) ($data['version_code'] ?? 100),
                    'released_at' => (string) ($data['released_at'] ?? ''),
                    'min_php' => (string) ($data['min_php'] ?? '8.1.0'),
                    'changelog' => is_array($data['changelog'] ?? null) ? $data['changelog'] : [],
                    'release_history' => is_array($data['release_history'] ?? null) ? $data['release_history'] : [],
                ];
            }
        }
        return [
            'panel_name' => 'Separe Payamak cPanel Admin',
            'version' => '1.0.0',
            'version_code' => 100,
            'released_at' => '',
            'min_php' => '8.1.0',
            'changelog' => [],
            'release_history' => [],
        ];
    }

    public static function isNewerVersion(array $candidate, array $current): bool
    {
        $newCode = (int) ($candidate['version_code'] ?? 0);
        $curCode = (int) ($current['version_code'] ?? 0);
        if ($newCode > $curCode) {
            return true;
        }
        if ($newCode < $curCode) {
            return false;
        }
        return version_compare((string) ($candidate['version'] ?? '0.0.0'), (string) ($current['version'] ?? '0.0.0'), '>');
    }

    /**
     * Validates a ZIP update archive without extracting it, detects optional wrapper root folder,
     * prevents ZipSlip / symlink attacks, and checks whether the package version is newer.
     */
    public static function inspectPackage(string $zipPath): array
    {
        if (!class_exists(ZipArchive::class)) {
            throw new RuntimeException('افزونه PHP ZipArchive روی سرور فعال نیست. از بخش Select PHP Version سی‌پنل تیک zip را فعال کنید.');
        }
        if (!is_file($zipPath) || filesize($zipPath) <= 0) {
            throw new RuntimeException('فایل ZIP آپلودشده معتبر یا قابل خواندن نیست.');
        }
        if (filesize($zipPath) > self::MAX_ZIP_BYTES) {
            throw new RuntimeException('حجم فایل بروزرسانی بیش از حد مجاز (۵۰ مگابایت) است.');
        }

        $zip = new ZipArchive();
        if ($zip->open($zipPath) !== true) {
            throw new RuntimeException('امکان باز کردن فایل ZIP وجود ندارد. مطمئن شوید فایل سالم است.');
        }

        try {
            $count = $zip->numFiles;
            if ($count <= 0 || $count > self::MAX_ENTRIES) {
                throw new RuntimeException('تعداد فایل‌های داخل بسته بروزرسانی نامعتبر است.');
            }

            $totalSize = 0;
            $cleanNames = [];
            for ($i = 0; $i < $count; $i++) {
                $stat = $zip->statIndex($i);
                if (!is_array($stat)) {
                    throw new RuntimeException('ساختار آرشیو ZIP آسیب دیده است.');
                }
                $rawName = str_replace('\\', '/', (string) $stat['name']);
                $name = preg_replace('#^(\./)+#', '', $rawName) ?? $rawName;
                if ($name === '' || str_contains($name, "\0") || str_starts_with($name, '/')) {
                    throw new RuntimeException('مسیر فایل ناامن در بسته ZIP شناسایی شد.');
                }
                $segments = explode('/', trim($name, '/'));
                foreach ($segments as $seg) {
                    if ($seg === '..' || $seg === '.') {
                        throw new RuntimeException('دستکاری مسیر (Path Traversal) در بسته ZIP مسدود شد.');
                    }
                }
                // Block UNIX symlinks inside zip
                $opsys = 0;
                $attr = 0;
                if ($zip->getExternalAttributesIndex($i, $opsys, $attr) && $opsys === ZipArchive::OPSYS_UNIX) {
                    if ((($attr >> 16) & 0170000) === 0120000) {
                        throw new RuntimeException('وجود Symbolic Link در بسته بروزرسانی مجاز نیست.');
                    }
                }
                $totalSize += max(0, (int) ($stat['size'] ?? 0));
                if ($totalSize > self::MAX_UNCOMPRESSED_BYTES) {
                    throw new RuntimeException('حجم بازشده بسته از سقف امن ۱۰۰ مگابایت بیشتر است.');
                }
                if (!self::isIgnoredArchiveEntry($name)) {
                    $cleanNames[] = $name;
                }
            }

            $prefix = self::detectRootPrefix($cleanNames);
            $current = self::getCurrentVersion();
            $manifestIndex = $zip->locateName($prefix . 'version.json', ZipArchive::FL_NOCASE);
            if ($manifestIndex === false) {
                // Locate actual case-exact entry inside archive (handles ./ or backslash paths)
                for ($j = 0; $j < $count; $j++) {
                    $candRaw = str_replace('\\', '/', (string) $zip->getNameIndex($j));
                    $candClean = preg_replace('#^(\./)+#', '', $candRaw) ?? $candRaw;
                    if (strcasecmp($candClean, $prefix . 'version.json') === 0) {
                        $manifestIndex = $j;
                        break;
                    }
                }
            }

            if ($manifestIndex !== false) {
                $manifestRaw = $zip->getFromIndex($manifestIndex);
                $manifest = is_string($manifestRaw) ? json_decode($manifestRaw, true) : null;
                if (!is_array($manifest) || empty($manifest['version']) || empty($manifest['version_code'])) {
                    throw new RuntimeException('محتوای فایل version.json در بسته بروزرسانی معتبر نیست.');
                }
            } else {
                // Allow manual panel folder ZIP without version.json if core panel files are present
                $hasIndex = false;
                $hasAdminPages = false;
                foreach ($cleanNames as $cn) {
                    if ($prefix !== '' && !str_starts_with($cn, $prefix)) {
                        continue;
                    }
                    $rel = ltrim(substr($cn, strlen($prefix)), '/');
                    if (strcasecmp($rel, 'index.php') === 0) {
                        $hasIndex = true;
                    }
                    if (strcasecmp($rel, 'admin/pages.php') === 0) {
                        $hasAdminPages = true;
                    }
                }
                if (!$hasIndex || !$hasAdminPages) {
                    throw new RuntimeException('ساختار پوشه پنل (index.php و admin/pages.php یا version.json) در فایل ZIP یافت نشد.');
                }
                $manifest = [
                    'panel_name' => $current['panel_name'],
                    'version' => $current['version'],
                    'version_code' => $current['version_code'],
                    'released_at' => gmdate('Y-m-d'),
                    'min_php' => $current['min_php'],
                    'changelog' => ['بروزرسانی دستی فایل‌های پنل از فایل ZIP'],
                ];
            }

            $minPhp = (string) ($manifest['min_php'] ?? '8.1.0');
            if (version_compare(PHP_VERSION, $minPhp, '<')) {
                throw new RuntimeException("این نسخه نیازمند PHP {$minPhp} یا بالاتر است (نسخه فعلی هاست: " . PHP_VERSION . ').');
            }

            $candidate = [
                'panel_name' => (string) ($manifest['panel_name'] ?? $current['panel_name']),
                'version' => (string) $manifest['version'],
                'version_code' => (int) $manifest['version_code'],
                'released_at' => (string) ($manifest['released_at'] ?? ''),
                'min_php' => $minPhp,
                'changelog' => is_array($manifest['changelog'] ?? null) ? array_values($manifest['changelog']) : [],
            ];

            $isNewer = self::isNewerVersion($candidate, $current);
            $isOlder = !$isNewer && (
                (int) $candidate['version_code'] < (int) $current['version_code']
                || ((int) $candidate['version_code'] === (int) $current['version_code']
                    && version_compare((string) $candidate['version'], (string) $current['version'], '<'))
            );

            $writableRoot = is_writable(self::rootDir());
            $sqlCount = 0;
            foreach ($cleanNames as $cn) {
                $relCn = $prefix !== '' ? ltrim(substr($cn, strlen($prefix)), '/') : $cn;
                if (preg_match('#^database/migrations/[^/]+\.sql$#i', $relCn)) {
                    $sqlCount++;
                }
            }

            return [
                'prefix' => $prefix,
                'current' => $current,
                'candidate' => $candidate,
                'is_newer' => $isNewer,
                'is_older' => $isOlder,
                'is_same' => !$isNewer && !$isOlder,
                'entry_count' => $count,
                'checks' => [
                    'zip_valid' => true,
                    'writable_root' => $writableRoot,
                    'php_ok' => true,
                    'php_required' => $minPhp,
                    'php_current' => PHP_VERSION,
                    'has_manifest' => ($manifestIndex !== false),
                    'sql_migrations_in_zip' => $sqlCount,
                    'uncompressed_kb' => (int) ceil($totalSize / 1024),
                ],
            ];
        } finally {
            $zip->close();
        }
    }

    /**
     * پوشه نگهداری بسته‌های اعتبارسنجی‌شده (بین «بررسی سلامت» و «نصب»).
     */
    public static function stagingDir(): string
    {
        return self::rootDir() . DIRECTORY_SEPARATOR . 'storage' . DIRECTORY_SEPARATOR . 'uploads';
    }

    /**
     * اعتبارسنجی عمیق بسته بروزرسانی بدون نصب — مرحله‌ی اولِ جریان دو مرحله‌ای.
     * بسته را در پوشه staging نگه می‌دارد و توکنی برمی‌گرداند که «نصب» با آن انجام می‌شود.
     *
     * بررسی‌ها: باز شدن ZIP، سلامت CRC همه‌ی فایل‌ها، مسیرهای امن، version.json معتبر،
     * نسخه جدیدتر، سازگاری PHP، وجود فایل‌های اصلی پنل، فایل‌های مشکوک،
     * فضای دیسک، دسترسی نوشتن و فهرست فایل‌های تغییریافده/جدید نسبت به نصب فعلی.
     */
    public static function validateUpdatePackage(string $zipPath, bool $force = false): array
    {
        // بررسی‌های پایه (بازشدن ZIP، ZipSlip، symlink، version.json، PHP، نسخه)
        $info = self::inspectPackage($zipPath);
        $current = $info['current'];
        $candidate = $info['candidate'];
        $prefix = (string) $info['prefix'];

        $checks = [];
        $addCheck = static function (string $key, string $label, string $status, string $detail = '') use (&$checks): void {
            $checks[] = ['key' => $key, 'label' => $label, 'status' => $status, 'detail' => $detail];
        };

        $addCheck('zip_valid', 'فایل ZIP سالم و قابل بازکردن است', 'pass', (int) $info['entry_count'] . ' فایل در بسته');

        // ---- بررسی سلامت CRC همه‌ی فایل‌ها + جمع‌آوری محتواها ----
        $zip = new ZipArchive();
        if ($zip->open($zipPath) !== true) {
            throw new RuntimeException('امکان باز کردن مجدد فایل ZIP برای بررسی سلامت وجود ندارد.');
        }
        $crcFailures = [];
        $phpFiles = [];
        $suspicious = [];
        $suspiciousExtensions = ['sh', 'bat', 'cmd', 'exe', 'dll', 'so', 'phar', 'bin', 'com', 'msi', 'scr', 'vbs', 'ps1'];
        $sqlMigrations = [];
        $contents = [];
        try {
            for ($i = 0; $i < $zip->numFiles; $i++) {
                $stat = $zip->statIndex($i);
                if (!is_array($stat)) {
                    $crcFailures[] = 'ردیف ' . $i;
                    continue;
                }
                $rawName = str_replace('\\', '/', (string) $stat['name']);
                $name = preg_replace('#^(\./)+#', '', $rawName) ?? $rawName;
                if (str_ends_with($name, '/') || self::isIgnoredArchiveEntry($name)) {
                    continue;
                }
                // CRC هنگام خواندن کامل محتوا راستی‌آزمایی می‌شود
                $content = $zip->getFromIndex($i);
                if ($content === false) {
                    $crcFailures[] = $name;
                    continue;
                }
                $rel = $prefix !== '' ? ltrim(substr($name, strlen($prefix)), '/') : $name;
                if ($rel === '' || self::isProtectedPath($rel)) {
                    continue;
                }
                $contents[$rel] = $content;
                $ext = strtolower(pathinfo($rel, PATHINFO_EXTENSION));
                if (in_array($ext, $suspiciousExtensions, true)) {
                    $suspicious[] = $rel;
                }
                if ($ext === 'php') {
                    $phpFiles[] = $rel;
                }
                if (preg_match('#^database/migrations/[^/]+\.sql$#i', $rel)) {
                    $sqlMigrations[] = basename($rel);
                }
            }
        } finally {
            $zip->close();
        }

        if ($contents === []) {
            throw new RuntimeException('هیچ فایل قابل نصبی در بسته ZIP یافت نشد.');
        }

        // ---- CRC / سلامت فایل‌ها ----
        if ($crcFailures) {
            $addCheck('crc', 'سلامت فایل‌های داخل بسته (CRC)', 'fail', 'خرابی در: ' . implode('، ', array_slice($crcFailures, 0, 5)));
        } else {
            $addCheck('crc', 'سلامت فایل‌های داخل بسته (CRC)', 'pass', 'همه‌ی فایل‌ها بدون خطا خوانده شدند');
        }

        // ---- version.json ----
        $addCheck('manifest', 'فایل version.json معتبر', 'pass', 'نسخه ' . $candidate['version'] . ' (کد ' . $candidate['version_code'] . ')');

        // ---- نسخه ----
        if ($info['is_newer']) {
            $addCheck('version', 'نسخه بسته جدیدتر از نسخه نصب‌شده است', 'pass', $current['version'] . ' ← ' . $candidate['version']);
        } elseif ($info['is_same']) {
            $addCheck('version', 'نسخه بسته با نسخه نصب‌شده یکسان است', 'warn', 'برای نصب مجدد، «نصب اجباری» را فعال کنید (' . $current['version'] . ' = ' . $candidate['version'] . ')');
        } else {
            $addCheck('version', 'نسخه بسته قدیمی‌تر از نسخه نصب‌شده است', 'warn', $current['version'] . ' → ' . $candidate['version'] . ' — برای نصب، «نصب اجباری» لازم است (بازگشت به نسخه قبل هم از تاریخچه ممکن است)');
        }

        // ---- PHP ----
        $addCheck('php', 'سازگاری نسخه PHP هاست', 'pass', 'نیازمند ' . $candidate['min_php'] . ' — فعلی ' . PHP_VERSION);

        // ---- فایل‌های اصلی پنل ----
        $coreFiles = ['index.php', 'admin/api.php', 'admin/pages.php', 'assets/panel.js', 'assets/panel.css', 'src/bootstrap.php', 'version.json'];
        $missingCore = [];
        foreach ($coreFiles as $cf) {
            if (!isset($contents[$cf])) {
                $missingCore[] = $cf;
            }
        }
        if ($missingCore) {
            $addCheck('core_files', 'فایل‌های اصلی پنل در بسته موجودند', 'warn', 'در بسته نیست: ' . implode('، ', $missingCore) . ' — این فایل‌ها دست‌نخورده می‌مانند');
        } else {
            $addCheck('core_files', 'فایل‌های اصلی پنل در بسته موجودند', 'pass', 'همه‌ی ' . count($coreFiles) . ' فایل اصلی موجود است');
        }

        // ---- فایل‌های مشکوک ----
        if ($suspicious) {
            $addCheck('suspicious', 'عدم وجود فایل مشکوک/اجرایی در بسته', 'fail', 'فایل غیرمجاز: ' . implode('، ', array_slice($suspicious, 0, 5)));
        } else {
            $addCheck('suspicious', 'عدم وجود فایل مشکوک/اجرایی در بسته', 'pass', 'هیچ فایل اجرایی یا اسکریپت سیستمی‌ای در بسته نیست');
        }

        // ---- دسترسی نوشتن روی فایل‌هایی که جایگزین می‌شوند ----
        $root = self::rootDir();
        $notWritable = [];
        $newFiles = [];
        $changedFiles = [];
        $unchanged = 0;
        foreach ($contents as $rel => $content) {
            $destPath = $root . DIRECTORY_SEPARATOR . $rel;
            if (is_file($destPath)) {
                if (!is_writable($destPath)) {
                    $notWritable[] = $rel;
                }
                if (hash_equals(hash('sha256', (string) file_get_contents($destPath)), hash('sha256', $content))) {
                    $unchanged++;
                } else {
                    $changedFiles[] = $rel;
                }
            } else {
                $newFiles[] = $rel;
            }
        }
        if (!is_writable($root)) {
            $addCheck('writable', 'دسترسی نوشتن روی فایل‌های پنل', 'fail', 'پوشه اصلی پنل قابل نوشتن نیست (دسترسی 755 و مالکیت را در cPanel بررسی کنید)');
        } elseif ($notWritable) {
            $addCheck('writable', 'دسترسی نوشتن روی فایل‌های پنل', 'fail', 'قابل نوشتن نیست: ' . implode('، ', array_slice($notWritable, 0, 5)));
        } else {
            $addCheck('writable', 'دسترسی نوشتن روی فایل‌های پنل', 'pass', (count($changedFiles) + count($newFiles)) . ' فایل قابل جایگزینی است');
        }

        // ---- فضای دیسک ----
        $neededBytes = (int) array_sum(array_map('strlen', $contents)) * 3; // فایل‌های جدید + بکاپ + حاشیه
        $freeBytes = false;
        if (function_exists('disk_free_space')) {
            $freeBytes = @disk_free_space($root);
        }
        if ($freeBytes === false) {
            $addCheck('disk', 'فضای دیسک هاست', 'warn', 'امکان بررسی فضای دیسک وجود ندارد — حدود ' . (int) ceil($neededBytes / 1048576) . ' مگابایت لازم است');
        } elseif ($freeBytes < $neededBytes) {
            $addCheck('disk', 'فضای دیسک هاست', 'fail', 'فضا کافی نیست: ' . (int) ceil($freeBytes / 1048576) . ' مگابایت آزاد، حداقل ' . (int) ceil($neededBytes / 1048576) . ' مگابایت لازم است');
        } else {
            $addCheck('disk', 'فضای دیسک هاست', 'pass', (int) ceil($freeBytes / 1048576) . ' مگابایت آزاد (حداقل ' . (int) ceil($neededBytes / 1048576) . ' مگابایت لازم است)');
        }

        // ---- مایگریشن‌ها ----
        if ($sqlMigrations) {
            $pending = [];
            foreach ($sqlMigrations as $mig) {
                $migPath = $root . DIRECTORY_SEPARATOR . 'database' . DIRECTORY_SEPARATOR . 'migrations' . DIRECTORY_SEPARATOR . $mig;
                if (!is_file($migPath)) {
                    $pending[] = $mig;
                }
            }
            if ($pending) {
                $addCheck('migrations', 'مایگریشن‌های دیتابیس', 'pass', count($pending) . ' مایگریشن جدید اجرا می‌شود: ' . implode('، ', array_slice($pending, 0, 4)));
            } else {
                $addCheck('migrations', 'مایگریشن‌های دیتابیس', 'pass', 'مایگریشن جدیدی در بسته نیست (همه از قبل اعمال شده‌اند)');
            }
        } else {
            $addCheck('migrations', 'مایگریشن‌های دیتابیس', 'pass', 'مایگریشنی در بسته نیست');
        }

        // ---- نتیجه کلی ----
        $hasFail = false;
        foreach ($checks as $c) {
            if ($c['status'] === 'fail') {
                $hasFail = true;
                break;
            }
        }
        $needsForce = !$info['is_newer'];
        $canInstall = !$hasFail && (!$needsForce || $force);

        // نگهداری بسته برای مرحله نصب
        $token = bin2hex(random_bytes(16));
        self::ensureStorageDirs();
        $stageDir = self::stagingDir();
        if (!is_dir($stageDir) && !@mkdir($stageDir, 0750, true) && !is_dir($stageDir)) {
            throw new RuntimeException('امکان ایجاد پوشه نگهداری بسته (storage/uploads) وجود ندارد.');
        }
        // پاکسازی بسته‌های قدیمیِ اعتبارسنجی‌شده (بیش از ۶ ساعت)
        foreach (glob($stageDir . DIRECTORY_SEPARATOR . 'update_staged_*.zip') ?: [] as $old) {
            if (is_file($old) && (time() - (int) filemtime($old)) > 21600) {
                @unlink($old);
            }
        }
        $stagedPath = $stageDir . DIRECTORY_SEPARATOR . 'update_staged_' . $token . '.zip';
        if (!@copy($zipPath, $stagedPath)) {
            throw new RuntimeException('خطا در آماده‌سازی بسته برای نصب (کپی به storage/uploads ناموفق).');
        }

        sort($newFiles);
        sort($changedFiles);

        return [
            'ok' => !$hasFail,
            'can_install' => $canInstall,
            'needs_force' => $needsForce,
            'token' => $token,
            'from' => [
                'version' => $current['version'],
                'version_code' => $current['version_code'],
            ],
            'to' => [
                'version' => $candidate['version'],
                'version_code' => $candidate['version_code'],
                'released_at' => $candidate['released_at'],
                'min_php' => $candidate['min_php'],
                'changelog' => $candidate['changelog'],
            ],
            'is_newer' => (bool) $info['is_newer'],
            'is_same' => (bool) $info['is_same'],
            'is_older' => (bool) $info['is_older'],
            'checks' => $checks,
            'files_count' => count($contents),
            'files_new' => array_slice($newFiles, 0, 200),
            'files_new_count' => count($newFiles),
            'files_changed' => array_slice($changedFiles, 0, 200),
            'files_changed_count' => count($changedFiles),
            'files_unchanged_count' => $unchanged,
            'php_files_count' => count($phpFiles),
            'sql_migrations' => array_slice($sqlMigrations, 0, 50),
        ];
    }

    /**
     * نصب بسته‌ای که قبلاً با validateUpdatePackage اعتبارسنجی شده است.
     * توکن از همان اعتبارسنجی برمی‌آید؛ بسته بدون اعتبارسنجی قابل نصب نیست.
     */
    public static function applyStagedUpdate(PDO $pdo, string $token, int $adminId, bool $force = false): array
    {
        $token = strtolower(trim($token));
        if (!preg_match('/^[a-f0-9]{16,64}$/', $token)) {
            throw new RuntimeException('شناسه بسته اعتبارسنجی‌شده نامعتبر است.');
        }
        $stagedPath = self::stagingDir() . DIRECTORY_SEPARATOR . 'update_staged_' . $token . '.zip';
        if (!is_file($stagedPath)) {
            throw new RuntimeException('بسته اعتبارسنجی‌شده‌ای با این شناسه یافت نشد (منقضی یا حذف شده). لطفاً فایل ZIP را دوباره انتخاب کنید تا سلامت بسته به‌صورت خودکار بررسی شود.');
        }
        try {
            return self::applyUpdatePackage($pdo, $stagedPath, $adminId, $force);
        } finally {
            @unlink($stagedPath);
        }
    }

    public static function applyUpdatePackage(PDO $pdo, string $zipPath, int $adminId, bool $forceUpdate = true): array
    {
        $lock = self::acquireUpdateLock();
        try {
            // A previous PHP request may have been killed after replacing only some files.
            self::recoverInterruptedUpdate();

            $info = self::inspectPackage($zipPath);
            if (!empty($info['is_older']) && !$forceUpdate) {
                $curV = $info['current']['version'] . ' (' . $info['current']['version_code'] . ')';
                $newV = $info['candidate']['version'] . ' (' . $info['candidate']['version_code'] . ')';
                throw new RuntimeException("نسخه آپلودشده ({$newV}) قدیمی‌تر از نسخه فعلی پنل ({$curV}) است. در صورت اطمینان گزینه «بروزرسانی اجباری» را فعال کنید.");
            }

            $root = self::rootDir();
            if (!is_writable($root)) {
                throw new RuntimeException('پوشه اصلی پنل قابلیت نوشتن (Write Permission) ندارد.');
            }

            $backupName = self::createBackupSnapshot($info['current']['version']);
            $journal = [
                'backup_file' => $backupName,
                'phase' => 'files',
                'changes' => [],
            ];
            self::writeUpdateJournal($journal);

            $filesUpdated = 0;
            $migrationsRun = 0;
            try {
                $zip = new ZipArchive();
                if ($zip->open($zipPath) !== true) {
                    throw new RuntimeException('خطا در بازگشایی مجدد فایل ZIP.');
                }

                try {
                    $seenPaths = [];
                    for ($i = 0; $i < $zip->numFiles; $i++) {
                        $stat = $zip->statIndex($i);
                        if (!is_array($stat)) {
                            continue;
                        }
                        $rawName = str_replace('\\', '/', (string) $stat['name']);
                        $entryName = preg_replace('#^(\./)+#', '', $rawName) ?? $rawName;
                        if (str_ends_with($entryName, '/') || self::isIgnoredArchiveEntry($entryName)) {
                            continue;
                        }
                        if ($info['prefix'] !== '' && !str_starts_with($entryName, $info['prefix'])) {
                            continue;
                        }
                        $rel = ltrim(substr($entryName, strlen($info['prefix'])), '/');
                        if ($rel === '' || self::isProtectedPath($rel)) {
                            continue;
                        }
                        if (isset($seenPaths[$rel])) {
                            throw new RuntimeException("مسیر تکراری در فایل ZIP شناسایی شد: {$rel}");
                        }
                        $seenPaths[$rel] = true;

                        $destPath = self::resolveConfinedPath($root, $rel);
                        if (is_link($destPath)) {
                            throw new RuntimeException("به‌روزرسانی فایل نمادین (symlink) مجاز نیست: {$rel}");
                        }
                        if (is_dir($destPath)) {
                            throw new RuntimeException("مسیر فایل مقصد یک پوشه است: {$rel}");
                        }
                        $wasExisting = is_file($destPath);
                        if (file_exists($destPath) && !$wasExisting) {
                            throw new RuntimeException("نوع فایل مقصد پشتیبانی نمی‌شود: {$rel}");
                        }

                        $content = $zip->getFromIndex($i);
                        if ($content === false) {
                            throw new RuntimeException("خطا در خواندن فایل {$rel} از بسته ZIP.");
                        }

                        $changeKey = base64_encode($rel);
                        if (!isset($journal['changes'][$changeKey])) {
                            $mode = $wasExisting ? ((int) (fileperms($destPath) ?: 0644) & 0777) : 0644;
                            $journal['changes'][$changeKey] = ['path' => $rel, 'existed' => $wasExisting, 'mode' => $mode];
                            // Persist recovery information before the atomic rename below.
                            self::writeUpdateJournal($journal);
                        }

                        $destDir = dirname($destPath);
                        if (!is_dir($destDir) && !mkdir($destDir, 0755, true) && !is_dir($destDir)) {
                            throw new RuntimeException("امکان ایجاد پوشه {$rel} وجود ندارد.");
                        }

                        $tmpTarget = $destPath . '.upd_' . bin2hex(random_bytes(4));
                        $written = file_put_contents($tmpTarget, $content);
                        if ($written === false || $written !== strlen($content) || !rename($tmpTarget, $destPath)) {
                            @unlink($tmpTarget);
                            throw new RuntimeException("خطا در نوشتن فایل {$rel} روی هاست.");
                        }
                        @chmod($destPath, 0644);
                        $filesUpdated++;
                    }
                } finally {
                    $zip->close();
                }

                if ($filesUpdated === 0) {
                    throw new RuntimeException('هیچ فایل قابل جایگزینی در بسته ZIP یافت نشد.');
                }

                clearstatcache(true);
                $migrationsRun = self::applyPendingMigrations($pdo);

                // Migrations have completed; a later logging problem must not roll good files back.
                $journal['phase'] = 'migrated';
                try {
                    self::writeUpdateJournal($journal);
                } catch (\Throwable) {
                    @unlink(self::updateJournalPath());
                }
            } catch (\Throwable $updateError) {
                try {
                    self::restoreChangedFilesFromBackup($journal['backup_file'], $journal['changes']);
                    self::deleteUpdateJournal();
                    clearstatcache(true);
                    if (function_exists('opcache_reset')) {
                        @opcache_reset();
                    }
                } catch (\Throwable $rollbackError) {
                    self::recordFailedUpdate($pdo, $info, $backupName, $filesUpdated, $migrationsRun, $adminId, $updateError->getMessage());
                    throw new RuntimeException(
                        "به‌روزرسانی شکست خورد و بازگردانی خودکار کامل نشد. بکاپ {$backupName} و گزارش بازیابی برای تلاش بعدی حفظ شده‌اند. خطای به‌روزرسانی: {$updateError->getMessage()}؛ خطای بازگردانی: {$rollbackError->getMessage()}",
                        0,
                        $updateError
                    );
                }
                self::recordFailedUpdate($pdo, $info, $backupName, $filesUpdated, $migrationsRun, $adminId, $updateError->getMessage());
                throw new RuntimeException(
                    "به‌روزرسانی انجام نشد؛ فایل‌های تغییرکرده به بکاپ {$backupName} بازگردانده شدند. پس از رفع علت، می‌توانید همان ZIP را دوباره بارگذاری کنید. خطای اصلی: {$updateError->getMessage()}",
                    0,
                    $updateError
                );
            }

            self::deleteUpdateJournal();
            clearstatcache(true);
            if (function_exists('opcache_reset')) {
                @opcache_reset();
            }

            $cur = $info['current'];
            $cand = $info['candidate'];
            $changelogJson = json_encode($cand['changelog'], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES) ?: '[]';
            try {
                $pdo->prepare(
                    "INSERT INTO panel_updates (from_version, from_code, to_version, to_code, backup_file, files_updated, migrations_run, status, notes, changelog_json, admin_id)
                     VALUES (?, ?, ?, ?, ?, ?, ?, 'success', ?, ?, ?)"
                )->execute([
                    $cur['version'],
                    (int) $cur['version_code'],
                    $cand['version'],
                    (int) $cand['version_code'],
                    $backupName,
                    $filesUpdated,
                    $migrationsRun,
                    implode(' | ', array_slice($cand['changelog'], 0, 5)),
                    $changelogJson,
                    $adminId,
                ]);
            } catch (\Throwable) {
                try {
                    $pdo->prepare(
                        "INSERT INTO panel_updates (from_version, from_code, to_version, to_code, backup_file, files_updated, migrations_run, status, notes, admin_id)
                         VALUES (?, ?, ?, ?, ?, ?, ?, 'success', ?, ?)"
                    )->execute([
                        $cur['version'],
                        (int) $cur['version_code'],
                        $cand['version'],
                        (int) $cand['version_code'],
                        $backupName,
                        $filesUpdated,
                        $migrationsRun,
                        implode(' | ', array_slice($cand['changelog'], 0, 5)),
                        $adminId,
                    ]);
                } catch (\Throwable) {
                    // Update success is independent from optional history logging.
                }
            }

            try {
                Security::auditLog($pdo, $adminId, 'panel_self_update', 'panel', $cand['version'], "files={$filesUpdated}, migrations={$migrationsRun}");
            } catch (\Throwable) {
                // Do not turn a completed update into an apparent failure just because audit logging failed.
            }

            return [
                'from' => $cur,
                'to' => $cand,
                'backup_file' => $backupName,
                'files_updated' => $filesUpdated,
                'migrations_run' => $migrationsRun,
            ];
        } finally {
            self::releaseUpdateLock($lock);
        }
    }

    private static function acquireUpdateLock()
    {
        $dir = self::backupDir();
        if (!is_dir($dir) && !@mkdir($dir, 0755, true) && !is_dir($dir)) {
            throw new RuntimeException('امکان ایجاد پوشه قفل به‌روزرسانی وجود ندارد.');
        }
        $handle = @fopen($dir . DIRECTORY_SEPARATOR . '.update.lock', 'c');
        if (!is_resource($handle)) {
            throw new RuntimeException('امکان ایجاد قفل به‌روزرسانی وجود ندارد.');
        }
        if (!@flock($handle, LOCK_EX | LOCK_NB)) {
            @fclose($handle);
            throw new RuntimeException('یک به‌روزرسانی دیگر در حال اجراست؛ چند لحظه صبر کنید و دوباره تلاش کنید.');
        }
        return $handle;
    }

    private static function releaseUpdateLock(mixed $handle): void
    {
        if (is_resource($handle)) {
            @flock($handle, LOCK_UN);
            @fclose($handle);
        }
    }

    private static function updateJournalPath(): string
    {
        return self::backupDir() . DIRECTORY_SEPARATOR . self::UPDATE_JOURNAL_NAME;
    }

    private static function writeUpdateJournal(array $journal): void
    {
        $dir = self::backupDir();
        if (!is_dir($dir) && !@mkdir($dir, 0755, true) && !is_dir($dir)) {
            throw new RuntimeException('امکان ایجاد پوشه گزارش بازیابی به‌روزرسانی وجود ندارد.');
        }
        $json = json_encode($journal, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        if (!is_string($json)) {
            throw new RuntimeException('ساخت گزارش بازیابی به‌روزرسانی ناموفق بود.');
        }
        $path = self::updateJournalPath();
        $tmp = $path . '.tmp_' . bin2hex(random_bytes(6));
        $written = @file_put_contents($tmp, $json, LOCK_EX);
        if ($written === false || $written !== strlen($json) || !@rename($tmp, $path)) {
            @unlink($tmp);
            throw new RuntimeException('ثبت امن گزارش بازیابی به‌روزرسانی ناموفق بود.');
        }
        @chmod($path, 0600);
    }

    private static function readUpdateJournal(): array
    {
        $path = self::updateJournalPath();
        if (is_link($path)) {
            throw new RuntimeException('گزارش بازیابی به‌روزرسانی معتبر نیست.');
        }
        $raw = @file_get_contents($path);
        $data = is_string($raw) ? json_decode($raw, true) : null;
        if (!is_array($data)) {
            throw new RuntimeException('گزارش بازیابی به‌روزرسانی خراب است؛ فایل‌ها دست‌کاری نشدند.');
        }

        $backup = $data['backup_file'] ?? null;
        $phase = $data['phase'] ?? null;
        $rawChanges = $data['changes'] ?? null;
        if (!is_string($backup) || !preg_match('/^backup_[a-zA-Z0-9._\-]+\.zip$/', $backup)
            || !in_array($phase, ['files', 'migrated'], true) || !is_array($rawChanges)) {
            throw new RuntimeException('اطلاعات گزارش بازیابی به‌روزرسانی معتبر نیست؛ فایل‌ها دست‌کاری نشدند.');
        }

        $changes = [];
        foreach ($rawChanges as $entry) {
            if (!is_array($entry) || !is_string($entry['path'] ?? null) || !is_bool($entry['existed'] ?? null)) {
                throw new RuntimeException('فهرست فایل‌های گزارش بازیابی نامعتبر است؛ فایل‌ها دست‌کاری نشدند.');
            }
            $rel = $entry['path'];
            self::assertSafeJournalPath($rel);
            $mode = $entry['mode'] ?? 0644;
            if (!is_int($mode) && !ctype_digit((string) $mode)) {
                throw new RuntimeException('مجوز فایل در گزارش بازیابی نامعتبر است.');
            }
            $changes[] = ['path' => $rel, 'existed' => $entry['existed'], 'mode' => ((int) $mode) & 0777];
        }

        return ['backup_file' => $backup, 'phase' => $phase, 'changes' => $changes];
    }

    private static function assertSafeJournalPath(string $relativePath): void
    {
        if ($relativePath === '' || str_starts_with($relativePath, '/') || str_contains($relativePath, "\0")
            || str_contains($relativePath, '\\') || self::isProtectedPath($relativePath)) {
            throw new RuntimeException('مسیر گزارش بازیابی خارج از محدوده مجاز است.');
        }
        foreach (explode('/', $relativePath) as $segment) {
            if ($segment === '' || $segment === '.' || $segment === '..') {
                throw new RuntimeException('مسیر گزارش بازیابی ناامن است.');
            }
        }
    }

    private static function recoverInterruptedUpdate(): void
    {
        $path = self::updateJournalPath();
        if (!is_file($path)) {
            return;
        }
        $journal = self::readUpdateJournal();
        if ($journal['phase'] === 'files') {
            self::restoreChangedFilesFromBackup($journal['backup_file'], $journal['changes']);
            clearstatcache(true);
            if (function_exists('opcache_reset')) {
                @opcache_reset();
            }
        }
        self::deleteUpdateJournal();
    }

    private static function restoreChangedFilesFromBackup(string $backupFilename, array $changes): void
    {
        if (!$changes) {
            return;
        }
        if (!preg_match('/^backup_[a-zA-Z0-9._\-]+\.zip$/', $backupFilename)) {
            throw new RuntimeException('نام فایل بکاپ بازیابی نامعتبر است.');
        }
        $backupDir = realpath(self::backupDir());
        $zipPath = $backupDir !== false ? realpath($backupDir . DIRECTORY_SEPARATOR . $backupFilename) : false;
        if ($backupDir === false || $zipPath === false || !str_starts_with($zipPath, $backupDir . DIRECTORY_SEPARATOR) || !is_file($zipPath)) {
            throw new RuntimeException('فایل بکاپ لازم برای بازگردانی پیدا نشد.');
        }

        $normalized = [];
        foreach ($changes as $entry) {
            if (!is_array($entry) || !is_string($entry['path'] ?? null) || !is_bool($entry['existed'] ?? null)) {
                throw new RuntimeException('فهرست تغییرات به‌روزرسانی برای بازگردانی نامعتبر است.');
            }
            self::assertSafeJournalPath($entry['path']);
            $normalized[] = [
                'path' => $entry['path'],
                'existed' => $entry['existed'],
                'mode' => ((int) ($entry['mode'] ?? 0644)) & 0777,
            ];
        }

        $zip = new ZipArchive();
        if ($zip->open($zipPath) !== true) {
            throw new RuntimeException('فایل بکاپ برای بازگردانی قابل بازگشایی نیست.');
        }

        try {
            $entryIndexes = [];
            for ($i = 0; $i < $zip->numFiles; $i++) {
                $stat = $zip->statIndex($i);
                if (!is_array($stat)) {
                    continue;
                }
                $name = str_replace('\\', '/', (string) $stat['name']);
                if ($name !== '' && !str_ends_with($name, '/')) {
                    $entryIndexes[$name] = $i;
                }
            }

            // Validate the whole restore set before changing any live file.
            foreach ($normalized as $entry) {
                if ($entry['existed'] && !array_key_exists($entry['path'], $entryIndexes)) {
                    throw new RuntimeException("فایل قدیمی {$entry['path']} در بکاپ یافت نشد.");
                }
            }

            $root = self::rootDir();
            foreach ($normalized as $entry) {
                $destPath = self::resolveConfinedPath($root, $entry['path']);
                if (!$entry['existed']) {
                    if (is_dir($destPath)) {
                        throw new RuntimeException("مسیر فایل جدید هنگام بازگردانی به پوشه تبدیل شده است: {$entry['path']}");
                    }
                    if ((is_file($destPath) || is_link($destPath)) && !@unlink($destPath)) {
                        throw new RuntimeException("حذف فایل جدید {$entry['path']} هنگام بازگردانی ناموفق بود.");
                    }
                    continue;
                }

                $destDir = dirname($destPath);
                if (!is_dir($destDir) && !@mkdir($destDir, 0755, true) && !is_dir($destDir)) {
                    throw new RuntimeException("ایجاد پوشه بازگردانی برای {$entry['path']} ناموفق بود.");
                }
                $content = $zip->getFromIndex($entryIndexes[$entry['path']]);
                if ($content === false) {
                    throw new RuntimeException("خواندن فایل {$entry['path']} از بکاپ ناموفق بود.");
                }
                $tmpTarget = $destPath . '.rb_' . bin2hex(random_bytes(6));
                $written = @file_put_contents($tmpTarget, $content);
                if ($written === false || $written !== strlen($content) || !@rename($tmpTarget, $destPath)) {
                    @unlink($tmpTarget);
                    throw new RuntimeException("بازگردانی فایل {$entry['path']} ناموفق بود.");
                }
                @chmod($destPath, $entry['mode']);
            }
        } finally {
            $zip->close();
        }
    }

    private static function deleteUpdateJournal(): void
    {
        $path = self::updateJournalPath();
        if (is_file($path)) {
            @unlink($path);
        }
    }

    private static function recordFailedUpdate(PDO $pdo, array $info, string $backupName, int $filesUpdated, int $migrationsRun, int $adminId, string $error): void
    {
        try {
            $pdo->prepare(
                "INSERT INTO panel_updates (from_version, from_code, to_version, to_code, backup_file, files_updated, migrations_run, status, notes, admin_id)
                 VALUES (?, ?, ?, ?, ?, ?, ?, 'failed', ?, ?)"
            )->execute([
                (string) ($info['current']['version'] ?? ''),
                (int) ($info['current']['version_code'] ?? 0),
                (string) ($info['candidate']['version'] ?? ''),
                (int) ($info['candidate']['version_code'] ?? 0),
                $backupName,
                $filesUpdated,
                $migrationsRun,
                'Update failed: ' . substr($error, 0, 1500),
                $adminId,
            ]);
        } catch (\Throwable) {
            // Failure history is best-effort and must never block file recovery.
        }
    }

    public static function createBackupSnapshot(string $versionLabel = 'manual'): string
    {
        if (!class_exists(ZipArchive::class)) {
            throw new RuntimeException('افزونه ZipArchive برای تهیه بکاپ فعال نیست.');
        }
        self::ensureStorageDirs();
        $backupDir = self::backupDir();
        if (!is_dir($backupDir) && !mkdir($backupDir, 0755, true) && !is_dir($backupDir)) {
            throw new RuntimeException('امکان ایجاد پوشه storage/backups وجود ندارد.');
        }
        $htFile = dirname($backupDir) . DIRECTORY_SEPARATOR . '.htaccess';
        if (!is_file($htFile)) {
            @file_put_contents($htFile, "Options -Indexes\n<IfModule mod_authz_core.c>\nRequire all denied\n</IfModule>\n<IfModule !mod_authz_core.c>\nOrder allow,deny\nDeny from all\n</IfModule>\n");
        }

        $safeVer = preg_replace('/[^a-zA-Z0-9._\-]/', '_', $versionLabel) ?: '1.0.0';
        $filename = 'backup_v' . $safeVer . '_' . gmdate('Ymd_His') . '_' . bin2hex(random_bytes(3)) . '.zip';
        $zipPath = $backupDir . DIRECTORY_SEPARATOR . $filename;

        $zip = new ZipArchive();
        if ($zip->open($zipPath, ZipArchive::CREATE | ZipArchive::OVERWRITE) !== true) {
            throw new RuntimeException('امکان ایجاد فایل پشتیبان وجود ندارد.');
        }

        $root = self::rootDir();
        $it = new \RecursiveIteratorIterator(
            new \RecursiveDirectoryIterator($root, \FilesystemIterator::SKIP_DOTS),
            \RecursiveIteratorIterator::SELF_FIRST
        );
        foreach ($it as $item) {
            $full = $item->getPathname();
            $rel = ltrim(str_replace('\\', '/', substr($full, strlen($root))), '/');
            if ($rel === '' || str_starts_with($rel, 'storage/backups') || str_starts_with($rel, '.git')) {
                continue;
            }
            if ($item->isFile()) {
                $zip->addFile($full, $rel);
            }
        }
        $zip->close();
        return $filename;
    }

    public static function rollbackBackup(PDO $pdo, string $backupFilename, int $adminId): array
    {
        if (!preg_match('/^backup_[a-zA-Z0-9._\-]+\.zip$/', $backupFilename)) {
            throw new RuntimeException('نام فایل بکاپ نامعتبر است.');
        }
        $backupDir = realpath(self::backupDir());
        if ($backupDir === false) {
            throw new RuntimeException('پوشه بکاپ‌ها یافت نشد.');
        }
        $zipPath = $backupDir . DIRECTORY_SEPARATOR . $backupFilename;
        if (!is_file($zipPath)) {
            throw new RuntimeException('فایل بکاپ انتخاب‌شده یافت نشد.');
        }

        $zip = new ZipArchive();
        if ($zip->open($zipPath) !== true) {
            throw new RuntimeException('فایل بکاپ آسیب دیده و قابل بازگردانی نیست.');
        }

        $root = self::rootDir();
        $restored = 0;
        $before = self::getCurrentVersion();
        try {
            for ($i = 0; $i < $zip->numFiles; $i++) {
                $stat = $zip->statIndex($i);
                if (!is_array($stat)) {
                    continue;
                }
                $rel = ltrim(str_replace('\\', '/', (string) $stat['name']), '/');
                if ($rel === '' || str_ends_with($rel, '/') || self::isProtectedPath($rel)) {
                    continue;
                }
                $destPath = self::resolveConfinedPath($root, $rel);
                $destDir = dirname($destPath);
                if (!is_dir($destDir)) {
                    @mkdir($destDir, 0755, true);
                }
                $bytes = $zip->getFromIndex($i);
                if ($bytes !== false) {
                    $tmpTarget = $destPath . '.rb_' . bin2hex(random_bytes(4));
                    if (file_put_contents($tmpTarget, $bytes) !== false && rename($tmpTarget, $destPath)) {
                        $restored++;
                    } else {
                        @unlink($tmpTarget);
                    }
                }
            }
        } finally {
            $zip->close();
        }

        if (function_exists('opcache_reset')) {
            @opcache_reset();
        }
        $after = self::getCurrentVersion();
        $pdo->prepare(
            "INSERT INTO panel_updates (from_version, from_code, to_version, to_code, backup_file, files_updated, migrations_run, status, notes, admin_id)
             VALUES (?, ?, ?, ?, ?, ?, 0, 'rolled_back', ?, ?)"
        )->execute([
            $before['version'],
            (int) $before['version_code'],
            $after['version'],
            (int) $after['version_code'],
            $backupFilename,
            $restored,
            'بازگردانی دستی از بکاپ ' . $backupFilename,
            $adminId,
        ]);
        Security::auditLog($pdo, $adminId, 'panel_rollback', 'panel', $after['version'], "backup={$backupFilename}, restored={$restored}");

        return [
            'restored_files' => $restored,
            'version' => $after,
        ];
    }

    public static function listBackups(): array
    {
        $dir = self::backupDir();
        if (!is_dir($dir)) {
            return [];
        }
        $files = glob($dir . DIRECTORY_SEPARATOR . 'backup_*.zip') ?: [];
        usort($files, static fn (string $a, string $b): int => filemtime($b) <=> filemtime($a));
        $out = [];
        foreach (array_slice($files, 0, 50) as $file) {
            $out[] = [
                'name' => basename($file),
                'size_kb' => (int) ceil((filesize($file) ?: 0) / 1024),
                'created_utc' => gmdate('Y-m-d H:i:s', (int) (filemtime($file) ?: time())),
            ];
        }
        return $out;
    }

    public static function deleteBackup(PDO $pdo, string $backupFilename, int $adminId): void
    {
        if (!preg_match('/^backup_[a-zA-Z0-9._\-]+\.zip$/', $backupFilename)) {
            throw new RuntimeException('نام فایل بکاپ نامعتبر است.');
        }
        $backupDir = realpath(self::backupDir());
        if ($backupDir === false) {
            throw new RuntimeException('پوشه بکاپ‌ها یافت نشد.');
        }
        $target = realpath($backupDir . DIRECTORY_SEPARATOR . $backupFilename);
        if ($target === false || !str_starts_with($target, $backupDir . DIRECTORY_SEPARATOR) || !is_file($target)) {
            throw new RuntimeException('فایل بکاپ انتخاب‌شده یافت نشد.');
        }
        if (!@unlink($target)) {
            throw new RuntimeException('امکان حذف فایل بکاپ وجود ندارد. دسترسی نوشتن پوشه storage/backups را بررسی کنید.');
        }
        Security::auditLog($pdo, $adminId, 'delete_update_backup', 'update_backup', $backupFilename);
    }

    /**
     * Merges stored update records with bundled version.json release_history so
     * added features per version are always viewable at any time.
     */
    public static function getReleaseHistory(PDO $pdo): array
    {
        $byVersion = [];
        $cur = self::getCurrentVersion();
        foreach (($cur['release_history'] ?? []) as $entry) {
            if (!is_array($entry) || empty($entry['version'])) {
                continue;
            }
            $v = (string) $entry['version'];
            $byVersion[$v] = [
                'version' => $v,
                'version_code' => (int) ($entry['version_code'] ?? 0),
                'released_at' => (string) ($entry['released_at'] ?? ''),
                'changelog' => is_array($entry['changelog'] ?? null) ? array_values($entry['changelog']) : [],
            ];
        }
        if (!empty($cur['version']) && !isset($byVersion[$cur['version']])) {
            $byVersion[$cur['version']] = [
                'version' => (string) $cur['version'],
                'version_code' => (int) ($cur['version_code'] ?? 0),
                'released_at' => (string) ($cur['released_at'] ?? ''),
                'changelog' => is_array($cur['changelog'] ?? null) ? array_values($cur['changelog']) : [],
            ];
        }
        try {
            $rowsStmt = $pdo->query("SELECT to_version, to_code, notes, changelog_json, created_at FROM panel_updates WHERE status = 'success' ORDER BY id DESC LIMIT 40");
            $rows = self::fetchAllAndClose($rowsStmt);
            foreach ($rows as $r) {
                $v = (string) ($r['to_version'] ?? '');
                if ($v === '') {
                    continue;
                }
                $items = [];
                if (!empty($r['changelog_json'])) {
                    $dec = json_decode((string) $r['changelog_json'], true);
                    if (is_array($dec)) {
                        $items = array_values(array_filter(array_map('strval', $dec)));
                    }
                }
                if (!$items && !empty($r['notes'])) {
                    $items = array_values(array_filter(array_map('trim', explode('|', (string) $r['notes']))));
                }
                if (!isset($byVersion[$v]) || (count($items) > count($byVersion[$v]['changelog'] ?? []))) {
                    $byVersion[$v] = [
                        'version' => $v,
                        'version_code' => (int) ($r['to_code'] ?? 0),
                        'released_at' => (string) ($r['created_at'] ?? ''),
                        'changelog' => $items,
                    ];
                }
            }
        } catch (\Throwable) {
        }
        $list = array_values($byVersion);
        usort($list, static function (array $a, array $b): int {
            $cmp = ((int) ($b['version_code'] ?? 0)) <=> ((int) ($a['version_code'] ?? 0));
            return $cmp !== 0 ? $cmp : version_compare((string) $b['version'], (string) $a['version']);
        });
        return $list;
    }

    /**
     * Lightweight boot-time schema sync so manual ZIP/FTP upgrades stay database-compatible.
     */
    public static function ensureSchemaFresh(PDO $pdo): void
    {
        $ver = self::getCurrentVersion();
        $targetCode = (int) ($ver['version_code'] ?? 100);
        try {
            $recorded = (int) Database::getSetting($pdo, 'panel_schema_version_code', '0');
        } catch (\Throwable) {
            $recorded = 0;
        }
        if ($recorded < $targetCode) {
            self::applyPendingMigrations($pdo);
            try {
                Database::setSetting($pdo, 'panel_schema_version_code', (string) $targetCode);
            } catch (\Throwable) {
            }
        }
    }

    /**
     * Runs idempotent schema upgrades + all pending *.sql files inside database/migrations/.
     */
    public static function applyPendingMigrations(PDO $pdo): int
    {
        self::enableBufferedQueries($pdo);

        // Ensure tracking, security, & notification tables exist cleanly even on upgraded hosts
        $pdo->exec(
            "CREATE TABLE IF NOT EXISTS `panel_migrations` (
                `migration_name` VARCHAR(160) NOT NULL,
                `applied_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                PRIMARY KEY (`migration_name`)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"
        );
        $pdo->exec(
            "CREATE TABLE IF NOT EXISTS `panel_updates` (
                `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                `from_version` VARCHAR(32) NOT NULL,
                `from_code` INT UNSIGNED NOT NULL DEFAULT 100,
                `to_version` VARCHAR(32) NOT NULL,
                `to_code` INT UNSIGNED NOT NULL DEFAULT 100,
                `backup_file` VARCHAR(190) NULL,
                `files_updated` INT UNSIGNED NOT NULL DEFAULT 0,
                `migrations_run` INT UNSIGNED NOT NULL DEFAULT 0,
                `status` ENUM('success', 'rolled_back', 'failed') NOT NULL DEFAULT 'success',
                `notes` TEXT NULL,
                `admin_id` BIGINT UNSIGNED NULL,
                `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                PRIMARY KEY (`id`),
                KEY `idx_panel_updates_created` (`created_at`)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"
        );
        $pdo->exec(
            "CREATE TABLE IF NOT EXISTS `admin_audit_logs` (
                `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                `admin_id` BIGINT UNSIGNED NULL,
                `action` VARCHAR(96) NOT NULL,
                `target_type` VARCHAR(64) NULL,
                `target_id` VARCHAR(64) NULL,
                `details` TEXT NULL,
                `ip_address` VARCHAR(64) NULL,
                `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                PRIMARY KEY (`id`),
                KEY `idx_audit_created` (`created_at`)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"
        );
        $pdo->exec(
            "CREATE TABLE IF NOT EXISTS `remote_dialogs` (
                `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                `title` VARCHAR(160) NOT NULL,
                `body` TEXT NOT NULL,
                `dialog_type` ENUM('info', 'warning', 'update') NOT NULL DEFAULT 'info',
                `is_mandatory` TINYINT(1) NOT NULL DEFAULT 0,
                `dismissible` TINYINT(1) NOT NULL DEFAULT 1,
                `min_version_code` INT UNSIGNED NOT NULL DEFAULT 1,
                `max_version_code` INT UNSIGNED NOT NULL DEFAULT 999999,
                `cta_text` VARCHAR(80) NULL,
                `cta_url` VARCHAR(512) NULL,
                `starts_at` DATETIME NULL,
                `ends_at` DATETIME NULL,
                `is_active` TINYINT(1) NOT NULL DEFAULT 1,
                `views_count` BIGINT UNSIGNED NOT NULL DEFAULT 0,
                `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                PRIMARY KEY (`id`),
                KEY `idx_dialog_active` (`is_active`, `min_version_code`, `max_version_code`)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"
        );
        $pdo->exec(
            "CREATE TABLE IF NOT EXISTS `app_notifications` (
                `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                `title` VARCHAR(160) NOT NULL,
                `body` TEXT NOT NULL,
                `notif_type` ENUM('info', 'offer', 'alert', 'update', 'vip_gift') NOT NULL DEFAULT 'info',
                `target_scope` ENUM('all', 'vip', 'free', 'user') NOT NULL DEFAULT 'all',
                `target_user_id` BIGINT UNSIGNED NULL,
                `action_text` VARCHAR(80) NULL,
                `action_url` VARCHAR(512) NULL,
                `min_version_code` INT UNSIGNED NOT NULL DEFAULT 1,
                `max_version_code` INT UNSIGNED NOT NULL DEFAULT 999999,
                `is_active` TINYINT(1) NOT NULL DEFAULT 1,
                `expires_at` DATETIME NULL,
                `created_by_admin_id` BIGINT UNSIGNED NULL,
                `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                PRIMARY KEY (`id`),
                KEY `idx_notif_active` (`is_active`, `target_scope`, `expires_at`)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"
        );
        $pdo->exec(
            "CREATE TABLE IF NOT EXISTS `app_notification_deliveries` (
                `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                `notification_id` BIGINT UNSIGNED NOT NULL,
                `user_id` BIGINT UNSIGNED NULL,
                `device_hash` VARCHAR(128) NOT NULL,
                `delivered_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                `read_at` DATETIME NULL,
                PRIMARY KEY (`id`),
                UNIQUE KEY `uq_notif_device` (`notification_id`, `device_hash`),
                KEY `idx_nd_user` (`user_id`),
                CONSTRAINT `fk_nd_notif` FOREIGN KEY (`notification_id`) REFERENCES `app_notifications` (`id`) ON DELETE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"
        );

        // Idempotent column checks for admins & security
        try {
            self::ensureColumnExists($pdo, 'admins', 'role', "ENUM('super_admin', 'moderator') NOT NULL DEFAULT 'super_admin' AFTER `password_hash`");
            self::ensureColumnExists($pdo, 'admins', 'is_active', 'TINYINT(1) NOT NULL DEFAULT 1 AFTER `role`');
            self::ensureColumnExists($pdo, 'admins', 'last_login_at', 'DATETIME NULL AFTER `is_active`');
            self::ensureColumnExists($pdo, 'admins', 'created_at', 'DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP AFTER `last_login_at`');
        } catch (\Throwable) {
        }

        // Idempotent column checks for Auth, Market separation, Guest mode, Bazaar billing, & device subscriptions on MySQL 8 & MariaDB
        self::ensureColumnExists($pdo, 'users', 'bazaar_account_id', 'VARCHAR(190) NULL AFTER `id`');
        self::ensureColumnExists($pdo, 'users', 'google_sub', 'VARCHAR(190) NULL AFTER `bazaar_account_id`');
        self::ensureColumnExists($pdo, 'users', 'avatar_url', 'VARCHAR(512) NULL AFTER `full_name`');
        self::ensureColumnExists($pdo, 'users', 'auth_provider', "ENUM('guest', 'phone', 'otp', 'bazaar', 'google', 'hybrid') NOT NULL DEFAULT 'guest' AFTER `avatar_url`");
        try {
            $pdo->exec("ALTER TABLE `users` MODIFY COLUMN `auth_provider` ENUM('guest', 'phone', 'otp', 'bazaar', 'google', 'hybrid') NOT NULL DEFAULT 'guest'");
        } catch (\Throwable) {
        }
        self::ensureColumnExists($pdo, 'users', 'app_market', "VARCHAR(32) NOT NULL DEFAULT 'bazaar' AFTER `auth_provider`");
        self::ensureColumnExists($pdo, 'users', 'is_guest', 'TINYINT(1) NOT NULL DEFAULT 0 AFTER `app_market`');
        self::ensureColumnExists($pdo, 'users', 'guest_code', 'VARCHAR(40) NULL AFTER `is_guest`');
        self::ensureColumnExists($pdo, 'users', 'guest_device_hash', 'VARCHAR(128) NULL AFTER `guest_code`');
        self::ensureColumnExists($pdo, 'users', 'hardware_id', 'VARCHAR(128) NULL AFTER `guest_device_hash`');
        self::ensureColumnExists($pdo, 'users', 'sim1_phone', 'VARCHAR(24) NULL AFTER `phone`');
        self::ensureColumnExists($pdo, 'users', 'sim2_phone', 'VARCHAR(24) NULL AFTER `sim1_phone`');
        self::ensureIndexExists($pdo, 'users', 'idx_users_sim1', '`sim1_phone`');
        self::ensureIndexExists($pdo, 'users', 'idx_users_sim2', '`sim2_phone`');
        self::ensureIndexExists($pdo, 'users', 'idx_users_app_market', '`app_market`');
        self::ensureColumnExists($pdo, 'users', 'trial_hardware_id', 'VARCHAR(128) NULL AFTER `trial_device_hash`');
        self::ensureColumnExists($pdo, 'users', 'password_set_at', 'DATETIME NULL AFTER `password_hash`');
        self::ensureColumnExists($pdo, 'users', 'upgraded_at', 'DATETIME NULL AFTER `last_login_at`');
        self::ensureUniqueIndexExists($pdo, 'users', 'uq_users_bazaar_account', '`bazaar_account_id`');
        self::ensureUniqueIndexExists($pdo, 'users', 'uq_users_google_sub', '`google_sub`');
        self::ensureUniqueIndexExists($pdo, 'users', 'uq_users_guest_code', '`guest_code`');
        self::ensureUniqueIndexExists($pdo, 'users', 'uq_users_guest_device_hash', '`guest_device_hash`');
        self::ensureIndexExists($pdo, 'users', 'idx_users_hardware_id', '`hardware_id`');
        self::ensureIndexExists($pdo, 'users', 'idx_users_trial_hw', '`trial_hardware_id`');
        self::ensureIndexExists($pdo, 'users', 'idx_users_is_guest', '`is_guest`');
        try {
            self::ensureColumnExists($pdo, 'user_devices', 'hardware_id', 'VARCHAR(128) NULL AFTER `device_hash`');
            self::ensureColumnExists($pdo, 'user_devices', 'app_market', "VARCHAR(32) NOT NULL DEFAULT 'bazaar' AFTER `app_version`");
            self::ensureIndexExists($pdo, 'user_devices', 'idx_ud_hardware_id', '`hardware_id`');
            self::ensureIndexExists($pdo, 'user_devices', 'idx_ud_app_market', '`app_market`');
        } catch (\Throwable) {
        }
        self::ensureColumnExists($pdo, 'subscription_plans', 'target_market', "VARCHAR(32) NOT NULL DEFAULT 'all' AFTER `features_json`");
        self::ensureIndexExists($pdo, 'subscription_plans', 'idx_plan_market', '`target_market`, `is_active`');

        self::ensureColumnExists($pdo, 'promo_codes', 'target_user_id', 'BIGINT UNSIGNED NULL AFTER `code`');
        self::ensureColumnExists($pdo, 'promo_codes', 'target_market', "VARCHAR(32) NOT NULL DEFAULT 'all' AFTER `target_user_id`");
        self::ensureColumnExists($pdo, 'promo_codes', 'code_type', "ENUM('gift_days', 'discount_percent') NOT NULL DEFAULT 'gift_days' AFTER `target_market`");
        self::ensureColumnExists($pdo, 'promo_codes', 'discount_percent', 'TINYINT UNSIGNED NOT NULL DEFAULT 0 AFTER `bonus_days`');
        self::ensureColumnExists($pdo, 'promo_codes', 'discount_plan_code', 'VARCHAR(32) NULL AFTER `discount_percent`');
        self::ensureIndexExists($pdo, 'promo_codes', 'idx_promo_target_user', '`target_user_id`');
        self::ensureIndexExists($pdo, 'promo_codes', 'idx_promo_market', '`target_market`');
        try {
            $pdo->exec('ALTER TABLE `subscriptions` MODIFY COLUMN `user_id` BIGINT UNSIGNED NULL');
        } catch (\Throwable) {
        }
        self::ensureColumnExists($pdo, 'subscriptions', 'device_hash', 'VARCHAR(128) NULL AFTER `user_id`');
        self::ensureColumnExists($pdo, 'subscriptions', 'app_market', "VARCHAR(32) NOT NULL DEFAULT 'bazaar' AFTER `source`");
        self::ensureIndexExists($pdo, 'subscriptions', 'idx_sub_device_status_exp', '`device_hash`, `status`, `expires_at`');
        self::ensureColumnExists($pdo, 'bazaar_purchases', 'app_market', "VARCHAR(32) NOT NULL DEFAULT 'bazaar' AFTER `plan_code`");
        self::ensureIndexExists($pdo, 'bazaar_purchases', 'idx_bp_market', '`app_market`');
        try {
            $pdo->exec('ALTER TABLE `promo_redemptions` MODIFY COLUMN `user_id` BIGINT UNSIGNED NULL');
        } catch (\Throwable) {
        }
        self::ensureColumnExists($pdo, 'promo_redemptions', 'device_hash', 'VARCHAR(128) NULL AFTER `user_id`');
        self::ensureUniqueIndexExists($pdo, 'promo_redemptions', 'uq_promo_device', '`promo_id`, `device_hash`');

        // Idempotent column checks for notification channels/caps, dialog deliveries, device discounts, market filters, and spam/suspicious banks
        $pdo->exec(
            "CREATE TABLE IF NOT EXISTS `remote_dialog_deliveries` (
                `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                `dialog_id` BIGINT UNSIGNED NOT NULL,
                `user_id` BIGINT UNSIGNED NULL,
                `device_hash` VARCHAR(128) NOT NULL,
                `delivered_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                `dismissed_at` DATETIME NULL,
                PRIMARY KEY (`id`),
                UNIQUE KEY `uq_dialog_device` (`dialog_id`, `device_hash`),
                KEY `idx_dd_user` (`user_id`),
                CONSTRAINT `fk_dd_dialog` FOREIGN KEY (`dialog_id`) REFERENCES `remote_dialogs` (`id`) ON DELETE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"
        );
        // ۲.۰.۲۰ — «هر دستگاه یک بار»: ستون شناسه سخت‌افزاری (لنگر MediaDrm؛ پایدار پس از حذف/نصب مجدد اپ)
        // در جدول‌های تحویل نوتیفیکیشن/دیالوگ؛ DDL فقط همین‌جا (مایگریشن SQL متناظر فقط نشانگر است)
        try {
            self::ensureColumnExists($pdo, 'app_notification_deliveries', 'hardware_id', 'VARCHAR(128) NULL AFTER `device_hash`');
            self::ensureIndexExists($pdo, 'app_notification_deliveries', 'idx_nd_hardware', '`hardware_id`');
        } catch (\Throwable) {
        }
        try {
            self::ensureColumnExists($pdo, 'remote_dialog_deliveries', 'hardware_id', 'VARCHAR(128) NULL AFTER `device_hash`');
            self::ensureIndexExists($pdo, 'remote_dialog_deliveries', 'idx_dd_hardware', '`hardware_id`');
        } catch (\Throwable) {
        }
        // ۲.۰.۲۱ — دفتر خرید کافه‌بازار: یک رسید خرید = یک ردیف.
        // ردیف‌های تکراری ساخته‌شده در نسخه‌های قبلی (هر تلاش ناموفق تایید، یک ردیف جدید
        // با همان توکن می‌ساخت و شمار فهرست خریدها را نسبت به پنل کافه‌بازار متورم می‌کرد)
        // ادغام می‌شوند و کلید یکتای purchase_token_hash تکرار آینده را ناممکن می‌کند.
        try {
            self::deduplicateBazaarPurchases($pdo);
            self::ensureUniqueIndexExists($pdo, 'bazaar_purchases', 'uq_bp_purchase_token_hash', '`purchase_token_hash`');
            // ایندکس غیریکتای قدیمی دیگر لازم نیست
            try {
                $pdo->exec('ALTER TABLE `bazaar_purchases` DROP INDEX `idx_bp_token_hash`');
            } catch (\Throwable) {
            }
        } catch (\Throwable) {
        }
        // ۲.۰.۲۲ — گزارش‌های مالی کافه‌بازار: همه پرداخت‌ها (موفق/ناموفق/لغو/بازگشت وجه/…)
        // از سرویس رسمی بازار دریافت و در دفتر خریدها ثبت می‌شوند؛ برای همین:
        //  - verification_status از ENUM به VARCHAR تبدیل می‌شود تا وضعیت‌های پرداخت بازار
        //    (bazaar_successful / bazaar_failed / …) هم جا بگیرند؛
        //  - ستون‌های report_key (کلید یکتای هر ردیف گزارش مالی) و bazaar_payment_status
        //    (وضعیت خام پرداخت از بازار) اضافه می‌شوند.
        try {
            $pdo->exec("ALTER TABLE `bazaar_purchases` MODIFY COLUMN `verification_status` VARCHAR(32) NOT NULL DEFAULT 'bazaar_api_error'");
        } catch (\Throwable) {
        }
        try {
            self::ensureColumnExists($pdo, 'bazaar_purchases', 'report_key', 'CHAR(64) NULL AFTER `purchase_token_preview`');
            self::ensureColumnExists($pdo, 'bazaar_purchases', 'bazaar_payment_status', 'VARCHAR(48) NULL AFTER `verification_status`');
            self::ensureIndexExists($pdo, 'bazaar_purchases', 'idx_bp_report_key', '`report_key`');
            self::ensureIndexExists($pdo, 'bazaar_purchases', 'idx_bp_pay_status', '`bazaar_payment_status`');
        } catch (\Throwable) {
        }
        try {
            self::ensureColumnExists($pdo, 'user_plan_discounts', 'device_hash', 'VARCHAR(128) NULL AFTER `user_id`');
            self::ensureColumnExists($pdo, 'user_plan_discounts', 'target_market', "VARCHAR(32) NOT NULL DEFAULT 'all' AFTER `plan_code`");
            self::ensureIndexExists($pdo, 'user_plan_discounts', 'idx_upd_device_active', '`device_hash`, `is_active`, `expires_at`');
            try {
                $pdo->exec("ALTER TABLE `app_notifications` MODIFY COLUMN `target_scope` VARCHAR(24) NOT NULL DEFAULT 'all'");
            } catch (\Throwable) {
            }
            self::ensureColumnExists($pdo, 'app_notifications', 'delivery_channel', "VARCHAR(24) NOT NULL DEFAULT 'both' AFTER `notif_type`");
            self::ensureColumnExists($pdo, 'app_notifications', 'priority', "VARCHAR(16) NOT NULL DEFAULT 'high' AFTER `delivery_channel`");
            self::ensureColumnExists($pdo, 'app_notifications', 'sound_enabled', 'TINYINT(1) NOT NULL DEFAULT 1 AFTER `priority`');
            self::ensureColumnExists($pdo, 'app_notifications', 'banner_style', "VARCHAR(24) NOT NULL DEFAULT 'card' AFTER `sound_enabled`");
            self::ensureColumnExists($pdo, 'app_notifications', 'dismissible', 'TINYINT(1) NOT NULL DEFAULT 1 AFTER `banner_style`');
            self::ensureColumnExists($pdo, 'app_notifications', 'target_market', "VARCHAR(32) NOT NULL DEFAULT 'all' AFTER `target_user_id`");
            self::ensureColumnExists($pdo, 'app_notifications', 'promo_code', 'VARCHAR(48) NULL AFTER `action_url`');
            self::ensureColumnExists($pdo, 'app_notifications', 'max_recipients', 'INT UNSIGNED NOT NULL DEFAULT 0 AFTER `max_version_code`');
            self::ensureColumnExists($pdo, 'app_notifications', 'include_new_users', 'TINYINT(1) NOT NULL DEFAULT 1 AFTER `max_recipients`');

            self::ensureColumnExists($pdo, 'remote_dialogs', 'target_scope', "VARCHAR(24) NOT NULL DEFAULT 'all' AFTER `dialog_type`");
            self::ensureColumnExists($pdo, 'remote_dialogs', 'target_user_id', 'BIGINT UNSIGNED NULL AFTER `target_scope`');
            self::ensureColumnExists($pdo, 'remote_dialogs', 'target_user_ids', 'TEXT NULL AFTER `target_user_id`');
            self::ensureColumnExists($pdo, 'remote_dialogs', 'target_market', "VARCHAR(32) NOT NULL DEFAULT 'all' AFTER `target_user_ids`");
            self::ensureColumnExists($pdo, 'remote_dialogs', 'promo_code', 'VARCHAR(48) NULL AFTER `cta_url`');
            self::ensureColumnExists($pdo, 'remote_dialogs', 'max_recipients', 'INT UNSIGNED NOT NULL DEFAULT 0 AFTER `promo_code`');
            self::ensureColumnExists($pdo, 'remote_dialogs', 'include_new_users', 'TINYINT(1) NOT NULL DEFAULT 1 AFTER `max_recipients`');

            // ارسال به کاربران مشخص (چند کاربر): ستون لیست شناسه کاربران هدف
            self::ensureColumnExists($pdo, 'app_notifications', 'target_user_ids', 'TEXT NULL AFTER `target_user_id`');
            self::ensureColumnExists($pdo, 'promo_codes', 'target_user_ids', 'TEXT NULL AFTER `target_user_id`');

            self::ensureColumnExists($pdo, 'panel_updates', 'changelog_json', 'LONGTEXT NULL AFTER `notes`');
            self::ensureColumnExists($pdo, 'spam_reports', 'sample_body', 'TEXT NULL AFTER `normalized_sender`');
            self::ensureColumnExists($pdo, 'spam_reports', 'original_category', 'VARCHAR(64) NULL AFTER `sample_body`');
            self::ensureColumnExists($pdo, 'spam_reports', 'report_kind', "ENUM('ad_spam', 'suspicious_fraud') NOT NULL DEFAULT 'ad_spam' AFTER `original_category`");
            self::ensureColumnExists($pdo, 'spam_reports', 'report_reason', 'VARCHAR(190) NULL AFTER `report_kind`');
            self::ensureColumnExists($pdo, 'spam_reports', 'app_version', 'VARCHAR(32) NULL AFTER `report_reason`');
            self::ensureColumnExists($pdo, 'spam_reports', 'report_count', 'INT UNSIGNED NOT NULL DEFAULT 1 AFTER `status`');
            self::ensureColumnExists($pdo, 'spam_reports', 'last_reported_at', 'DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP AFTER `report_count`');
            $pdo->exec('ALTER TABLE `spam_reports` MODIFY COLUMN `sample_body` TEXT NULL');
            self::ensureIndexHasColumns($pdo, 'spam_reports', 'uq_spam_report_norm_status', true, ['normalized_sender', 'status', 'report_kind']);
            self::ensureIndexExists($pdo, 'spam_reports', 'idx_spam_report_kind_status', '`report_kind`, `status`, `report_count`');

            self::ensureColumnExists($pdo, 'spam_rules', 'normalized_value', 'VARCHAR(190) NULL AFTER `value`');
            self::ensureColumnExists($pdo, 'spam_rules', 'report_kind', "ENUM('ad_spam', 'suspicious_fraud') NOT NULL DEFAULT 'ad_spam' AFTER `rule_type`");
            if (!self::columnExists($pdo, 'spam_rules', 'status')) {
                $pdo->exec("ALTER TABLE `spam_rules` ADD COLUMN `status` ENUM('pending', 'approved', 'rejected') NOT NULL DEFAULT 'pending' AFTER `note`");
                $pdo->exec("UPDATE `spam_rules` SET `status` = CASE WHEN `is_active` = 1 THEN 'approved' ELSE 'pending' END");
            }
            if (!self::columnExists($pdo, 'app_notifications', 'show_push')) {
                $pdo->exec('ALTER TABLE `app_notifications` ADD COLUMN `show_push` TINYINT(1) NOT NULL DEFAULT 1 AFTER `delivery_channel`');
                $pdo->exec('ALTER TABLE `app_notifications` ADD COLUMN `show_dashboard` TINYINT(1) NOT NULL DEFAULT 1 AFTER `show_push`');
                $pdo->exec('ALTER TABLE `app_notifications` ADD COLUMN `show_in_app` TINYINT(1) NOT NULL DEFAULT 1 AFTER `show_dashboard`');
                $pdo->exec(
                    "UPDATE `app_notifications`
                     SET `show_push` = CASE WHEN COALESCE(`delivery_channel`, 'both') IN ('push', 'both') THEN 1 ELSE 0 END,
                         `show_dashboard` = CASE WHEN COALESCE(`delivery_channel`, 'both') IN ('in_app', 'both') THEN 1 ELSE 0 END,
                         `show_in_app` = CASE WHEN COALESCE(`delivery_channel`, 'both') IN ('in_app', 'both') THEN 1 ELSE 0 END"
                );
            } else {
                self::ensureColumnExists($pdo, 'app_notifications', 'show_dashboard', 'TINYINT(1) NOT NULL DEFAULT 1 AFTER `show_push`');
                self::ensureColumnExists($pdo, 'app_notifications', 'show_in_app', 'TINYINT(1) NOT NULL DEFAULT 1 AFTER `show_dashboard`');
            }
            self::deduplicateSpamRules($pdo);
            self::ensureIndexHasColumns($pdo, 'spam_rules', 'uq_spam_rule_val_type', true, ['value', 'rule_type', 'report_kind']);
            self::ensureIndexHasColumns($pdo, 'spam_rules', 'uq_spam_rule_norm_type', true, ['normalized_value', 'rule_type', 'report_kind']);
            self::ensureIndexExists($pdo, 'spam_rules', 'idx_spam_rule_kind_active', '`is_active`, `report_kind`, `rule_type`');
            self::ensureIndexExists($pdo, 'spam_rules', 'idx_spam_rule_status', '`status`, `is_active`, `report_kind`');
        } catch (\Throwable) {
        }

        try {
            $pdo->exec("INSERT IGNORE INTO `app_settings` (`setting_key`, `setting_value`) VALUES ('admin_session_timeout_minutes', '720'), ('admin_login_max_attempts', '10'), ('auto_bank_reported_senders', '1'), ('spam_sync_interval_hours', '24'), ('myket_package_name', 'com.AMessage.apktak'), ('myket_access_token', '')");
        } catch (\Throwable) {
        }

        $applied = [];
        $appliedStmt = $pdo->query('SELECT migration_name FROM panel_migrations');
        foreach (self::fetchAllAndClose($appliedStmt) as $r) {
            $applied[(string) $r['migration_name']] = true;
        }

        $migDir = self::rootDir() . DIRECTORY_SEPARATOR . 'database' . DIRECTORY_SEPARATOR . 'migrations';
        if (!is_dir($migDir)) {
            return 0;
        }
        $files = glob($migDir . DIRECTORY_SEPARATOR . '*.sql') ?: [];
        sort($files, SORT_STRING);

        $ran = 0;
        foreach ($files as $sqlFile) {
            $name = basename($sqlFile);
            if (isset($applied[$name])) {
                continue;
            }
            $sql = file_get_contents($sqlFile);
            if ($sql === false) {
                continue;
            }
            self::executeSqlBatch($pdo, $sql);
            $pdo->prepare('INSERT IGNORE INTO panel_migrations (migration_name) VALUES (?)')->execute([$name]);
            $ran++;
        }

        return $ran;
    }

    public static function executeSqlBatch(PDO $pdo, string $sql): void
    {
        $lines = explode("\n", str_replace("\r\n", "\n", $sql));
        $clean = '';
        foreach ($lines as $ln) {
            if (!str_starts_with(ltrim($ln), '--')) {
                $clean .= $ln . "\n";
            }
        }
        $driverName = strtolower((string) $pdo->getAttribute(PDO::ATTR_DRIVER_NAME));
        foreach (array_filter(array_map('trim', explode(";\n", $clean))) as $stmtSql) {
            // query() gives us a statement handle even for statements with result sets (for example,
            // SELECT 1 in migration files). PDO::exec() cannot expose or drain that result handle;
            // leaving it active can make MySQL raise HY000/2014 on the next statement.
            $statement = $pdo->query($stmtSql);
            if (!($statement instanceof PDOStatement)) {
                $errorInfo = $pdo->errorInfo();
                $detail = isset($errorInfo[2]) ? (string) $errorInfo[2] : '';
                throw new RuntimeException('اجرای یکی از دستورات SQL مایگریشن ناموفق بود.' . ($detail !== '' ? ' ' . $detail : ''));
            }

            try {
                while ($statement->columnCount() > 0) {
                    while ($statement->fetch(PDO::FETCH_NUM) !== false) {
                        // Consume the complete result set before issuing any further SQL.
                    }
                    if ($driverName !== 'mysql' || !$statement->nextRowset()) {
                        break;
                    }
                }
            } finally {
                $statement->closeCursor();
            }
        }
    }

    private static function enableBufferedQueries(PDO $pdo): void
    {
        $attribute = 'PDO::MYSQL_ATTR_USE_BUFFERED_QUERY';
        if (!defined($attribute)) {
            return;
        }
        try {
            if (strtolower((string) $pdo->getAttribute(PDO::ATTR_DRIVER_NAME)) === 'mysql') {
                $pdo->setAttribute(constant($attribute), true);
            }
        } catch (\Throwable) {
            // Cursor cleanup below remains mandatory even when the driver cannot toggle buffering.
        }
    }

    private static function fetchColumnAndClose(PDOStatement $stmt): mixed
    {
        try {
            return $stmt->fetchColumn();
        } finally {
            $stmt->closeCursor();
        }
    }

    private static function fetchAllAndClose(PDOStatement $stmt, int $mode = PDO::FETCH_DEFAULT): array
    {
        try {
            return $stmt->fetchAll($mode);
        } finally {
            $stmt->closeCursor();
        }
    }

    private static function columnExists(PDO $pdo, string $table, string $column): bool
    {
        $stmt = $pdo->prepare(
            'SELECT 1 FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?
             LIMIT 1'
        );
        $stmt->execute([$table, $column]);
        return (bool) self::fetchColumnAndClose($stmt);
    }

    private static function ensureColumnExists(PDO $pdo, string $table, string $column, string $definition): void
    {
        if (!self::columnExists($pdo, $table, $column)) {
            $pdo->exec("ALTER TABLE `{$table}` ADD COLUMN `{$column}` {$definition}");
        }
    }

    private static function ensureUniqueIndexExists(PDO $pdo, string $table, string $indexName, string $columnsSql): void
    {
        $stmt = $pdo->prepare(
            'SELECT 1 FROM information_schema.STATISTICS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND INDEX_NAME = ?
             LIMIT 1'
        );
        $stmt->execute([$table, $indexName]);
        $exists = (bool) self::fetchColumnAndClose($stmt);
        if (!$exists) {
            $pdo->exec("ALTER TABLE `{$table}` ADD UNIQUE KEY `{$indexName}` ({$columnsSql})");
        }
    }

    private static function ensureIndexExists(PDO $pdo, string $table, string $indexName, string $columnsSql): void
    {
        $stmt = $pdo->prepare(
            'SELECT 1 FROM information_schema.STATISTICS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND INDEX_NAME = ?
             LIMIT 1'
        );
        $stmt->execute([$table, $indexName]);
        $exists = (bool) self::fetchColumnAndClose($stmt);
        if (!$exists) {
            $pdo->exec("ALTER TABLE `{$table}` ADD KEY `{$indexName}` ({$columnsSql})");
        }
    }

    private static function indexColumnsList(PDO $pdo, string $table, string $indexName): array
    {
        $stmt = $pdo->prepare(
            'SELECT COLUMN_NAME FROM information_schema.STATISTICS
             WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND INDEX_NAME = ?
             ORDER BY SEQ_IN_INDEX ASC'
        );
        $stmt->execute([$table, $indexName]);
        try {
            $columns = $stmt->fetchAll(PDO::FETCH_COLUMN);
        } finally {
            $stmt->closeCursor();
        }
        return array_map(static fn ($c): string => strtolower((string) $c), $columns);
    }

    private static function ensureIndexHasColumns(PDO $pdo, string $table, string $indexName, bool $unique, array $expectedCols): void
    {
        $existing = self::indexColumnsList($pdo, $table, $indexName);
        $expectedLower = array_map(static fn ($c): string => strtolower((string) $c), $expectedCols);
        if ($existing === $expectedLower) {
            return;
        }
        if ($existing) {
            try {
                $pdo->exec("ALTER TABLE `{$table}` DROP INDEX `{$indexName}`");
            } catch (\Throwable) {
            }
        }
        $colsSql = implode(', ', array_map(static fn ($c): string => "`{$c}`", $expectedCols));
        $kind = $unique ? 'UNIQUE KEY' : 'KEY';
        $pdo->exec("ALTER TABLE `{$table}` ADD {$kind} `{$indexName}` ({$colsSql})");
    }

    private static function deduplicateSpamRules(PDO $pdo): void
    {
        $needsPassStmt = $pdo->query("SELECT 1 FROM `spam_rules` WHERE `normalized_value` IS NULL OR `normalized_value` = '' LIMIT 1");
        $needsPass = (bool) self::fetchColumnAndClose($needsPassStmt);
        if (!$needsPass) {
            $idxCols = self::indexColumnsList($pdo, 'spam_rules', 'uq_spam_rule_norm_type');
            if ($idxCols === ['normalized_value', 'rule_type', 'report_kind']) {
                return;
            }
        }

        $rowsStmt = $pdo->query('SELECT id, value, normalized_value, rule_type, report_kind, is_active FROM `spam_rules` ORDER BY is_active DESC, id ASC');
        $rows = self::fetchAllAndClose($rowsStmt);
        if (!$rows) {
            return;
        }
        $seen = [];
        $delStmt = $pdo->prepare('DELETE FROM `spam_rules` WHERE id = ?');
        $updStmt = $pdo->prepare('UPDATE `spam_rules` SET normalized_value = ? WHERE id = ?');
        foreach ($rows as $r) {
            $id = (int) $r['id'];
            $ruleType = (string) $r['rule_type'];
            $reportKind = (string) ($r['report_kind'] ?? 'ad_spam');
            if ($reportKind !== 'suspicious_fraud') {
                $reportKind = 'ad_spam';
            }
            $rawVal = (string) $r['value'];
            $norm = Security::normalizeSpamRuleValue($rawVal, $ruleType);
            if ($norm === '') {
                $norm = mb_strtolower(trim($rawVal), 'UTF-8');
            }
            $norm = mb_substr($norm, 0, 190);
            $key = $reportKind . '|' . $ruleType . '|' . $norm;
            if (isset($seen[$key])) {
                $delStmt->execute([$id]);
                continue;
            }
            $seen[$key] = $id;
            if ((string) ($r['normalized_value'] ?? '') !== $norm) {
                $updStmt->execute([$norm, $id]);
            }
        }
    }

    /**
     * ادغام ردیف‌های تکراری دفتر خرید کافه‌بازار (نسخه‌های قبل از ۲.۰.۲۱ برای هر
     * تلاش ناموفق تایید، ردیف جدید با همان توکن می‌ساختند). برای هر توکن بهترین
     * ردیف نگه داشته می‌شود (اولویت: دارای توکن رمزشده برای استعلام مجدد ← وضعیت
     * تاییدشده ← جدیدترین) و اطلاعات مفید ردیف‌های دیگر (مالک، اشتراک وصل، سفارش،
     * مبلغ) پیش از حذف در آن ادغام می‌شود.
     */
    private static function deduplicateBazaarPurchases(PDO $pdo): void
    {
        $existsStmt = $pdo->query(
            "SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'bazaar_purchases' LIMIT 1"
        );
        if (!self::fetchColumnAndClose($existsStmt)) {
            return;
        }

        $dupStmt = $pdo->query(
            "SELECT purchase_token_hash, COUNT(*) c FROM bazaar_purchases
             WHERE purchase_token_hash <> '' GROUP BY purchase_token_hash HAVING c > 1 LIMIT 5000"
        );
        $dups = self::fetchAllAndClose($dupStmt);
        if (!$dups) {
            return;
        }

        $rowsFor = $pdo->prepare(
            'SELECT id, user_id, subscription_id, order_id, purchase_token_enc, amount_toman, verification_status, device_hash
             FROM bazaar_purchases WHERE purchase_token_hash = ? ORDER BY id ASC'
        );
        $mergeStmt = $pdo->prepare(
            'UPDATE bazaar_purchases
             SET user_id = COALESCE(user_id, ?),
                 subscription_id = COALESCE(subscription_id, ?),
                 order_id = COALESCE(NULLIF(?, ""), order_id),
                 purchase_token_enc = COALESCE(NULLIF(?, ""), purchase_token_enc),
                 device_hash = COALESCE(NULLIF(?, ""), device_hash),
                 amount_toman = GREATEST(amount_toman, ?)
             WHERE id = ?'
        );
        $delStmt = $pdo->prepare('DELETE FROM bazaar_purchases WHERE id = ?');

        $statusRank = static function (string $s): int {
            return match ($s) {
                'verified_active' => 4,
                'verified_expired' => 3,
                'refunded_revoked', 'replay_blocked' => 2,
                default => 1, // invalid_receipt / sku_mismatch / bazaar_api_error
            };
        };

        foreach ($dups as $dup) {
            $hash = (string) $dup['purchase_token_hash'];
            $rowsFor->execute([$hash]);
            $rows = $rowsFor->fetchAll();
            if (count($rows) < 2) {
                continue;
            }

            // انتخاب بهترین ردیف: توکن رمزشده (قابل استعلام مجدد) > وضعیت بهتر > جدیدترین
            $bestIdx = 0;
            $bestScore = -1;
            foreach ($rows as $i => $r) {
                $score = (((string) ($r['purchase_token_enc'] ?? '')) !== '' ? 100 : 0)
                    + $statusRank((string) ($r['verification_status'] ?? '')) * 10
                    + (int) $r['id'] / 1000000;
                if ($score > $bestScore) {
                    $bestScore = $score;
                    $bestIdx = $i;
                }
            }
            $best = $rows[$bestIdx];

            $mergeUser = null;
            $mergeSub = null;
            $mergeOrder = '';
            $mergeEnc = '';
            $mergeDevice = '';
            $mergeAmount = 0;
            foreach ($rows as $i => $r) {
                if ($i === $bestIdx) {
                    continue;
                }
                if ($mergeUser === null && $r['user_id'] !== null) {
                    $mergeUser = $r['user_id'];
                }
                if ($mergeSub === null && $r['subscription_id'] !== null) {
                    $mergeSub = $r['subscription_id'];
                }
                if ($mergeOrder === '' && (string) ($r['order_id'] ?? '') !== '') {
                    $mergeOrder = (string) $r['order_id'];
                }
                if ($mergeEnc === '' && (string) ($r['purchase_token_enc'] ?? '') !== '') {
                    $mergeEnc = (string) $r['purchase_token_enc'];
                }
                if ($mergeDevice === '' && (string) ($r['device_hash'] ?? '') !== '') {
                    $mergeDevice = (string) $r['device_hash'];
                }
                if ((int) $r['amount_toman'] > $mergeAmount) {
                    $mergeAmount = (int) $r['amount_toman'];
                }
            }

            $mergeStmt->execute([
                $mergeUser,
                $mergeSub,
                $mergeOrder,
                $mergeEnc,
                $mergeDevice,
                $mergeAmount,
                (int) $best['id'],
            ]);
            foreach ($rows as $i => $r) {
                if ($i !== $bestIdx) {
                    $delStmt->execute([(int) $r['id']]);
                }
            }
        }

        // توکن‌های خالی (نباید وجود داشته باشند ولی برای کلید یکتا): فقط قدیمی‌ترین می‌ماند
        try {
            $pdo->exec(
                "DELETE t1 FROM bazaar_purchases t1
                 INNER JOIN bazaar_purchases t2
                   ON t1.purchase_token_hash = t2.purchase_token_hash AND t1.id > t2.id
                 WHERE t1.purchase_token_hash = ''"
            );
        } catch (\Throwable) {
        }
    }

    private static function isIgnoredArchiveEntry(string $name): bool
    {
        $norm = trim(str_replace('\\', '/', $name), '/');
        if ($norm === '') {
            return true;
        }
        $lower = strtolower($norm);
        if ($lower === '__macosx' || str_starts_with($lower, '__macosx/') || str_contains($lower, '/__macosx/')) {
            return true;
        }
        if ($lower === '.git' || str_starts_with($lower, '.git/') || str_contains($lower, '/.git/')) {
            return true;
        }
        $base = basename($lower);
        return in_array($base, ['.ds_store', 'thumbs.db', 'desktop.ini'], true);
    }

    private static function detectRootPrefix(array $names): string
    {
        $entrySet = [];
        foreach ($names as $n) {
            $entrySet[strtolower(trim($n, '/'))] = true;
        }

        // 1) Look for version.json at any depth (root, cpanel-admin-panel/, repo-main/cpanel-admin-panel/, etc.)
        $verCandidates = [];
        foreach ($names as $n) {
            $clean = trim($n, '/');
            if ($clean === '') {
                continue;
            }
            if (strcasecmp($clean, 'version.json') === 0) {
                return '';
            }
            if (preg_match('#^(.*)/version\.json$#i', $clean, $m)) {
                $prefix = $m[1] . '/';
                $pLower = strtolower($prefix);
                $hasPanelMarkers = isset($entrySet[$pLower . 'index.php']) && isset($entrySet[$pLower . 'admin/pages.php']);
                $verCandidates[] = [
                    'prefix' => $prefix,
                    'score' => ($hasPanelMarkers ? 1000 : 0) - substr_count($prefix, '/'),
                ];
            }
        }
        if ($verCandidates) {
            usort($verCandidates, static fn (array $a, array $b): int => $b['score'] <=> $a['score']);
            return (string) $verCandidates[0]['prefix'];
        }

        // 2) Fallback: if version.json wasn't zipped, detect directory containing both index.php and admin/pages.php
        if (isset($entrySet['index.php']) && isset($entrySet['admin/pages.php'])) {
            return '';
        }
        foreach ($names as $n) {
            $clean = trim($n, '/');
            if (preg_match('#^(.*)/admin/pages\.php$#i', $clean, $m)) {
                $prefix = $m[1] . '/';
                $pLower = strtolower($prefix);
                if (isset($entrySet[$pLower . 'index.php'])) {
                    return $prefix;
                }
            }
        }

        return '';
    }

    private static function isProtectedPath(string $relativePath): bool
    {
        $norm = ltrim(str_replace('\\', '/', $relativePath), '/');
        foreach (self::PROTECTED_PREFIXES as $prefix) {
            if (str_ends_with($prefix, '/')) {
                if (str_starts_with($norm, $prefix)) {
                    return true;
                }
            } elseif (strcasecmp($norm, $prefix) === 0) {
                return true;
            }
        }
        return false;
    }

    private static function resolveConfinedPath(string $rootDir, string $relativePath): string
    {
        $rootReal = realpath($rootDir);
        $normalized = str_replace('\\', '/', $relativePath);
        if ($rootReal === false || $normalized === '' || str_starts_with($normalized, '/') || str_contains($normalized, "\0")) {
            throw new RuntimeException('مسیر فایل خارج از محدوده مجاز پنل است.');
        }

        $segments = explode('/', $normalized);
        foreach ($segments as $segment) {
            if ($segment === '' || $segment === '.' || $segment === '..') {
                throw new RuntimeException('مسیر فایل خارج از محدوده مجاز پنل است.');
            }
        }

        $rootPrefix = rtrim($rootReal, DIRECTORY_SEPARATOR) . DIRECTORY_SEPARATOR;
        $cursor = $rootReal;
        $lastIndex = count($segments) - 1;
        foreach ($segments as $index => $segment) {
            $cursor .= DIRECTORY_SEPARATOR . $segment;
            if (is_link($cursor)) {
                throw new RuntimeException('استفاده از مسیر دارای symbolic link مجاز نیست.');
            }
            if (!file_exists($cursor)) {
                break;
            }
            $real = realpath($cursor);
            if ($real === false || ($real !== $rootReal && !str_starts_with($real . DIRECTORY_SEPARATOR, $rootPrefix))) {
                throw new RuntimeException('مسیر فایل خارج از محدوده مجاز پنل است.');
            }
            if ($index < $lastIndex && !is_dir($real)) {
                throw new RuntimeException('یکی از پوشه‌های مسیر مقصد معتبر نیست.');
            }
        }

        return $rootReal . DIRECTORY_SEPARATOR . implode(DIRECTORY_SEPARATOR, $segments);
    }
}
