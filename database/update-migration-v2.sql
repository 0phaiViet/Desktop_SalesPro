-- Upgrade existing SalesPro databases with fine-grained role permissions.
-- Run after update-migration-v1.sql. Does not update/delete users or reset passwords.
-- Run once per database; rerunning safely keeps schema and rows but can restore default role grants.
USE salespro;

CREATE TABLE IF NOT EXISTS permissions(
  code VARCHAR(50) PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  module_name VARCHAR(80) NOT NULL
);

CREATE TABLE IF NOT EXISTS role_permissions(
  role_id BIGINT NOT NULL,
  permission_code VARCHAR(50) NOT NULL,
  PRIMARY KEY(role_id,permission_code),
  FOREIGN KEY(role_id) REFERENCES roles(id),
  FOREIGN KEY(permission_code) REFERENCES permissions(code)
);

INSERT IGNORE INTO permissions(code,name,module_name) VALUES
('dashboard.view','Xem tổng quan','Tổng quan'),('pos.use','Sử dụng quầy bán hàng','Bán hàng'),('discount.apply','Áp dụng giảm giá','Bán hàng'),
('orders.view','Xem đơn đang mở','Đơn hàng'),('orders.cancel','Hủy đơn chờ','Đơn hàng'),('orders.transfer','Chuyển/gộp bàn','Đơn hàng'),
('reservations.manage','Quản lý đặt bàn','Đặt bàn'),('menu.manage','Quản lý thực đơn','Thực đơn'),('tables.manage','Quản lý bàn ăn','Bàn ăn'),
('inventory.manage','Quản lý kho','Kho'),('recipes.manage','Quản lý định mức món','Kho'),('customers.manage','Quản lý khách hàng','Khách hàng'),
('employees.manage','Quản lý nhân viên','Nhân sự'),('accounts.manage','Quản lý tài khoản','Nhân sự'),('suppliers.manage','Quản lý nhà cung cấp','Nhập hàng'),
('purchases.manage','Lập phiếu nhập hàng','Nhập hàng'),('reports.view','Xem báo cáo','Báo cáo'),('settings.manage','Thay đổi cài đặt','Cài đặt'),
('shifts.manage','Quản lý ca làm','Nhân sự'),('invoices.view','Xem hóa đơn','Hóa đơn'),('refunds.manage','Hoàn tiền','Hóa đơn');

INSERT IGNORE INTO role_permissions(role_id,permission_code)
SELECT r.id,p.code FROM roles r CROSS JOIN permissions p
WHERE r.code='ADMIN'
   OR (r.code='MANAGER' AND p.code NOT IN ('accounts.manage','settings.manage'))
   OR (r.code='STAFF' AND p.code IN ('dashboard.view','pos.use','orders.view','orders.transfer','reservations.manage','shifts.manage','invoices.view'));
