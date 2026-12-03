-- ============================================================
-- 群组角色管理
-- ============================================================

BEGIN;

-- 1. 新增角色列
ALTER TABLE t_user_group
    ADD COLUMN c_role smallint NOT NULL DEFAULT 0;

COMMENT ON COLUMN t_user_group.c_role IS '角色: 0=成员 1=管理员 2=群主';

-- 2. 创建者设为群主
UPDATE t_user_group ug
SET c_role = 2
WHERE EXISTS (
    SELECT 1 FROM t_group g
    WHERE g.c_id = ug.c_group_id
      AND g.c_created_user_id = ug.c_user_id
);

-- 3. 兜底：无群主的群，第一个成员当群主
UPDATE t_user_group ug
SET c_role = 2
WHERE c_role = 0
  AND NOT EXISTS (
    SELECT 1 FROM t_user_group ug2
    WHERE ug2.c_group_id = ug.c_group_id AND ug2.c_role = 2
  )
  AND c_id IN (
    SELECT MIN(c_id)
    FROM t_user_group ug3
    WHERE ug3.c_group_id = ug.c_group_id
  );

-- 4. 唯一约束（无重复数据，直接加）
ALTER TABLE t_user_group
    ADD UNIQUE(c_user_id, c_group_id);

COMMIT;
