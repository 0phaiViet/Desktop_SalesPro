-- Adds ingredient expiry tracking and a tenant/date index. Existing stock rows remain unchanged.
-- Safe to run repeatedly after v1-v9.
USE salespro;

SET @ddl=(SELECT IF(COUNT(*)=0,'ALTER TABLE ingredients ADD COLUMN expiry_date DATE NULL','SELECT 1')
 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ingredients' AND COLUMN_NAME='expiry_date');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl=(SELECT IF(COUNT(*)=0,'ALTER TABLE ingredients ADD INDEX idx_ingredients_expiry(restaurant_id,expiry_date,active)','SELECT 1')
 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ingredients' AND INDEX_NAME='idx_ingredients_expiry');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
