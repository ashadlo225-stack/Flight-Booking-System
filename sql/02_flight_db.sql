-- =============================================================================
-- 02_flight_db.sql (Port 8082)
-- =============================================================================
USE light_db;

DROP TABLE IF EXISTS lights;

CREATE TABLE lights (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  light_number VARCHAR(50) NOT NULL UNIQUE,
  irline VARCHAR(100) NOT NULL,
  source VARCHAR(100) NOT NULL,
  destination VARCHAR(100) NOT NULL,
  departure_time VARCHAR(20) NOT NULL,
  rrival_time VARCHAR(20) NOT NULL,
  departure_date DATE NOT NULL,
  rrival_date DATE DEFAULT NULL,
  duration VARCHAR(50) DEFAULT NULL,
  	otal_seats INT NOT NULL,
  vailable_seats INT NOT NULL,
  status VARCHAR(50) NOT NULL DEFAULT 'ACTIVE',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_flight_route (source, destination, departure_date),
  INDEX idx_flight_number (light_number)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO lights (light_number, irline, source, destination, departure_time, rrival_time, departure_date, rrival_date, duration, 	otal_seats, vailable_seats, status)
VALUES
('FL-101', 'SkyWay Airlines', 'New York (JFK)', 'London (LHR)', '08:00', '20:00', '2026-10-15', '2026-10-15', '12h 00m', 180, 180, 'ACTIVE'),
('FL-202', 'AeroGlobal', 'San Francisco (SFO)', 'Tokyo (HND)', '11:30', '15:30', '2026-10-16', '2026-10-17', '11h 00m', 250, 250, 'ACTIVE'),
('FL-303', 'EuroFlyer', 'Paris (CDG)', 'Dubai (DXB)', '14:00', '23:30', '2026-10-18', '2026-10-18', '6h 30m', 200, 200, 'ACTIVE');