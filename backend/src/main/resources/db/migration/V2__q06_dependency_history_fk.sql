-- ============================================================================
-- Q-06 独立后续迁移（T111）
-- 依据：db-design.md 4.10 / 15.1（唯一例外外键）
-- 内容：为 DependencyHistory.dependency_id 追加可空外键，
--       删除当前 KnowledgeDependency 行时由数据库自动将历史行的 dependency_id 置 NULL，
--       历史行本身保留（两端 public_id 与快照继续可追溯）。
-- 边界：不重复创建 V1 已创建的表、字段或其他约束；不引入任何 ON DELETE CASCADE；
--       其他外键仍保持默认 RESTRICT / NO ACTION。
-- ============================================================================

CREATE INDEX idx_dependency_history_dependency_id ON dependency_history (dependency_id);

ALTER TABLE dependency_history
    ADD CONSTRAINT fk_dependency_history_dependency
    FOREIGN KEY (dependency_id) REFERENCES knowledge_dependency (id)
    ON DELETE SET NULL;
