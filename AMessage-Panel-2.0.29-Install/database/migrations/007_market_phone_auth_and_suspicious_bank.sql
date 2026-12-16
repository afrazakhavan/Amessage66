-- نسخه 1.7.0: احراز هویت با شماره موبایل و نام (ضد تقلب شناسه سخت‌افزاری)، جداسازی مارکت‌ها (بازار/مایکت) و بانک پیام‌های مشکوک و کلاهبرداری
SET NAMES utf8mb4;

INSERT IGNORE INTO `app_settings` (`setting_key`, `setting_value`) VALUES
('google_login_enabled', '0');

INSERT IGNORE INTO `spam_rules` (`value`, `normalized_value`, `rule_type`, `report_kind`, `source`, `note`, `is_active`) VALUES
('ابلاغیه ثنا قوه قضاییه', 'ابلاغیه ثنا قوه قضاییه', 'KEYWORD_BLOCK', 'suspicious_fraud', 'admin', 'الگوی فیشینگ ابلاغیه جعلی ثنا', 1),
('سهام عدالت سود فوری', 'سهام عدالت سود فوری', 'KEYWORD_BLOCK', 'suspicious_fraud', 'admin', 'الگوی کلاهبرداری سود سهام عدالت', 1),
('بسته حمایتی معیشتی دولت لینک', 'بسته حمایتی معیشتی دولت لینک', 'KEYWORD_BLOCK', 'suspicious_fraud', 'admin', 'الگوی کلاهبرداری بسته معیشتی', 1);
