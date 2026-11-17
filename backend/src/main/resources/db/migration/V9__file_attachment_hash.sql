-- 文件中心：内容哈希去重（同用户上传相同内容时复用已有附件记录，不再重复落盘）
ALTER TABLE file_attachment
    ADD COLUMN content_hash VARCHAR(64) NULL COMMENT '文件内容 SHA-256（小写十六进制），用于同用户重复上传去重' AFTER storage_path;

CREATE INDEX idx_file_attachment_user_hash ON file_attachment (user_id, content_hash);
