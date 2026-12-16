-- نسخه 2.0.16: بن‌بست دائمی رسیدهای خرید لغو/حذف‌شده
-- خریدی که مدیر آن را لغو یا حذف می‌کند، هرگز نباید با «بازیابی خرید کافه‌بازار»
-- دوباره فعال شود؛ این جدول هش SHA-256 رسید را نگه می‌دارد (بدون خود توکن).
CREATE TABLE IF NOT EXISTS `blocked_purchase_tokens` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    `purchase_token_hash` CHAR(64) NOT NULL,
    `reason` VARCHAR(190) NULL,
    `admin_id` INT UNSIGNED NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_blocked_purchase_token` (`purchase_token_hash`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
