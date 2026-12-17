-- T009 / DDL-03：MySQL 8.0.43 通用约束能力最小验证脚本
-- 覆盖：① JSON 路径生成列；② 含 JSON_CONTAINS_PATH/TRIM 的 CHECK；③ UNIQUE 对 NULL 的语义（含 IF() 生成列）；④ 组合外键引用唯一键的左前缀要求
-- 预期：所有 CASE 行 passed = 1；任一失败即能力假设不成立，需按 DB Design 15.2 降级并回写。

DROP DATABASE IF EXISTS trellislearn_m0_capability;
CREATE DATABASE trellislearn_m0_capability CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE trellislearn_m0_capability;

CREATE TABLE cap_result (
    seq INT PRIMARY KEY,
    item VARCHAR(128) NOT NULL,
    expected VARCHAR(64) NOT NULL,
    actual VARCHAR(128) NOT NULL,
    passed TINYINT(1) NOT NULL
);

DROP PROCEDURE IF EXISTS run_case;
DELIMITER $$
CREATE PROCEDURE run_case(IN p_seq INT, IN p_item VARCHAR(128), IN p_expected VARCHAR(64), IN p_sql TEXT)
BEGIN
    DECLARE v_sqlstate VARCHAR(5) DEFAULT '00000';
    DECLARE v_errno INT DEFAULT 0;
    DECLARE CONTINUE HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_sqlstate = RETURNED_SQLSTATE, v_errno = MYSQL_ERRNO;
    END;
    SET @stmt = p_sql;
    PREPARE stmt FROM @stmt;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
    INSERT INTO cap_result(seq, item, expected, actual, passed)
    VALUES (p_seq, p_item, p_expected, CONCAT('sqlstate=', v_sqlstate, ',errno=', v_errno),
            IF((p_expected = 'sqlstate=00000' AND v_sqlstate = '00000')
               OR (p_expected = 'sqlstate!=00000' AND v_sqlstate <> '00000'), 1, 0));
END$$
DELIMITER ;

-- ============ ① JSON 路径生成列（对应 ContentAccessList.has_threshold_snapshot） ============
CREATE TABLE cap_json_generated (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    access_basis JSON NOT NULL,
    has_threshold_snapshot TINYINT(1) GENERATED ALWAYS AS
        (JSON_CONTAINS_PATH(access_basis, 'one', '$.threshold_percent_snapshot')) STORED
);

INSERT INTO cap_json_generated(access_basis) VALUES ('{"threshold_percent_snapshot": 70}');
INSERT INTO cap_json_generated(access_basis) VALUES ('{"threshold_decision": "not_applicable_no_prerequisite"}');
INSERT INTO cap_result(seq, item, expected, actual, passed)
SELECT 1, 'JSON path generated column returns 1/0',
       '1,0',
       GROUP_CONCAT(has_threshold_snapshot ORDER BY id),
       IF(GROUP_CONCAT(has_threshold_snapshot ORDER BY id) = '1,0', 1, 0)
FROM cap_json_generated;

-- ============ ② 含 JSON_CONTAINS_PATH / TRIM 的 CHECK（对应 ContentAccessList 配对约束） ============
CREATE TABLE cap_check (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    access_basis JSON NOT NULL,
    has_threshold_snapshot TINYINT(1) GENERATED ALWAYS AS
        (JSON_CONTAINS_PATH(access_basis, 'one', '$.threshold_percent_snapshot')) STORED,
    rule_version_id BIGINT UNSIGNED NULL,
    CONSTRAINT chk_pair CHECK ((rule_version_id IS NOT NULL AND has_threshold_snapshot = 1)
                               OR (rule_version_id IS NULL AND has_threshold_snapshot = 0))
);

CREATE TABLE cap_trim (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    basis VARCHAR(255) NOT NULL,
    CONSTRAINT chk_basis_not_blank CHECK (TRIM(basis) <> '')
);

CALL run_case(2, 'CHECK pairing accepts (rule_version_id=9 + snapshot present)',
              'sqlstate=00000', 'INSERT INTO cap_check(access_basis, rule_version_id) VALUES (''{"threshold_percent_snapshot": 70}'', 9)');
CALL run_case(3, 'CHECK pairing rejects (rule_version_id=9 without snapshot)',
              'sqlstate!=00000', 'INSERT INTO cap_check(access_basis, rule_version_id) VALUES (''{"threshold_decision": "applied"}'', 9)');
CALL run_case(4, 'CHECK pairing rejects (snapshot present without rule_version_id)',
              'sqlstate!=00000', 'INSERT INTO cap_check(access_basis, rule_version_id) VALUES (''{"threshold_percent_snapshot": 70}'', NULL)');
CALL run_case(5, 'CHECK TRIM rejects blank VARCHAR value',
              'sqlstate!=00000', 'INSERT INTO cap_trim(basis) VALUES (''   '')');
CALL run_case(15, 'CHECK TRIM accepts non-blank VARCHAR value',
              'sqlstate=00000', 'INSERT INTO cap_trim(basis) VALUES (''ok'')');

-- ============ ③ UNIQUE 对 NULL 的统一语义（IF() 生成列 + 普通可空唯一列） ============
CREATE TABLE cap_generated_unique (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    status VARCHAR(16) NOT NULL,
    active_flag TINYINT GENERATED ALWAYS AS (IF(status = 'active', 1, NULL)) STORED,
    CONSTRAINT uk_active_flag UNIQUE (active_flag)
);

CALL run_case(6, 'UNIQUE(active_flag) accepts first active row',
              'sqlstate=00000', 'INSERT INTO cap_generated_unique(status) VALUES (''active'')');
CALL run_case(7, 'UNIQUE(active_flag) rejects second active row',
              'sqlstate!=00000', 'INSERT INTO cap_generated_unique(status) VALUES (''active'')');
CALL run_case(8, 'UNIQUE(active_flag) allows multiple NULL (superseded) rows',
              'sqlstate=00000', 'INSERT INTO cap_generated_unique(status) VALUES (''superseded''), (''superseded'')');

CREATE TABLE cap_nullable_unique (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    source_attempt_id BIGINT UNSIGNED NULL,
    CONSTRAINT uk_source_attempt UNIQUE (source_attempt_id)
);

CALL run_case(9, 'UNIQUE nullable column allows multiple NULL values',
              'sqlstate=00000', 'INSERT INTO cap_nullable_unique(source_attempt_id) VALUES (NULL), (NULL)');
CALL run_case(10, 'UNIQUE nullable column rejects duplicate non-NULL value',
              'sqlstate!=00000', 'INSERT INTO cap_nullable_unique(source_attempt_id) VALUES (1), (1)');
CALL run_case(11, 'UNIQUE nullable column accepts distinct non-NULL values',
              'sqlstate=00000', 'INSERT INTO cap_nullable_unique(source_attempt_id) VALUES (2), (3)');

-- ============ ④ 组合外键引用唯一键的左前缀要求（对应 15.5 组合外键） ============
CREATE TABLE cap_parent (
    id BIGINT UNSIGNED NOT NULL,
    original_file_id BIGINT UNSIGNED NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_parent_id_file UNIQUE (id, original_file_id)
);

CREATE TABLE cap_child (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    parent_id BIGINT UNSIGNED NOT NULL,
    original_file_id BIGINT UNSIGNED NOT NULL,
    CONSTRAINT fk_child_parent_file FOREIGN KEY (parent_id, original_file_id)
        REFERENCES cap_parent (id, original_file_id)
);

INSERT INTO cap_parent(id, original_file_id) VALUES (1, 10), (2, 20);
CALL run_case(12, 'Composite FK accepts matching (parent_id, original_file_id)',
              'sqlstate=00000', 'INSERT INTO cap_child(parent_id, original_file_id) VALUES (1, 10)');
CALL run_case(13, 'Composite FK rejects mismatched (parent_id from A + file_id from B)',
              'sqlstate!=00000', 'INSERT INTO cap_child(parent_id, original_file_id) VALUES (1, 20)');

-- 反向验证：唯一索引列顺序不符合左前缀时，外键创建应失败（errno 1822）
CREATE TABLE cap_parent_wrong_order (
    id BIGINT UNSIGNED NOT NULL,
    original_file_id BIGINT UNSIGNED NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_parent_file_id UNIQUE (original_file_id, id)
);
CALL run_case(14, 'Composite FK creation rejected when parent unique key order is not left-prefix',
              'sqlstate!=00000', 'CREATE TABLE cap_child_wrong_order (id BIGINT UNSIGNED PRIMARY KEY, parent_id BIGINT UNSIGNED NOT NULL, original_file_id BIGINT UNSIGNED NOT NULL, CONSTRAINT fk_wrong FOREIGN KEY (parent_id, original_file_id) REFERENCES cap_parent_wrong_order (id, original_file_id))');

DROP PROCEDURE run_case;

SELECT VERSION() AS mysql_version;
SELECT seq, item, expected, actual, passed FROM cap_result ORDER BY seq;
SELECT CONCAT('FAILED_CASES=', COUNT(*)) AS summary FROM cap_result WHERE passed = 0;
