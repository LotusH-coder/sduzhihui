-- 知识库中心：为 V1 基线 knowledge_document 增量扩展全文检索与文档能力。
-- doc_type: FILE=文件资料 NOTE=文本笔记；content_text 为提取后的可检索正文（仅 INDEXED 文档有值）。
ALTER TABLE knowledge_document
    ADD COLUMN doc_type VARCHAR(30) NOT NULL DEFAULT 'FILE' AFTER attachment_id,
    ADD COLUMN content_text LONGTEXT NULL AFTER summary,
    ADD COLUMN updated_at DATETIME NULL AFTER created_at;

-- ngram 分词器正确支持中文全文检索（MySQL 8 内置）
ALTER TABLE knowledge_document
    ADD FULLTEXT KEY ft_knowledge_doc(title, content_text) WITH PARSER ngram;

ALTER TABLE knowledge_document
    ADD INDEX idx_knowledge_user(user_id, deleted, created_at);
