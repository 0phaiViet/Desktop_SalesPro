-- Full SalesPro install and sample data for a new/demo database.
-- This is the only SQL file needed for a fresh clone. It DROPS existing SalesPro tables.
-- Run only on a new/empty database or when intentionally resetting all data.
CREATE DATABASE IF NOT EXISTS salespro CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE salespro;
SET FOREIGN_KEY_CHECKS=0;
DROP TABLE IF EXISTS loyalty_transactions,reservations,refunds,order_cancellations,purchase_order_details,purchase_orders,suppliers,inventory_transactions,recipes,ingredients,payments,invoices,order_details,orders,dining_tables,products,categories,work_shifts,customers,employees,users,role_permissions,permissions,roles,app_settings;
SET FOREIGN_KEY_CHECKS=1;
CREATE TABLE roles(id BIGINT PRIMARY KEY AUTO_INCREMENT,code VARCHAR(24) NOT NULL UNIQUE,name VARCHAR(80) NOT NULL);
CREATE TABLE permissions(code VARCHAR(50) PRIMARY KEY,name VARCHAR(100) NOT NULL,module_name VARCHAR(80) NOT NULL);
CREATE TABLE role_permissions(role_id BIGINT NOT NULL,permission_code VARCHAR(50) NOT NULL,PRIMARY KEY(role_id,permission_code),FOREIGN KEY(role_id) REFERENCES roles(id),FOREIGN KEY(permission_code) REFERENCES permissions(code));
CREATE TABLE employees(id BIGINT PRIMARY KEY AUTO_INCREMENT,full_name VARCHAR(120) NOT NULL,phone VARCHAR(25),position VARCHAR(80),active BOOLEAN NOT NULL DEFAULT TRUE,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP);
CREATE TABLE customers(id BIGINT PRIMARY KEY AUTO_INCREMENT,full_name VARCHAR(120) NOT NULL,phone VARCHAR(25),address VARCHAR(255),loyalty_points INT NOT NULL DEFAULT 0,active BOOLEAN NOT NULL DEFAULT TRUE,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,INDEX idx_customer_phone(phone),INDEX idx_customer_name(full_name));
CREATE TABLE categories(id BIGINT PRIMARY KEY AUTO_INCREMENT,name VARCHAR(80) NOT NULL UNIQUE,active BOOLEAN NOT NULL DEFAULT TRUE);
CREATE TABLE dining_tables(id BIGINT PRIMARY KEY AUTO_INCREMENT,table_code VARCHAR(32) NOT NULL UNIQUE,area VARCHAR(80) NOT NULL,status ENUM('FREE','SERVING','RESERVED') NOT NULL DEFAULT 'FREE',active BOOLEAN NOT NULL DEFAULT TRUE);
CREATE TABLE ingredients(id BIGINT PRIMARY KEY AUTO_INCREMENT,name VARCHAR(120) NOT NULL,unit VARCHAR(30) NOT NULL,quantity DECIMAL(13,3) NOT NULL DEFAULT 0,minimum_quantity DECIMAL(13,3) NOT NULL DEFAULT 0,unit_cost DECIMAL(13,2) NOT NULL DEFAULT 0,active BOOLEAN NOT NULL DEFAULT TRUE,INDEX idx_ingredient_name(name));
CREATE TABLE suppliers(id BIGINT PRIMARY KEY AUTO_INCREMENT,name VARCHAR(140) NOT NULL,phone VARCHAR(25),address VARCHAR(255),active BOOLEAN NOT NULL DEFAULT TRUE);
CREATE TABLE users(id BIGINT PRIMARY KEY AUTO_INCREMENT,employee_id BIGINT NULL,role_id BIGINT NOT NULL,username VARCHAR(60) NOT NULL UNIQUE,password_hash VARCHAR(255) NOT NULL,full_name VARCHAR(120) NOT NULL,active BOOLEAN NOT NULL DEFAULT TRUE,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,FOREIGN KEY(employee_id) REFERENCES employees(id),FOREIGN KEY(role_id) REFERENCES roles(id));
CREATE TABLE products(id BIGINT PRIMARY KEY AUTO_INCREMENT,category_id BIGINT NOT NULL,name VARCHAR(140) NOT NULL,description VARCHAR(500),image_path VARCHAR(500),price DECIMAL(13,2) NOT NULL,available BOOLEAN NOT NULL DEFAULT TRUE,active BOOLEAN NOT NULL DEFAULT TRUE,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,INDEX idx_product_name(name),FOREIGN KEY(category_id) REFERENCES categories(id));
CREATE TABLE reservations(id BIGINT PRIMARY KEY AUTO_INCREMENT,table_id BIGINT NOT NULL,customer_id BIGINT NULL,created_by BIGINT NOT NULL,guest_name VARCHAR(120) NOT NULL,phone VARCHAR(25) NOT NULL,party_size INT NOT NULL,reserved_at DATETIME NOT NULL,duration_minutes INT NOT NULL DEFAULT 120,note VARCHAR(255),status ENUM('BOOKED','SEATED','CANCELLED','COMPLETED') NOT NULL DEFAULT 'BOOKED',created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,INDEX idx_reservation_table_time(table_id,reserved_at,status),INDEX idx_reservation_customer(customer_id),FOREIGN KEY(table_id) REFERENCES dining_tables(id),FOREIGN KEY(customer_id) REFERENCES customers(id),FOREIGN KEY(created_by) REFERENCES users(id));
CREATE TABLE orders(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_code VARCHAR(48) NOT NULL UNIQUE,user_id BIGINT NOT NULL,customer_id BIGINT NULL,table_id BIGINT NULL,status ENUM('OPEN','PAID','CANCELLED','REFUNDED') NOT NULL DEFAULT 'OPEN',subtotal DECIMAL(13,2) NOT NULL,discount DECIMAL(13,2) NOT NULL DEFAULT 0,tax_amount DECIMAL(13,2) NOT NULL DEFAULT 0,total DECIMAL(13,2) NOT NULL,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,paid_at DATETIME NULL,INDEX idx_order_paid(paid_at,status),INDEX idx_order_code(order_code),FOREIGN KEY(user_id) REFERENCES users(id),FOREIGN KEY(customer_id) REFERENCES customers(id),FOREIGN KEY(table_id) REFERENCES dining_tables(id));
CREATE TABLE order_details(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_id BIGINT NOT NULL,product_id BIGINT NOT NULL,quantity INT NOT NULL,unit_price DECIMAL(13,2) NOT NULL,note VARCHAR(255),FOREIGN KEY(order_id) REFERENCES orders(id),FOREIGN KEY(product_id) REFERENCES products(id));
CREATE TABLE invoices(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_id BIGINT NOT NULL UNIQUE,invoice_code VARCHAR(48) NOT NULL UNIQUE,issued_at DATETIME NOT NULL,FOREIGN KEY(order_id) REFERENCES orders(id));
CREATE TABLE payments(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_id BIGINT NOT NULL,method ENUM('CASH','TRANSFER') NOT NULL,amount DECIMAL(13,2) NOT NULL,status ENUM('PAID','REFUNDED') NOT NULL,paid_at DATETIME NOT NULL,FOREIGN KEY(order_id) REFERENCES orders(id));
CREATE TABLE refunds(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_id BIGINT NOT NULL UNIQUE,user_id BIGINT NOT NULL,amount DECIMAL(13,2) NOT NULL,reason VARCHAR(255) NOT NULL,refunded_at DATETIME NOT NULL,FOREIGN KEY(order_id) REFERENCES orders(id),FOREIGN KEY(user_id) REFERENCES users(id));
CREATE TABLE order_cancellations(id BIGINT PRIMARY KEY AUTO_INCREMENT,order_id BIGINT NOT NULL UNIQUE,user_id BIGINT NOT NULL,reason VARCHAR(255) NOT NULL,cancelled_at DATETIME NOT NULL,FOREIGN KEY(order_id) REFERENCES orders(id),FOREIGN KEY(user_id) REFERENCES users(id));
CREATE TABLE recipes(id BIGINT PRIMARY KEY AUTO_INCREMENT,product_id BIGINT NOT NULL,ingredient_id BIGINT NOT NULL,quantity DECIMAL(13,3) NOT NULL,UNIQUE KEY uq_recipe(product_id,ingredient_id),FOREIGN KEY(product_id) REFERENCES products(id),FOREIGN KEY(ingredient_id) REFERENCES ingredients(id));
CREATE TABLE inventory_transactions(id BIGINT PRIMARY KEY AUTO_INCREMENT,ingredient_id BIGINT NOT NULL,kind ENUM('IN','OUT','ADJUST') NOT NULL,quantity DECIMAL(13,3) NOT NULL,reference_type VARCHAR(30),reference_id BIGINT NULL,user_id BIGINT NOT NULL,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,INDEX idx_inventory_date(created_at),FOREIGN KEY(ingredient_id) REFERENCES ingredients(id),FOREIGN KEY(user_id) REFERENCES users(id));
CREATE TABLE purchase_orders(id BIGINT PRIMARY KEY AUTO_INCREMENT,supplier_id BIGINT NOT NULL,user_id BIGINT NOT NULL,status ENUM('DRAFT','RECEIVED','CANCELLED') NOT NULL DEFAULT 'DRAFT',created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,FOREIGN KEY(supplier_id) REFERENCES suppliers(id),FOREIGN KEY(user_id) REFERENCES users(id));
CREATE TABLE purchase_order_details(id BIGINT PRIMARY KEY AUTO_INCREMENT,purchase_order_id BIGINT NOT NULL,ingredient_id BIGINT NOT NULL,quantity DECIMAL(13,3) NOT NULL,unit_cost DECIMAL(13,2) NOT NULL,FOREIGN KEY(purchase_order_id) REFERENCES purchase_orders(id),FOREIGN KEY(ingredient_id) REFERENCES ingredients(id));
CREATE TABLE work_shifts(id BIGINT PRIMARY KEY AUTO_INCREMENT,employee_id BIGINT NOT NULL,started_at DATETIME NOT NULL,ended_at DATETIME NULL,status ENUM('OPEN','CLOSED') NOT NULL DEFAULT 'OPEN',FOREIGN KEY(employee_id) REFERENCES employees(id));
CREATE TABLE loyalty_transactions(id BIGINT PRIMARY KEY AUTO_INCREMENT,customer_id BIGINT NOT NULL,order_id BIGINT NULL,points INT NOT NULL,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,FOREIGN KEY(customer_id) REFERENCES customers(id),FOREIGN KEY(order_id) REFERENCES orders(id));
CREATE TABLE app_settings(setting_key VARCHAR(80) PRIMARY KEY,setting_value VARCHAR(255) NOT NULL,updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP);
INSERT INTO app_settings(setting_key,setting_value) VALUES('tax_percent','0');

INSERT INTO roles(code,name) VALUES('ADMIN','Quản trị viên'),('MANAGER','Quản lý'),('STAFF','Nhân viên');
INSERT INTO permissions(code,name,module_name) VALUES
('dashboard.view','Xem tổng quan','Tổng quan'),('pos.use','Sử dụng quầy bán hàng','Bán hàng'),('discount.apply','Áp dụng giảm giá','Bán hàng'),
('orders.view','Xem đơn đang mở','Đơn hàng'),('orders.cancel','Hủy đơn chờ','Đơn hàng'),('orders.transfer','Chuyển/gộp bàn','Đơn hàng'),
('reservations.manage','Quản lý đặt bàn','Đặt bàn'),('menu.manage','Quản lý thực đơn','Thực đơn'),('tables.manage','Quản lý bàn ăn','Bàn ăn'),
('inventory.manage','Quản lý kho','Kho'),('recipes.manage','Quản lý định mức món','Kho'),('customers.manage','Quản lý khách hàng','Khách hàng'),
('employees.manage','Quản lý nhân viên','Nhân sự'),('accounts.manage','Quản lý tài khoản','Nhân sự'),('suppliers.manage','Quản lý nhà cung cấp','Nhập hàng'),
('purchases.manage','Lập phiếu nhập hàng','Nhập hàng'),('reports.view','Xem báo cáo','Báo cáo'),('settings.manage','Thay đổi cài đặt','Cài đặt'),
('shifts.manage','Quản lý ca làm','Nhân sự'),('invoices.view','Xem hóa đơn','Hóa đơn'),('refunds.manage','Hoàn tiền','Hóa đơn');
INSERT INTO role_permissions(role_id,permission_code)
SELECT r.id,p.code FROM roles r CROSS JOIN permissions p
WHERE r.code='ADMIN'
   OR (r.code='MANAGER' AND p.code NOT IN ('accounts.manage','settings.manage'))
   OR (r.code='STAFF' AND p.code IN ('dashboard.view','pos.use','orders.view','orders.transfer','reservations.manage','shifts.manage','invoices.view'));
-- Demo accounts: admin/admin123 and staff/staff123. Replace hashes before production use.
INSERT INTO employees(full_name,phone,position) VALUES('Nguyễn Minh Anh','0901000001','Quản lý'),('Trần Gia Huy','0901000002','Nhân viên');
INSERT INTO users(employee_id,role_id,username,password_hash,full_name)
SELECT e.id,r.id,'admin','pbkdf2$210000$eI+uyL6eR64uqbiEuUq9nw==$kJ1tX9Ek8fHhXBjFRWwX+6oAQC6LoE8EQVAqFZWc38U=',e.full_name
FROM employees e JOIN roles r ON r.code='ADMIN' WHERE e.full_name='Nguyễn Minh Anh';
INSERT INTO users(employee_id,role_id,username,password_hash,full_name)
SELECT e.id,r.id,'staff','pbkdf2$210000$u8dKapT7Hqfp4bEXGi1stw==$Cv/zBC27t976NxaWEsglR8D5r4tgNrwDFB9OgzF062k=',e.full_name
FROM employees e JOIN roles r ON r.code='STAFF' WHERE e.full_name='Trần Gia Huy';
INSERT INTO categories(name) VALUES('Cà phê'),('Trà & đá xay'),('Đồ ăn nhẹ');
INSERT INTO products(category_id,name,description,price) VALUES(1,'Cà phê sữa đá','Cà phê phin với sữa đặc',35000),(1,'Bạc xỉu','Sữa tươi và cà phê',39000),(2,'Trà đào cam sả','Trà trái cây',45000),(2,'Matcha latte','Matcha Nhật',49000),(3,'Bánh croissant','Bánh bơ nướng',32000);
INSERT INTO ingredients(name,unit,quantity,minimum_quantity,unit_cost) VALUES('Cà phê hạt','g',1800,500,0.45),('Sữa đặc','ml',1200,300,0.08),('Sữa tươi','ml',2400,500,0.035),('Trà đào','g',500,100,0.22),('Bánh croissant','cái',24,5,18000);
INSERT INTO recipes(product_id,ingredient_id,quantity) VALUES(1,1,18),(1,2,25),(2,1,10),(2,3,120),(3,4,12),(5,5,1);
INSERT INTO dining_tables(table_code,area,status) VALUES('A01','Tầng 1','FREE'),('A02','Tầng 1','FREE'),('A03','Tầng 1','FREE'),('B01','Sân vườn','FREE');
INSERT INTO customers(full_name,phone,address,loyalty_points) VALUES('Lê Thu Hà','0912345678','Quận 1, TP.HCM',120),('Phạm Quốc Bảo','0987654321','Bình Thạnh, TP.HCM',60);
INSERT INTO suppliers(name,phone) VALUES('Nhà cung cấp nguyên liệu An Phú','0281234567');
INSERT INTO reservations(table_id,customer_id,created_by,guest_name,phone,party_size,reserved_at,duration_minutes,note) VALUES(1,1,1,'Lê Thu Hà','0912345678',4,DATE_ADD(NOW(),INTERVAL 1 DAY),120,'Bàn trong khu vực yên tĩnh');
-- Small transaction history for the dashboard and report demo.
INSERT INTO orders(id,order_code,user_id,customer_id,table_id,status,subtotal,discount,total,created_at,paid_at) VALUES
(1,'SP-DEMO-001',1,1,NULL,'PAID',115000,0,115000,DATE_SUB(NOW(),INTERVAL 5 DAY),DATE_SUB(NOW(),INTERVAL 5 DAY)),
(2,'SP-DEMO-002',2,2,NULL,'PAID',106000,0,106000,DATE_SUB(NOW(),INTERVAL 1 DAY),DATE_SUB(NOW(),INTERVAL 1 DAY)),
(3,'SP-DEMO-003',1,1,NULL,'PAID',80000,0,80000,NOW(),NOW());
INSERT INTO order_details(order_id,product_id,quantity,unit_price) VALUES(1,1,2,35000),(1,3,1,45000),(2,2,1,39000),(2,5,1,32000),(2,1,1,35000),(3,3,1,45000),(3,5,1,35000);
INSERT INTO payments(order_id,method,amount,status,paid_at) VALUES(1,'CASH',115000,'PAID',DATE_SUB(NOW(),INTERVAL 5 DAY)),(2,'TRANSFER',106000,'PAID',DATE_SUB(NOW(),INTERVAL 1 DAY)),(3,'CASH',80000,'PAID',NOW());
INSERT INTO invoices(order_id,invoice_code,issued_at) VALUES(1,'HD-DEMO-001',DATE_SUB(NOW(),INTERVAL 5 DAY)),(2,'HD-DEMO-002',DATE_SUB(NOW(),INTERVAL 1 DAY)),(3,'HD-DEMO-003',NOW());
