-- 综测学院审核节点：记录提交时间、审核人、审核意见与审核时间
ALTER TABLE assessment_record
  ADD COLUMN reviewer VARCHAR(64) NULL AFTER status,
  ADD COLUMN review_comment VARCHAR(500) NULL AFTER reviewer,
  ADD COLUMN submitted_at DATETIME NULL AFTER review_comment,
  ADD COLUMN reviewed_at DATETIME NULL AFTER submitted_at;

CREATE INDEX idx_assessment_record_status ON assessment_record(user_id, academic_year, status);
