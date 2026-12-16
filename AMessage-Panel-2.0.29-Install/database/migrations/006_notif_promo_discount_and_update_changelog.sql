-- مهاجرت نسخه 1.5.0: فعال‌سازی ثبت خودکار سرشماره‌های تبلیغاتی در بانک اسپم و همگام‌سازی تنظیمات
INSERT IGNORE INTO `app_settings` (`setting_key`, `setting_value`) VALUES
('auto_bank_reported_senders', '1');
