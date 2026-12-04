-- 依赖关系缺省类型：兼容前端/脚本漏传 relation_type 的调用，避免 NOT NULL 约束触发 500
ALTER TABLE experiment_dependency MODIFY relation_type VARCHAR(40) NOT NULL DEFAULT 'PRECEDES';
