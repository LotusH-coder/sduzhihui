-- 提醒设置：待办存放具体提醒时间，日程存放“提前多少分钟提醒”
ALTER TABLE todo_task ADD COLUMN remind_at DATETIME NULL;
ALTER TABLE calendar_event ADD COLUMN remind_minutes INT NULL;
