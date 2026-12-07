-- sys_user 相关 SQL（全部参数化，方案 §1.2；对应需求书 §6.1、BR-01、BR-02、§4.2、§4.6）

-- @findByUsername
-- 登录用：取密文与状态，password 只在 service 内比对，绝不进 VO（DM-01）
SELECT id, username, password, role, can_publish, status, create_time
FROM sys_user
WHERE username = :username

-- @findById
-- 会话校验用（可选）：确认账号仍存在且未被禁用
SELECT id, username, password, role, can_publish, status, create_time
FROM sys_user
WHERE id = :id

-- @countByUsername
-- 注册前置查重（BR-01 唯一）；真正的兜底是 uk_username 唯一索引
SELECT COUNT(1) FROM sys_user WHERE username = :username

-- @insert
-- 注册（方案 §4.2）：显式写 can_publish = 0，不依赖 DDL 的 DEFAULT 1；role=USER、status=1
INSERT INTO sys_user (username, password, role, can_publish, status)
VALUES (:username, :password, :role, :canPublish, :status)

-- @updatePassword
-- 管理员重置密码用（FR-17，第 7 步实现）；本步先备好，SQL 同样参数化
UPDATE sys_user SET password = :password WHERE id = :id

-- @updateStatus
-- 禁用/启用（FR-17，第 7 步）
UPDATE sys_user SET status = :status WHERE id = :id

-- @updateCanPublish
-- 授予/收回发布权（FR-17、§4.2，第 7 步）
UPDATE sys_user SET can_publish = :canPublish WHERE id = :id

-- @listUsersWhere
-- FR-17/DM-16：管理员用户列表（绝不查 password 列，BR-02）；/*filters*/ 仅由白名单列名 + 命名参数拼接
SELECT id, username, role, can_publish, status, create_time
FROM sys_user
WHERE 1 = 1 /*filters*/

-- @listUsersOrder
-- 用户列表排序与分页（按 id 倒序，新增用户排前且顺序稳定；LIMIT/OFFSET 全参数化）
ORDER BY id DESC
LIMIT :limit OFFSET :offset

-- @countUsersWhere
-- 用户列表总数（与 @listUsersWhere 同套白名单过滤条件）
SELECT COUNT(1)
FROM sys_user
WHERE 1 = 1 /*filters*/
