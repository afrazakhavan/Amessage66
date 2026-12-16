-- Migration 004: Google auth and device-bound subscriptions.
-- UpdaterService applies these schema changes with idempotent column/index checks
-- before running migration files; keeping DDL here would duplicate the same
-- ALTER TABLE operations on retry and can leave the migration unrecorded.
INSERT IGNORE INTO `app_settings` (`setting_key`, `setting_value`) VALUES
('google_web_client_id', '');
