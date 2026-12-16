<?php
declare(strict_types=1);

/*
 * Separe Payamak (سپر پیامک) — Admin Panel v2.0.2
 * Front controller / SPA shell. All data flows through admin/api.php (JSON).
 * The Android app API stays untouched at api/v1.php.
 */

if (!is_file(__DIR__ . '/.env') && is_file(__DIR__ . '/install.php')) {
    header('Location: install.php');
    exit;
}

require_once __DIR__ . '/src/bootstrap.php';

use SeparePanel\Database;
use SeparePanel\Security;
use SeparePanel\UpdaterService;

Security::startAdminSession();

$version = UpdaterService::getCurrentVersion();
$panelVersion = (string) $version['version'];
$panelVersionCode = (int) $version['version_code'];
$assetVer = rawurlencode($panelVersion);

$needsSetup = false;
$dbReady = true;
try {
    $pdo = Database::pdo();
    UpdaterService::ensureSchemaFresh($pdo);
    $needsSetup = ((int) $pdo->query('SELECT COUNT(*) FROM admins')->fetchColumn()) === 0;
} catch (\Throwable $e) {
    $dbReady = false;
}

$csrfToken = Security::csrfToken();

$initialView = '';
$pageParam = strtolower(trim((string) ($_GET['page'] ?? '')));
$allowedViews = ['dashboard', 'users', 'plans', 'discounts', 'purchases', 'notifications', 'spam', 'backups', 'security', 'update', 'settings'];
if (in_array($pageParam, $allowedViews, true)) {
    $initialView = $pageParam;
}
?>
<!doctype html>
<html lang="fa" dir="rtl">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <meta name="robots" content="noindex, nofollow">
    <title>پنل مدیریت سپر پیامک</title>
    <link rel="stylesheet" href="assets/panel.css?v=<?= $assetVer ?>">
</head>
<body>
<div id="app">
    <div class="boot-splash">
        <div class="boot-logo"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" width="28" height="28"><path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="m9 12 2 2 4-4"/></svg></div>
        <p>در حال بارگذاری پنل مدیریت...</p>
    </div>
</div>
<noscript>
    <div style="max-width:420px;margin:80px auto;padding:24px;border:1px solid #ddd;border-radius:14px;font-family:Tahoma;text-align:center;line-height:2">
        برای نمایش پنل مدیریت سپر پیامک، لطفاً جاوااسکریپت مرورگر خود را فعال کنید.
    </div>
</noscript>
<script>
    window.PANEL_BOOT = {
        csrf: <?= json_encode($csrfToken, JSON_UNESCAPED_SLASHES) ?>,
        needsSetup: <?= $needsSetup ? 'true' : 'false' ?>,
        dbReady: <?= $dbReady ? 'true' : 'false' ?>,
        version: <?= json_encode($panelVersion, JSON_UNESCAPED_SLASHES) ?>,
        versionCode: <?= (int) $panelVersionCode ?>,
        initialView: <?= json_encode($initialView, JSON_UNESCAPED_SLASHES) ?>
    };
</script>
<script src="assets/panel.js?v=<?= $assetVer ?>" defer></script>
</body>
</html>
