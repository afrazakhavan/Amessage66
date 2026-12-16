<?php
declare(strict_types=1);

/*
 * v2.0.0 — All admin actions moved to admin/api.php (JSON API).
 * Legacy form-POST endpoints were removed together with the old UI.
 */

http_response_code(410);
header('Content-Type: application/json; charset=utf-8');
echo json_encode(['ok' => false, 'error' => 'این مسیر قدیمی است؛ از پنل مدیریت جدید استفاده کنید.'], JSON_UNESCAPED_UNICODE);
