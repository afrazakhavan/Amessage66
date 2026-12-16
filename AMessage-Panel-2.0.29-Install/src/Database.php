<?php
declare(strict_types=1);

namespace SeparePanel;

use PDO;
use PDOException;

final class Database
{
    private static ?PDO $pdo = null;

    public static function pdo(): PDO
    {
        if (self::$pdo !== null) {
            return self::$pdo;
        }

        $host = Env::get('DB_HOST', 'localhost');
        $port = Env::get('DB_PORT', '3306');
        $name = Env::get('DB_NAME', '');
        $user = Env::get('DB_USER', '');
        $pass = Env::get('DB_PASS', '');

        if ($name === '' || $user === '') {
            throw new PDOException('Database credentials are not configured in .env');
        }

        $dsn = "mysql:host={$host};port={$port};dbname={$name};charset=utf8mb4";
        $options = [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
            PDO::ATTR_EMULATE_PREPARES => false,
        ];
        // Make the expected MySQL behavior explicit; some hosts disable buffering globally.
        $bufferedQueryAttribute = 'PDO::MYSQL_ATTR_USE_BUFFERED_QUERY';
        if (defined($bufferedQueryAttribute)) {
            $options[constant($bufferedQueryAttribute)] = true;
        }
        $pdo = new PDO($dsn, $user, $pass, $options);
        $pdo->exec("SET time_zone = '+00:00'");
        self::$pdo = $pdo;
        return $pdo;
    }

    public static function getSetting(PDO $pdo, string $key, string $default = ''): string
    {
        $stmt = $pdo->prepare('SELECT setting_value FROM app_settings WHERE setting_key = ? LIMIT 1');
        $stmt->execute([$key]);
        try {
            $val = $stmt->fetchColumn();
        } finally {
            $stmt->closeCursor();
        }
        return ($val !== false && $val !== null) ? (string) $val : $default;
    }

    public static function setSetting(PDO $pdo, string $key, string $value): void
    {
        $stmt = $pdo->prepare(
            'INSERT INTO app_settings (setting_key, setting_value) VALUES (?, ?)
             ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value)'
        );
        $stmt->execute([$key, $value]);
    }

    public static function bumpBlocklistVersion(PDO $pdo): int
    {
        $current = (int) self::getSetting($pdo, 'blocklist_version', '1');
        $next = $current + 1;
        self::setSetting($pdo, 'blocklist_version', (string) $next);
        return $next;
    }
}
