-- Upgrade existing SalesPro databases with scheduled table reservations.
-- Requires the existing roles/users/customers/dining_tables schema.
-- This file does not update or delete user accounts.
USE salespro;

CREATE TABLE IF NOT EXISTS reservations(
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  table_id BIGINT NOT NULL,
  customer_id BIGINT NULL,
  created_by BIGINT NOT NULL,
  guest_name VARCHAR(120) NOT NULL,
  phone VARCHAR(25) NOT NULL,
  party_size INT NOT NULL,
  reserved_at DATETIME NOT NULL,
  duration_minutes INT NOT NULL DEFAULT 120,
  note VARCHAR(255),
  status ENUM('BOOKED','SEATED','CANCELLED','COMPLETED') NOT NULL DEFAULT 'BOOKED',
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_reservation_table_time(table_id,reserved_at,status),
  INDEX idx_reservation_customer(customer_id),
  FOREIGN KEY(table_id) REFERENCES dining_tables(id),
  FOREIGN KEY(customer_id) REFERENCES customers(id),
  FOREIGN KEY(created_by) REFERENCES users(id)
);
