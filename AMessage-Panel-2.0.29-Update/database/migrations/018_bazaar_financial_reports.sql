-- نسخه 2.0.22: گزارش‌های مالی کافه‌بازار — همه پرداخت‌ها (موفق/ناموفق/لغو/بازگشت وجه/…)
-- از سرویس رسمی بازار (devapi/v2/api/app payments) دریافت و در دفتر خریدها ثبت می‌شوند.
-- DDL واقعی (تبدیل ENUM→VARCHAR برای verification_status، ستون‌های report_key و
-- bazaar_payment_status و ایندکس‌ها) به‌صورت idempotent در
-- UpdaterService::applyPendingMigrations اجرا می‌شود (الگوی مایگریشن 017)؛
-- این فایل فقط نشانگر نسخه است تا روی نصب‌های تازه هم اجرا شود.
SELECT 1;
