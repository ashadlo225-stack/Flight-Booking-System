-- =============================================================================
-- 05_flight_booking_db.sql (Port 8084)
-- =============================================================================
USE light_booking_db;

DROP TABLE IF EXISTS passengers;
DROP TABLE IF EXISTS ookings;

CREATE TABLE ookings (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  ooking_reference VARCHAR(50) NOT NULL UNIQUE,
  user_id BIGINT NOT NULL,
  light_id BIGINT NOT NULL,
  seat_id BIGINT DEFAULT NULL,
  seat_number VARCHAR(20) DEFAULT NULL,
  are_id BIGINT DEFAULT NULL,
  are_amount DECIMAL(10,2) NOT NULL,
  status VARCHAR(50) NOT NULL,
  payment_status VARCHAR(50) NOT NULL,
  ooking_date DATETIME NOT NULL,
  customer_name VARCHAR(150) DEFAULT NULL,
  customer_email VARCHAR(150) DEFAULT NULL,
  customer_phone VARCHAR(50) DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_booking_user (user_id),
  INDEX idx_booking_reference (ooking_reference)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE passengers (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  ooking_id BIGINT NOT NULL,
  irst_name VARCHAR(100) NOT NULL,
  last_name VARCHAR(100) NOT NULL,
  email VARCHAR(150) NOT NULL,
  phone_number VARCHAR(50) DEFAULT NULL,
  passport_number VARCHAR(50) DEFAULT NULL,
  gender VARCHAR(20) DEFAULT NULL,
  ge INT DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_passenger_booking (ooking_id),
  CONSTRAINT k_passenger_booking FOREIGN KEY (ooking_id) REFERENCES ookings (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;