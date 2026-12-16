<?php
declare(strict_types=1);

require_once __DIR__ . '/src/bootstrap.php';

use SeparePanel\BazaarClient;
use SeparePanel\Database;
use SeparePanel\Env;
use SeparePanel\MyketClient;
use SeparePanel\Security;

$isCli = (PHP_SAPI === 'cli');
if (!$isCli) {
    $provided = (string) ($_GET['secret'] ?? '');
    $expected = Env::get('CRON_SECRET', '');
    if ($expected === '' || !hash_equals($expected, $provided)) {
        http_response_code(403);
        echo "Forbidden\n";
        exit;
    }
    header('Content-Type: text/plain; charset=utf-8');
}

$pdo = Database::pdo();

// 1. Mark expired non-store subscriptions as expired
$expiredCount = $pdo->exec(
    "UPDATE subscriptions SET status = 'expired'
     WHERE status = 'active' AND source <> 'bazaar' AND expires_at <= UTC_TIMESTAMP()"
);

// 2. Re-verify Bazaar & Myket subscriptions expiring within next 24h
$bazaarReady = BazaarClient::isConfigured($pdo);
$myketReady = MyketClient::isConfigured($pdo);
$bazaarChecked = 0;
$bazaarRenewed = 0;
$myketChecked = 0;
$myketRenewed = 0;
if ($bazaarReady || $myketReady) {
    try {
        $bazaarStmt = $pdo->query(
            "SELECT s.id AS sub_id, s.bazaar_sku, s.app_market AS sub_market,
                    bp.id AS bp_id, bp.app_market AS bp_market, bp.purchase_token_enc
             FROM subscriptions s
             INNER JOIN bazaar_purchases bp ON bp.purchase_token_hash = s.purchase_token_hash
             WHERE s.source = 'bazaar'
               AND s.status = 'active'
               AND s.expires_at <= DATE_ADD(UTC_TIMESTAMP(), INTERVAL 24 HOUR)
               AND bp.purchase_token_enc IS NOT NULL
               AND bp.purchase_token_enc <> ''
             GROUP BY s.id
             LIMIT 40"
        );
        foreach ($bazaarStmt->fetchAll() as $row) {
            $token = Security::decryptToken((string) $row['purchase_token_enc']);
            if ($token === '') {
                continue;
            }
            $rowMarket = strtolower(trim((string) (($row['bp_market'] ?: $row['sub_market']) ?: 'bazaar')));
            if ($rowMarket === 'myket') {
                if (!$myketReady) {
                    continue;
                }
                $myketChecked++;
                $res = MyketClient::validateSubscriptionPurchase($pdo, (string) $row['bazaar_sku'], $token);
            } else {
                if (!$bazaarReady) {
                    continue;
                }
                $bazaarChecked++;
                $res = BazaarClient::validateSubscriptionPurchase($pdo, (string) $row['bazaar_sku'], $token);
            }
            if (!empty($res['ok'])) {
                $isActive = !empty($res['is_active']);
                $expSql = gmdate('Y-m-d H:i:s', (int) floor(((int) $res['valid_until_ms']) / 1000));
                $autoRenew = !empty($res['auto_renewing']) ? 1 : 0;
                $newSubStatus = $isActive ? 'active' : 'expired';
                $pdo->prepare(
                    'UPDATE subscriptions SET status = ?, expires_at = ?, auto_renewing = ?, last_verified_at = UTC_TIMESTAMP() WHERE id = ?'
                )->execute([$newSubStatus, $expSql, $autoRenew, $row['sub_id']]);

                $bpStatus = $isActive ? 'verified_active' : 'verified_expired';
                $pdo->prepare(
                    'UPDATE bazaar_purchases SET verification_status = ?, valid_until_at = ?, auto_renewing = ?, updated_at = UTC_TIMESTAMP() WHERE id = ?'
                )->execute([$bpStatus, $expSql, $autoRenew, $row['bp_id']]);
                if ($isActive) {
                    if ($rowMarket === 'myket') {
                        $myketRenewed++;
                    } else {
                        $bazaarRenewed++;
                    }
                }
            }
        }
    } catch (\Throwable) {
        // Ignore if table not yet migrated
    }
}

// 2b. Keep purchase statuses fresh from Cafe Bazaar & Myket (source of truth)
$bazaarRefreshed = ['checked' => 0, 'verified_active' => 0, 'verified_expired' => 0, 'invalid' => 0, 'errors' => 0, 'skipped' => 0, 'remaining' => 0];
if ($bazaarReady) {
    try {
        $bazaarRefreshed = BazaarClient::refreshPurchaseStatuses($pdo, 25, 20.0, true, 6);
        if (!empty($bazaarRefreshed['checked'])) {
            Database::setSetting($pdo, 'bazaar_last_sync_at', gmdate('Y-m-d H:i:s'));
        }
    } catch (\Throwable) {
    }
}

$myketRefreshed = ['checked' => 0, 'verified_active' => 0, 'verified_expired' => 0, 'invalid' => 0, 'errors' => 0, 'skipped' => 0, 'remaining' => 0];
if ($myketReady) {
    try {
        $myketRefreshed = MyketClient::refreshPurchaseStatuses($pdo, 25, 20.0, true, 6);
        if (!empty($myketRefreshed['checked'])) {
            Database::setSetting($pdo, 'myket_last_sync_at', gmdate('Y-m-d H:i:s'));
        }
    } catch (\Throwable) {
    }
}

$bazaarExpired = $pdo->exec(
    "UPDATE subscriptions SET status = 'expired'
     WHERE source = 'bazaar' AND status = 'active' AND expires_at <= DATE_SUB(UTC_TIMESTAMP(), INTERVAL 6 HOUR)"
);

// 3. Cleanup old rate limits (> 24h)
$rlCleaned = $pdo->exec("DELETE FROM rate_limits WHERE window_start < " . (time() - 86400));

// 4. Refresh Bazaar OAuth token proactively if configured
$bazaarMsg = 'not_configured';
if (BazaarClient::isOAuthConfigured($pdo)) {
    $tok = BazaarClient::getAccessToken($pdo, false);
    $bazaarMsg = $tok['ok'] ? 'token_ok' : ('token_error: ' . ($tok['error'] ?? ''));
} elseif ($bazaarReady) {
    $bazaarMsg = 'pishkhan_secret_ok';
}
$myketMsg = $myketReady ? 'access_token_ok' : 'not_configured';

echo sprintf(
    "[%s] cron done | expired=%d | bazaar_checked=%d | bazaar_renewed=%d | bazaar_refreshed=%d (active=%d expired=%d invalid=%d err=%d) | myket_checked=%d | myket_renewed=%d | myket_refreshed=%d (active=%d expired=%d invalid=%d err=%d) | store_expired=%d | rl_pruned=%d | bazaar=%s | myket=%s\n",
    gmdate('c'),
    (int) $expiredCount,
    $bazaarChecked,
    $bazaarRenewed,
    (int) ($bazaarRefreshed['checked'] ?? 0),
    (int) ($bazaarRefreshed['verified_active'] ?? 0),
    (int) ($bazaarRefreshed['verified_expired'] ?? 0),
    (int) ($bazaarRefreshed['invalid'] ?? 0),
    (int) ($bazaarRefreshed['errors'] ?? 0),
    $myketChecked,
    $myketRenewed,
    (int) ($myketRefreshed['checked'] ?? 0),
    (int) ($myketRefreshed['verified_active'] ?? 0),
    (int) ($myketRefreshed['verified_expired'] ?? 0),
    (int) ($myketRefreshed['invalid'] ?? 0),
    (int) ($myketRefreshed['errors'] ?? 0),
    (int) $bazaarExpired,
    (int) $rlCleaned,
    $bazaarMsg,
    $myketMsg
);
