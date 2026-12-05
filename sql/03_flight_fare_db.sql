-- =============================================================================
-- 03_flight_fare_db.sql (Port 8085)
-- =============================================================================
USE light_fare_db;

DROP TABLE IF EXISTS ares;

CREATE TABLE ares (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  light_id BIGINT NOT NULL,
  seat_class VARCHAR(50) NOT NULL,
  class_type VARCHAR(50) DEFAULT NULL,
  ase_fare DECIMAL(10,2) NOT NULL,
  	ax DECIMAL(10,2) NOT NULL,
  	otal_fare DECIMAL(10,2) DEFAULT NULL,
  currency VARCHAR(10) NOT NULL DEFAULT 'USD',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_fare_flight (light_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO ares (light_id, seat_class, class_type, ase_fare, 	ax, 	otal_fare, currency)
VALUES
(1, 'ECONOMY', 'ECONOMY', 450.00, 50.00, 500.00, 'USD'),
(1, 'BUSINESS', 'BUSINESS', 1200.00, 150.00, 1350.00, 'USD'),
(1, 'FIRST', 'FIRST', 2500.00, 300.00, 2800.00, 'USD'),
(2, 'ECONOMY', 'ECONOMY', 600.00, 75.00, 675.00, 'USD'),
(2, 'BUSINESS', 'BUSINESS', 1600.00, 200.00, 1800.00, 'USD'),
(3, 'ECONOMY', 'ECONOMY', 350.00, 45.00, 395.00, 'USD');