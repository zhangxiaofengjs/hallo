-- ============================================================
-- 20260928: 空间后台管理字段（space 配额/用量/锁定）
-- 后台「空间管理」列表用：分配空间、占用文件空间、占用表空间（估算）、锁定。
-- 幂等：ADD COLUMN IF NOT EXISTS + ON CONFLICT DO NOTHING，可重复执行。
-- 用量口径：
--   c_used_file_bytes 文件空间 = SUM(t_file.c_file_size) 按 c_space_id 聚合；
--   c_used_db_bytes   表空间   = 业务表行数据估算（pg_column_size 抽样，非精确值，前端标注“估算”）。
-- 定时统计任务尚未引入框架，本次只加字段并展示；统计回填后续补。
-- 上线步骤：
--   1. 在 add_space_tables.sql / migrate_space_id.sql 之后执行本脚本。
--   2. 执行 add_space_config.sql 之后执行本脚本亦可（无依赖顺序要求，两个都需跑）。
--   3. 跑完重启 hallo-be（SystemConfig 进程内缓存，space.default-quota-bytes 需重启/失效后可见）。
-- ============================================================

ALTER TABLE t_space ADD COLUMN IF NOT EXISTS c_quota_bytes      BIGINT;
ALTER TABLE t_space ADD COLUMN IF NOT EXISTS c_used_file_bytes  BIGINT NOT NULL DEFAULT 0;
ALTER TABLE t_space ADD COLUMN IF NOT EXISTS c_used_db_bytes    BIGINT NOT NULL DEFAULT 0;
ALTER TABLE t_space ADD COLUMN IF NOT EXISTS c_locked           BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN t_space.c_quota_bytes IS '分配空间大小(字节)，NULL=用 space.default-quota-bytes 全局默认';
COMMENT ON COLUMN t_space.c_used_file_bytes IS '占用文件空间(字节)，定时任务回填，非实时';
COMMENT ON COLUMN t_space.c_used_db_bytes IS '占用表空间估算(字节)，定时任务回填，非实时';
COMMENT ON COLUMN t_space.c_locked IS '是否锁定：锁定后空间无法使用，存量数据保留';

INSERT INTO t_system_config (c_key, c_value, c_comment, c_created_user_id, c_updated_user_id) VALUES
  ('space.default-quota-bytes', '10737418240', '空间默认分配大小(字节)，默认10GB；单空间配额为空时兜底', 0, 0)
ON CONFLICT (c_key) DO NOTHING;
