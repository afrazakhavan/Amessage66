-- اسکیمای کامل پایگاه داده MySQL برای پنل مدیریت سپر پیامک
SET NAMES utf8mb4;
SET time_zone = '+00:00';

CREATE TABLE IF NOT EXISTS `admins` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `username` VARCHAR(64) NOT NULL,
    `email` VARCHAR(190) NOT NULL,
    `password_hash` VARCHAR(255) NOT NULL,
    `role` ENUM('super_admin', 'moderator') NOT NULL DEFAULT 'super_admin',
    `is_active` TINYINT(1) NOT NULL DEFAULT 1,
    `last_login_at` DATETIME NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_admins_username` (`username`),
    UNIQUE KEY `uq_admins_email` (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `app_settings` (
    `setting_key` VARCHAR(100) NOT NULL,
    `setting_value` TEXT NULL,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`setting_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `users` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `bazaar_account_id` VARCHAR(190) NULL,
    `google_sub` VARCHAR(190) NULL,
    `email` VARCHAR(190) NULL,
    `phone` VARCHAR(24) NULL,
    `sim1_phone` VARCHAR(24) NULL,
    `sim2_phone` VARCHAR(24) NULL,
    `full_name` VARCHAR(120) NULL,
    `avatar_url` VARCHAR(512) NULL,
    `auth_provider` ENUM('guest', 'phone', 'otp', 'bazaar', 'google', 'hybrid') NOT NULL DEFAULT 'guest',
    `app_market` VARCHAR(32) NOT NULL DEFAULT 'bazaar',
    `is_guest` TINYINT(1) NOT NULL DEFAULT 0,
    `guest_code` VARCHAR(40) NULL,
    `guest_device_hash` VARCHAR(128) NULL,
    `hardware_id` VARCHAR(128) NULL,
    `password_hash` VARCHAR(255) NOT NULL DEFAULT '',
    `password_set_at` DATETIME NULL,
    `email_verified_at` DATETIME NULL,
    `phone_verified_at` DATETIME NULL,
    `status` ENUM('active', 'banned') NOT NULL DEFAULT 'active',
    `ban_reason` VARCHAR(255) NULL,
    `trial_claimed_at` DATETIME NULL,
    `trial_device_hash` VARCHAR(128) NULL,
    `trial_hardware_id` VARCHAR(128) NULL,
    `last_login_at` DATETIME NULL,
    `upgraded_at` DATETIME NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_users_bazaar_account` (`bazaar_account_id`),
    UNIQUE KEY `uq_users_google_sub` (`google_sub`),
    UNIQUE KEY `uq_users_email` (`email`),
    UNIQUE KEY `uq_users_phone` (`phone`),
    UNIQUE KEY `uq_users_guest_code` (`guest_code`),
    UNIQUE KEY `uq_users_guest_device_hash` (`guest_device_hash`),
    KEY `idx_users_hardware_id` (`hardware_id`),
    KEY `idx_users_app_market` (`app_market`),
    KEY `idx_users_is_guest` (`is_guest`),
    KEY `idx_users_sim1` (`sim1_phone`),
    KEY `idx_users_sim2` (`sim2_phone`),
    KEY `idx_users_trial_device` (`trial_device_hash`),
    KEY `idx_users_trial_hw` (`trial_hardware_id`),
    KEY `idx_users_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `bazaar_oauth_states` (
    `state` CHAR(48) NOT NULL,
    `device_hash` VARCHAR(128) NOT NULL,
    `device_name` VARCHAR(120) NULL,
    `app_version` VARCHAR(32) NULL,
    `prefill_phone` VARCHAR(24) NULL,
    `prefill_name` VARCHAR(120) NULL,
    `status` ENUM('pending', 'completed', 'consumed', 'failed') NOT NULL DEFAULT 'pending',
    `user_id` BIGINT UNSIGNED NULL,
    `exchange_code` CHAR(48) NULL,
    `error_message` VARCHAR(255) NULL,
    `expires_at` DATETIME NOT NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`state`),
    KEY `idx_bazaar_oauth_exchange` (`exchange_code`),
    KEY `idx_bazaar_oauth_exp` (`expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `user_devices` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT UNSIGNED NOT NULL,
    `device_hash` VARCHAR(128) NOT NULL,
    `hardware_id` VARCHAR(128) NULL,
    `device_name` VARCHAR(120) NULL,
    `app_version` VARCHAR(32) NULL,
    `app_market` VARCHAR(32) NOT NULL DEFAULT 'bazaar',
    `is_revoked` TINYINT(1) NOT NULL DEFAULT 0,
    `last_seen_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_user_device` (`user_id`, `device_hash`),
    KEY `idx_ud_hardware_id` (`hardware_id`),
    KEY `idx_ud_app_market` (`app_market`),
    CONSTRAINT `fk_devices_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `user_tokens` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT UNSIGNED NOT NULL,
    `device_id` BIGINT UNSIGNED NULL,
    `token_hash` CHAR(64) NOT NULL,
    `expires_at` DATETIME NOT NULL,
    `revoked_at` DATETIME NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_token_hash` (`token_hash`),
    KEY `idx_token_user` (`user_id`),
    CONSTRAINT `fk_tokens_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_tokens_device` FOREIGN KEY (`device_id`) REFERENCES `user_devices` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `subscription_plans` (
    `id` INT UNSIGNED NOT NULL AUTO_INCREMENT,
    `code` VARCHAR(32) NOT NULL,
    `title_fa` VARCHAR(120) NOT NULL,
    `subtitle_fa` VARCHAR(190) NULL,
    `duration_days` INT UNSIGNED NOT NULL,
    `bazaar_sku` VARCHAR(96) NOT NULL,
    `base_price_toman` INT UNSIGNED NOT NULL DEFAULT 0,
    `discount_percent` TINYINT UNSIGNED NOT NULL DEFAULT 0,
    `final_price_toman` INT UNSIGNED NOT NULL DEFAULT 0,
    `badge_text` VARCHAR(64) NULL,
    `features_json` TEXT NOT NULL,
    `target_market` VARCHAR(32) NOT NULL DEFAULT 'all',
    `is_featured` TINYINT(1) NOT NULL DEFAULT 0,
    `is_active` TINYINT(1) NOT NULL DEFAULT 1,
    `sort_order` INT NOT NULL DEFAULT 0,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_plan_code` (`code`),
    KEY `idx_plan_market` (`target_market`, `is_active`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `promo_codes` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `code` VARCHAR(48) NOT NULL,
    `target_user_id` BIGINT UNSIGNED NULL,
    `target_user_ids` TEXT NULL,
    `target_market` VARCHAR(32) NOT NULL DEFAULT 'all',
    `code_type` ENUM('gift_days', 'discount_percent') NOT NULL DEFAULT 'gift_days',
    `bonus_days` INT UNSIGNED NOT NULL DEFAULT 7,
    `discount_percent` TINYINT UNSIGNED NOT NULL DEFAULT 0,
    `discount_plan_code` VARCHAR(32) NULL,
    `note_fa` VARCHAR(190) NULL,
    `max_uses` INT UNSIGNED NOT NULL DEFAULT 100,
    `used_count` INT UNSIGNED NOT NULL DEFAULT 0,
    `expires_at` DATETIME NULL,
    `is_active` TINYINT(1) NOT NULL DEFAULT 1,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_promo_code` (`code`),
    KEY `idx_promo_target_user` (`target_user_id`),
    KEY `idx_promo_market` (`target_market`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `promo_redemptions` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `promo_id` BIGINT UNSIGNED NOT NULL,
    `user_id` BIGINT UNSIGNED NULL,
    `device_hash` VARCHAR(128) NULL,
    `redeemed_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_promo_user` (`promo_id`, `user_id`),
    UNIQUE KEY `uq_promo_device` (`promo_id`, `device_hash`),
    CONSTRAINT `fk_redemption_promo` FOREIGN KEY (`promo_id`) REFERENCES `promo_codes` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_redemption_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `subscriptions` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT UNSIGNED NULL,
    `device_hash` VARCHAR(128) NULL,
    `plan_code` VARCHAR(32) NOT NULL,
    `source` ENUM('bazaar', 'trial', 'admin_grant', 'promo') NOT NULL,
    `app_market` VARCHAR(32) NOT NULL DEFAULT 'bazaar',
    `bazaar_sku` VARCHAR(96) NULL,
    `purchase_token_hash` CHAR(64) NULL,
    `purchase_token_preview` VARCHAR(64) NULL,
    `order_id` VARCHAR(128) NULL,
    `status` ENUM('active', 'expired', 'canceled', 'revoked') NOT NULL DEFAULT 'active',
    `auto_renewing` TINYINT(1) NOT NULL DEFAULT 0,
    `starts_at` DATETIME NOT NULL,
    `expires_at` DATETIME NOT NULL,
    `last_verified_at` DATETIME NULL,
    `note` VARCHAR(255) NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_bazaar_purchase_token_hash` (`purchase_token_hash`),
    KEY `idx_sub_user_status_exp` (`user_id`, `status`, `expires_at`),
    KEY `idx_sub_device_status_exp` (`device_hash`, `status`, `expires_at`),
    CONSTRAINT `fk_sub_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `remote_dialogs` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `title` VARCHAR(160) NOT NULL,
    `body` TEXT NOT NULL,
    `dialog_type` ENUM('info', 'warning', 'update') NOT NULL DEFAULT 'info',
    `target_scope` VARCHAR(24) NOT NULL DEFAULT 'all',
    `target_user_id` BIGINT UNSIGNED NULL,
    `target_user_ids` TEXT NULL,
    `target_market` VARCHAR(32) NOT NULL DEFAULT 'all',
    `is_mandatory` TINYINT(1) NOT NULL DEFAULT 0,
    `dismissible` TINYINT(1) NOT NULL DEFAULT 1,
    `min_version_code` INT UNSIGNED NOT NULL DEFAULT 1,
    `max_version_code` INT UNSIGNED NOT NULL DEFAULT 999999,
    `cta_text` VARCHAR(80) NULL,
    `cta_url` VARCHAR(512) NULL,
    `promo_code` VARCHAR(48) NULL,
    `max_recipients` INT UNSIGNED NOT NULL DEFAULT 0,
    `include_new_users` TINYINT(1) NOT NULL DEFAULT 1,
    `starts_at` DATETIME NULL,
    `ends_at` DATETIME NULL,
    `is_active` TINYINT(1) NOT NULL DEFAULT 1,
    `views_count` BIGINT UNSIGNED NOT NULL DEFAULT 0,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_dialog_active` (`is_active`, `min_version_code`, `max_version_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `remote_dialog_deliveries` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `dialog_id` BIGINT UNSIGNED NOT NULL,
    `user_id` BIGINT UNSIGNED NULL,
    `device_hash` VARCHAR(128) NOT NULL,
    `hardware_id` VARCHAR(128) NULL,
    `delivered_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `dismissed_at` DATETIME NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_dialog_device` (`dialog_id`, `device_hash`),
    KEY `idx_dd_user` (`user_id`),
    KEY `idx_dd_hardware` (`hardware_id`),
    CONSTRAINT `fk_dd_dialog` FOREIGN KEY (`dialog_id`) REFERENCES `remote_dialogs` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `spam_reports` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT UNSIGNED NULL,
    `sender` VARCHAR(120) NOT NULL,
    `normalized_sender` VARCHAR(120) NOT NULL,
    `sample_body` TEXT NULL,
    `original_category` VARCHAR(64) NULL,
    `report_kind` ENUM('ad_spam', 'suspicious_fraud') NOT NULL DEFAULT 'ad_spam',
    `report_reason` VARCHAR(190) NULL,
    `app_version` VARCHAR(32) NULL,
    `status` ENUM('pending', 'approved', 'rejected') NOT NULL DEFAULT 'pending',
    `report_count` INT UNSIGNED NOT NULL DEFAULT 1,
    `last_reported_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_spam_report_norm_status` (`normalized_sender`, `status`, `report_kind`),
    KEY `idx_spam_report_status` (`status`, `report_count`),
    KEY `idx_spam_report_kind_status` (`report_kind`, `status`, `report_count`),
    CONSTRAINT `fk_report_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `spam_rules` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `value` VARCHAR(120) NOT NULL,
    `normalized_value` VARCHAR(190) NULL,
    `rule_type` ENUM('BLACKLIST', 'PREFIX_BLOCK', 'KEYWORD_BLOCK') NOT NULL DEFAULT 'BLACKLIST',
    `report_kind` ENUM('ad_spam', 'suspicious_fraud') NOT NULL DEFAULT 'ad_spam',
    `source` ENUM('admin', 'crowd', 'manual_import') NOT NULL DEFAULT 'admin',
    `note` VARCHAR(190) NULL,
    `status` ENUM('pending', 'approved', 'rejected') NOT NULL DEFAULT 'pending',
    `is_active` TINYINT(1) NOT NULL DEFAULT 0,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_spam_rule_val_type` (`value`, `rule_type`, `report_kind`),
    UNIQUE KEY `uq_spam_rule_norm_type` (`normalized_value`, `rule_type`, `report_kind`),
    KEY `idx_spam_rule_active` (`is_active`, `report_kind`, `rule_type`),
    KEY `idx_spam_rule_status` (`status`, `is_active`, `report_kind`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `rate_limits` (
    `limit_key` VARCHAR(190) NOT NULL,
    `hits` INT UNSIGNED NOT NULL DEFAULT 1,
    `window_start` INT UNSIGNED NOT NULL,
    PRIMARY KEY (`limit_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `admin_audit_logs` (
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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `panel_migrations` (
    `migration_name` VARCHAR(160) NOT NULL,
    `applied_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`migration_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `panel_updates` (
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
    `changelog_json` LONGTEXT NULL,
    `admin_id` BIGINT UNSIGNED NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_panel_updates_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `user_plan_discounts` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT UNSIGNED NULL,
    `device_hash` VARCHAR(128) NULL,
    `plan_code` VARCHAR(32) NULL,
    `target_market` VARCHAR(32) NOT NULL DEFAULT 'all',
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
    KEY `idx_upd_device_active` (`device_hash`, `is_active`, `expires_at`),
    CONSTRAINT `fk_upd_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `bazaar_purchases` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT UNSIGNED NULL,
    `subscription_id` BIGINT UNSIGNED NULL,
    `plan_code` VARCHAR(32) NOT NULL,
    `app_market` VARCHAR(32) NOT NULL DEFAULT 'bazaar',
    `bazaar_sku` VARCHAR(96) NOT NULL,
    `order_id` VARCHAR(128) NULL,
    `purchase_token_hash` CHAR(64) NOT NULL,
    `purchase_token_preview` VARCHAR(64) NULL,
    `report_key` CHAR(64) NULL,
    `purchase_token_enc` TEXT NULL,
    `developer_payload` VARCHAR(255) NULL,
    `amount_toman` INT UNSIGNED NOT NULL DEFAULT 0,
    `verification_status` VARCHAR(32) NOT NULL DEFAULT 'bazaar_api_error',
    `bazaar_payment_status` VARCHAR(48) NULL,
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
    KEY `idx_bp_market` (`app_market`),
    UNIQUE KEY `uq_bp_purchase_token_hash` (`purchase_token_hash`),
    KEY `idx_bp_report_key` (`report_key`),
    KEY `idx_bp_pay_status` (`bazaar_payment_status`),
    KEY `idx_bp_order` (`order_id`),
    KEY `idx_bp_status` (`verification_status`),
    CONSTRAINT `fk_bp_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `app_notifications` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `title` VARCHAR(160) NOT NULL,
    `body` TEXT NOT NULL,
    `notif_type` ENUM('info', 'offer', 'alert', 'update', 'vip_gift') NOT NULL DEFAULT 'info',
    `delivery_channel` VARCHAR(24) NOT NULL DEFAULT 'both',
    `show_push` TINYINT(1) NOT NULL DEFAULT 1,
    `show_dashboard` TINYINT(1) NOT NULL DEFAULT 1,
    `show_in_app` TINYINT(1) NOT NULL DEFAULT 1,
    `priority` VARCHAR(16) NOT NULL DEFAULT 'high',
    `sound_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `banner_style` VARCHAR(24) NOT NULL DEFAULT 'card',
    `dismissible` TINYINT(1) NOT NULL DEFAULT 1,
    `target_scope` VARCHAR(24) NOT NULL DEFAULT 'all',
    `target_user_id` BIGINT UNSIGNED NULL,
    `target_user_ids` TEXT NULL,
    `target_market` VARCHAR(32) NOT NULL DEFAULT 'all',
    `action_text` VARCHAR(80) NULL,
    `action_url` VARCHAR(512) NULL,
    `promo_code` VARCHAR(48) NULL,
    `min_version_code` INT UNSIGNED NOT NULL DEFAULT 1,
    `max_version_code` INT UNSIGNED NOT NULL DEFAULT 999999,
    `max_recipients` INT UNSIGNED NOT NULL DEFAULT 0,
    `include_new_users` TINYINT(1) NOT NULL DEFAULT 1,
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
    `hardware_id` VARCHAR(128) NULL,
    `delivered_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `read_at` DATETIME NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_notif_device` (`notification_id`, `device_hash`),
    KEY `idx_nd_user` (`user_id`),
    KEY `idx_nd_hardware` (`hardware_id`),
    CONSTRAINT `fk_nd_notif` FOREIGN KEY (`notification_id`) REFERENCES `app_notifications` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- داده‌های پیش‌فرض تنظیمات
INSERT IGNORE INTO `app_settings` (`setting_key`, `setting_value`) VALUES
('welcome_trial_enabled', '1'),
('welcome_trial_days', '7'),
('max_devices_per_user', '2'),
('offline_grace_hours', '72'),
('auto_approve_spam_threshold', '0'),
('auto_bank_reported_senders', '1'),
('spam_sync_interval_hours', '24'),
('blocklist_version', '1'),
('support_email', 'afrazdeveloper@gmail.com'),
('bazaar_package_name', 'com.AMessage.apktak'),
('bazaar_client_id', ''),
('bazaar_client_secret', ''),
('bazaar_refresh_token', ''),
('bazaar_access_token', ''),
('bazaar_access_token_expires_at', '0'),
('bazaar_login_client_id', ''),
('bazaar_login_client_secret', ''),
('bazaar_login_redirect_url', ''),
('myket_package_name', 'com.AMessage.apktak'),
('myket_access_token', ''),
('admin_session_timeout_minutes', '720'),
('admin_login_max_attempts', '10');

-- ۴ پلن اشتراک پیش‌فرض کافه‌بازار
INSERT IGNORE INTO `subscription_plans`
(`code`, `title_fa`, `subtitle_fa`, `duration_days`, `bazaar_sku`, `base_price_toman`, `discount_percent`, `final_price_toman`, `badge_text`, `features_json`, `is_featured`, `is_active`, `sort_order`)
VALUES
('sub_1m', 'اشتراک ۱ ماهه ویژه', 'مناسب تست کامل سپر ابری', 30, 'separe_vip_1m', 49000, 0, 49000, NULL, '["همگام‌سازی خودکار بانک شماره مزاحمان","به‌روزرسانی لحظه‌ای قواعد ضدکلاهبرداری","پشتیبانی از گزارش مردمی و فیلتر ابری","فعال روی ۲ دستگاه هم‌زمان"]', 0, 1, 1),
('sub_3m', 'اشتراک ۳ ماهه ویژه', 'انتخاب محبوب کاربران', 90, 'separe_vip_3m', 147000, 20, 118000, '۲۰٪ تخفیف', '["تمام امکانات سپر ابری و ضدکلاهبرداری","همگام‌سازی خودکار دیتابیس اسپم","به‌روزرسانی هوشمند الگوهای فیشینگ","فعال روی ۲ دستگاه هم‌زمان"]', 0, 1, 2),
('sub_6m', 'اشتراک ۶ ماهه ویژه', 'صرفه‌جویی اقتصادی نیم‌ساله', 180, 'separe_vip_6m', 294000, 30, 205000, '۳۰٪ تخفیف', '["حفاظت کامل ۶ ماهه بدون وقفه","دیتابیس ابری اسپم + سرشماره‌های تبلیغاتی","اولویت بررسی گزارش‌های ارسالی","فعال روی ۲ دستگاه هم‌زمان"]', 0, 1, 3),
('sub_1y', 'اشتراک ۱ ساله طلایی', 'به‌صرفه‌ترین انتخاب سالانه', 365, 'separe_vip_1y', 588000, 40, 349000, '۴۰٪ تخفیف ویژه', '["یک سال کامل آرامش در برابر مزاحمان و فیشینگ","دسترسی کامل به کل دیتابیس ابری و قواعد نوین","پشتیبانی ویژه و پشتیبان‌گیری ابری تنظیمات","فعال روی ۲ دستگاه هم‌زمان"]', 1, 1, 4);

-- چند قاعده اولیه نمونه در بانک اسپم سرور
INSERT IGNORE INTO `spam_rules` (`value`, `normalized_value`, `rule_type`, `report_kind`, `source`, `note`, `status`, `is_active`) VALUES
('983000%', '983000', 'PREFIX_BLOCK', 'ad_spam', 'admin', 'نمونه پیش‌شماره انبوه ۳۰۰۰ (قابل ویرایش در پنل)', 'pending', 0),
('کسب درآمد تضمینی در منزل', 'کسب درآمد تضمینی در منزل', 'KEYWORD_BLOCK', 'ad_spam', 'admin', 'الگوی کلاهبرداری شغلی', 'approved', 1),
('بسته اینترنت هدیه فوری لینک زیر', 'بسته اینترنت هدیه فوری لینک زیر', 'KEYWORD_BLOCK', 'ad_spam', 'admin', 'فیشینگ بسته اینترنت', 'approved', 1),
('ابلاغیه ثنا قوه قضاییه', 'ابلاغیه ثنا قوه قضاییه', 'KEYWORD_BLOCK', 'suspicious_fraud', 'admin', 'الگوی فیشینگ ابلاغیه جعلی ثنا', 'approved', 1),
('سهام عدالت سود فوری', 'سهام عدالت سود فوری', 'KEYWORD_BLOCK', 'suspicious_fraud', 'admin', 'الگوی کلاهبرداری سود سهام عدالت', 'approved', 1);

-- v2.0.0: active admin sessions shown on the security page
CREATE TABLE IF NOT EXISTS admin_sessions (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  session_id VARCHAR(120) NOT NULL,
  admin_id BIGINT NOT NULL,
  username VARCHAR(64) NOT NULL,
  ip_address VARCHAR(64) NOT NULL DEFAULT '',
  user_agent VARCHAR(255) NOT NULL DEFAULT '',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  expires_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  KEY idx_admin_sessions_expires (expires_at),
  KEY idx_admin_sessions_admin (admin_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- نسخه 2.0.12: قواعد دسته‌بندی پیش‌شماره‌ها توسط مدیر (بانکی/قبض/خدماتی...)
CREATE TABLE IF NOT EXISTS `sender_category_rules` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `prefix_value` VARCHAR(60) NOT NULL,
    `normalized_prefix` VARCHAR(120) NOT NULL,
    `category` VARCHAR(32) NOT NULL DEFAULT 'BANK_IMPORTANT',
    `label_fa` VARCHAR(120) NULL,
    `is_active` TINYINT(1) NOT NULL DEFAULT 1,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_sender_category_prefix` (`normalized_prefix`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- نسخه 2.0.12: سابقه تغییر روزهای اشتراک توسط مدیر (با یادداشت)
CREATE TABLE IF NOT EXISTS `subscription_adjustments` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT UNSIGNED NOT NULL,
    `admin_id` BIGINT UNSIGNED NULL,
    `delta_days` INT NOT NULL,
    `note` VARCHAR(190) NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_subadj_user` (`user_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
