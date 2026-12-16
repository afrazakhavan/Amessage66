-- Migration 003: Security settings, user discounts, Bazaar purchase tracking, and app notifications
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `user_plan_discounts` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT UNSIGNED NULL,
    `plan_code` VARCHAR(32) NULL,
    `discount_percent` TINYINT UNSIGNED NOT NULL DEFAULT 0,
    `custom_bazaar_sku` VARCHAR(96) NULL,
    `badge_text` VARCHAR(64) NULL,
    `note_fa` VARCHAR(190) NULL,
    `expires_at` DATETIME NULL,
    `is_active` TINYINT(1) NOT NULL DEFAULT 1,
    `created_by_admin_id` BIGINT UNSIGNED NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_upd_user_active` (`user_id`, `is_active`, `expires_at`),
    CONSTRAINT `fk_upd_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `bazaar_purchases` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT UNSIGNED NULL,
    `subscription_id` BIGINT UNSIGNED NULL,
    `plan_code` VARCHAR(32) NOT NULL,
    `bazaar_sku` VARCHAR(96) NOT NULL,
    `order_id` VARCHAR(128) NULL,
    `purchase_token_hash` CHAR(64) NOT NULL,
    `purchase_token_preview` VARCHAR(64) NULL,
    `purchase_token_enc` TEXT NULL,
    `developer_payload` VARCHAR(255) NULL,
    `amount_toman` INT UNSIGNED NOT NULL DEFAULT 0,
    `verification_status` ENUM('verified_active', 'verified_expired', 'invalid_receipt', 'replay_blocked', 'bazaar_api_error', 'refunded_revoked', 'sku_mismatch') NOT NULL DEFAULT 'bazaar_api_error',
    `bazaar_http_code` INT NULL,
    `bazaar_response_json` TEXT NULL,
    `auto_renewing` TINYINT(1) NOT NULL DEFAULT 0,
    `initiation_at` DATETIME NULL,
    `valid_until_at` DATETIME NULL,
    `device_hash` VARCHAR(128) NULL,
    `client_ip` VARCHAR(64) NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_bp_user` (`user_id`),
    KEY `idx_bp_token_hash` (`purchase_token_hash`),
    KEY `idx_bp_order` (`order_id`),
    KEY `idx_bp_status` (`verification_status`),
    CONSTRAINT `fk_bp_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `app_notifications` (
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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `app_notification_deliveries` (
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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT IGNORE INTO `app_settings` (`setting_key`, `setting_value`) VALUES
('admin_session_timeout_minutes', '720'),
('admin_login_max_attempts', '10');
