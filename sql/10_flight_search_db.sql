-- =============================================================================
-- 10_flight_search_db.sql (Port 8083)
-- =============================================================================
USE light_search_db;

-- Search Service operates as an aggregator / cache service over Flight & Fare services.
-- Database is provisioned for query caching / analytics if enabled.
CREATE TABLE IF NOT EXISTS search_history (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  source VARCHAR(100) NOT NULL,
  destination VARCHAR(100) NOT NULL,
  search_date DATE NOT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;