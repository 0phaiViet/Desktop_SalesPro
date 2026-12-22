-- Multi-tenant foundation. Keeps existing business data and assigns it to the
-- default restaurant. Run after v1 and v2. This migration is safe to rerun.
USE salespro;

CREATE TABLE IF NOT EXISTS restaurants (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  restaurant_code VARCHAR(40) NOT NULL UNIQUE,
  name VARCHAR(140) NOT NULL,
  business_type VARCHAR(40) NOT NULL DEFAULT 'RESTAURANT',
  phone VARCHAR(25),
  address VARCHAR(255),
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT IGNORE INTO restaurants(restaurant_code,name,business_type)
VALUES('SALESPRO-DEFAULT','SalesPro - Nhà hàng mặc định','RESTAURANT');

SET @has_col=(SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='users' AND COLUMN_NAME='restaurant_id');
SET @ddl=IF(@has_col=0,'ALTER TABLE users ADD COLUMN restaurant_id BIGINT NULL', 'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
UPDATE users SET restaurant_id=(SELECT id FROM restaurants WHERE restaurant_code='SALESPRO-DEFAULT')
WHERE restaurant_id IS NULL;

-- Existing ADMIN accounts continue as restaurant administrators. SUPER_ADMIN
-- accounts are provisioned explicitly by a platform operator in the next step.
INSERT IGNORE INTO roles(code,name) VALUES('SUPER_ADMIN','Quản trị toàn hệ thống');
INSERT IGNORE INTO permissions(code,name,module_name) VALUES('restaurants.manage','Quản lý nhà hàng','Nền tảng');
INSERT IGNORE INTO role_permissions(role_id,permission_code)
SELECT r.id,'restaurants.manage' FROM roles r WHERE r.code='SUPER_ADMIN';

INSERT INTO users(employee_id,role_id,restaurant_id,username,password_hash,full_name)
SELECT NULL,r.id,NULL,'superadmin','pbkdf2$210000$OmpjsW2c8deLR67tgeUIjQ==$1lLXCzzIrmv93qafsbRWCvCUbUYAGQxaXU2+k6RmfLs=','SalesPro Super Admin'
FROM roles r WHERE r.code='SUPER_ADMIN'
  AND NOT EXISTS(SELECT 1 FROM users WHERE username='superadmin');

SET @fk_exists=(SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS
  WHERE CONSTRAINT_SCHEMA=DATABASE() AND TABLE_NAME='users' AND CONSTRAINT_NAME='fk_users_restaurant');
SET @ddl=IF(@fk_exists=0,'ALTER TABLE users ADD CONSTRAINT fk_users_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id)', 'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @has_idx=(SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='users' AND INDEX_NAME='idx_users_restaurant');
SET @ddl=IF(@has_idx=0,'CREATE INDEX idx_users_restaurant ON users(restaurant_id,active)', 'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

