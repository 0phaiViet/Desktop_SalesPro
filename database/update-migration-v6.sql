-- Adds per-order-line kitchen workflow tracking for open restaurant orders.
-- Safe to run repeatedly; existing order details begin in WAITING state.
USE salespro;

SET @ddl=(SELECT IF(COUNT(*)=0,
  'ALTER TABLE order_details ADD COLUMN kitchen_status ENUM(''WAITING'',''PREPARING'',''READY'',''SERVED'') NOT NULL DEFAULT ''WAITING''',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='order_details' AND COLUMN_NAME='kitchen_status');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
