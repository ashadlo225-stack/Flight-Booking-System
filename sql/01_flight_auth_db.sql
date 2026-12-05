-- =============================================================================
-- 01_flight_auth_db.sql (Port 8081)
-- =============================================================================
USE light_auth_db;

DROP TABLE IF EXISTS users;

CREATE TABLE users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  email VARCHAR(150) NOT NULL UNIQUE,
  username VARCHAR(150) DEFAULT NULL,
  password VARCHAR(255) NOT NULL,
  irst_name VARCHAR(100) NOT NULL,
  last_name VARCHAR(100) NOT NULL,
  phone_number VARCHAR(20) DEFAULT NULL,
  ole VARCHAR(50) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Sample Users with default password: password123 (BCrypt encoded)
-- '.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi' represents password123
INSERT INTO users (email, username, password, irst_name, last_name, phone_number, ole, enabled)
VALUES
('admin@flight.com', 'admin@flight.com', '.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', 'System', 'Admin', '1234567890', 'ADMIN', TRUE),
('customer@flight.com', 'customer@flight.com', '.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', 'John', 'Doe', '9876543210', 'CUSTOMER', TRUE),
('support@flight.com', 'support@flight.com', '.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', 'Alice', 'Support', '5551234567', 'SUPPORT', TRUE),
('airport.admin@flight.com', 'airport.admin@flight.com', '.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', 'Bob', 'AirportAdmin', '5559876543', 'AIRPORT_ADMIN', TRUE),
('airline.admin@flight.com', 'airline.admin@flight.com', '.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', 'Charlie', 'AirlineAdmin', '5554567890', 'AIRCRAFT_COMPANY_ADMIN', TRUE);