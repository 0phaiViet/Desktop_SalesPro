-- Adds a tenant-scoped event trail for order creation and edits.
-- Safe to run repeatedly on a database migrated through v7.
USE salespro;

CREATE TABLE IF NOT EXISTS order_events(
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  restaurant_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  related_order_id BIGINT NULL,
  user_id BIGINT NOT NULL,
  event_type VARCHAR(40) NOT NULL,
  details VARCHAR(500) NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_order_event_tenant(restaurant_id,order_id,created_at),
  CONSTRAINT fk_order_event_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id),
  CONSTRAINT fk_order_event_order FOREIGN KEY(order_id) REFERENCES orders(id),
  CONSTRAINT fk_order_event_related FOREIGN KEY(related_order_id) REFERENCES orders(id),
  CONSTRAINT fk_order_event_user FOREIGN KEY(user_id) REFERENCES users(id)
);
