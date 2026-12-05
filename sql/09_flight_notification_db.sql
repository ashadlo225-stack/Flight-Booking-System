-- =============================================================================
-- 09_flight_notification_db.sql (Port 8089)
-- =============================================================================
USE light_notification_db;

DROP TABLE IF EXISTS 
otifications;

CREATE TABLE 
otifications (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT DEFAULT NULL,
  ooking_id BIGINT DEFAULT NULL,
  	ype VARCHAR(50) NOT NULL,
  ecipient VARCHAR(150) NOT NULL,
  subject VARCHAR(255) NOT NULL,
  message TEXT NOT NULL,
  status VARCHAR(50) NOT NULL DEFAULT 'SENT',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_notification_user (user_id),
  INDEX idx_notification_booking (ooking_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;