-- 信息中心 P0-4：抽取证据、抓取频率控制与失败重试、通知偏好

-- 抽取字段对应的原文片段证据（JSON：字段名 → 片段文本）
ALTER TABLE campus_information
  ADD COLUMN evidence_json JSON NULL AFTER ai_raw_json;

-- 抓取调度：下次允许抓取时间与连续失败次数（用于失败退避重试）
ALTER TABLE information_source
  ADD COLUMN next_fetch_at DATETIME NULL AFTER last_error,
  ADD COLUMN consecutive_failures INT NOT NULL DEFAULT 0 AFTER next_fetch_at;

-- 通知偏好：每个用户一行，未建行时视为全部开启
CREATE TABLE IF NOT EXISTS user_notification_pref (
  user_id BIGINT PRIMARY KEY,
  information_new TINYINT NOT NULL DEFAULT 1 COMMENT '新信息站内通知：1 开 0 关',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);
