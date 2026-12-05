-- =============================================================================
-- 08_flight_checkin_db.sql (Port 8090)
-- =============================================================================
USE light_checkin_db;

DROP TABLE IF EXISTS checkins;

CREATE TABLE checkins (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  check_in_reference VARCHAR(50) NOT NULL UNIQUE,
  ooking_id VARCHAR(50) NOT NULL,
  passenger_id VARCHAR(50) NOT NULL,
  light_id VARCHAR(50) NOT NULL,
  seat_number VARCHAR(20) NOT NULL,
  aggage_count INT NOT NULL DEFAULT 0,
  aggage_weight DOUBLE NOT NULL DEFAULT 0.0,
  status VARCHAR(50) NOT NULL DEFAULT 'CHECKED_IN',
  checked_in_at DATETIME DEFAULT NULL,
  oarding_pass_id VARCHAR(50) NOT NULL,
  customer_email VARCHAR(150) DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_checkin_booking (ooking_id),
  INDEX idx_checkin_flight (light_id),
  INDEX idx_checkin_reference (check_in_reference)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;