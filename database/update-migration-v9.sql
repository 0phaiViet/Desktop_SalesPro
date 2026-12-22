-- Adds tenant-scoped zones and rooms for restaurant table/facility organization.
-- Safe to run repeatedly on a database migrated through v8.
USE salespro;

CREATE TABLE IF NOT EXISTS restaurant_areas(
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  restaurant_id BIGINT NOT NULL,
  name VARCHAR(80) NOT NULL,
  area_type ENUM('ZONE','ROOM') NOT NULL DEFAULT 'ZONE',
  capacity INT NOT NULL DEFAULT 0,
  notes VARCHAR(255) NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uq_restaurant_area_name(restaurant_id,name),
  INDEX idx_restaurant_areas(restaurant_id,area_type,active),
  CONSTRAINT fk_restaurant_areas_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurants(id)
);

INSERT INTO restaurant_areas(restaurant_id,name,area_type,capacity,active)
SELECT DISTINCT t.restaurant_id,t.area,'ZONE',0,TRUE FROM dining_tables t
WHERE t.active=TRUE
AND NOT EXISTS(SELECT 1 FROM restaurant_areas a WHERE a.restaurant_id=t.restaurant_id AND a.name=t.area);
