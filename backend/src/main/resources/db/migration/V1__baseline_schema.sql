-- ============================================================================
-- TrellisLearn 首批基础 Flyway 迁移（T012）
-- 基线：db-design.md（2026-12-16 定稿签核版）
-- 引擎/字符集：InnoDB / utf8mb4；默认排序规则 utf8mb4_0900_ai_ci（例外字段显式 COLLATE utf8mb4_bin / ascii_bin）
-- 说明：
--   1) 外键默认 RESTRICT / NO ACTION；全库不引入 ON DELETE CASCADE。
--   2) Q-06 例外外键 DependencyHistory.dependency_id -> KnowledgeDependency.id（ON DELETE SET NULL）
--      不在本基础迁移中定义，由 T111 以独立后续迁移 V2 追加。
--   3) KnowledgePoint.source_verification_status 与 KnowledgeSourceLink.verification_status
--      仅建无 CHECK 的 VARCHAR(32) 列，值域与聚合规则留待 M4/T121 前确认。
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. 横切治理：删除墓碑、清理任务、密钥组、密钥版本
-- ----------------------------------------------------------------------------
CREATE TABLE deletion_tombstone (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    object_type VARCHAR(64) NOT NULL,
    object_public_id BINARY(16) NOT NULL,
    deletion_scope VARCHAR(32) NOT NULL,
    requested_at DATETIME(6) NOT NULL,
    recycle_started_at DATETIME(6) NULL,
    purge_due_at DATETIME(6) NULL,
    purge_status VARCHAR(24) NOT NULL DEFAULT 'pending',
    dependency_resolution_snapshot JSON NOT NULL,
    backup_cleanup_status VARCHAR(24) NOT NULL DEFAULT 'pending',
    key_destruction_status VARCHAR(24) NULL,
    verified_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    KEY idx_deletion_tombstone_purge_queue (purge_status, purge_due_at),
    KEY idx_deletion_tombstone_object (object_type, object_public_id),
    CONSTRAINT chk_deletion_tombstone_deletion_scope
        CHECK (deletion_scope IN ('backup', 'model_credential', 'owner_credential')),
    CONSTRAINT chk_deletion_tombstone_purge_status
        CHECK (purge_status IN ('pending', 'in_progress', 'completed', 'failed')),
    CONSTRAINT chk_deletion_tombstone_backup_cleanup_status
        CHECK (backup_cleanup_status IN ('pending', 'in_progress', 'completed', 'failed')),
    CONSTRAINT chk_deletion_tombstone_key_destruction_status
        CHECK (key_destruction_status IS NULL
               OR key_destruction_status IN ('not_started', 'in_progress', 'completed', 'failed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE cleanup_task (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    cleanup_type VARCHAR(32) NOT NULL,
    tombstone_id BIGINT UNSIGNED NULL,
    target_snapshot JSON NOT NULL,
    status VARCHAR(24) NOT NULL,
    attempt_count INT UNSIGNED NOT NULL,
    next_retry_at DATETIME(6) NULL,
    last_error TEXT NULL,
    idempotency_key VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    started_at DATETIME(6) NULL,
    completed_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_cleanup_task_idempotency_key (idempotency_key),
    KEY idx_cleanup_task_status_retry (status, next_retry_at),
    CONSTRAINT fk_cleanup_task_tombstone FOREIGN KEY (tombstone_id) REFERENCES deletion_tombstone (id),
    CONSTRAINT chk_cleanup_task_cleanup_type
        CHECK (cleanup_type IN ('backup', 'primary_storage', 'derived_artifact', 'key_destruction', 'log_retention')),
    CONSTRAINT chk_cleanup_task_status
        CHECK (status IN ('待执行', '执行中', '已完成', '部分完成', '失败', '已取消'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE key_group (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    group_code VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    deletion_domain VARCHAR(32) NOT NULL,
    key_version INT UNSIGNED NOT NULL,
    key_reference VARCHAR(512) NOT NULL,
    rotation_status VARCHAR(24) NOT NULL,
    migration_status VARCHAR(24) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_key_group_group_code (group_code),
    CONSTRAINT chk_key_group_deletion_domain
        CHECK (deletion_domain IN ('backup', 'model_credential', 'owner_credential')),
    CONSTRAINT chk_key_group_rotation_status
        CHECK (rotation_status IN ('none', 'rotating', 'completed', 'failed')),
    CONSTRAINT chk_key_group_migration_status
        CHECK (migration_status IN ('none', 'pending', 'in_progress', 'completed', 'failed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE key_version (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    key_group_id BIGINT UNSIGNED NOT NULL,
    key_version INT UNSIGNED NOT NULL,
    key_reference VARCHAR(512) NOT NULL,
    status VARCHAR(24) NOT NULL,
    migration_status VARCHAR(24) NOT NULL,
    migration_verified_at DATETIME(6) NULL,
    migration_verified_basis VARCHAR(255) NULL,
    active_flag TINYINT GENERATED ALWAYS AS (IF(status = 'active', 1, NULL)) STORED,
    destruction_task_id BIGINT UNSIGNED NULL,
    activated_at DATETIME(6) NOT NULL,
    retired_at DATETIME(6) NULL,
    destroyed_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_key_version_group_version (key_group_id, key_version),
    UNIQUE KEY uk_key_version_id_group (id, key_group_id),
    UNIQUE KEY uk_key_version_destruction_task (destruction_task_id),
    UNIQUE KEY uk_key_version_group_active (key_group_id, active_flag),
    CONSTRAINT fk_key_version_group FOREIGN KEY (key_group_id) REFERENCES key_group (id),
    CONSTRAINT fk_key_version_destruction_task FOREIGN KEY (destruction_task_id) REFERENCES cleanup_task (id),
    CONSTRAINT chk_key_version_status
        CHECK (status IN ('active', 'rotating', 'retired', 'destroy_pending', 'destroyed')),
    CONSTRAINT chk_key_version_migration_status
        CHECK (migration_status IN ('none', 'pending', 'in_progress', 'completed', 'failed')),
    CONSTRAINT chk_key_version_destroy_fields
        CHECK ((status <> 'destroyed' OR destroyed_at IS NOT NULL)
               AND (status NOT IN ('destroy_pending', 'destroyed') OR destruction_task_id IS NOT NULL)
               AND (destroyed_at IS NULL OR status NOT IN ('active', 'rotating'))),
    CONSTRAINT chk_key_version_destroy_migration
        CHECK (status NOT IN ('destroy_pending', 'destroyed')
               OR migration_status = 'completed'
               OR (migration_status = 'none' AND migration_verified_at IS NOT NULL)),
    CONSTRAINT chk_key_version_destroy_retired
        CHECK (status <> 'destroyed' OR retired_at IS NOT NULL),
    CONSTRAINT chk_key_version_verification_completed_pair
        CHECK (migration_status NOT IN ('completed', 'none')
               OR (migration_verified_at IS NOT NULL
                   AND migration_verified_basis IS NOT NULL
                   AND TRIM(migration_verified_basis) <> '')),
    CONSTRAINT chk_key_version_verification_pending_null
        CHECK (migration_status NOT IN ('pending', 'in_progress', 'failed')
               OR (migration_verified_at IS NULL AND migration_verified_basis IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 2. 系统配置：规则（当前生效版本与版本表互相引用，键表先建后补外键）
-- ----------------------------------------------------------------------------
CREATE TABLE config_rule (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    rule_code VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    scope_type VARCHAR(16) NOT NULL,
    scope_id BIGINT UNSIGNED NULL,
    scope_key BIGINT UNSIGNED GENERATED ALWAYS AS (IFNULL(scope_id, 0)) STORED,
    priority_level INT NOT NULL,
    source_type VARCHAR(16) NOT NULL,
    enabled TINYINT(1) NOT NULL,
    current_version_id BIGINT UNSIGNED NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_config_rule_scope (rule_code, scope_type, scope_key),
    CONSTRAINT chk_config_rule_scope_type
        CHECK (scope_type IN ('core', 'global', 'branch', 'user')),
    CONSTRAINT chk_config_rule_mastery_threshold_scope
        CHECK (rule_code <> 'mastery_threshold' OR scope_type IN ('global', 'branch'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE config_rule_version (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    rule_id BIGINT UNSIGNED NOT NULL,
    version_number INT UNSIGNED NOT NULL,
    rule_value JSON NOT NULL,
    validation_status VARCHAR(24) NOT NULL,
    change_reason TEXT NULL,
    impact_snapshot JSON NULL,
    effective_from DATETIME(6) NOT NULL,
    effective_to DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_config_rule_version_number (rule_id, version_number),
    UNIQUE KEY uk_config_rule_version_id_rule (id, rule_id),
    KEY idx_config_rule_version_rule (rule_id),
    CONSTRAINT fk_config_rule_version_rule FOREIGN KEY (rule_id) REFERENCES config_rule (id),
    CONSTRAINT chk_config_rule_version_window
        CHECK (effective_to IS NULL OR effective_to > effective_from)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE config_rule
    ADD CONSTRAINT fk_config_rule_current_version
    FOREIGN KEY (current_version_id, id) REFERENCES config_rule_version (id, rule_id);

-- ----------------------------------------------------------------------------
-- 3. 资料中心
-- ----------------------------------------------------------------------------
CREATE TABLE original_file (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    original_name VARCHAR(512) NOT NULL,
    storage_path VARCHAR(2048) NOT NULL,
    mime_type VARCHAR(127) NOT NULL,
    file_size_bytes BIGINT UNSIGNED NOT NULL,
    checksum_sha256 BINARY(32) NOT NULL,
    upload_status VARCHAR(24) NOT NULL,
    uploaded_at DATETIME(6) NOT NULL,
    deleted_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_original_file_public_id (public_id),
    KEY idx_original_file_uploaded (uploaded_at, id),
    KEY idx_original_file_checksum (checksum_sha256),
    KEY idx_original_file_upload_status (upload_status, uploaded_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE analysis_task (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    original_file_id BIGINT UNSIGNED NOT NULL,
    user_instruction TEXT NULL,
    effective_instruction_snapshot TEXT NULL,
    task_status VARCHAR(24) NOT NULL,
    processing_stage VARCHAR(32) NULL,
    failure_category VARCHAR(64) NULL,
    failure_reason TEXT NULL,
    retry_of_task_id BIGINT UNSIGNED NULL,
    idempotency_key VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    started_at DATETIME(6) NULL,
    completed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_analysis_task_public_id (public_id),
    UNIQUE KEY uk_analysis_task_idempotency_key (idempotency_key),
    UNIQUE KEY uk_analysis_task_id_file (id, original_file_id),
    KEY idx_analysis_task_status_created (task_status, created_at, id),
    KEY idx_analysis_task_original_file (original_file_id),
    KEY idx_analysis_task_retry_of (retry_of_task_id),
    CONSTRAINT fk_analysis_task_original_file FOREIGN KEY (original_file_id) REFERENCES original_file (id),
    CONSTRAINT fk_analysis_task_retry_of FOREIGN KEY (retry_of_task_id) REFERENCES analysis_task (id),
    CONSTRAINT chk_analysis_task_task_status
        CHECK (task_status IN ('待执行', '执行中', '已完成', '部分完成', '失败', '已取消'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE analysis_task_history (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    analysis_task_id BIGINT UNSIGNED NOT NULL,
    from_status VARCHAR(24) NULL,
    to_status VARCHAR(24) NOT NULL,
    stage VARCHAR(32) NULL,
    detail JSON NULL,
    occurred_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_analysis_task_history_task (analysis_task_id, occurred_at),
    CONSTRAINT fk_analysis_task_history_task FOREIGN KEY (analysis_task_id) REFERENCES analysis_task (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE parsing_artifact (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    original_file_id BIGINT UNSIGNED NOT NULL,
    analysis_task_id BIGINT UNSIGNED NOT NULL,
    version_number INT UNSIGNED NOT NULL,
    storage_path VARCHAR(2048) NOT NULL,
    artifact_format VARCHAR(32) NOT NULL,
    processing_status VARCHAR(24) NOT NULL,
    quality_status VARCHAR(24) NULL,
    failure_reason TEXT NULL,
    checksum_sha256 BINARY(32) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_parsing_artifact_public_id (public_id),
    UNIQUE KEY uk_parsing_artifact_file_version (original_file_id, version_number),
    UNIQUE KEY uk_parsing_artifact_id_file (id, original_file_id),
    KEY idx_parsing_artifact_task (analysis_task_id, original_file_id),
    CONSTRAINT fk_parsing_artifact_original_file FOREIGN KEY (original_file_id) REFERENCES original_file (id),
    CONSTRAINT fk_parsing_artifact_task_file
        FOREIGN KEY (analysis_task_id, original_file_id) REFERENCES analysis_task (id, original_file_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE upload_resource_policy (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    policy_version VARCHAR(64) NOT NULL,
    allowed_format VARCHAR(255) NOT NULL,
    max_file_size_bytes BIGINT UNSIGNED NULL,
    max_batch_count INT UNSIGNED NULL,
    max_concurrent_tasks INT UNSIGNED NULL,
    queue_capacity INT UNSIGNED NULL,
    enabled TINYINT(1) NOT NULL,
    effective_from DATETIME(6) NOT NULL,
    effective_to DATETIME(6) NULL,
    PRIMARY KEY (id),
    CONSTRAINT chk_upload_resource_policy_window
        CHECK (effective_to IS NULL OR effective_to > effective_from)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 4. 知识库管理
-- ----------------------------------------------------------------------------
CREATE TABLE knowledge_branch (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    parent_branch_id BIGINT UNSIGNED NULL,
    branch_name VARCHAR(255) NOT NULL,
    description TEXT NULL,
    depth TINYINT UNSIGNED NOT NULL,
    sibling_order INT UNSIGNED NOT NULL,
    status VARCHAR(24) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_knowledge_branch_public_id (public_id),
    UNIQUE KEY uk_knowledge_branch_parent_name (parent_branch_id, branch_name),
    KEY idx_knowledge_branch_parent_order (parent_branch_id, sibling_order, id),
    KEY idx_knowledge_branch_status_updated (status, updated_at),
    CONSTRAINT fk_knowledge_branch_parent FOREIGN KEY (parent_branch_id) REFERENCES knowledge_branch (id),
    CONSTRAINT chk_knowledge_branch_depth CHECK (depth BETWEEN 1 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE knowledge_tag (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    parent_tag_id BIGINT UNSIGNED NULL,
    tag_name VARCHAR(255) NOT NULL,
    enabled TINYINT(1) NOT NULL,
    sibling_order INT UNSIGNED NOT NULL,
    merged_into_tag_id BIGINT UNSIGNED NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_knowledge_tag_public_id (public_id),
    KEY idx_knowledge_tag_parent (parent_tag_id),
    KEY idx_knowledge_tag_merged (merged_into_tag_id),
    CONSTRAINT fk_knowledge_tag_parent FOREIGN KEY (parent_tag_id) REFERENCES knowledge_tag (id),
    CONSTRAINT fk_knowledge_tag_merged FOREIGN KEY (merged_into_tag_id) REFERENCES knowledge_tag (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE knowledge_entry (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    branch_id BIGINT UNSIGNED NULL,
    branch_assignment_source VARCHAR(24) NULL,
    branch_assigned_at DATETIME(6) NULL,
    title VARCHAR(255) NOT NULL,
    buffer_status VARCHAR(32) NOT NULL,
    buffer_entered_at DATETIME(6) NULL,
    organization_note TEXT NULL,
    source_analysis_task_id BIGINT UNSIGNED NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_knowledge_entry_public_id (public_id),
    KEY idx_knowledge_entry_branch_updated (branch_id, updated_at, id),
    KEY idx_knowledge_entry_buffer (buffer_status, buffer_entered_at, id),
    KEY idx_knowledge_entry_assignment (branch_assignment_source, branch_assigned_at, id),
    KEY idx_knowledge_entry_source_task (source_analysis_task_id),
    CONSTRAINT fk_knowledge_entry_branch FOREIGN KEY (branch_id) REFERENCES knowledge_branch (id),
    CONSTRAINT fk_knowledge_entry_source_task FOREIGN KEY (source_analysis_task_id) REFERENCES analysis_task (id),
    CONSTRAINT chk_knowledge_entry_buffer_status
        CHECK (buffer_status IN ('in_buffer', 'assigned')),
    CONSTRAINT chk_knowledge_entry_branch_assignment_source
        CHECK (branch_assignment_source IS NULL
               OR branch_assignment_source IN ('cluster_auto', 'user_manual', 'cluster_accepted', 'cluster_adjusted', 'unknown')),
    CONSTRAINT chk_knowledge_entry_buffer_branch
        CHECK ((buffer_status = 'in_buffer' AND branch_id IS NULL)
               OR (buffer_status = 'assigned' AND branch_id IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE entry_tag_link (
    entry_id BIGINT UNSIGNED NOT NULL,
    tag_id BIGINT UNSIGNED NOT NULL,
    linked_at DATETIME(6) NOT NULL,
    linked_by VARCHAR(32) NOT NULL,
    PRIMARY KEY (entry_id, tag_id),
    KEY idx_entry_tag_link_tag (tag_id),
    CONSTRAINT fk_entry_tag_link_entry FOREIGN KEY (entry_id) REFERENCES knowledge_entry (id),
    CONSTRAINT fk_entry_tag_link_tag FOREIGN KEY (tag_id) REFERENCES knowledge_tag (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE knowledge_point (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    entry_id BIGINT UNSIGNED NOT NULL,
    title VARCHAR(255) NOT NULL,
    content JSON NOT NULL,
    knowledge_type VARCHAR(32) NOT NULL,
    lifecycle_status VARCHAR(24) NOT NULL,
    dependency_review_status VARCHAR(24) NULL,
    source_verification_status VARCHAR(32) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_knowledge_point_public_id (public_id),
    KEY idx_knowledge_point_entry_lifecycle (entry_id, lifecycle_status, updated_at),
    KEY idx_knowledge_point_lifecycle_type (lifecycle_status, knowledge_type, updated_at),
    CONSTRAINT fk_knowledge_point_entry FOREIGN KEY (entry_id) REFERENCES knowledge_entry (id),
    CONSTRAINT chk_knowledge_point_knowledge_type
        CHECK (knowledge_type IN ('事实记忆型', '概念理解型', '操作技能型', '应用实践型', '综合知识型')),
    CONSTRAINT chk_knowledge_point_lifecycle_status
        CHECK (lifecycle_status IN ('待整理', '待确认', '有效', '待复核', '已归档', '已废弃'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE content_unit (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    title VARCHAR(255) NOT NULL,
    body JSON NOT NULL,
    unit_order INT UNSIGNED NOT NULL,
    candidate_status VARCHAR(24) NOT NULL,
    prerequisite_spec JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_content_unit_public_id (public_id),
    UNIQUE KEY uk_content_unit_point_order (knowledge_point_id, unit_order),
    UNIQUE KEY uk_content_unit_id_point (id, knowledge_point_id),
    CONSTRAINT fk_content_unit_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT chk_content_unit_candidate_status
        CHECK (candidate_status IN ('candidate', 'confirmed', 'rejected'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE content_unit_history (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    content_unit_id BIGINT UNSIGNED NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    action VARCHAR(24) NOT NULL,
    before_snapshot JSON NULL,
    after_snapshot JSON NULL,
    actor VARCHAR(32) NOT NULL,
    reason TEXT NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_content_unit_history_unit (content_unit_id, occurred_at),
    KEY idx_content_unit_history_point (knowledge_point_id, occurred_at),
    CONSTRAINT fk_content_unit_history_unit FOREIGN KEY (content_unit_id) REFERENCES content_unit (id),
    CONSTRAINT fk_content_unit_history_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT chk_content_unit_history_action
        CHECK (action IN ('create', 'edit', 'reorder', 'merge', 'delete', 'confirm', 'reject'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE knowledge_version (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    version_number INT UNSIGNED NOT NULL,
    content_snapshot JSON NOT NULL,
    change_summary TEXT NOT NULL,
    source_analysis_task_id BIGINT UNSIGNED NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_knowledge_version_public_id (public_id),
    UNIQUE KEY uk_knowledge_version_point_version (knowledge_point_id, version_number),
    KEY idx_knowledge_version_source_task (source_analysis_task_id),
    CONSTRAINT fk_knowledge_version_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT fk_knowledge_version_source_task FOREIGN KEY (source_analysis_task_id) REFERENCES analysis_task (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE knowledge_dependency (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    prerequisite_knowledge_point_id BIGINT UNSIGNED NOT NULL,
    dependent_knowledge_point_id BIGINT UNSIGNED NOT NULL,
    source_layer CHAR(2) NOT NULL,
    dependency_kind VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    confidence DECIMAL(5,2) NULL,
    rationale TEXT NOT NULL,
    evidence_snapshot JSON NULL,
    confirmed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_knowledge_dependency_public_id (public_id),
    UNIQUE KEY uk_knowledge_dependency_endpoints (prerequisite_knowledge_point_id, dependent_knowledge_point_id),
    KEY idx_knowledge_dependency_prereq_status (prerequisite_knowledge_point_id, status, created_at, id),
    KEY idx_knowledge_dependency_dependent_status (dependent_knowledge_point_id, status, created_at, id),
    CONSTRAINT fk_knowledge_dependency_prereq FOREIGN KEY (prerequisite_knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT fk_knowledge_dependency_dependent FOREIGN KEY (dependent_knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT chk_knowledge_dependency_source_layer CHECK (source_layer IN ('L0', 'L1', 'L2', 'L3')),
    CONSTRAINT chk_knowledge_dependency_kind CHECK (dependency_kind IN ('hard', 'non_hard')),
    CONSTRAINT chk_knowledge_dependency_status CHECK (status IN ('pending', 'active')),
    CONSTRAINT chk_knowledge_dependency_no_self
        CHECK (prerequisite_knowledge_point_id <> dependent_knowledge_point_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Q-06 例外外键由 T111 的独立迁移 V2 追加；本表仅创建可空依赖列与历史字段
CREATE TABLE dependency_history (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    dependency_id BIGINT UNSIGNED NULL,
    prerequisite_public_id BINARY(16) NOT NULL,
    dependent_public_id BINARY(16) NOT NULL,
    event_type VARCHAR(16) NOT NULL,
    before_snapshot JSON NULL,
    after_snapshot JSON NULL,
    decision_reason TEXT NOT NULL,
    actor VARCHAR(32) NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_dependency_history_occurred (occurred_at, id),
    CONSTRAINT chk_dependency_history_event_type
        CHECK (event_type IN ('proposed', 'confirmed', 'rejected', 'changed', 'revoked', 'archived'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE dependency_review (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    dependency_id BIGINT UNSIGNED NULL,
    trigger_reason TEXT NOT NULL,
    impact_snapshot JSON NOT NULL,
    status VARCHAR(16) NOT NULL,
    resolution TEXT NULL,
    created_at DATETIME(6) NOT NULL,
    resolved_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    KEY idx_dependency_review_point (knowledge_point_id, status),
    KEY idx_dependency_review_dependency (dependency_id),
    CONSTRAINT fk_dependency_review_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT fk_dependency_review_dependency FOREIGN KEY (dependency_id) REFERENCES knowledge_dependency (id),
    CONSTRAINT chk_dependency_review_status CHECK (status IN ('pending', 'resolved', 'dismissed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE cluster_record (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    algorithm_name VARCHAR(100) NOT NULL,
    algorithm_version VARCHAR(64) NOT NULL,
    parameter_version VARCHAR(64) NOT NULL,
    threshold DECIMAL(5,2) NOT NULL,
    result_status VARCHAR(24) NOT NULL,
    input_snapshot JSON NOT NULL,
    result_snapshot JSON NULL,
    started_at DATETIME(6) NOT NULL,
    completed_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_cluster_record_public_id (public_id),
    CONSTRAINT chk_cluster_record_result_status
        CHECK (result_status IN ('completed', 'unable_to_determine', 'failed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE cluster_member (
    cluster_record_id BIGINT UNSIGNED NOT NULL,
    cluster_key VARCHAR(64) NOT NULL,
    entry_id BIGINT UNSIGNED NOT NULL,
    similarity_min DECIMAL(5,2) NOT NULL,
    feature_version VARCHAR(64) NOT NULL,
    PRIMARY KEY (cluster_record_id, cluster_key, entry_id),
    KEY idx_cluster_member_entry (entry_id),
    CONSTRAINT fk_cluster_member_record FOREIGN KEY (cluster_record_id) REFERENCES cluster_record (id),
    CONSTRAINT fk_cluster_member_entry FOREIGN KEY (entry_id) REFERENCES knowledge_entry (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE branch_proposal (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    cluster_record_id BIGINT UNSIGNED NULL,
    proposed_name VARCHAR(255) NOT NULL,
    proposed_description TEXT NULL,
    rationale TEXT NOT NULL,
    proposal_source VARCHAR(32) NOT NULL,
    status VARCHAR(16) NOT NULL,
    decision_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_branch_proposal_public_id (public_id),
    KEY idx_branch_proposal_cluster (cluster_record_id),
    CONSTRAINT fk_branch_proposal_cluster FOREIGN KEY (cluster_record_id) REFERENCES cluster_record (id),
    CONSTRAINT chk_branch_proposal_status
        CHECK (status IN ('pending', 'accepted', 'rejected', 'revoked'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE knowledge_source_link (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    original_file_id BIGINT UNSIGNED NOT NULL,
    parsing_artifact_id BIGINT UNSIGNED NULL,
    locator_type VARCHAR(24) NOT NULL,
    locator_value VARCHAR(512) NULL,
    verification_status VARCHAR(32) NULL,
    source_snapshot JSON NOT NULL,
    linked_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_knowledge_source_link_public_id (public_id),
    KEY idx_knowledge_source_link_point_status (knowledge_point_id, verification_status),
    KEY idx_knowledge_source_link_file_artifact (original_file_id, parsing_artifact_id),
    KEY idx_knowledge_source_link_artifact_file (parsing_artifact_id, original_file_id),
    CONSTRAINT fk_knowledge_source_link_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT fk_knowledge_source_link_file FOREIGN KEY (original_file_id) REFERENCES original_file (id),
    CONSTRAINT fk_knowledge_source_link_artifact_file
        FOREIGN KEY (parsing_artifact_id, original_file_id) REFERENCES parsing_artifact (id, original_file_id),
    CONSTRAINT chk_knowledge_source_link_locator_type
        CHECK (locator_type IN ('page', 'section', 'paragraph', 'unspecified'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 5. 知识评估中心
-- ----------------------------------------------------------------------------
CREATE TABLE assessment_record (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    knowledge_version_id BIGINT UNSIGNED NOT NULL,
    mastery_value DECIMAL(5,2) NULL,
    assessment_status VARCHAR(24) NOT NULL,
    confidence_value DECIMAL(5,2) NULL,
    confidence_status VARCHAR(24) NULL,
    evidence_coverage JSON NOT NULL,
    calculation_basis JSON NOT NULL,
    algorithm_version VARCHAR(64) NULL,
    rule_version_id BIGINT UNSIGNED NULL,
    assessed_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_assessment_record_public_id (public_id),
    UNIQUE KEY uk_assessment_record_id_point (id, knowledge_point_id),
    KEY idx_assessment_record_point_assessed (knowledge_point_id, assessed_at, id),
    KEY idx_assessment_record_status_assessed (assessment_status, assessed_at),
    KEY idx_assessment_record_rule_version (rule_version_id),
    CONSTRAINT fk_assessment_record_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT fk_assessment_record_version FOREIGN KEY (knowledge_version_id) REFERENCES knowledge_version (id),
    CONSTRAINT fk_assessment_record_rule_version FOREIGN KEY (rule_version_id) REFERENCES config_rule_version (id),
    CONSTRAINT chk_assessment_record_mastery_range
        CHECK (mastery_value IS NULL OR (mastery_value >= 0 AND mastery_value <= 100)),
    CONSTRAINT chk_assessment_record_confidence_range
        CHECK (confidence_value IS NULL OR (confidence_value >= 0 AND confidence_value <= 100))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE knowledge_mastery (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    current_mastery DECIMAL(5,2) NULL,
    assessment_status VARCHAR(24) NOT NULL,
    confidence_value DECIMAL(5,2) NULL,
    confidence_status VARCHAR(24) NULL,
    latest_assessment_id BIGINT UNSIGNED NULL,
    latest_assessed_at DATETIME(6) NULL,
    current_knowledge_version_id BIGINT UNSIGNED NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_knowledge_mastery_point (knowledge_point_id),
    KEY idx_knowledge_mastery_latest_assessment (latest_assessment_id),
    KEY idx_knowledge_mastery_version (current_knowledge_version_id),
    CONSTRAINT fk_knowledge_mastery_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT fk_knowledge_mastery_latest_assessment FOREIGN KEY (latest_assessment_id) REFERENCES assessment_record (id),
    CONSTRAINT fk_knowledge_mastery_version FOREIGN KEY (current_knowledge_version_id) REFERENCES knowledge_version (id),
    CONSTRAINT chk_knowledge_mastery_mastery_range
        CHECK (current_mastery IS NULL OR (current_mastery >= 0 AND current_mastery <= 100)),
    CONSTRAINT chk_knowledge_mastery_confidence_range
        CHECK (confidence_value IS NULL OR (confidence_value >= 0 AND confidence_value <= 100))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE evidence_validity_policy (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    evidence_type VARCHAR(32) NOT NULL,
    validity_duration_seconds BIGINT UNSIGNED NULL,
    policy_status VARCHAR(24) NOT NULL,
    start_basis VARCHAR(64) NULL,
    policy_version VARCHAR(64) NOT NULL,
    effective_from DATETIME(6) NOT NULL,
    effective_to DATETIME(6) NULL,
    rationale TEXT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_evidence_validity_policy_type_version (evidence_type, policy_version),
    CONSTRAINT chk_evidence_validity_policy_evidence_type
        CHECK (evidence_type IN ('test', 'self_assessment', 'understanding', 'application')),
    CONSTRAINT chk_evidence_validity_policy_policy_status
        CHECK (policy_status IN ('undetermined', 'proposed', 'validated', 'active')),
    CONSTRAINT chk_evidence_validity_policy_window
        CHECK (effective_to IS NULL OR effective_to > effective_from)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE assessment_question (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    knowledge_version_id BIGINT UNSIGNED NOT NULL,
    question_type VARCHAR(24) NOT NULL,
    stem JSON NOT NULL,
    answer_snapshot JSON NOT NULL,
    scoring_rule JSON NOT NULL,
    difficulty VARCHAR(24) NULL,
    source_type VARCHAR(24) NOT NULL,
    validity_status VARCHAR(24) NOT NULL,
    current_version INT UNSIGNED NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_assessment_question_public_id (public_id),
    UNIQUE KEY uk_assessment_question_id_point (id, knowledge_point_id),
    KEY idx_assessment_question_point (knowledge_point_id),
    KEY idx_assessment_question_version (knowledge_version_id),
    CONSTRAINT fk_assessment_question_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT fk_assessment_question_version FOREIGN KEY (knowledge_version_id) REFERENCES knowledge_version (id),
    CONSTRAINT chk_assessment_question_source_type
        CHECK (source_type IN ('user_created', 'example'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE assessment_question_version (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    question_id BIGINT UNSIGNED NOT NULL,
    version_number INT UNSIGNED NOT NULL,
    question_snapshot JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_assessment_question_version_number (question_id, version_number),
    UNIQUE KEY uk_assessment_question_version_id_question (id, question_id),
    CONSTRAINT fk_assessment_question_version_question FOREIGN KEY (question_id) REFERENCES assessment_question (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE assessment_attempt (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    question_id BIGINT UNSIGNED NOT NULL,
    question_version_id BIGINT UNSIGNED NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    answer_snapshot JSON NOT NULL,
    score DECIMAL(5,2) NULL,
    scoring_basis JSON NULL,
    attempt_status VARCHAR(24) NOT NULL,
    submitted_at DATETIME(6) NOT NULL,
    reviewed_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_assessment_attempt_public_id (public_id),
    UNIQUE KEY uk_assessment_attempt_id_point (id, knowledge_point_id),
    KEY idx_assessment_attempt_point_submitted (knowledge_point_id, submitted_at, id),
    KEY idx_assessment_attempt_question_submitted (question_id, submitted_at),
    KEY idx_assessment_attempt_version_question (question_version_id, question_id),
    KEY idx_assessment_attempt_question_point (question_id, knowledge_point_id),
    CONSTRAINT fk_assessment_attempt_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT fk_assessment_attempt_version_question
        FOREIGN KEY (question_version_id, question_id) REFERENCES assessment_question_version (id, question_id),
    CONSTRAINT fk_assessment_attempt_question_point
        FOREIGN KEY (question_id, knowledge_point_id) REFERENCES assessment_question (id, knowledge_point_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE assessment_evidence (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    assessment_record_id BIGINT UNSIGNED NULL,
    evidence_type VARCHAR(32) NOT NULL,
    evidence_value JSON NOT NULL,
    evidence_weight DECIMAL(5,2) NULL,
    validity_status VARCHAR(24) NOT NULL,
    evidence_time DATETIME(6) NOT NULL,
    collected_at DATETIME(6) NOT NULL,
    last_verified_at DATETIME(6) NULL,
    knowledge_version_id BIGINT UNSIGNED NULL,
    source_attempt_id BIGINT UNSIGNED NULL,
    source_ref JSON NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_assessment_evidence_public_id (public_id),
    UNIQUE KEY uk_assessment_evidence_source_attempt (source_attempt_id),
    KEY idx_assessment_evidence_point_type_time (knowledge_point_id, evidence_type, evidence_time, id),
    KEY idx_assessment_evidence_record_point (assessment_record_id, knowledge_point_id),
    KEY idx_assessment_evidence_version (knowledge_version_id),
    CONSTRAINT fk_assessment_evidence_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT fk_assessment_evidence_record_point
        FOREIGN KEY (assessment_record_id, knowledge_point_id) REFERENCES assessment_record (id, knowledge_point_id),
    CONSTRAINT fk_assessment_evidence_version FOREIGN KEY (knowledge_version_id) REFERENCES knowledge_version (id),
    CONSTRAINT fk_assessment_evidence_source_attempt FOREIGN KEY (source_attempt_id) REFERENCES assessment_attempt (id),
    CONSTRAINT chk_assessment_evidence_evidence_type
        CHECK (evidence_type IN ('test', 'self_assessment', 'understanding', 'application')),
    CONSTRAINT chk_assessment_evidence_test_attempt
        CHECK (evidence_type <> 'test' OR source_attempt_id IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE evidence_review (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    evidence_id BIGINT UNSIGNED NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    trigger_reason TEXT NOT NULL,
    impact_snapshot JSON NOT NULL,
    status VARCHAR(24) NOT NULL,
    resolution TEXT NULL,
    created_at DATETIME(6) NOT NULL,
    resolved_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    KEY idx_evidence_review_evidence (evidence_id),
    KEY idx_evidence_review_point (knowledge_point_id, status),
    CONSTRAINT fk_evidence_review_evidence FOREIGN KEY (evidence_id) REFERENCES assessment_evidence (id),
    CONSTRAINT fk_evidence_review_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE evidence_review_history (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    review_id BIGINT UNSIGNED NOT NULL,
    action VARCHAR(32) NOT NULL,
    before_snapshot JSON NULL,
    after_snapshot JSON NULL,
    rationale TEXT NOT NULL,
    actor VARCHAR(32) NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_evidence_review_history_review (review_id, occurred_at),
    CONSTRAINT fk_evidence_review_history_review FOREIGN KEY (review_id) REFERENCES evidence_review (id),
    CONSTRAINT chk_evidence_review_history_action
        CHECK (action IN ('confirm_valid', 'confirm_invalid', 'supplement', 'replace', 'comment'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE wrong_cause_tag (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tag_code VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    tag_name VARCHAR(255) NOT NULL,
    enabled TINYINT(1) NOT NULL,
    sort_order INT UNSIGNED NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_wrong_cause_tag_code (tag_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE wrong_answer_record (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    assessment_attempt_id BIGINT UNSIGNED NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    knowledge_version_id BIGINT UNSIGNED NULL,
    occurred_at DATETIME(6) NOT NULL,
    handling_status VARCHAR(24) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_wrong_answer_record_attempt (assessment_attempt_id),
    KEY idx_wrong_answer_record_point (knowledge_point_id),
    KEY idx_wrong_answer_record_version (knowledge_version_id),
    KEY idx_wrong_answer_record_attempt_point (assessment_attempt_id, knowledge_point_id),
    CONSTRAINT fk_wrong_answer_record_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT fk_wrong_answer_record_version FOREIGN KEY (knowledge_version_id) REFERENCES knowledge_version (id),
    CONSTRAINT fk_wrong_answer_record_attempt_point
        FOREIGN KEY (assessment_attempt_id, knowledge_point_id) REFERENCES assessment_attempt (id, knowledge_point_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE wrong_answer_cause_link (
    wrong_answer_id BIGINT UNSIGNED NOT NULL,
    cause_tag_id BIGINT UNSIGNED NOT NULL,
    is_primary TINYINT(1) NOT NULL,
    attribution_source VARCHAR(32) NOT NULL,
    confirmation_status VARCHAR(24) NOT NULL,
    linked_at DATETIME(6) NOT NULL,
    PRIMARY KEY (wrong_answer_id, cause_tag_id),
    KEY idx_wrong_answer_cause_tag (cause_tag_id),
    CONSTRAINT fk_wrong_answer_cause_link_answer FOREIGN KEY (wrong_answer_id) REFERENCES wrong_answer_record (id),
    CONSTRAINT fk_wrong_answer_cause_link_tag FOREIGN KEY (cause_tag_id) REFERENCES wrong_cause_tag (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE wrong_cause_history (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    wrong_answer_id BIGINT UNSIGNED NOT NULL,
    before_snapshot JSON NULL,
    after_snapshot JSON NULL,
    action VARCHAR(24) NOT NULL,
    rationale TEXT NOT NULL,
    actor VARCHAR(32) NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_wrong_cause_history_answer (wrong_answer_id, occurred_at),
    CONSTRAINT fk_wrong_cause_history_answer FOREIGN KEY (wrong_answer_id) REFERENCES wrong_answer_record (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 6. 学习计划中心
-- ----------------------------------------------------------------------------
CREATE TABLE learning_goal (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    goal_name VARCHAR(255) NOT NULL,
    goal_description TEXT NULL,
    goal_type VARCHAR(64) NOT NULL,
    user_priority INT NOT NULL,
    status VARCHAR(24) NOT NULL,
    start_time DATETIME(6) NOT NULL,
    end_time DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_learning_goal_public_id (public_id),
    CONSTRAINT chk_learning_goal_time_window
        CHECK (end_time IS NULL OR end_time >= start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE learning_goal_link (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    goal_id BIGINT UNSIGNED NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    link_status VARCHAR(24) NOT NULL,
    relevance_level DECIMAL(5,2) NULL,
    target_level VARCHAR(32) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_learning_goal_link_goal_point (goal_id, knowledge_point_id),
    KEY idx_learning_goal_link_point (knowledge_point_id),
    CONSTRAINT fk_learning_goal_link_goal FOREIGN KEY (goal_id) REFERENCES learning_goal (id),
    CONSTRAINT fk_learning_goal_link_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT chk_learning_goal_link_target_level
        CHECK (target_level IN ('了解', '理解', '掌握', '熟练应用'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE learning_goal_history (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    goal_id BIGINT UNSIGNED NOT NULL,
    event_type VARCHAR(24) NOT NULL,
    before_snapshot JSON NULL,
    after_snapshot JSON NULL,
    reason TEXT NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_learning_goal_history_goal (goal_id, occurred_at),
    CONSTRAINT fk_learning_goal_history_goal FOREIGN KEY (goal_id) REFERENCES learning_goal (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE learning_plan_version (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    version_number INT UNSIGNED NOT NULL,
    parent_version_id BIGINT UNSIGNED NULL,
    status VARCHAR(16) NOT NULL,
    active_flag TINYINT GENERATED ALWAYS AS (IF(status = 'active', 1, NULL)) STORED,
    plan_snapshot JSON NOT NULL,
    goal_snapshot JSON NOT NULL,
    dependency_snapshot JSON NOT NULL,
    estimate_snapshot JSON NOT NULL,
    daily_budget_snapshot JSON NOT NULL,
    generation_basis JSON NOT NULL,
    adaptation_proposal_id BIGINT UNSIGNED NULL,
    effective_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_learning_plan_version_public_id (public_id),
    UNIQUE KEY uk_learning_plan_version_active_flag (active_flag),
    KEY idx_learning_plan_version_parent (parent_version_id),
    KEY idx_learning_plan_version_proposal (adaptation_proposal_id),
    CONSTRAINT fk_learning_plan_version_parent FOREIGN KEY (parent_version_id) REFERENCES learning_plan_version (id),
    CONSTRAINT chk_learning_plan_version_status
        CHECK (status IN ('draft', 'active', 'superseded', 'failed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE adaptation_proposal (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    current_plan_version_id BIGINT UNSIGNED NOT NULL,
    proposed_plan_snapshot JSON NOT NULL,
    diff_snapshot JSON NOT NULL,
    reason_snapshot JSON NOT NULL,
    basis_snapshot JSON NOT NULL,
    status VARCHAR(16) NOT NULL,
    decision_reason TEXT NULL,
    created_at DATETIME(6) NOT NULL,
    decided_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_adaptation_proposal_public_id (public_id),
    KEY idx_adaptation_proposal_plan (current_plan_version_id),
    CONSTRAINT fk_adaptation_proposal_plan FOREIGN KEY (current_plan_version_id) REFERENCES learning_plan_version (id),
    CONSTRAINT chk_adaptation_proposal_status
        CHECK (status IN ('pending', 'accepted', 'rejected', 'deferred'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE learning_plan_version
    ADD CONSTRAINT fk_learning_plan_version_proposal
    FOREIGN KEY (adaptation_proposal_id) REFERENCES adaptation_proposal (id);

CREATE TABLE daily_task_group (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    plan_version_id BIGINT UNSIGNED NOT NULL,
    task_date DATE NOT NULL,
    group_order INT UNSIGNED NOT NULL,
    daily_budget_minutes INT UNSIGNED NOT NULL,
    allocated_minutes INT UNSIGNED NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_daily_task_group_order (plan_version_id, task_date, group_order),
    UNIQUE KEY uk_daily_task_group_id_plan_date (id, plan_version_id, task_date),
    CONSTRAINT fk_daily_task_group_plan FOREIGN KEY (plan_version_id) REFERENCES learning_plan_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE learning_task (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    plan_version_id BIGINT UNSIGNED NOT NULL,
    daily_task_group_id BIGINT UNSIGNED NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    task_date DATE NOT NULL,
    task_order INT UNSIGNED NOT NULL,
    allocated_minutes INT UNSIGNED NOT NULL,
    estimated_minutes_snapshot INT UNSIGNED NULL,
    primary_mode VARCHAR(24) NOT NULL,
    task_status VARCHAR(24) NOT NULL,
    execution_marker VARCHAR(24) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_learning_task_public_id (public_id),
    UNIQUE KEY uk_learning_task_id_plan_point (id, plan_version_id, knowledge_point_id),
    UNIQUE KEY uk_learning_task_id_point (id, knowledge_point_id),
    KEY idx_learning_task_plan_date_order (plan_version_id, task_date, task_order, id),
    KEY idx_learning_task_status_date (task_status, task_date, id),
    KEY idx_learning_task_point_date (knowledge_point_id, task_date, id),
    KEY idx_learning_task_group_plan_date (daily_task_group_id, plan_version_id, task_date),
    CONSTRAINT fk_learning_task_plan FOREIGN KEY (plan_version_id) REFERENCES learning_plan_version (id),
    CONSTRAINT fk_learning_task_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT fk_learning_task_group_plan_date
        FOREIGN KEY (daily_task_group_id, plan_version_id, task_date)
        REFERENCES daily_task_group (id, plan_version_id, task_date),
    CONSTRAINT chk_learning_task_primary_mode
        CHECK (primary_mode IN ('新知识学习', '薄弱巩固', '周期复习')),
    CONSTRAINT chk_learning_task_task_status
        CHECK (task_status IN ('待开始', '进行中', '已完成', '已延期', '已跳过', '已取消')),
    CONSTRAINT chk_learning_task_execution_marker
        CHECK (execution_marker IS NULL OR execution_marker IN ('受限执行', '阶段性完成'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE task_status_history (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    learning_task_id BIGINT UNSIGNED NOT NULL,
    from_status VARCHAR(24) NULL,
    to_status VARCHAR(24) NOT NULL,
    execution_marker_before VARCHAR(24) NULL,
    execution_marker_after VARCHAR(24) NULL,
    reason TEXT NOT NULL,
    actor VARCHAR(32) NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_task_status_history_task (learning_task_id, occurred_at),
    CONSTRAINT fk_task_status_history_task FOREIGN KEY (learning_task_id) REFERENCES learning_task (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE learning_time_record (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    learning_task_id BIGINT UNSIGNED NOT NULL,
    plan_version_id BIGINT UNSIGNED NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    started_at DATETIME(6) NOT NULL,
    ended_at DATETIME(6) NOT NULL,
    actual_duration_seconds INT UNSIGNED NOT NULL,
    record_status VARCHAR(24) NOT NULL,
    correction_of_record_id BIGINT UNSIGNED NULL,
    note TEXT NULL,
    recorded_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_learning_time_record_public_id (public_id),
    KEY idx_learning_time_record_task_recorded (learning_task_id, recorded_at),
    KEY idx_learning_time_record_task_composite (learning_task_id, plan_version_id, knowledge_point_id),
    KEY idx_learning_time_record_correction (correction_of_record_id),
    CONSTRAINT fk_learning_time_record_task_composite
        FOREIGN KEY (learning_task_id, plan_version_id, knowledge_point_id)
        REFERENCES learning_task (id, plan_version_id, knowledge_point_id),
    CONSTRAINT fk_learning_time_record_correction FOREIGN KEY (correction_of_record_id) REFERENCES learning_time_record (id),
    CONSTRAINT chk_learning_time_record_window CHECK (ended_at >= started_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE learning_time_estimate (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    system_estimated_minutes INT UNSIGNED NULL,
    user_override_minutes INT UNSIGNED NULL,
    adopted_minutes INT UNSIGNED NULL,
    estimate_status VARCHAR(24) NOT NULL,
    basis_snapshot JSON NOT NULL,
    estimate_version INT UNSIGNED NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_learning_time_estimate_point (knowledge_point_id),
    CONSTRAINT fk_learning_time_estimate_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT chk_learning_time_estimate_status
        CHECK (estimate_status IN ('complete', 'incomplete', 'unable_to_estimate', 'conservative'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE learning_time_estimate_history (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    estimate_version INT UNSIGNED NOT NULL,
    system_estimated_minutes INT UNSIGNED NULL,
    user_override_minutes INT UNSIGNED NULL,
    adopted_minutes INT UNSIGNED NULL,
    basis_snapshot JSON NOT NULL,
    change_reason TEXT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_learning_time_estimate_history_point (knowledge_point_id, created_at),
    CONSTRAINT fk_learning_time_estimate_history_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE learning_time_calibration (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    knowledge_point_id BIGINT UNSIGNED NULL,
    learning_mode VARCHAR(24) NOT NULL,
    sample_count INT UNSIGNED NOT NULL,
    sample_range_start DATETIME(6) NOT NULL,
    sample_range_end DATETIME(6) NOT NULL,
    median_minutes INT UNSIGNED NOT NULL,
    outlier_record_ids JSON NOT NULL,
    proposal_minutes INT UNSIGNED NOT NULL,
    status VARCHAR(24) NOT NULL,
    user_decision_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_learning_time_calibration_point (knowledge_point_id),
    CONSTRAINT fk_learning_time_calibration_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE learning_readiness (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    plan_version_id BIGINT UNSIGNED NOT NULL,
    readiness_status VARCHAR(24) NOT NULL,
    reason_snapshot JSON NOT NULL,
    dependency_snapshot JSON NOT NULL,
    mastery_snapshot JSON NOT NULL,
    confidence_snapshot JSON NOT NULL,
    calculated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_learning_readiness_plan_point (plan_version_id, knowledge_point_id),
    KEY idx_learning_readiness_point (knowledge_point_id),
    CONSTRAINT fk_learning_readiness_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id),
    CONSTRAINT fk_learning_readiness_plan FOREIGN KEY (plan_version_id) REFERENCES learning_plan_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE learning_priority (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    plan_version_id BIGINT UNSIGNED NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    rank_order INT UNSIGNED NOT NULL,
    factor_scores JSON NOT NULL,
    explanation TEXT NOT NULL,
    calculated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_learning_priority_plan_rank (plan_version_id, rank_order),
    KEY idx_learning_priority_point (knowledge_point_id),
    CONSTRAINT fk_learning_priority_plan FOREIGN KEY (plan_version_id) REFERENCES learning_plan_version (id),
    CONSTRAINT fk_learning_priority_point FOREIGN KEY (knowledge_point_id) REFERENCES knowledge_point (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 7. 学习分析中心
-- ----------------------------------------------------------------------------
CREATE TABLE learning_report (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    report_type VARCHAR(32) NOT NULL,
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    data_cutoff_at DATETIME(6) NOT NULL,
    generated_at DATETIME(6) NOT NULL,
    calculation_version VARCHAR(64) NOT NULL,
    scope_snapshot JSON NOT NULL,
    status VARCHAR(24) NOT NULL,
    failure_reason TEXT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_learning_report_public_id (public_id),
    KEY idx_learning_report_period (period_start, period_end, report_type, generated_at),
    CONSTRAINT chk_learning_report_status
        CHECK (status IN ('succeeded', 'failed', 'insufficient_data')),
    CONSTRAINT chk_learning_report_period CHECK (period_end >= period_start)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE learning_report_metric (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    report_id BIGINT UNSIGNED NOT NULL,
    metric_code VARCHAR(64) NOT NULL,
    metric_name_snapshot VARCHAR(255) NOT NULL,
    metric_value DECIMAL(5,2) NULL,
    numerator BIGINT UNSIGNED NULL,
    denominator BIGINT UNSIGNED NULL,
    unit VARCHAR(32) NOT NULL,
    sample_count INT UNSIGNED NOT NULL,
    data_scope_snapshot JSON NOT NULL,
    source_reference_snapshot JSON NOT NULL,
    result_status VARCHAR(24) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_learning_report_metric_report (report_id),
    CONSTRAINT fk_learning_report_metric_report FOREIGN KEY (report_id) REFERENCES learning_report (id),
    CONSTRAINT chk_learning_report_metric_metric_code
        CHECK (metric_code IN ('parse_success_rate', 'point_extraction_usability_rate',
                               'auto_classification_accuracy', 'knowledge_entry_time_saving_rate',
                               'effective_plan_completion_rate', 'mastery_effective_improvement_rate')),
    CONSTRAINT chk_learning_report_metric_result_status
        CHECK (result_status IN ('valid', 'no_data', 'insufficient_sample', 'abnormal', 'calculation_failed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE quality_scan (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    scan_scope JSON NOT NULL,
    rule_version VARCHAR(64) NOT NULL,
    started_at DATETIME(6) NOT NULL,
    completed_at DATETIME(6) NULL,
    status VARCHAR(24) NOT NULL,
    summary_snapshot JSON NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE quality_issue (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    scan_id BIGINT UNSIGNED NOT NULL,
    issue_type VARCHAR(32) NOT NULL,
    object_type VARCHAR(32) NOT NULL,
    object_public_id BINARY(16) NOT NULL,
    severity VARCHAR(16) NOT NULL,
    evidence_location JSON NULL,
    detection_basis JSON NOT NULL,
    confidence DECIMAL(5,2) NULL,
    status VARCHAR(24) NOT NULL,
    first_detected_at DATETIME(6) NOT NULL,
    last_detected_at DATETIME(6) NOT NULL,
    related_issue_id BIGINT UNSIGNED NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_quality_issue_public_id (public_id),
    KEY idx_quality_issue_scan (scan_id),
    KEY idx_quality_issue_status_severity (status, severity, last_detected_at),
    KEY idx_quality_issue_related (related_issue_id),
    CONSTRAINT fk_quality_issue_scan FOREIGN KEY (scan_id) REFERENCES quality_scan (id),
    CONSTRAINT fk_quality_issue_related FOREIGN KEY (related_issue_id) REFERENCES quality_issue (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE quality_issue_history (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    quality_issue_id BIGINT UNSIGNED NOT NULL,
    action VARCHAR(24) NOT NULL,
    before_snapshot JSON NULL,
    after_snapshot JSON NULL,
    rationale TEXT NOT NULL,
    actor VARCHAR(32) NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_quality_issue_history_issue (quality_issue_id, occurred_at),
    CONSTRAINT fk_quality_issue_history_issue FOREIGN KEY (quality_issue_id) REFERENCES quality_issue (id),
    CONSTRAINT chk_quality_issue_history_action
        CHECK (action IN ('ignore', 'handle', 'correct', 'rescan', 'reopen'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 8. AI 模型、调用、用量与性能
-- ----------------------------------------------------------------------------
CREATE TABLE ai_model_config (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    display_name VARCHAR(255) NOT NULL,
    provider_name VARCHAR(128) NOT NULL,
    protocol_type VARCHAR(32) NOT NULL,
    api_base_url VARCHAR(2048) NOT NULL,
    api_key_ciphertext TEXT NULL,
    api_key_key_group_id BIGINT UNSIGNED NULL,
    api_key_key_version_id BIGINT UNSIGNED NULL,
    model_id VARCHAR(255) NOT NULL,
    enabled TINYINT(1) NOT NULL,
    connection_status VARCHAR(24) NOT NULL,
    context_length INT UNSIGNED NULL,
    capability_snapshot JSON NOT NULL,
    capability_validation_status JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_model_config_public_id (public_id),
    KEY idx_ai_model_config_key_group (api_key_key_group_id),
    KEY idx_ai_model_config_key_version (api_key_key_version_id),
    KEY idx_ai_model_config_key_version_group (api_key_key_version_id, api_key_key_group_id),
    CONSTRAINT fk_ai_model_config_key_group FOREIGN KEY (api_key_key_group_id) REFERENCES key_group (id),
    CONSTRAINT fk_ai_model_config_key_version FOREIGN KEY (api_key_key_version_id) REFERENCES key_version (id),
    CONSTRAINT fk_ai_model_config_key_version_group
        FOREIGN KEY (api_key_key_version_id, api_key_key_group_id) REFERENCES key_version (id, key_group_id),
    CONSTRAINT chk_ai_model_config_api_key_version
        CHECK (api_key_ciphertext IS NULL OR api_key_key_version_id IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ai_model_purpose_mapping (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    purpose_code VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    model_config_id BIGINT UNSIGNED NOT NULL,
    priority_order INT UNSIGNED NOT NULL,
    enabled TINYINT(1) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_ai_model_purpose_mapping_model (model_config_id),
    KEY idx_ai_model_purpose_mapping_purpose (purpose_code, priority_order),
    CONSTRAINT fk_ai_model_purpose_mapping_model FOREIGN KEY (model_config_id) REFERENCES ai_model_config (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ai_model_price_version (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    model_config_id BIGINT UNSIGNED NOT NULL,
    input_price_per_million DECIMAL(20,8) NULL,
    output_price_per_million DECIMAL(20,8) NULL,
    currency_code VARCHAR(8) NOT NULL,
    effective_from DATETIME(6) NOT NULL,
    effective_to DATETIME(6) NULL,
    source_note TEXT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_model_price_version_id_model (id, model_config_id),
    KEY idx_ai_model_price_version_model (model_config_id, effective_from),
    CONSTRAINT fk_ai_model_price_version_model FOREIGN KEY (model_config_id) REFERENCES ai_model_config (id),
    CONSTRAINT chk_ai_model_price_version_window
        CHECK (effective_to IS NULL OR effective_to > effective_from)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ai_task (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    task_type VARCHAR(64) NOT NULL,
    purpose_code VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    business_object_type VARCHAR(64) NOT NULL,
    business_object_id BIGINT UNSIGNED NOT NULL,
    status VARCHAR(24) NOT NULL,
    idempotency_key VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    created_at DATETIME(6) NOT NULL,
    completed_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_task_public_id (public_id),
    UNIQUE KEY uk_ai_task_idempotency_key (idempotency_key),
    KEY idx_ai_task_business_object (business_object_type, business_object_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ai_invocation (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    ai_task_id BIGINT UNSIGNED NOT NULL,
    request_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    retry_of_request_id VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL,
    idempotency_key VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    model_config_id BIGINT UNSIGNED NOT NULL,
    price_version_id BIGINT UNSIGNED NULL,
    purpose_code VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    status VARCHAR(16) NOT NULL,
    failure_category VARCHAR(64) NULL,
    provider_request_id VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL,
    input_tokens BIGINT UNSIGNED NOT NULL,
    output_tokens BIGINT UNSIGNED NOT NULL,
    total_tokens BIGINT UNSIGNED NULL,
    usage_truth_status VARCHAR(24) NOT NULL,
    estimated_cost DECIMAL(20,8) NULL,
    currency_code VARCHAR(8) NULL,
    started_at DATETIME(6) NULL,
    completed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_invocation_public_id (public_id),
    UNIQUE KEY uk_ai_invocation_request_id (request_id),
    KEY idx_ai_invocation_task_idempotency (ai_task_id, idempotency_key),
    KEY idx_ai_invocation_model_created (model_config_id, created_at, id),
    KEY idx_ai_invocation_purpose_created (purpose_code, created_at, id),
    KEY idx_ai_invocation_retry_of (retry_of_request_id),
    KEY idx_ai_invocation_price_model (price_version_id, model_config_id),
    CONSTRAINT fk_ai_invocation_task FOREIGN KEY (ai_task_id) REFERENCES ai_task (id),
    CONSTRAINT fk_ai_invocation_retry_of FOREIGN KEY (retry_of_request_id) REFERENCES ai_invocation (request_id),
    CONSTRAINT fk_ai_invocation_model FOREIGN KEY (model_config_id) REFERENCES ai_model_config (id),
    CONSTRAINT fk_ai_invocation_price_model
        FOREIGN KEY (price_version_id, model_config_id) REFERENCES ai_model_price_version (id, model_config_id),
    CONSTRAINT chk_ai_invocation_status
        CHECK (status IN ('pending', 'running', 'succeeded', 'failed')),
    CONSTRAINT chk_ai_invocation_usage_truth_status
        CHECK (usage_truth_status IN ('actual', 'estimated', 'pending_verification', 'unavailable')),
    CONSTRAINT chk_ai_invocation_retry_not_self
        CHECK (retry_of_request_id IS NULL OR retry_of_request_id <> request_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ai_usage_record (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    invocation_id BIGINT UNSIGNED NOT NULL,
    input_tokens BIGINT UNSIGNED NOT NULL,
    output_tokens BIGINT UNSIGNED NOT NULL,
    total_tokens BIGINT UNSIGNED NOT NULL,
    usage_status VARCHAR(24) NOT NULL,
    recorded_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_usage_record_invocation (invocation_id),
    CONSTRAINT fk_ai_usage_record_invocation FOREIGN KEY (invocation_id) REFERENCES ai_invocation (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ai_quota_policy (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    scope_type VARCHAR(16) NOT NULL,
    model_config_id BIGINT UNSIGNED NULL,
    period_type VARCHAR(16) NOT NULL,
    token_limit BIGINT UNSIGNED NOT NULL,
    enabled TINYINT(1) NOT NULL,
    effective_from DATETIME(6) NOT NULL,
    effective_to DATETIME(6) NULL,
    PRIMARY KEY (id),
    KEY idx_ai_quota_policy_model (model_config_id),
    CONSTRAINT fk_ai_quota_policy_model FOREIGN KEY (model_config_id) REFERENCES ai_model_config (id),
    CONSTRAINT chk_ai_quota_policy_scope_type
        CHECK (scope_type IN ('global', 'model', 'request')),
    CONSTRAINT chk_ai_quota_policy_period_type
        CHECK (period_type IN ('daily', 'monthly', 'per_request')),
    CONSTRAINT chk_ai_quota_policy_window
        CHECK (effective_to IS NULL OR effective_to > effective_from)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ai_quota_ledger (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    invocation_id BIGINT UNSIGNED NOT NULL,
    policy_id BIGINT UNSIGNED NOT NULL,
    event_type VARCHAR(16) NOT NULL,
    reserved_tokens BIGINT UNSIGNED NOT NULL,
    actual_tokens BIGINT UNSIGNED NULL,
    delta_tokens BIGINT NULL,
    period_start DATETIME(6) NOT NULL,
    period_end DATETIME(6) NOT NULL,
    timezone_name VARCHAR(64) NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    idempotency_key VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_quota_ledger_idempotency_key (idempotency_key),
    KEY idx_ai_quota_ledger_policy_period (policy_id, period_start, occurred_at),
    KEY idx_ai_quota_ledger_invocation (invocation_id),
    CONSTRAINT fk_ai_quota_ledger_invocation FOREIGN KEY (invocation_id) REFERENCES ai_invocation (id),
    CONSTRAINT fk_ai_quota_ledger_policy FOREIGN KEY (policy_id) REFERENCES ai_quota_policy (id),
    CONSTRAINT chk_ai_quota_ledger_event_type
        CHECK (event_type IN ('reserve', 'settle', 'release', 'adjust'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ai_invocation_metric (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    invocation_id BIGINT UNSIGNED NOT NULL,
    stage_code VARCHAR(32) NOT NULL,
    started_at DATETIME(6) NULL,
    ended_at DATETIME(6) NULL,
    duration_ms BIGINT UNSIGNED NULL,
    measurement_status VARCHAR(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_ai_invocation_metric_invocation_stage (invocation_id, stage_code),
    CONSTRAINT fk_ai_invocation_metric_invocation FOREIGN KEY (invocation_id) REFERENCES ai_invocation (id),
    CONSTRAINT chk_ai_invocation_metric_measurement_status
        CHECK (measurement_status IN ('measured', 'unavailable', 'failed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ai_benchmark_record (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    model_config_id BIGINT UNSIGNED NOT NULL,
    model_version VARCHAR(128) NOT NULL,
    adapter_version VARCHAR(64) NOT NULL,
    prompt_template_version VARCHAR(64) NOT NULL,
    environment_snapshot JSON NOT NULL,
    input_size_snapshot JSON NOT NULL,
    parameters_snapshot JSON NOT NULL,
    quality_result JSON NOT NULL,
    latency_result JSON NOT NULL,
    token_cost_result JSON NOT NULL,
    sample_count INT UNSIGNED NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_ai_benchmark_record_model (model_config_id),
    CONSTRAINT fk_ai_benchmark_record_model FOREIGN KEY (model_config_id) REFERENCES ai_model_config (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 9. 系统配置、偏好与通知
-- ----------------------------------------------------------------------------
CREATE TABLE system_config (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    config_key VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    config_group VARCHAR(64) NOT NULL,
    value_json JSON NOT NULL,
    value_type VARCHAR(32) NOT NULL,
    source_type VARCHAR(16) NOT NULL,
    sensitivity_level VARCHAR(24) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_system_config_key (config_key),
    CONSTRAINT chk_system_config_source_type
        CHECK (source_type IN ('default', 'user', 'experimental'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE system_config_version (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    config_key VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    version_number INT UNSIGNED NOT NULL,
    value_snapshot JSON NOT NULL,
    source_type VARCHAR(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_system_config_version_key (config_key, version_number),
    CONSTRAINT chk_system_config_version_source_type
        CHECK (source_type IN ('default', 'user', 'experimental'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE system_config_change (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    config_key VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    before_version_id BIGINT UNSIGNED NULL,
    after_version_id BIGINT UNSIGNED NULL,
    change_reason TEXT NOT NULL,
    impact_scope JSON NOT NULL,
    confirmation_info JSON NULL,
    actor VARCHAR(32) NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_system_config_change_key (config_key, occurred_at),
    KEY idx_system_config_change_before (before_version_id),
    KEY idx_system_config_change_after (after_version_id),
    CONSTRAINT fk_system_config_change_before FOREIGN KEY (before_version_id) REFERENCES system_config_version (id),
    CONSTRAINT fk_system_config_change_after FOREIGN KEY (after_version_id) REFERENCES system_config_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE dashboard_preference (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    module_code VARCHAR(64) NOT NULL,
    visible TINYINT(1) NOT NULL,
    display_order INT UNSIGNED NOT NULL,
    layout_config JSON NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE user_preference (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    business_timezone VARCHAR(64) NOT NULL,
    daily_available_minutes INT UNSIGNED NOT NULL,
    preference_json JSON NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE initialization_progress (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    flow_version VARCHAR(64) NOT NULL,
    current_step VARCHAR(64) NOT NULL,
    completed_steps JSON NOT NULL,
    skipped_steps JSON NOT NULL,
    status VARCHAR(24) NOT NULL,
    last_checkpoint_at DATETIME(6) NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE notification (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    notification_type VARCHAR(32) NOT NULL,
    title VARCHAR(255) NOT NULL,
    content TEXT NOT NULL,
    importance VARCHAR(16) NOT NULL,
    object_type VARCHAR(64) NULL,
    object_public_id BINARY(16) NULL,
    deduplication_key VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notification_public_id (public_id),
    UNIQUE KEY uk_notification_deduplication_key (deduplication_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE notification_user_state (
    notification_id BIGINT UNSIGNED NOT NULL,
    read_status VARCHAR(24) NOT NULL,
    handled_status VARCHAR(24) NOT NULL,
    ignored_at DATETIME(6) NULL,
    handled_at DATETIME(6) NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (notification_id),
    KEY idx_notification_user_state_filter (read_status, handled_status, updated_at),
    CONSTRAINT fk_notification_user_state_notification FOREIGN KEY (notification_id) REFERENCES notification (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE notification_deduplication (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    deduplication_key VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    notification_id BIGINT UNSIGNED NOT NULL,
    first_seen_at DATETIME(6) NOT NULL,
    last_seen_at DATETIME(6) NOT NULL,
    occurrence_count INT UNSIGNED NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notification_deduplication_key (deduplication_key),
    KEY idx_notification_deduplication_notification (notification_id),
    CONSTRAINT fk_notification_deduplication_notification FOREIGN KEY (notification_id) REFERENCES notification (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 10. 审计、日志、备份
-- ----------------------------------------------------------------------------
CREATE TABLE audit_event (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    event_id BINARY(16) NOT NULL,
    actor VARCHAR(32) NOT NULL,
    object_type VARCHAR(64) NOT NULL,
    object_public_id BINARY(16) NOT NULL,
    action_type VARCHAR(64) NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    before_summary JSON NULL,
    after_summary JSON NULL,
    result_status VARCHAR(16) NOT NULL,
    failure_reason TEXT NULL,
    operation_id VARCHAR(64) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_audit_event_event_id (event_id),
    KEY idx_audit_event_object (object_type, object_public_id, occurred_at),
    CONSTRAINT chk_audit_event_action_type
        CHECK (action_type IN ('create', 'update', 'delete', 'archive', 'recycle', 'restore', 'purge',
                               'confirm', 'reject', 'revoke', 'replace', 'plan_activate', 'config_change',
                               'backup', 'key_rotate', 'key_destroy', 'manual_verification')),
    CONSTRAINT chk_audit_event_result_status
        CHECK (result_status IN ('succeeded', 'failed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE system_log (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    log_type VARCHAR(32) NOT NULL,
    severity VARCHAR(16) NOT NULL,
    component VARCHAR(64) NOT NULL,
    error_code VARCHAR(64) NULL,
    message_redacted TEXT NOT NULL,
    diagnostic_path VARCHAR(2048) NULL,
    correlation_id VARCHAR(64) NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_system_log_query (log_type, severity, occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE backup_record (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    backup_type VARCHAR(16) NOT NULL,
    storage_location VARCHAR(2048) NOT NULL,
    encryption_key_group_id BIGINT UNSIGNED NOT NULL,
    encryption_key_version_id BIGINT UNSIGNED NOT NULL,
    status VARCHAR(24) NOT NULL,
    idempotency_key VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    started_at DATETIME(6) NOT NULL,
    completed_at DATETIME(6) NULL,
    checksum BINARY(32) NULL,
    expires_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_backup_record_public_id (public_id),
    UNIQUE KEY uk_backup_record_idempotency_key (idempotency_key),
    KEY idx_backup_record_key_group (encryption_key_group_id),
    KEY idx_backup_record_key_version (encryption_key_version_id),
    KEY idx_backup_record_key_version_group (encryption_key_version_id, encryption_key_group_id),
    CONSTRAINT fk_backup_record_key_group FOREIGN KEY (encryption_key_group_id) REFERENCES key_group (id),
    CONSTRAINT fk_backup_record_key_version FOREIGN KEY (encryption_key_version_id) REFERENCES key_version (id),
    CONSTRAINT fk_backup_record_key_version_group
        FOREIGN KEY (encryption_key_version_id, encryption_key_group_id) REFERENCES key_version (id, key_group_id),
    CONSTRAINT chk_backup_record_backup_type
        CHECK (backup_type IN ('daily', 'weekly', 'monthly', 'protection', 'manual'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE backup_manifest (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    backup_id BIGINT UNSIGNED NOT NULL,
    object_type VARCHAR(64) NOT NULL,
    object_public_id BINARY(16) NOT NULL,
    content_checksum BINARY(32) NOT NULL,
    included_at DATETIME(6) NOT NULL,
    manifest_status VARCHAR(24) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_backup_manifest_backup (backup_id),
    CONSTRAINT fk_backup_manifest_backup FOREIGN KEY (backup_id) REFERENCES backup_record (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE restore_record (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    backup_id BIGINT UNSIGNED NOT NULL,
    protection_snapshot_id BIGINT UNSIGNED NULL,
    deletion_manifest_applied_at DATETIME(6) NULL,
    integrity_check_status VARCHAR(24) NOT NULL,
    user_confirmed_at DATETIME(6) NULL,
    status VARCHAR(24) NOT NULL,
    started_at DATETIME(6) NOT NULL,
    completed_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    KEY idx_restore_record_backup (backup_id),
    KEY idx_restore_record_protection_snapshot (protection_snapshot_id),
    CONSTRAINT fk_restore_record_backup FOREIGN KEY (backup_id) REFERENCES backup_record (id),
    CONSTRAINT fk_restore_record_protection_snapshot FOREIGN KEY (protection_snapshot_id) REFERENCES backup_record (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 11. 数据导入导出
-- ----------------------------------------------------------------------------
CREATE TABLE data_import_job (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    import_type VARCHAR(32) NOT NULL,
    original_file_id BIGINT UNSIGNED NULL,
    source_format VARCHAR(32) NOT NULL,
    validation_status VARCHAR(24) NOT NULL,
    preview_snapshot JSON NOT NULL,
    user_confirmed_at DATETIME(6) NULL,
    execution_status VARCHAR(24) NOT NULL,
    idempotency_key VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    created_at DATETIME(6) NOT NULL,
    completed_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_data_import_job_public_id (public_id),
    UNIQUE KEY uk_data_import_job_idempotency_key (idempotency_key),
    KEY idx_data_import_job_file (original_file_id),
    CONSTRAINT fk_data_import_job_file FOREIGN KEY (original_file_id) REFERENCES original_file (id),
    CONSTRAINT chk_data_import_job_execution_status
        CHECK (execution_status IN ('pending', 'in_progress', 'completed', 'partially_completed', 'failed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE data_import_item (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    import_job_id BIGINT UNSIGNED NOT NULL,
    source_item_key VARCHAR(255) NOT NULL,
    target_object_type VARCHAR(64) NULL,
    target_public_id BINARY(16) NULL,
    item_status VARCHAR(24) NOT NULL,
    validation_errors JSON NULL,
    conflict_snapshot JSON NULL,
    failure_reason TEXT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_data_import_item_source (import_job_id, source_item_key),
    KEY idx_data_import_item_job_status (import_job_id, item_status),
    CONSTRAINT fk_data_import_item_job FOREIGN KEY (import_job_id) REFERENCES data_import_job (id),
    CONSTRAINT chk_data_import_item_item_status
        CHECK (item_status IN ('pending', 'succeeded', 'failed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE data_export_job (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    export_type VARCHAR(32) NOT NULL,
    scope_snapshot JSON NOT NULL,
    format VARCHAR(32) NOT NULL,
    status VARCHAR(24) NOT NULL,
    storage_path VARCHAR(2048) NULL,
    checksum BINARY(32) NULL,
    requested_at DATETIME(6) NOT NULL,
    completed_at DATETIME(6) NULL,
    failure_reason TEXT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_data_export_job_public_id (public_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 12. 认证与会话
-- ----------------------------------------------------------------------------
CREATE TABLE owner_account (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    username VARCHAR(128) NOT NULL,
    password_hash VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    password_changed_at DATETIME(6) NOT NULL,
    totp_enabled TINYINT(1) NOT NULL,
    totp_secret_ciphertext TEXT NULL,
    totp_secret_key_group_id BIGINT UNSIGNED NULL,
    totp_secret_key_version_id BIGINT UNSIGNED NULL,
    totp_confirmed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_owner_account_username (username),
    KEY idx_owner_account_key_group (totp_secret_key_group_id),
    KEY idx_owner_account_key_version (totp_secret_key_version_id),
    KEY idx_owner_account_key_version_group (totp_secret_key_version_id, totp_secret_key_group_id),
    CONSTRAINT fk_owner_account_key_group FOREIGN KEY (totp_secret_key_group_id) REFERENCES key_group (id),
    CONSTRAINT fk_owner_account_key_version FOREIGN KEY (totp_secret_key_version_id) REFERENCES key_version (id),
    CONSTRAINT fk_owner_account_key_version_group
        FOREIGN KEY (totp_secret_key_version_id, totp_secret_key_group_id) REFERENCES key_version (id, key_group_id),
    CONSTRAINT chk_owner_account_totp_version
        CHECK (totp_secret_ciphertext IS NULL OR totp_secret_key_version_id IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE auth_session (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    public_id BINARY(16) NOT NULL,
    session_token_hash VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    created_at DATETIME(6) NOT NULL,
    last_seen_at DATETIME(6) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6) NULL,
    revocation_reason VARCHAR(255) NULL,
    client_fingerprint_hash VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ip_metadata_redacted JSON NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_auth_session_public_id (public_id),
    UNIQUE KEY uk_auth_session_token_hash (session_token_hash)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE auth_event (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    event_type VARCHAR(64) NOT NULL,
    result_status VARCHAR(24) NOT NULL,
    failure_category VARCHAR(64) NULL,
    occurred_at DATETIME(6) NOT NULL,
    session_id BIGINT UNSIGNED NULL,
    metadata_redacted JSON NULL,
    PRIMARY KEY (id),
    KEY idx_auth_event_session (session_id),
    KEY idx_auth_event_occurred (occurred_at),
    CONSTRAINT fk_auth_event_session FOREIGN KEY (session_id) REFERENCES auth_session (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE recovery_code (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    owner_account_id BIGINT UNSIGNED NOT NULL,
    code_hash VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    used_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_recovery_code_owner (owner_account_id),
    CONSTRAINT fk_recovery_code_owner FOREIGN KEY (owner_account_id) REFERENCES owner_account (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 13. 内容访问清单（跨知识/配置/计划域，最后创建）
-- ----------------------------------------------------------------------------
CREATE TABLE content_access_list (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    learning_task_id BIGINT UNSIGNED NOT NULL,
    content_unit_id BIGINT UNSIGNED NOT NULL,
    knowledge_point_id BIGINT UNSIGNED NOT NULL,
    access_mode VARCHAR(24) NOT NULL,
    access_status VARCHAR(24) NOT NULL,
    access_basis JSON NOT NULL,
    has_threshold_snapshot TINYINT(1) GENERATED ALWAYS AS
        (JSON_CONTAINS_PATH(access_basis, 'one', '$.threshold_percent_snapshot')) STORED,
    rule_version_id BIGINT UNSIGNED NULL,
    opened_at DATETIME(6) NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_content_access_list_task_unit (learning_task_id, content_unit_id),
    KEY idx_content_access_list_rule_version (rule_version_id),
    KEY idx_content_access_list_task_point (learning_task_id, knowledge_point_id),
    KEY idx_content_access_list_unit_point (content_unit_id, knowledge_point_id),
    CONSTRAINT fk_content_access_list_task_point
        FOREIGN KEY (learning_task_id, knowledge_point_id) REFERENCES learning_task (id, knowledge_point_id),
    CONSTRAINT fk_content_access_list_unit_point
        FOREIGN KEY (content_unit_id, knowledge_point_id) REFERENCES content_unit (id, knowledge_point_id),
    CONSTRAINT fk_content_access_list_rule_version FOREIGN KEY (rule_version_id) REFERENCES config_rule_version (id),
    CONSTRAINT chk_content_access_list_access_mode
        CHECK (access_mode IN ('normal', 'temporary_channel')),
    CONSTRAINT chk_content_access_list_access_status
        CHECK (access_status IN ('open', 'blocked')),
    CONSTRAINT chk_content_access_list_threshold_pair
        CHECK ((rule_version_id IS NOT NULL AND has_threshold_snapshot = 1)
               OR (rule_version_id IS NULL AND has_threshold_snapshot = 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
