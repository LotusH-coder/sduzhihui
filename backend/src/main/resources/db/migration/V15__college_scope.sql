-- 学院维度：学院字典、学生学院归属、审核员负责学院、综测审核处理人与转交记录
CREATE TABLE IF NOT EXISTS college (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  college_code VARCHAR(32) NOT NULL UNIQUE,
  college_name VARCHAR(128) NOT NULL,
  enabled TINYINT NOT NULL DEFAULT 1,
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

-- 学生所属学院：由管理员维护或通过学生名单导入确认后写入
ALTER TABLE sys_user
  ADD COLUMN college_id BIGINT NULL AFTER role;

CREATE INDEX idx_sys_user_college ON sys_user(college_id);

-- 审核员负责的学院：一个审核员可负责多个学院，待审范围按此过滤
CREATE TABLE IF NOT EXISTS sys_user_college (
  user_id BIGINT NOT NULL,
  college_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id, college_id),
  INDEX idx_user_college_college (college_id)
);

-- 综测审核任务处理人：仅作分工标记，不锁定审核权限
ALTER TABLE assessment_record
  ADD COLUMN assignee_id BIGINT NULL AFTER reviewer,
  ADD COLUMN assigned_at DATETIME NULL AFTER assignee_id;

CREATE TABLE IF NOT EXISTS assessment_assignment_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  record_id BIGINT NOT NULL,
  action VARCHAR(20) NOT NULL,
  from_user_id BIGINT NULL,
  to_user_id BIGINT NOT NULL,
  operator_id BIGINT NOT NULL,
  remark VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_assignment_record (record_id)
);

-- 学院字典只内置软件学院；其余学院暂未开放，由管理员按需新增
INSERT IGNORE INTO college (college_code, college_name, enabled, sort_order)
VALUES ('SOFTWARE', '软件学院', 1, 10);
