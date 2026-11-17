-- 用户角色：区分学生与学院审核账号；刷新令牌：支持续期与退出失效
-- 角色取值：STUDENT（学生，默认）/ REVIEWER（学院审核）
ALTER TABLE sys_user
  ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'STUDENT' AFTER display_name;

CREATE TABLE IF NOT EXISTS sys_refresh_token (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  token_hash CHAR(64) NOT NULL COMMENT '刷新令牌的SHA-256十六进制摘要，不存明文',
  expires_at DATETIME NOT NULL,
  revoked TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_refresh_token_hash (token_hash),
  INDEX idx_refresh_token_user (user_id, revoked)
);
