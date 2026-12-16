<?php
declare(strict_types=1);

/*
 * v2.0.2 — Compatibility stub.
 * The whole admin UI is now a single-page app rendered by /index.php and
 * served data by /admin/api.php. This file only exists so that legacy
 * URLs like /admin/pages.php keep working (and as a package marker).
 */

require_once dirname(__DIR__) . '/index.php';
