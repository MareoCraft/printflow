-- PrintFlow V5: Default customer document & photo retention to 1 hour
ALTER TABLE shop_settings ALTER COLUMN file_retention_hours SET DEFAULT 1;
UPDATE shop_settings SET file_retention_hours = 1 WHERE file_retention_hours = 24;
