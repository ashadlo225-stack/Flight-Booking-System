-- =============================================================================
-- 07_flight_invoice_db.sql (Port 8088)
-- =============================================================================
USE light_invoice_db;

DROP TABLE IF EXISTS invoices;

CREATE TABLE invoices (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  invoice_number VARCHAR(50) NOT NULL UNIQUE,
  ooking_id BIGINT NOT NULL,
  payment_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  	otal_amount DECIMAL(10,2) NOT NULL,
  	ax_amount DECIMAL(10,2) NOT NULL,
  currency VARCHAR(10) NOT NULL DEFAULT 'USD',
  invoice_date DATETIME NOT NULL,
  status VARCHAR(50) NOT NULL DEFAULT 'GENERATED',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_invoice_booking (ooking_id),
  INDEX idx_invoice_user (user_id),
  INDEX idx_invoice_number (invoice_number)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;