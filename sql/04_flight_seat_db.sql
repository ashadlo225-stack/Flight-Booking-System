-- =============================================================================
-- 04_flight_seat_db.sql (Port 8086)
-- =============================================================================
USE light_seat_db;

DROP TABLE IF EXISTS seats;

CREATE TABLE seats (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  light_id BIGINT NOT NULL,
  seat_number VARCHAR(20) NOT NULL,
  seat_class VARCHAR(50) NOT NULL,
  is_available BOOLEAN NOT NULL DEFAULT TRUE,
  status VARCHAR(50) NOT NULL DEFAULT 'AVAILABLE',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_flight_seat (light_id, seat_number),
  INDEX idx_seat_flight (light_id, is_available)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO seats (light_id, seat_number, seat_class, is_available, status)
VALUES
(1, '1A', 'FIRST', TRUE, 'AVAILABLE'),
(1, '1B', 'FIRST', TRUE, 'AVAILABLE'),
(1, '12A', 'BUSINESS', TRUE, 'AVAILABLE'),
(1, '12B', 'BUSINESS', TRUE, 'AVAILABLE'),
(1, '24A', 'ECONOMY', TRUE, 'AVAILABLE'),
(1, '24B', 'ECONOMY', TRUE, 'AVAILABLE'),
(1, '24C', 'ECONOMY', TRUE, 'AVAILABLE'),
(2, '1A', 'BUSINESS', TRUE, 'AVAILABLE'),
(2, '20A', 'ECONOMY', TRUE, 'AVAILABLE'),
(3, '15A', 'ECONOMY', TRUE, 'AVAILABLE');