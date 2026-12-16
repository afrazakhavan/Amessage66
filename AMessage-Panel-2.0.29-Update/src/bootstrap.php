<?php
declare(strict_types=1);

require_once __DIR__ . '/Env.php';
require_once __DIR__ . '/Database.php';
require_once __DIR__ . '/Security.php';
require_once __DIR__ . '/BazaarClient.php';
require_once __DIR__ . '/MyketClient.php';
require_once __DIR__ . '/EntitlementService.php';
require_once __DIR__ . '/UpdaterService.php';
require_once __DIR__ . '/BackupService.php';

\SeparePanel\Env::load();
$tz = \SeparePanel\Env::get('APP_TIMEZONE', 'Asia/Tehran');
@date_default_timezone_set($tz ?: 'UTC');
