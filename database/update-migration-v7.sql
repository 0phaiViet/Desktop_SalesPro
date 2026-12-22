-- Adds restaurant assets, promotions, scheduled/cash-tracked shifts, and cashier audit data.
-- Safe to run repeatedly on a database migrated through v6.
USE salespro;

CREATE TABLE IF NOT EXISTS restaurant_assets(
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  restaurant_id BIGINT NOT NULL,
  name VARCHAR(120) NOT NULL,
  asset_type VARCHAR(60) NOT NULL,
  location VARCHAR(120) NULL,
  status ENUM('ACTIVE','MAINTENANCE','RETIRED') NOT NULL DEFAULT 'ACTIVE',
  active BOOLEAN NOT NULL DEFAULT TRUE,
  notes VARCHAR(500) NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_assets_tenant(restaurant_id,status),
  CONSTRAINT fk_assets_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id)
);

CREATE TABLE IF NOT EXISTS promotions(
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  restaurant_id BIGINT NOT NULL,
  code VARCHAR(40) NOT NULL,
  name VARCHAR(120) NOT NULL,
  discount_percent DECIMAL(5,2) NOT NULL,
  minimum_order DECIMAL(13,2) NOT NULL DEFAULT 0,
  starts_at DATETIME NOT NULL,
  ends_at DATETIME NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uq_promotion_tenant_code(restaurant_id,code),
  INDEX idx_promotion_active(restaurant_id,active,starts_at,ends_at),
  CONSTRAINT fk_promotions_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id)
);

SET @ddl=(SELECT IF(COUNT(*)=0,'ALTER TABLE orders ADD COLUMN promotion_code VARCHAR(40) NULL','SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='orders' AND COLUMN_NAME='promotion_code');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl=(SELECT IF(COUNT(*)=0,'ALTER TABLE payments ADD COLUMN user_id BIGINT NULL','SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='payments' AND COLUMN_NAME='user_id');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl=(SELECT IF(COUNT(*)=0,'ALTER TABLE payments ADD CONSTRAINT fk_payments_user FOREIGN KEY(user_id) REFERENCES users(id)','SELECT 1') FROM information_schema.KEY_COLUMN_USAGE WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='payments' AND COLUMN_NAME='user_id' AND REFERENCED_TABLE_NAME='users');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl=(SELECT IF(COUNT(*)=0,'ALTER TABLE work_shifts ADD COLUMN scheduled_start DATETIME NULL','SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='work_shifts' AND COLUMN_NAME='scheduled_start');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl=(SELECT IF(COUNT(*)=0,'ALTER TABLE work_shifts ADD COLUMN scheduled_end DATETIME NULL','SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='work_shifts' AND COLUMN_NAME='scheduled_end');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl=(SELECT IF(COUNT(*)=0,'ALTER TABLE work_shifts ADD COLUMN opening_cash DECIMAL(13,2) NOT NULL DEFAULT 0','SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='work_shifts' AND COLUMN_NAME='opening_cash');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl=(SELECT IF(COUNT(*)=0,'ALTER TABLE work_shifts ADD COLUMN closing_cash DECIMAL(13,2) NULL','SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='work_shifts' AND COLUMN_NAME='closing_cash');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl=(SELECT IF(COUNT(*)=0,'ALTER TABLE work_shifts ADD COLUMN handover_note VARCHAR(500) NULL','SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='work_shifts' AND COLUMN_NAME='handover_note');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

INSERT IGNORE INTO permissions(code,name,module_name) VALUES
 ('assets.manage','Quản lý cơ sở vật chất và tài sản','Cơ sở vật chất'),
 ('promotions.manage','Quản lý khuyến mãi','Khuyến mãi');
INSERT IGNORE INTO role_permissions(restaurant_id,role_id,permission_code)
SELECT t.id,r.id,p.code FROM restaurants t JOIN roles r ON r.code IN ('ADMIN','MANAGER')
JOIN permissions p ON p.code IN ('assets.manage','promotions.manage');

SET @ddl=(SELECT IF(COUNT(*)=0,'ALTER TABLE restaurant_assets ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE','SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='restaurant_assets' AND COLUMN_NAME='active');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS shift_schedules(
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  restaurant_id BIGINT NOT NULL,
  employee_id BIGINT NOT NULL,
  starts_at DATETIME NOT NULL,
  ends_at DATETIME NOT NULL,
  status ENUM('SCHEDULED','CANCELLED','COMPLETED') NOT NULL DEFAULT 'SCHEDULED',
  created_by BIGINT NOT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_shift_schedule_restaurant(restaurant_id,starts_at,status),
  CONSTRAINT fk_shift_schedule_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id),
  CONSTRAINT fk_shift_schedule_employee FOREIGN KEY(employee_id) REFERENCES employees(id),
  CONSTRAINT fk_shift_schedule_creator FOREIGN KEY(created_by) REFERENCES users(id)
);
