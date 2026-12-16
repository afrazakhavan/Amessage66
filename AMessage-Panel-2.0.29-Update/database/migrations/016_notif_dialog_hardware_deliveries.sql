-- نسخه 2.0.20: «هر دستگاه یک بار» برای نوتیفیکیشن و دیالوگ
-- ستون‌های hardware_id و ایندکس‌های آن‌ها در جدول‌های app_notification_deliveries و
-- remote_dialog_deliveries توسط UpdaterService::applyPendingMigrations به‌صورت
-- idempotent (ensureColumnExists/ensureIndexExists) اضافه می‌شوند؛ این فایل فقط
-- نشانگر نسخه است تا در panel_migrations ثبت شود.
-- (DDL در فایل SQL نمی‌آید چون روی نصب تازه — که schema.sql ستون‌ها را دارد —
--  خطای Duplicate column می‌دهد.)
SELECT 1;
