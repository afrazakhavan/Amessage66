-- نسخه 2.0.5: حذف کامل ورود با گوگل از سرور (اپ و پنل) و افزودن کلید فعال/غیرفعال هدیه ورود اول
SET NAMES utf8mb4;

-- پاکسازی کلیدهای مرتبط با ورود گوگل از تنظیمات (ستون legacy users.google_sub حفظ می‌شود تا سازگاری نسخه‌های قبلی باطل نشود)
DELETE FROM `app_settings` WHERE `setting_key` IN ('google_login_enabled', 'google_web_client_id');

-- کلید جدید: هدیه ورود اول (اشتراک خوش‌آمدگویی) — به‌صورت پیش‌فرض فعال
INSERT IGNORE INTO `app_settings` (`setting_key`, `setting_value`) VALUES
('welcome_trial_enabled', '1');
