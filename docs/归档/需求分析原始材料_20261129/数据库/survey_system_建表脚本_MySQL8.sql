-- =============================================================
-- 在线问卷平台 Survey System —— 数据库物理结构（MySQL 8.0）
-- 库：survey_system  字符集：utf8mb4 / utf8mb4_general_ci
-- 共 6 张表、8 个外键、4 个二级索引、3 个唯一约束
-- =============================================================

SET NAMES utf8mb4;
USE survey_system;

-- 按外键依赖倒序删除，保证可重复执行
DROP TABLE IF EXISTS answer_detail;
DROP TABLE IF EXISTS answer_sheet;
DROP TABLE IF EXISTS question_option;
DROP TABLE IF EXISTS question;
DROP TABLE IF EXISTS survey;
DROP TABLE IF EXISTS sys_user;

-- -------------------------------------------------------------
-- 1. sys_user 系统用户表
--    前台注册用户与后台管理员同表存放，靠 role 区分
-- -------------------------------------------------------------
CREATE TABLE sys_user (
  id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  username     VARCHAR(50)  NOT NULL                COMMENT '登录账号',
  password     VARCHAR(100) NOT NULL                COMMENT 'BCrypt 密文，禁止明文',
  role         VARCHAR(20)  NOT NULL DEFAULT 'USER' COMMENT '角色：ADMIN 管理员 / USER 普通用户',
  can_publish  TINYINT      NOT NULL DEFAULT 1      COMMENT '是否可发布问卷：1=是 0=否',
  status       TINYINT      NOT NULL DEFAULT 1      COMMENT '账号状态：1=正常 0=禁用',
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '注册时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='系统用户表';

-- -------------------------------------------------------------
-- 2. survey 问卷表
--    状态机：0 草稿 → 1 已发布 → 2 已关闭 →（可再启用）1
--    删除采用逻辑删除，保护历史答卷
-- -------------------------------------------------------------
CREATE TABLE survey (
  id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '问卷ID',
  title        VARCHAR(100) NOT NULL                COMMENT '问卷标题',
  description  VARCHAR(500) DEFAULT NULL            COMMENT '问卷说明',
  status       TINYINT      NOT NULL DEFAULT 0      COMMENT '0=草稿 1=已发布 2=已关闭',
  creator_id   BIGINT       NOT NULL                COMMENT '创建人，关联 sys_user.id',
  is_deleted   TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除：0=正常 1=已删除',
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (id),
  KEY idx_status (status, is_deleted),
  KEY idx_creator (creator_id),
  CONSTRAINT fk_survey_creator FOREIGN KEY (creator_id) REFERENCES sys_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='问卷表';

-- -------------------------------------------------------------
-- 3. question 题目表
--    题型：1 单选 / 2 多选 / 3 填空
-- -------------------------------------------------------------
CREATE TABLE question (
  id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '题目ID',
  survey_id    BIGINT       NOT NULL                COMMENT '所属问卷，关联 survey.id',
  type         TINYINT      NOT NULL                COMMENT '1=单选 2=多选 3=填空',
  title        VARCHAR(200) NOT NULL                COMMENT '题干',
  is_required  TINYINT      NOT NULL DEFAULT 1      COMMENT '是否必填：1=是 0=否',
  sort_order   INT          NOT NULL DEFAULT 0      COMMENT '题干顺序，升序',
  max_choice   INT          DEFAULT NULL            COMMENT '多选题最多可选数，NULL=不限',
  is_deleted   TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除标记',
  PRIMARY KEY (id),
  KEY idx_survey_sort (survey_id, sort_order),
  CONSTRAINT fk_q_survey FOREIGN KEY (survey_id) REFERENCES survey (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='题目表';

-- -------------------------------------------------------------
-- 4. question_option 选项表
--    仅选择题有选项；填空题不产生选项记录
-- -------------------------------------------------------------
CREATE TABLE question_option (
  id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '选项ID',
  question_id  BIGINT       NOT NULL                COMMENT '所属题目，关联 question.id',
  content      VARCHAR(200) NOT NULL                COMMENT '选项文案',
  sort_order   INT          NOT NULL DEFAULT 0      COMMENT '选项顺序 A/B/C/D',
  is_deleted   TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除标记',
  PRIMARY KEY (id),
  KEY idx_q_sort (question_id, sort_order),
  CONSTRAINT fk_opt_q FOREIGN KEY (question_id) REFERENCES question (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='选项表';

-- -------------------------------------------------------------
-- 5. answer_sheet 答卷表（一次提交一行）
--    uk_survey_user 是并发防重复提交的最后一道闸
-- -------------------------------------------------------------
CREATE TABLE answer_sheet (
  id           BIGINT   NOT NULL AUTO_INCREMENT COMMENT '答卷ID',
  survey_id    BIGINT   NOT NULL                COMMENT '所属问卷，关联 survey.id',
  user_id      BIGINT   NOT NULL                COMMENT '答卷人，关联 sys_user.id',
  submit_time  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  duration_sec INT      DEFAULT NULL            COMMENT '答题耗时（秒），加分项',
  PRIMARY KEY (id),
  UNIQUE KEY uk_survey_user (survey_id, user_id),
  KEY idx_survey (survey_id),
  KEY idx_user (user_id),
  CONSTRAINT fk_sheet_survey FOREIGN KEY (survey_id) REFERENCES survey (id),
  CONSTRAINT fk_sheet_user   FOREIGN KEY (user_id)   REFERENCES sys_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='答卷表（一人一卷）';

-- -------------------------------------------------------------
-- 6. answer_detail 作答明细表（一项答案一行）
--    选择题写 option_id；填空题写 text_value
--    多选题一题多行，故不加 (sheet_id,question_id) 唯一约束
-- -------------------------------------------------------------
CREATE TABLE answer_detail (
  id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '明细ID',
  sheet_id    BIGINT        NOT NULL                COMMENT '所属答卷，关联 answer_sheet.id',
  question_id BIGINT        NOT NULL                COMMENT '对应题目，关联 question.id',
  option_id   BIGINT        DEFAULT NULL            COMMENT '选择题选中的选项；填空题为 NULL',
  text_value  VARCHAR(1000) DEFAULT NULL            COMMENT '填空题文本答案',
  PRIMARY KEY (id),
  UNIQUE KEY uk_sheet_q_opt (sheet_id, question_id, option_id),
  KEY idx_q_opt (question_id, option_id),
  KEY idx_sheet (sheet_id),
  CONSTRAINT fk_detail_sheet FOREIGN KEY (sheet_id)    REFERENCES answer_sheet (id),
  CONSTRAINT fk_detail_q     FOREIGN KEY (question_id) REFERENCES question (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='作答明细表';

-- =============================================================
-- 示例数据（便于演示与截图）
-- =============================================================
INSERT INTO sys_user (username, password, role, can_publish, status) VALUES
('admin',  '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'ADMIN', 1, 1),
('teacher','$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'ADMIN', 1, 1),
('zhangsan','$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy','USER', 0, 1),
('lisi',  '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'USER', 0, 1);

INSERT INTO survey (title, description, status, creator_id) VALUES
('2026 春季课程满意度调查', '共 5 题，约 2 分钟，匿名提交后不可修改。', 1, 1),
('校园食堂体验问卷',       '你的一票决定下季度菜单。',                 1, 2),
('新生入学适应情况调查',   '仅面向 2026 级新生。',                     0, 1);

INSERT INTO question (survey_id, type, title, is_required, sort_order, max_choice) VALUES
(1, 1, '你所在年级',                              1, 1, NULL),
(1, 2, '你希望增加哪些类型的课程（可多选）',      1, 2, 3),
(1, 1, '对课程整体安排是否满意',                  1, 3, NULL),
(1, 3, '对课程还有哪些建议',                      0, 4, NULL),
(2, 1, '每周在食堂就餐次数',                      1, 1, NULL),
(2, 3, '最想增加的菜品',                          0, 2, NULL);

INSERT INTO question_option (question_id, content, sort_order) VALUES
(1, '大一', 1), (1, '大二', 2), (1, '大三', 3), (1, '大四', 4),
(2, '通识类', 1), (2, '编程实践类', 2), (2, '外语类', 3), (2, '体育类', 4), (2, '艺术类', 5),
(3, '非常满意', 1), (3, '比较满意', 2), (3, '一般', 3), (3, '不满意', 4),
(5, '1-3 次', 1), (5, '4-7 次', 2), (5, '8 次以上', 3);

INSERT INTO answer_sheet (survey_id, user_id, submit_time, duration_sec) VALUES
(1, 3, '2026-11-28 09:12:31', 96),
(1, 4, '2026-11-28 10:05:47', 132),
(2, 3, '2026-11-28 14:20:10', 58);

INSERT INTO answer_detail (sheet_id, question_id, option_id, text_value) VALUES
(1, 1, 2,    NULL),   -- 大二
(1, 2, 6,    NULL),   -- 编程实践类
(1, 2, 7,    NULL),   -- 外语类（多选一题多行）
(1, 3, 10,   NULL),   -- 非常满意
(1, 4, NULL, '希望增加更多实践环节'),
(2, 1, 3,    NULL),   -- 大三
(2, 2, 5,    NULL),   -- 通识类
(2, 2, 8,    NULL),   -- 体育类
(2, 3, 11,   NULL),   -- 比较满意
(3, 5, 15,   NULL),   -- 4-7 次
(3, 6, NULL, '想增加夜宵窗口');
