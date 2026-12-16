-- نسخه 2.0.12: قواعد دسته‌بندی پیش‌شماره‌ها + سابقه تغییر روزهای اشتراک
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
