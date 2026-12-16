-- نسخه 2.0.21: دفتر خرید کافه‌بازار — یک رسید خرید = یک ردیف
-- ردیف‌های تکراری (ساخته‌شده در نسخه‌های قبلی؛ هر تلاش ناموفق تایید یک ردیف جدید
-- با همان توکن می‌ساخت و شمار خریدها را نسبت به پنل کافه‌بازار متورم می‌کرد)
-- توسط UpdaterService::applyPendingMigrations به‌صورت idempotent ادغام می‌شوند
-- (deduplicateBazaarPurchases) و کلید یکتای uq_bp_purchase_token_hash روی
-- purchase_token_hash اضافه می‌شود (ensureUniqueIndexExists).
-- (DDL در فایل SQL نمی‌آید چون روی نصب تازه — که schema.sql کلید یکتا را دارد —
--  خطای Duplicate key می‌دهد.)
SELECT 1;
