<?php
declare(strict_types=1);

/*
 * Separe Payamak (سپر پیامک) — Easy Installer v2.0.2
 * Web installer: requirements check → MySQL setup → super admin → .env → install.lock
 */

require_once __DIR__ . '/src/Env.php';
require_once __DIR__ . '/src/Security.php';
require_once __DIR__ . '/src/UpdaterService.php';

use SeparePanel\Env;
use SeparePanel\Security;
use SeparePanel\UpdaterService;

/** Build safe PDO options for installer DB connections. */
function installerPdoOptions(array $overrides = []): array
{
    $options = [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
        PDO::ATTR_EMULATE_PREPARES => false,
    ];
    $bufferedQueryAttribute = 'PDO::MYSQL_ATTR_USE_BUFFERED_QUERY';
    if (defined($bufferedQueryAttribute)) {
        $options[constant($bufferedQueryAttribute)] = true;
    }
    return array_replace($options, $overrides);
}

$panelVer = UpdaterService::getCurrentVersion();
$assetVer = rawurlencode((string) $panelVer['version']);
$lockFile = __DIR__ . '/install.lock';
if (is_file($lockFile)) {
    http_response_code(403);
    ?>
<!doctype html>
<html lang="fa" dir="rtl">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width,initial-scale=1">
  <title>نصب قبلاً انجام شده | سپر پیامک</title>
  <link rel="stylesheet" href="assets/panel.css?v=<?= $assetVer ?>">
</head>
<body>
<div class="login-wrap"><div class="login-card" style="text-align:center">
  <div class="login-logo" style="background:rgba(217,119,6,.12);color:var(--amber);box-shadow:none"><?php echo '<svg viewBox="0 0 24 24" width="30" height="30" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/></svg>'; ?></div>
  <h1 class="login-title">نصب‌کننده قفل شده است</h1>
  <p style="font-size:13px;color:var(--muted-fg);line-height:2;margin:0 0 18px">پنل مدیریت سپر پیامک قبلاً با موفقیت نصب شده است. برای ارتقای نسخه، از داخل خود پنل وارد بخش <strong>«بروزرسانی پنل»</strong> شوید و فایل ZIP نسخه جدید را نصب کنید.</p>
  <a href="index.php" class="btn primary" style="width:100%"><?php echo '<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="m9 12 2 2 4-4"/></svg>'; ?> ورود به پنل مدیریت</a>
</div></div>
</body>
</html>
    <?php
    exit;
}

// AJAX DB connection tester
if (($_GET['ajax'] ?? '') === 'test_db' && $_SERVER['REQUEST_METHOD'] === 'POST') {
    $host = trim((string) ($_POST['db_host'] ?? 'localhost'));
    $port = trim((string) ($_POST['db_port'] ?? '3306'));
    $name = trim((string) ($_POST['db_name'] ?? ''));
    $user = trim((string) ($_POST['db_user'] ?? ''));
    $pass = (string) ($_POST['db_pass'] ?? '');
    header('Content-Type: application/json; charset=utf-8');
    if ($name === '' || $user === '') {
        echo json_encode(['ok' => false, 'message' => 'نام دیتابیس و نام کاربری MySQL را وارد کنید.'], JSON_UNESCAPED_UNICODE);
        exit;
    }
    try {
        $dsn = "mysql:host={$host};port={$port};dbname={$name};charset=utf8mb4";
        $testPdo = new PDO($dsn, $user, $pass, installerPdoOptions([PDO::ATTR_TIMEOUT => 6]));
        $ver = (string) $testPdo->query('SELECT VERSION()')->fetchColumn();
        echo json_encode(['ok' => true, 'message' => "اتصال به MySQL موفقیت‌آمیز بود (نسخه سرور: {$ver})"], JSON_UNESCAPED_UNICODE);
    } catch (\Throwable $e) {
        echo json_encode(['ok' => false, 'message' => 'خطا در اتصال: ' . $e->getMessage()], JSON_UNESCAPED_UNICODE);
    }
    exit;
}

$scheme = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off') ? 'https' : 'http';
$hostHeader = (string) ($_SERVER['HTTP_HOST'] ?? 'example.com');
$basePath = rtrim(str_replace('\\', '/', dirname((string) ($_SERVER['SCRIPT_NAME'] ?? '/'))), '/');
if ($basePath === '.' || $basePath === '/') {
    $basePath = '';
}
$detectedAppUrl = $scheme . '://' . $hostHeader . $basePath;

$storageDir = __DIR__ . '/storage';
$backupsDir = $storageDir . '/backups';
if (!is_dir($storageDir)) {
    @mkdir($storageDir, 0755, true);
}
if (!is_dir($backupsDir)) {
    @mkdir($backupsDir, 0755, true);
}
// Protect storage tree from direct web access.
$denyAll = "Options -Indexes\n<IfModule mod_authz_core.c>\nRequire all denied\n</IfModule>\n<IfModule !mod_authz_core.c>\nOrder allow,deny\nDeny from all\n</IfModule>\n";
if (!is_file($storageDir . '/.htaccess')) {
    @file_put_contents($storageDir . '/.htaccess', $denyAll);
}
if (!is_file($backupsDir . '/.htaccess')) {
    @file_put_contents($backupsDir . '/.htaccess', $denyAll);
}

$checks = [
    'PHP 8.1+' => version_compare(PHP_VERSION, '8.1.0', '>='),
    'PDO MySQL' => extension_loaded('pdo_mysql'),
    'cURL' => extension_loaded('curl'),
    'OpenSSL' => extension_loaded('openssl'),
    'ZipArchive (آپدیت خودکار)' => extension_loaded('zip'),
    'JSON & Mbstring' => extension_loaded('json') && extension_loaded('mbstring'),
    'دسترسی نوشتن ریشه پنل' => is_writable(__DIR__),
    'دسترسی نوشتن storage' => is_dir($storageDir) && is_writable($storageDir),
];

$error = '';
$success = false;
$generatedHmac = '';
$cronSecret = '';
$installedUrl = $detectedAppUrl;

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $dbHost = trim((string) ($_POST['db_host'] ?? 'localhost'));
    $dbPort = trim((string) ($_POST['db_port'] ?? '3306'));
    $dbName = trim((string) ($_POST['db_name'] ?? ''));
    $dbUser = trim((string) ($_POST['db_user'] ?? ''));
    $dbPass = (string) ($_POST['db_pass'] ?? '');
    $appUrl = rtrim(trim((string) ($_POST['app_url'] ?? $detectedAppUrl)), '/');
    $adminUser = trim((string) ($_POST['admin_user'] ?? 'admin'));
    $adminEmail = Security::normalizeEmail($_POST['admin_email'] ?? '');
    $adminPass = (string) ($_POST['admin_pass'] ?? '');
    $bazaarPkg = trim((string) ($_POST['bazaar_package_name'] ?? 'com.AMessage.apktak'));

    if ($dbName === '' || $dbUser === '') {
        $error = 'نام دیتابیس و نام کاربری MySQL الزامی است.';
    } elseif ($adminUser === '' || $adminEmail === '' || strlen($adminPass) < 8) {
        $error = 'اطلاعات مدیر کل (ایمیل معتبر و رمز عبور حداقل ۸ کاراکتر) را کامل وارد کنید.';
    } else {
        try {
            $dsn = "mysql:host={$dbHost};port={$dbPort};dbname={$dbName};charset=utf8mb4";
            $pdo = new PDO($dsn, $dbUser, $dbPass, installerPdoOptions());
            $pdo->exec("SET time_zone = '+00:00'");

            $schemaSql = file_get_contents(__DIR__ . '/database/schema.sql');
            if ($schemaSql === false) {
                throw new RuntimeException('فایل schema.sql یافت نشد.');
            }
            UpdaterService::executeSqlBatch($pdo, $schemaSql);
            UpdaterService::applyPendingMigrations($pdo);

            $hash = Security::hashPassword($adminPass);
            $stmt = $pdo->prepare(
                "INSERT INTO admins (username, email, password_hash, role, is_active)
                 VALUES (?, ?, ?, 'super_admin', 1)
                 ON DUPLICATE KEY UPDATE email = VALUES(email), password_hash = VALUES(password_hash), is_active = 1"
            );
            $stmt->execute([$adminUser, $adminEmail, $hash]);

            $generatedHmac = bin2hex(random_bytes(32));
            $cronSecret = bin2hex(random_bytes(16));
            $installedUrl = $appUrl ?: $detectedAppUrl;

            Env::writeEnvFile(__DIR__ . '/.env', [
                'APP_NAME' => 'سپر پیامک - پنل مدیریت',
                'APP_URL' => $installedUrl,
                'APP_TIMEZONE' => 'Asia/Tehran',
                'DB_HOST' => $dbHost,
                'DB_PORT' => $dbPort,
                'DB_NAME' => $dbName,
                'DB_USER' => $dbUser,
                'DB_PASS' => $dbPass,
                'HMAC_SECRET' => $generatedHmac,
                'CRON_SECRET' => $cronSecret,
                'BAZAAR_PACKAGE_NAME' => $bazaarPkg ?: 'com.AMessage.apktak',
                'BAZAAR_CLIENT_ID' => '',
                'BAZAAR_CLIENT_SECRET' => '',
                'BAZAAR_REFRESH_TOKEN' => '',
                'BAZAAR_LOGIN_CLIENT_ID' => '',
                'BAZAAR_LOGIN_CLIENT_SECRET' => '',
                'MYKET_PACKAGE_NAME' => $bazaarPkg ?: 'com.AMessage.apktak',
                'MYKET_ACCESS_TOKEN' => '',
            ]);

            file_put_contents($lockFile, 'Installed v' . $panelVer['version'] . ' at ' . gmdate('c'));
            $success = true;
        } catch (\Throwable $e) {
            $error = 'خطا در نصب یا اتصال به دیتابیس: ' . $e->getMessage();
        }
    }
}

function escHtml(?string $v): string
{
    return htmlspecialchars((string) $v, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
}

$iconCheck = '<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M20 6 9 17l-5-5"/></svg>';
$iconShield = '<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="m9 12 2 2 4-4"/></svg>';
$iconDatabase = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><ellipse cx="12" cy="5" rx="9" ry="3"/><path d="M3 5v14a9 3 0 0 0 18 0V5"/><path d="M3 12a9 3 0 0 0 18 0"/></svg>';
$iconKey = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m21 2-2 2m-7.61 7.61a5.5 5.5 0 1 1-7.778 7.778 5.5 5.5 0 0 1 7.777-7.777zm0 0L15.5 7.5m0 0 3 3L22 7l-3-3m-3.5 3.5L19 4"/></svg>';
?>
<!doctype html>
<html lang="fa" dir="rtl">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width,initial-scale=1">
    <title>نصب آسان پنل مدیریت سپر پیامک (v<?= escHtml((string) $panelVer['version']) ?>)</title>
    <link rel="stylesheet" href="assets/panel.css?v=<?= $assetVer ?>">
    <style>
        .install-wrap { min-height:100vh; display:flex; align-items:center; justify-content:center; padding:32px 16px; background: radial-gradient(600px 300px at 85% 10%, rgba(5,150,105,.12), transparent), radial-gradient(500px 260px at 12% 90%, rgba(217,119,6,.07), transparent), var(--bg); }
        .install-card { width:100%; max-width:680px; background:var(--card); border:1px solid var(--border); border-radius:18px; box-shadow:var(--shadow-lg); padding:28px 26px; }
        .install-head { display:flex; align-items:center; gap:14px; }
        .install-logo { width:48px; height:48px; border-radius:14px; background:var(--primary); color:var(--primary-fg); display:flex; align-items:center; justify-content:center; box-shadow:var(--shadow-sm); flex-shrink:0; }
        .install-section { display:flex; align-items:center; gap:8px; font-size:13.5px; font-weight:800; margin:22px 0 10px; color:var(--primary-strong); }
        .check-pill { display:flex; align-items:center; justify-content:space-between; gap:8px; font-size:12.5px; padding:8px 12px; border:1px solid var(--border); border-radius:10px; background:var(--muted); }
        .checks-grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(220px,1fr)); gap:8px; margin-top:12px; }
        .code-row { display:flex; align-items:center; justify-content:space-between; gap:8px; background:var(--muted); border:1px solid var(--border); border-radius:10px; padding:8px 12px; font-size:12px; margin-bottom:8px; }
        .code-row code { font-family:ui-monospace,monospace; direction:ltr; word-break:break-all; }
        .flash { border-radius:11px; padding:10px 14px; font-size:13px; margin-top:14px; }
        .flash.err { background:rgba(225,29,72,.08); border:1px solid rgba(225,29,72,.3); color:var(--destructive); }
        .flash.ok { background:rgba(5,150,105,.08); border:1px solid rgba(5,150,105,.3); color:var(--primary); }
        .btn-ok { color:var(--primary); } .btn-err { color:var(--destructive); }
    </style>
</head>
<body>
<div class="install-wrap"><div class="install-card">
    <div class="install-head">
        <div class="install-logo"><?= $iconShield ?></div>
        <div>
            <h1 style="margin:0;font-size:18px;font-weight:800">نصب‌کننده آسان پنل سپر پیامک <span class="badge b-violet">v<?= escHtml((string) $panelVer['version']) ?></span></h1>
            <p style="margin:4px 0 0;font-size:12.5px;color:var(--muted-fg)">تشخیص خودکار پیش‌نیازهای هاست سی‌پنل، ایجاد جداول دیتابیس، ساخت فایل امن <code>.env</code> و راه‌اندازی حساب مدیر در یک مرحله.</p>
        </div>
    </div>

    <div class="checks-grid">
        <?php foreach ($checks as $label => $passed): ?>
            <div class="check-pill">
                <span><?= escHtml($label) ?></span>
                <span class="badge <?= $passed ? 'b-emerald' : 'b-rose' ?>"><?= $passed ? 'آماده' : 'بررسی شود' ?></span>
            </div>
        <?php endforeach; ?>
    </div>

    <?php if ($error !== ''): ?>
        <div class="flash err"><?= escHtml($error) ?></div>
    <?php endif; ?>

    <?php if ($success): ?>
        <div class="flash ok">نصب با موفقیت کامل انجام شد و فایل <code>install.lock</code> ایجاد گردید.</div>
        <div class="card" style="margin-top:16px;box-shadow:none">
            <p style="margin:0 0 12px;font-size:13px">مقادیر زیر را در بخش <strong>Secrets</strong> پروژه اندروید ثبت کنید:</p>
            <div class="code-row"><code>BACKEND_BASE_URL=<?= escHtml($installedUrl) ?>/api/v1</code><button type="button" class="btn outline sm copy-btn" data-copy="BACKEND_BASE_URL=<?= escHtml($installedUrl) ?>/api/v1">کپی</button></div>
            <div class="code-row"><code>BACKEND_HMAC_SECRET=<?= escHtml($generatedHmac) ?></code><button type="button" class="btn outline sm copy-btn" data-copy="BACKEND_HMAC_SECRET=<?= escHtml($generatedHmac) ?>">کپی</button></div>
            <div class="code-row"><code>CRON_SECRET=<?= escHtml($cronSecret) ?></code><button type="button" class="btn outline sm copy-btn" data-copy="CRON_SECRET=<?= escHtml($cronSecret) ?>">کپی</button></div>
            <p style="margin:12px 0 16px;font-size:12px;color:var(--muted-fg)">برای ثبت کلیدهای تایید اشتراک کافه‌بازار، بعد از ورود به بخش «پلن‌ها و کافه‌بازار» بروید. کرون‌جانب هر ۶ ساعت: <code>php <?= escHtml(dirname(__DIR__) !== '' ? '' : '') ?>cron.php</code> یا <code><?= escHtml($installedUrl) ?>/cron.php?secret=CRON_SECRET</code></p>
            <a href="index.php" class="btn primary" style="width:100%"><?= $iconShield ?> ورود به داشبورد مدیریت</a>
        </div>
        <script>
            document.addEventListener('click', function (e) {
                var btn = e.target.closest('.copy-btn');
                if (!btn) { return; }
                var val = btn.getAttribute('data-copy') || '';
                if (val && navigator.clipboard) {
                    navigator.clipboard.writeText(val);
                    btn.textContent = 'کپی شد ✓';
                    setTimeout(function () { btn.textContent = 'کپی'; }, 1600);
                }
            });
        </script>
    <?php else: ?>
        <form method="post" id="installForm">
            <div class="install-section"><?= $iconDatabase ?><span>۱. مشخصات پایگاه داده MySQL سی‌پنل</span></div>
            <div class="form-grid">
                <div class="field"><span class="label">هاست دیتابیس</span><input class="input" name="db_host" value="<?= escHtml($_POST['db_host'] ?? 'localhost') ?>" dir="ltr" required></div>
                <div class="field"><span class="label">پورت</span><input class="input" name="db_port" value="<?= escHtml($_POST['db_port'] ?? '3306') ?>" dir="ltr" required></div>
                <div class="field"><span class="label">نام دیتابیس</span><input class="input" name="db_name" value="<?= escHtml($_POST['db_name'] ?? '') ?>" dir="ltr" required></div>
                <div class="field"><span class="label">نام کاربری دیتابیس</span><input class="input" name="db_user" value="<?= escHtml($_POST['db_user'] ?? '') ?>" dir="ltr" required></div>
                <div class="field"><span class="label">رمز عبور دیتابیس</span><input class="input" type="password" name="db_pass" dir="ltr"></div>
                <div class="field"><span class="label">آدرس پایه پنل (تشخیص خودکار)</span><input class="input" name="app_url" value="<?= escHtml($_POST['app_url'] ?? $detectedAppUrl) ?>" dir="ltr"></div>
            </div>
            <div style="display:flex;align-items:center;gap:12px;flex-wrap:wrap;margin-top:12px">
                <button type="button" class="btn outline sm" id="testDbBtn"><?= $iconDatabase ?><span>تست زنده اتصال به دیتابیس</span></button>
                <span id="dbTestMsg" style="font-size:12px;color:var(--muted-fg)"></span>
            </div>

            <div class="install-section"><?= $iconKey ?><span>۲. اطلاعات مدیر کل و شناسه برنامه</span></div>
            <div class="form-grid">
                <div class="field"><span class="label">نام کاربری ادمین</span><input class="input" name="admin_user" value="<?= escHtml($_POST['admin_user'] ?? 'admin') ?>" dir="ltr" required></div>
                <div class="field"><span class="label">ایمیل ادمین</span><input class="input" type="email" name="admin_email" value="<?= escHtml($_POST['admin_email'] ?? '') ?>" dir="ltr" required></div>
                <div class="field"><span class="label">رمز عبور قوی مدیر (حداقل ۸ کاراکتر)</span><input class="input" type="password" name="admin_pass" minlength="8" dir="ltr" required></div>
                <div class="field"><span class="label">Package Name اندروید</span><input class="input" name="bazaar_package_name" value="<?= escHtml($_POST['bazaar_package_name'] ?? 'com.AMessage.apktak') ?>" dir="ltr"></div>
            </div>

            <button class="btn primary" style="width:100%;margin-top:24px;height:44px" type="submit"><?= $iconCheck ?><span>ایجاد خودکار جداول، ساخت .env و تکمیل نصب</span></button>
        </form>
        <script>
            async function testDbConnection() {
                var msg = document.getElementById('dbTestMsg');
                msg.style.color = '#d97706';
                msg.textContent = 'در حال بررسی اتصال...';
                var fd = new FormData(document.getElementById('installForm'));
                try {
                    var res = await fetch('install.php?ajax=test_db', { method: 'POST', body: fd });
                    var data = await res.json();
                    msg.style.color = data.ok ? '#059669' : '#e11d48';
                    msg.textContent = data.message;
                } catch (e) {
                    msg.style.color = '#e11d48';
                    msg.textContent = 'خطا در ارتباط با سرور.';
                }
            }
            document.getElementById('testDbBtn').addEventListener('click', testDbConnection);
        </script>
    <?php endif; ?>
</div></div>
</body>
</html>
