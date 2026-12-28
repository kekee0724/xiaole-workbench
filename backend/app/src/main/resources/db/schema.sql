CREATE TABLE IF NOT EXISTS executive_employees (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(40) NOT NULL,
  floor INT NOT NULL,
  duty VARCHAR(60) NOT NULL,
  status VARCHAR(20) NOT NULL,
  task VARCHAR(200) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_executive_employees_name (name),
  KEY idx_executive_employees_floor_order (floor, sort_order, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
