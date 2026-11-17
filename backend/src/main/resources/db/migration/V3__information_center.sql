ALTER TABLE campus_information
  ADD COLUMN activity_end_at DATETIME NULL AFTER activity_start_at,
  ADD COLUMN location VARCHAR(255) NULL AFTER publisher,
  ADD COLUMN target_audience VARCHAR(255) NULL AFTER location,
  ADD COLUMN attachment_id BIGINT NULL AFTER original_url,
  ADD COLUMN fingerprint VARCHAR(64) NULL AFTER attachment_id,
  ADD COLUMN material_requirements TEXT NULL AFTER summary,
  ADD COLUMN ai_confidence DECIMAL(4,3) NULL AFTER material_requirements,
  ADD COLUMN ai_raw_json JSON NULL AFTER ai_confidence,
  ADD COLUMN read_at DATETIME NULL AFTER process_status,
  ADD UNIQUE KEY uk_info_fingerprint(user_id, fingerprint),
  ADD KEY idx_info_deadline(user_id, deadline_at),
  ADD KEY idx_info_status(user_id, process_status, created_at);

ALTER TABLE information_source
  ADD COLUMN encoding VARCHAR(20) NOT NULL DEFAULT 'UTF-8' AFTER source_url,
  ADD COLUMN fetch_interval_minutes INT NOT NULL DEFAULT 360 AFTER enabled,
  ADD COLUMN last_fetched_at DATETIME NULL AFTER fetch_interval_minutes,
  ADD COLUMN last_status VARCHAR(40) NULL AFTER last_fetched_at,
  ADD COLUMN last_error TEXT NULL AFTER last_status;

CREATE TABLE IF NOT EXISTS notification (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  type VARCHAR(40) NOT NULL,
  title VARCHAR(255) NOT NULL,
  body TEXT,
  business_type VARCHAR(40),
  business_id BIGINT,
  read_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_notification_user(user_id, read_at, created_at)
);
