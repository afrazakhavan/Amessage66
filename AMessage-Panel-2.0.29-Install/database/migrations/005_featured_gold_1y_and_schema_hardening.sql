-- Migration 005: Default featured plan (sub_1y) & ensure admins/audit schema consistency
SET NAMES utf8mb4;

UPDATE `subscription_plans` SET `is_featured` = 0 WHERE `code` = 'sub_3m' AND `is_featured` = 1;
UPDATE `subscription_plans` SET `is_featured` = 1 WHERE `code` = 'sub_1y';
