CREATE TABLE assessment_rule_set (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  academic_year VARCHAR(20) NOT NULL,
  rule_version VARCHAR(64) NOT NULL,
  source_document VARCHAR(255) NOT NULL,
  confirmed TINYINT NOT NULL DEFAULT 0,
  note VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_assessment_rule_set(academic_year, rule_version)
);

CREATE TABLE assessment_profile (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  academic_year VARCHAR(20) NOT NULL,
  physical_test_passed TINYINT NOT NULL DEFAULT 0,
  moral_deduction DECIMAL(6,2) NOT NULL DEFAULT 0,
  moral_peer_review DECIMAL(6,2) NOT NULL DEFAULT 0,
  moral_teacher_review DECIMAL(6,2) NOT NULL DEFAULT 0,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_assessment_profile(user_id, academic_year)
);

CREATE TABLE assessment_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  academic_year VARCHAR(20) NOT NULL,
  category_code VARCHAR(20) NOT NULL,
  section_code VARCHAR(20) NOT NULL,
  item_code VARCHAR(64) NOT NULL,
  level_code VARCHAR(30) NULL,
  lecture TINYINT NOT NULL DEFAULT 0,
  role_code VARCHAR(30) NULL,
  award_code VARCHAR(40) NULL,
  team_index INT NOT NULL DEFAULT 1,
  quantity DECIMAL(8,2) NULL,
  group_key VARCHAR(128) NULL,
  score DECIMAL(8,2) NOT NULL DEFAULT 0,
  review_score DECIMAL(8,2) NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'CONFIRMED',
  evidence_attachment_id BIGINT NULL,
  note VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  INDEX idx_assessment_record(user_id, academic_year, category_code, section_code),
  INDEX idx_assessment_record_item(user_id, academic_year, item_code)
);

INSERT INTO assessment_rule_set(academic_year, rule_version, source_document, confirmed, note)
VALUES ('2026-2027', 'SDU-SC-ASSESS-2026-V1', '山东大学软件学院本科生综合评价实施办法0927(1) (1).pdf', 1,
        '依据学院正式文件整理；讲座类基础分、成果认定等执行口径在系统内单独标注来源，不冒充文件原文。')
ON DUPLICATE KEY UPDATE source_document = VALUES(source_document), confirmed = VALUES(confirmed), note = VALUES(note);
