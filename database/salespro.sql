-- Full SalesPro install and sample data for a new/demo database, including schema through migration v13 (staff salary).
-- This is the only SQL file needed for a fresh clone. It DROPS existing SalesPro tables.
-- Run only on a new/empty database or when intentionally resetting all data.
CREATE DATABASE IF NOT EXISTS salespro CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE salespro;
SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS=0;
DROP TABLE IF EXISTS restaurant_areas,order_events,loyalty_transactions,reservations,refunds,order_cancellations,purchase_order_details,purchase_orders,suppliers,inventory_transactions,recipes,ingredients,payments,invoices,order_details,orders,dining_tables,products,categories,work_shifts,customers,employees,users,role_permissions,permissions,roles,app_settings,shift_schedules,promotions,restaurant_assets,restaurants;
SET FOREIGN_KEY_CHECKS=1;
CREATE TABLE roles(id BIGINT PRIMARY KEY AUTO_INCREMENT,code VARCHAR(24) NOT NULL UNIQUE,name VARCHAR(80) NOT NULL);
CREATE TABLE restaurants(id BIGINT PRIMARY KEY AUTO_INCREMENT,restaurant_code VARCHAR(40) NOT NULL UNIQUE,name VARCHAR(140) NOT NULL,business_type VARCHAR(40) NOT NULL DEFAULT 'RESTAURANT',phone VARCHAR(25),address VARCHAR(255),active BOOLEAN NOT NULL DEFAULT TRUE,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP);
CREATE TABLE restaurant_areas(id BIGINT PRIMARY KEY AUTO_INCREMENT,restaurant_id BIGINT NOT NULL,name VARCHAR(80) NOT NULL,area_type ENUM('ZONE','ROOM') NOT NULL DEFAULT 'ZONE',capacity INT NOT NULL DEFAULT 0,notes VARCHAR(255),active BOOLEAN NOT NULL DEFAULT TRUE,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,UNIQUE KEY uq_restaurant_area_name(restaurant_id,name),INDEX idx_restaurant_areas(restaurant_id,area_type,active),FOREIGN KEY(restaurant_id) REFERENCES restaurants(id));
CREATE TABLE restaurant_assets(id BIGINT PRIMARY KEY AUTO_INCREMENT,restaurant_id BIGINT NOT NULL,name VARCHAR(120) NOT NULL,asset_type VARCHAR(60) NOT NULL,location VARCHAR(120),status ENUM('ACTIVE','MAINTENANCE','RETIRED') NOT NULL DEFAULT 'ACTIVE',active BOOLEAN NOT NULL DEFAULT TRUE,notes VARCHAR(500),created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,INDEX idx_assets_tenant(restaurant_id,status),FOREIGN KEY(restaurant_id) REFERENCES restaurants(id));
CREATE TABLE promotions(id BIGINT PRIMARY KEY AUTO_INCREMENT,restaurant_id BIGINT NOT NULL,code VARCHAR(40) NOT NULL,name VARCHAR(120) NOT NULL,discount_percent DECIMAL(5,2) NOT NULL,minimum_order DECIMAL(13,2) NOT NULL DEFAULT 0,starts_at DATETIME NOT NULL,ends_at DATETIME NOT NULL,active BOOLEAN NOT NULL DEFAULT TRUE,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,UNIQUE KEY uq_promotion_tenant_code(restaurant_id,code),INDEX idx_promotion_active(restaurant_id,active,starts_at,ends_at),FOREIGN KEY(restaurant_id) REFERENCES restaurants(id));
CREATE TABLE permissions(code VARCHAR(50) PRIMARY KEY,name VARCHAR(100) NOT NULL,module_name VARCHAR(80) NOT NULL);
CREATE TABLE role_permissions(role_id BIGINT NOT NULL,permission_code VARCHAR(50) NOT NULL,PRIMARY KEY(role_id,permission_code),FOREIGN KEY(role_id) REFERENCES roles(id),FOREIGN KEY(permission_code) REFERENCES permissions(code));
CREATE TABLE employees(id BIGINT PRIMARY KEY AUTO_INCREMENT,full_name VARCHAR(120) NOT NULL,phone VARCHAR(25),position VARCHAR(80),salary DECIMAL(13,2) NOT NULL DEFAULT 0,active BOOLEAN NOT NULL DEFAULT TRUE,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP);
CREATE TABLE customers(id BIGINT PRIMARY KEY AUTO_INCREMENT,full_name VARCHAR(120) NOT NULL,phone VARCHAR(25),address VARCHAR(255),loyalty_points INT NOT NULL DEFAULT 0,active BOOLEAN NOT NULL DEFAULT TRUE,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,INDEX idx_customer_phone(phone),INDEX idx_customer_name(full_name));
CREATE TABLE categories(id BIGINT PRIMARY KEY AUTO_INCREMENT,name VARCHAR(80) NOT NULL UNIQUE,active BOOLEAN NOT NULL DEFAULT TRUE);
CREATE TABLE dining_tables(id BIGINT PRIMARY KEY AUTO_INCREMENT,table_code VARCHAR(32) NOT NULL UNIQUE,area VARCHAR(80) NOT NULL,status ENUM('FREE','SERVING','RESERVED') NOT NULL DEFAULT 'FREE',layout_x DECIMAL(8,2) NULL,layout_y DECIMAL(8,2) NULL,active BOOLEAN NOT NULL DEFAULT TRUE);
CREATE TABLE ingredients(id BIGINT PRIMARY KEY AUTO_INCREMENT,name VARCHAR(120) NOT NULL,unit VARCHAR(30) NOT NULL,quantity DECIMAL(13,3) NOT NULL DEFAULT 0,minimum_quantity DECIMAL(13,3) NOT NULL DEFAULT 0,expiry_date DATE NULL,unit_cost DECIMAL(13,2) NOT NULL DEFAULT 0,active BOOLEAN NOT NULL DEFAULT TRUE,INDEX idx_ingredient_name(name));
CREATE TABLE suppliers(id BIGINT PRIMARY KEY AUTO_INCREMENT,name VARCHAR(140) NOT NULL,phone VARCHAR(25),address VARCHAR(255),active BOOLEAN NOT NULL DEFAULT TRUE);
CREATE TABLE users(id BIGINT PRIMARY KEY AUTO_INCREMENT,employee_id BIGINT NULL,role_id BIGINT NOT NULL,restaurant_id BIGINT NULL,username VARCHAR(60) NOT NULL UNIQUE,password_hash VARCHAR(255) NOT NULL,full_name VARCHAR(120) NOT NULL,active BOOLEAN NOT NULL DEFAULT TRUE,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,INDEX idx_users_restaurant(restaurant_id,active),FOREIGN KEY(employee_id) REFERENCES employees(id),FOREIGN KEY(role_id) REFERENCES roles(id),FOREIGN KEY(restaurant_id) REFERENCES restaurants(id));
CREATE TABLE products(id BIGINT PRIMARY KEY AUTO_INCREMENT,category_id BIGINT NOT NULL,name VARCHAR(140) NOT NULL,description VARCHAR(500),image_path VARCHAR(500),price DECIMAL(13,2) NOT NULL,available BOOLEAN NOT NULL DEFAULT TRUE,active BOOLEAN NOT NULL DEFAULT TRUE,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,INDEX idx_product_name(name),FOREIGN KEY(category_id) REFERENCES categories(id));
CREATE TABLE reservations(id BIGINT PRIMARY KEY AUTO_INCREMENT,table_id BIGINT NOT NULL,customer_id BIGINT NULL,created_by BIGINT NOT NULL,guest_name VARCHAR(120) NOT NULL,phone VARCHAR(25) NOT NULL,party_size INT NOT NULL,reserved_at DATETIME NOT NULL,duration_minutes INT NOT NULL DEFAULT 120,note VARCHAR(255),status ENUM('BOOKED','SEATED','CANCELLED','COMPLETED') NOT NULL DEFAULT 'BOOKED',created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,INDEX idx_reservation_table_time(table_id,reserved_at,status),INDEX idx_reservation_customer(customer_id),FOREIGN KEY(table_id) REFERENCES dining_tables(id),FOREIGN KEY(customer_id) REFERENCES customers(id),FOREIGN KEY(created_by) REFERENCES users(id));
CREATE TABLE orders(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_code VARCHAR(48) NOT NULL UNIQUE,user_id BIGINT NOT NULL,customer_id BIGINT NULL,table_id BIGINT NULL,status ENUM('OPEN','PAID','CANCELLED','REFUNDED') NOT NULL DEFAULT 'OPEN',subtotal DECIMAL(13,2) NOT NULL,discount DECIMAL(13,2) NOT NULL DEFAULT 0,promotion_code VARCHAR(40) NULL,tax_amount DECIMAL(13,2) NOT NULL DEFAULT 0,total DECIMAL(13,2) NOT NULL,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,paid_at DATETIME NULL,completed_at DATETIME NULL,INDEX idx_order_paid(paid_at,status),INDEX idx_order_code(order_code),FOREIGN KEY(user_id) REFERENCES users(id),FOREIGN KEY(customer_id) REFERENCES customers(id),FOREIGN KEY(table_id) REFERENCES dining_tables(id));
CREATE TABLE order_events(id BIGINT PRIMARY KEY AUTO_INCREMENT,restaurant_id BIGINT NOT NULL,order_id BIGINT NOT NULL,related_order_id BIGINT NULL,user_id BIGINT NOT NULL,event_type VARCHAR(40) NOT NULL,details VARCHAR(500),created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,INDEX idx_order_event_tenant(restaurant_id,order_id,created_at),FOREIGN KEY(restaurant_id) REFERENCES restaurants(id),FOREIGN KEY(order_id) REFERENCES orders(id),FOREIGN KEY(related_order_id) REFERENCES orders(id),FOREIGN KEY(user_id) REFERENCES users(id));
CREATE TABLE order_details(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_id BIGINT NOT NULL,product_id BIGINT NOT NULL,quantity INT NOT NULL,unit_price DECIMAL(13,2) NOT NULL,note VARCHAR(255),kitchen_status ENUM('WAITING','PREPARING','READY','SERVED') NOT NULL DEFAULT 'WAITING',FOREIGN KEY(order_id) REFERENCES orders(id),FOREIGN KEY(product_id) REFERENCES products(id));
CREATE TABLE invoices(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_id BIGINT NOT NULL UNIQUE,invoice_code VARCHAR(48) NOT NULL UNIQUE,issued_at DATETIME NOT NULL,FOREIGN KEY(order_id) REFERENCES orders(id));
CREATE TABLE payments(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_id BIGINT NOT NULL,user_id BIGINT NULL,method ENUM('CASH','TRANSFER') NOT NULL,amount DECIMAL(13,2) NOT NULL,status ENUM('PAID','REFUNDED') NOT NULL,paid_at DATETIME NOT NULL,FOREIGN KEY(order_id) REFERENCES orders(id),FOREIGN KEY(user_id) REFERENCES users(id));
CREATE TABLE refunds(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_id BIGINT NOT NULL UNIQUE,user_id BIGINT NOT NULL,amount DECIMAL(13,2) NOT NULL,reason VARCHAR(255) NOT NULL,refunded_at DATETIME NOT NULL,FOREIGN KEY(order_id) REFERENCES orders(id),FOREIGN KEY(user_id) REFERENCES users(id));
CREATE TABLE order_cancellations(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_id BIGINT NOT NULL UNIQUE,user_id BIGINT NOT NULL,reason VARCHAR(255) NOT NULL,cancelled_at DATETIME NOT NULL,FOREIGN KEY(order_id) REFERENCES orders(id),FOREIGN KEY(user_id) REFERENCES users(id));
CREATE TABLE recipes(id BIGINT PRIMARY KEY AUTO_INCREMENT,product_id BIGINT NOT NULL,ingredient_id BIGINT NOT NULL,quantity DECIMAL(13,3) NOT NULL,UNIQUE KEY uq_recipe(product_id,ingredient_id),FOREIGN KEY(product_id) REFERENCES products(id),FOREIGN KEY(ingredient_id) REFERENCES ingredients(id));
CREATE TABLE inventory_transactions(id BIGINT PRIMARY KEY AUTO_INCREMENT,ingredient_id BIGINT NOT NULL,kind ENUM('IN','OUT','ADJUST') NOT NULL,quantity DECIMAL(13,3) NOT NULL,reference_type VARCHAR(30),reference_id BIGINT NULL,user_id BIGINT NOT NULL,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,INDEX idx_inventory_date(created_at),FOREIGN KEY(ingredient_id) REFERENCES ingredients(id),FOREIGN KEY(user_id) REFERENCES users(id));
CREATE TABLE purchase_orders(id BIGINT PRIMARY KEY AUTO_INCREMENT,supplier_id BIGINT NOT NULL,user_id BIGINT NOT NULL,status ENUM('DRAFT','RECEIVED','CANCELLED') NOT NULL DEFAULT 'DRAFT',created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,FOREIGN KEY(supplier_id) REFERENCES suppliers(id),FOREIGN KEY(user_id) REFERENCES users(id));
CREATE TABLE purchase_order_details(id BIGINT PRIMARY KEY AUTO_INCREMENT,purchase_order_id BIGINT NOT NULL,ingredient_id BIGINT NOT NULL,quantity DECIMAL(13,3) NOT NULL,unit_cost DECIMAL(13,2) NOT NULL,FOREIGN KEY(purchase_order_id) REFERENCES purchase_orders(id),FOREIGN KEY(ingredient_id) REFERENCES ingredients(id));
CREATE TABLE work_shifts(id BIGINT PRIMARY KEY AUTO_INCREMENT,employee_id BIGINT NOT NULL,scheduled_start DATETIME NULL,scheduled_end DATETIME NULL,started_at DATETIME NOT NULL,ended_at DATETIME NULL,opening_cash DECIMAL(13,2) NOT NULL DEFAULT 0,closing_cash DECIMAL(13,2) NULL,handover_note VARCHAR(500),status ENUM('OPEN','CLOSED') NOT NULL DEFAULT 'OPEN',INDEX idx_shift_schedule(employee_id,scheduled_start,status),FOREIGN KEY(employee_id) REFERENCES employees(id));
CREATE TABLE shift_schedules(id BIGINT PRIMARY KEY AUTO_INCREMENT,restaurant_id BIGINT NOT NULL,employee_id BIGINT NOT NULL,starts_at DATETIME NOT NULL,ends_at DATETIME NOT NULL,status ENUM('SCHEDULED','CANCELLED','COMPLETED') NOT NULL DEFAULT 'SCHEDULED',created_by BIGINT NOT NULL,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,INDEX idx_shift_schedule_restaurant(restaurant_id,starts_at,status),FOREIGN KEY(restaurant_id) REFERENCES restaurants(id),FOREIGN KEY(employee_id) REFERENCES employees(id),FOREIGN KEY(created_by) REFERENCES users(id));
CREATE TABLE loyalty_transactions(id BIGINT PRIMARY KEY AUTO_INCREMENT,customer_id BIGINT NOT NULL,order_id BIGINT NULL,points INT NOT NULL,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,FOREIGN KEY(customer_id) REFERENCES customers(id),FOREIGN KEY(order_id) REFERENCES orders(id));
CREATE TABLE app_settings(setting_key VARCHAR(80) PRIMARY KEY,setting_value VARCHAR(255) NOT NULL,updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP);
INSERT INTO app_settings(setting_key,setting_value) VALUES('tax_percent','0');

INSERT INTO roles(code,name) VALUES('SUPER_ADMIN','Quản trị toàn hệ thống'),('ADMIN','Quản trị nhà hàng'),('MANAGER','Quản lý'),('STAFF','Nhân viên');
INSERT INTO restaurants(restaurant_code,name,business_type) VALUES('SALESPRO-DEFAULT','SalesPro - Nhà hàng mặc định','RESTAURANT');
INSERT INTO restaurant_assets(restaurant_id,name,asset_type,location,status,notes) SELECT id,'Máy pha cà phê','Thiết bị','Quầy bar','ACTIVE','Dữ liệu mẫu' FROM restaurants WHERE restaurant_code='SALESPRO-DEFAULT';
INSERT INTO promotions(restaurant_id,code,name,discount_percent,minimum_order,starts_at,ends_at,active) SELECT id,'SALESPRO10','Ưu đãi khai trương',10,100000,NOW(),DATE_ADD(NOW(),INTERVAL 1 YEAR),TRUE FROM restaurants WHERE restaurant_code='SALESPRO-DEFAULT';
-- Restaurant ownership is indexed on every operational table. New rows default
-- to the initial tenant for backward-compatible bootstrap; tenant-aware services
-- must pass the authenticated tenant id explicitly.
ALTER TABLE employees ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_employees_restaurant(restaurant_id,active);
ALTER TABLE customers ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_customers_restaurant(restaurant_id,active);
ALTER TABLE categories ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_categories_restaurant(restaurant_id,active);
ALTER TABLE dining_tables ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_tables_restaurant(restaurant_id,active);
ALTER TABLE ingredients ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_ingredients_restaurant(restaurant_id,active);
ALTER TABLE ingredients ADD INDEX idx_ingredients_expiry(restaurant_id,expiry_date,active);
ALTER TABLE suppliers ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_suppliers_restaurant(restaurant_id,active);
ALTER TABLE products ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_products_restaurant(restaurant_id,active);
ALTER TABLE reservations ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_reservations_restaurant(restaurant_id,reserved_at);
ALTER TABLE orders ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_orders_restaurant(restaurant_id,paid_at,status);
ALTER TABLE order_details ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_order_details_restaurant(restaurant_id,order_id);
ALTER TABLE invoices ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_invoices_restaurant(restaurant_id,issued_at);
ALTER TABLE payments ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_payments_restaurant(restaurant_id,paid_at);
ALTER TABLE refunds ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_refunds_restaurant(restaurant_id,refunded_at);
ALTER TABLE order_cancellations ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_cancellations_restaurant(restaurant_id,cancelled_at);
ALTER TABLE recipes ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_recipes_restaurant(restaurant_id,product_id);
ALTER TABLE inventory_transactions ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_inventory_restaurant(restaurant_id,created_at);
ALTER TABLE purchase_orders ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_purchase_orders_restaurant(restaurant_id,created_at);
ALTER TABLE purchase_order_details ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_purchase_details_restaurant(restaurant_id,purchase_order_id);
ALTER TABLE work_shifts ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_shifts_restaurant(restaurant_id,employee_id);
ALTER TABLE loyalty_transactions ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1, ADD INDEX idx_loyalty_restaurant(restaurant_id,customer_id);
ALTER TABLE app_settings ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1;
ALTER TABLE app_settings DROP PRIMARY KEY, ADD PRIMARY KEY(restaurant_id,setting_key);
INSERT INTO app_settings(restaurant_id,setting_key,setting_value) SELECT id,'payment_methods','CASH,TRANSFER' FROM restaurants WHERE restaurant_code='SALESPRO-DEFAULT' ON DUPLICATE KEY UPDATE setting_value=VALUES(setting_value);
ALTER TABLE categories DROP INDEX name, ADD UNIQUE KEY uq_category_tenant_name(restaurant_id,name);
ALTER TABLE dining_tables DROP INDEX table_code, ADD UNIQUE KEY uq_table_tenant_code(restaurant_id,table_code);
ALTER TABLE employees ADD CONSTRAINT fk_employees_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE customers ADD CONSTRAINT fk_customers_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE categories ADD CONSTRAINT fk_categories_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE dining_tables ADD CONSTRAINT fk_tables_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE ingredients ADD CONSTRAINT fk_ingredients_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE suppliers ADD CONSTRAINT fk_suppliers_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE products ADD CONSTRAINT fk_products_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE reservations ADD CONSTRAINT fk_reservations_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE orders ADD CONSTRAINT fk_orders_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE order_details ADD CONSTRAINT fk_order_details_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE invoices ADD CONSTRAINT fk_invoices_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE payments ADD CONSTRAINT fk_payments_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE refunds ADD CONSTRAINT fk_refunds_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE order_cancellations ADD CONSTRAINT fk_cancellations_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE recipes ADD CONSTRAINT fk_recipes_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE inventory_transactions ADD CONSTRAINT fk_inventory_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE purchase_orders ADD CONSTRAINT fk_purchase_orders_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE purchase_order_details ADD CONSTRAINT fk_purchase_details_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE work_shifts ADD CONSTRAINT fk_shifts_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE loyalty_transactions ADD CONSTRAINT fk_loyalty_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE app_settings ADD CONSTRAINT fk_settings_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
ALTER TABLE role_permissions ADD COLUMN restaurant_id BIGINT NOT NULL DEFAULT 1;
ALTER TABLE role_permissions ADD INDEX idx_role_permissions_role(role_id);
ALTER TABLE role_permissions DROP PRIMARY KEY, ADD PRIMARY KEY(restaurant_id,role_id,permission_code);
ALTER TABLE role_permissions ADD CONSTRAINT fk_role_permissions_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id);
INSERT INTO permissions(code,name,module_name) VALUES
('dashboard.view','Xem tổng quan','Tổng quan'),('pos.use','Sử dụng quầy bán hàng','Bán hàng'),('discount.apply','Áp dụng giảm giá','Bán hàng'),
('orders.view','Xem đơn đang mở','Đơn hàng'),('orders.cancel','Hủy đơn chờ','Đơn hàng'),('orders.transfer','Chuyển/gộp bàn','Đơn hàng'),
('reservations.manage','Quản lý đặt bàn','Đặt bàn'),('menu.manage','Quản lý thực đơn','Thực đơn'),('tables.manage','Quản lý bàn ăn','Bàn ăn'),
('inventory.manage','Quản lý kho','Kho'),('recipes.manage','Quản lý định mức món','Kho'),('customers.manage','Quản lý khách hàng','Khách hàng'),
('employees.manage','Quản lý nhân viên','Nhân sự'),('accounts.manage','Quản lý tài khoản','Nhân sự'),('suppliers.manage','Quản lý nhà cung cấp','Nhập hàng'),
('purchases.manage','Lập phiếu nhập hàng','Nhập hàng'),('reports.view','Xem báo cáo','Báo cáo'),('settings.manage','Thay đổi cài đặt','Cài đặt'),
('shifts.manage','Quản lý ca làm','Nhân sự'),('invoices.view','Xem hóa đơn','Hóa đơn'),('refunds.manage','Hoàn tiền','Hóa đơn'),('restaurants.manage','Quản lý nhà hàng','Nền tảng');
INSERT IGNORE INTO permissions(code,name,module_name) VALUES('assets.manage','Manage facilities and assets','Facilities'),('promotions.manage','Manage promotions','Promotions');
INSERT INTO role_permissions(restaurant_id,role_id,permission_code)
SELECT t.id,r.id,p.code FROM restaurants t CROSS JOIN roles r CROSS JOIN permissions p
WHERE (r.code='ADMIN' AND p.code<>'restaurants.manage')
   OR (r.code='MANAGER' AND p.code NOT IN ('accounts.manage','settings.manage'))
   OR (r.code='STAFF' AND p.code IN ('dashboard.view','pos.use','orders.view','orders.transfer','reservations.manage','shifts.manage','invoices.view'))
   OR (r.code='SUPER_ADMIN' AND p.code='restaurants.manage');
INSERT IGNORE INTO role_permissions(restaurant_id,role_id,permission_code) SELECT t.id,r.id,p.code FROM restaurants t JOIN roles r ON r.code IN ('ADMIN','MANAGER') JOIN permissions p ON p.code IN ('assets.manage','promotions.manage');
-- Demo accounts: admin/admin123 and staff/staff123. Replace hashes before production use.
INSERT INTO employees(full_name,phone,position) VALUES('Nguyễn Minh Anh','0901000001','Quản lý'),('Trần Gia Huy','0901000002','Nhân viên');
INSERT INTO users(employee_id,role_id,restaurant_id,username,password_hash,full_name)
SELECT e.id,r.id,t.id,'admin','pbkdf2$210000$+fwdILKcG34ZEtNa+lpuiA==$OKDmQWrI4arn8HfAOuYF2S8S1VhWDyAud+fDnd1IZX0=',e.full_name
FROM employees e JOIN roles r ON r.code='ADMIN' CROSS JOIN restaurants t WHERE e.full_name='Nguyễn Minh Anh' AND t.restaurant_code='SALESPRO-DEFAULT';
INSERT INTO users(employee_id,role_id,restaurant_id,username,password_hash,full_name)
SELECT e.id,r.id,t.id,'staff','pbkdf2$210000$u8dKapT7Hqfp4bEXGi1stw==$Cv/zBC27t976NxaWEsglR8D5r4tgNrwDFB9OgzF062k=',e.full_name
FROM employees e JOIN roles r ON r.code='STAFF' CROSS JOIN restaurants t WHERE e.full_name='Trần Gia Huy' AND t.restaurant_code='SALESPRO-DEFAULT';
INSERT INTO users(employee_id,role_id,restaurant_id,username,password_hash,full_name)
SELECT NULL,r.id,NULL,'superadmin','pbkdf2$210000$OmpjsW2c8deLR67tgeUIjQ==$1lLXCzzIrmv93qafsbRWCvCUbUYAGQxaXU2+k6RmfLs=','SalesPro Super Admin'
FROM roles r WHERE r.code='SUPER_ADMIN';
INSERT INTO categories(name) VALUES('Cà phê'),('Trà & đá xay'),('Đồ ăn nhẹ');
INSERT INTO products(category_id,name,description,price) VALUES(1,'Cà phê sữa đá','Cà phê phin với sữa đặc',35000),(1,'Bạc xỉu','Sữa tươi và cà phê',39000),(2,'Trà đào cam sả','Trà trái cây',45000),(2,'Matcha latte','Matcha Nhật',49000),(3,'Bánh croissant','Bánh bơ nướng',32000);
INSERT INTO ingredients(name,unit,quantity,minimum_quantity,unit_cost) VALUES('Cà phê hạt','g',1800,500,0.45),('Sữa đặc','ml',1200,300,0.08),('Sữa tươi','ml',2400,500,0.035),('Trà đào','g',500,100,0.22),('Bánh croissant','cái',24,5,18000);
UPDATE ingredients SET expiry_date=DATE_ADD(CURDATE(),INTERVAL 7 DAY) WHERE restaurant_id=1 AND id=2;
UPDATE ingredients SET expiry_date=DATE_ADD(CURDATE(),INTERVAL 45 DAY) WHERE restaurant_id=1 AND id=1;
INSERT INTO recipes(product_id,ingredient_id,quantity) VALUES(1,1,18),(1,2,25),(2,1,10),(2,3,120),(3,4,12),(5,5,1);
INSERT INTO dining_tables(table_code,area,status) VALUES('A01','Tầng 1','FREE'),('A02','Tầng 1','FREE'),('A03','Tầng 1','FREE'),('B01','Sân vườn','FREE');
INSERT INTO restaurant_areas(restaurant_id,name,area_type,capacity) SELECT DISTINCT restaurant_id,area,'ZONE',0 FROM dining_tables WHERE active=TRUE;
INSERT INTO customers(full_name,phone,address,loyalty_points) VALUES('Lê Thu Hà','0912345678','Quận 1, TP.HCM',120),('Phạm Quốc Bảo','0987654321','Bình Thạnh, TP.HCM',60);
INSERT INTO suppliers(name,phone) VALUES('Nhà cung cấp nguyên liệu An Phú','0281234567');
INSERT INTO reservations(table_id,customer_id,created_by,guest_name,phone,party_size,reserved_at,duration_minutes,note) VALUES(1,1,1,'Lê Thu Hà','0912345678',4,DATE_ADD(NOW(),INTERVAL 1 DAY),120,'Bàn trong khu vực yên tĩnh');
-- Small transaction history for the dashboard and report demo.
INSERT INTO orders(id,order_code,user_id,customer_id,table_id,status,subtotal,discount,total,created_at,paid_at,completed_at) VALUES
(1,'SP-DEMO-001',1,1,NULL,'PAID',115000,0,115000,DATE_SUB(NOW(),INTERVAL 5 DAY),DATE_SUB(NOW(),INTERVAL 5 DAY),DATE_SUB(NOW(),INTERVAL 5 DAY)),
(2,'SP-DEMO-002',2,2,NULL,'PAID',106000,0,106000,DATE_SUB(NOW(),INTERVAL 1 DAY),DATE_SUB(NOW(),INTERVAL 1 DAY),DATE_SUB(NOW(),INTERVAL 1 DAY)),
(3,'SP-DEMO-003',1,1,NULL,'PAID',80000,0,80000,NOW(),NOW(),NOW());
INSERT INTO order_details(order_id,product_id,quantity,unit_price) VALUES(1,1,2,35000),(1,3,1,45000),(2,2,1,39000),(2,5,1,32000),(2,1,1,35000),(3,3,1,45000),(3,5,1,35000);
INSERT INTO payments(order_id,method,amount,status,paid_at) VALUES(1,'CASH',115000,'PAID',DATE_SUB(NOW(),INTERVAL 5 DAY)),(2,'TRANSFER',106000,'PAID',DATE_SUB(NOW(),INTERVAL 1 DAY)),(3,'CASH',80000,'PAID',NOW());
INSERT INTO invoices(order_id,invoice_code,issued_at) VALUES(1,'HD-DEMO-001',DATE_SUB(NOW(),INTERVAL 5 DAY)),(2,'HD-DEMO-002',DATE_SUB(NOW(),INTERVAL 1 DAY)),(3,'HD-DEMO-003',NOW());

-- Keep paid historical/demo orders closed; new saved orders remain open until completion.
UPDATE orders
SET completed_at = COALESCE(paid_at, created_at)
WHERE status IN ('PAID', 'REFUNDED')
  AND completed_at IS NULL;
