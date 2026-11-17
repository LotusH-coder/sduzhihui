CREATE TABLE IF NOT EXISTS semester (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  academic_year VARCHAR(20) NOT NULL,
  term INT NOT NULL,
  name VARCHAR(40) NOT NULL,
  start_date DATE NOT NULL,
  total_weeks INT NOT NULL DEFAULT 19,
  current_flag TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_semester(academic_year, term)
);

INSERT IGNORE INTO semester(academic_year, term, name, start_date, total_weeks, current_flag)
VALUES ('2026-2027', 1, '2026-2027 学年第一学期', '2026-08-31', 19, 1);

ALTER TABLE data_import_batch ADD COLUMN detected_type VARCHAR(40) NULL AFTER import_type;
ALTER TABLE data_import_candidate ADD COLUMN candidate_type VARCHAR(40) NOT NULL DEFAULT 'COURSE_SCHEDULE' AFTER source_sheet;
UPDATE data_import_candidate SET candidate_type = 'TEXT'
WHERE JSON_UNQUOTE(JSON_EXTRACT(parsed_json, '$.sourceType')) IN ('PDF_TEXT', 'IMAGE_OCR');
