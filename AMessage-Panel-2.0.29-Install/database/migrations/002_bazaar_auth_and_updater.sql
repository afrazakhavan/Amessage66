-- Migration 002: Bazaar Auth user fields + Panel self-updater tracking tables
SET NAMES utf8mb4;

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
    `admin_id` BIGINT UNSIGNED NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_panel_updates_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
