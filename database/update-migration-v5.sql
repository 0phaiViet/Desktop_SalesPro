-- Persistent floor-plan coordinates for the interactive restaurant table map.
-- Safe to run repeatedly; existing tables keep their current order/status.
USE salespro;

SET @ddl=(SELECT IF(COUNT(*)=0,'ALTER TABLE dining_tables ADD COLUMN layout_x DECIMAL(8,2) NULL','SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dining_tables' AND COLUMN_NAME='layout_x');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl=(SELECT IF(COUNT(*)=0,'ALTER TABLE dining_tables ADD COLUMN layout_y DECIMAL(8,2) NULL','SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dining_tables' AND COLUMN_NAME='layout_y');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
