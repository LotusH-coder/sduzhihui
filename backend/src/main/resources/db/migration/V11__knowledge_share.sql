-- 知识库 P0-5：资料分享码
CREATE TABLE IF NOT EXISTS knowledge_share (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  doc_id BIGINT NOT NULL,
  owner_id BIGINT NOT NULL,
  share_code VARCHAR(16) NOT NULL,
  revoked_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_knowledge_share_code (share_code),
  KEY idx_knowledge_share_doc (doc_id)
);
