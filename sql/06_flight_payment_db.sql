-- =============================================================================
-- 06_flight_payment_db.sql (Port 8087)
-- =============================================================================
USE light_payment_db;

DROP TABLE IF EXISTS payments;

CREATE TABLE payments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  payment_reference VARCHAR(50) NOT NULL UNIQUE,
  ooking_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  mount DECIMAL(10,2) NOT NULL,
  currency VARCHAR(10) NOT NULL DEFAULT 'USD',
  payment_method VARCHAR(50) NOT NULL,
  payment_status VARCHAR(50) NOT NULL,
  	ransaction_id VARCHAR(100) DEFAULT NULL,
  payment_date DATETIME DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_payment_booking (ooking_id),
  INDEX idx_payment_user (user_id),
  INDEX idx_payment_reference (payment_reference)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;