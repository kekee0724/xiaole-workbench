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

CREATE TABLE IF NOT EXISTS lottery_entries (
  id BIGINT NOT NULL AUTO_INCREMENT,
  platform VARCHAR(16) NOT NULL DEFAULT 'weibo',
  organizer VARCHAR(120) NOT NULL DEFAULT '',
  title VARCHAR(200) NOT NULL,
  prize VARCHAR(200) NOT NULL DEFAULT '',
  prize_value DOUBLE DEFAULT NULL,
  url VARCHAR(1000) NOT NULL DEFAULT '',
  requirements VARCHAR(300) NOT NULL DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT 'todo',
  starred BIT(1) NOT NULL DEFAULT b'0',
  draw_at DATETIME(3) DEFAULT NULL,
  deadline_at DATETIME(3) DEFAULT NULL,
  entered_at DATETIME(3) DEFAULT NULL,
  result_note VARCHAR(500) NOT NULL DEFAULT '',
  notes VARCHAR(1000) NOT NULL DEFAULT '',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_lottery_entries_updated (updated_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
