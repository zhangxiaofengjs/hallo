-- ============================================================
-- V10: t_user.c_account 加唯一索引
-- 保证账号唯一（hallobot 等系统账号靠此约束唯一）
-- 若存在重复账号，需先清理再执行
-- ============================================================

BEGIN;

-- 1. 检查是否存在重复账号（存在则报错，需先清理）
DO $$
DECLARE
    dup_count bigint;
BEGIN
    SELECT COUNT(*) INTO dup_count
    FROM (
        SELECT c_account
        FROM t_user
        GROUP BY c_account
        HAVING COUNT(*) > 1
    ) d;
    IF dup_count > 0 THEN
        RAISE EXCEPTION 't_user 存在 % 个重复账号，请先清理再创建唯一索引', dup_count;
    END IF;
END;
$$;

-- 2. 创建唯一索引
CREATE UNIQUE INDEX IF NOT EXISTS idx_user_account ON t_user(c_account);

COMMIT;
