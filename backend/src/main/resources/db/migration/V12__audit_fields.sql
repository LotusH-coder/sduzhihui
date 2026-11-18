-- 核心业务表补充审计字段：记录创建人与最后修改人（继承自登录用户）
ALTER TABLE assessment_record ADD COLUMN created_by BIGINT NULL, ADD COLUMN updated_by BIGINT NULL;
ALTER TABLE grade_record ADD COLUMN created_by BIGINT NULL, ADD COLUMN updated_by BIGINT NULL;
ALTER TABLE campus_information ADD COLUMN created_by BIGINT NULL, ADD COLUMN updated_by BIGINT NULL;
ALTER TABLE todo_task ADD COLUMN created_by BIGINT NULL, ADD COLUMN updated_by BIGINT NULL;
ALTER TABLE calendar_event ADD COLUMN created_by BIGINT NULL, ADD COLUMN updated_by BIGINT NULL;
ALTER TABLE knowledge_document ADD COLUMN created_by BIGINT NULL, ADD COLUMN updated_by BIGINT NULL;
