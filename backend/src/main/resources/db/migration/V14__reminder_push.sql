-- 提醒推送：记录站内通知已生成时间，避免同一提醒被重复推送
ALTER TABLE todo_task ADD COLUMN reminder_sent_at DATETIME NULL;
ALTER TABLE calendar_event ADD COLUMN reminder_sent_at DATETIME NULL;

CREATE INDEX idx_task_reminder ON todo_task (reminder_sent_at, remind_at);
CREATE INDEX idx_event_reminder ON calendar_event (reminder_sent_at, start_at);
