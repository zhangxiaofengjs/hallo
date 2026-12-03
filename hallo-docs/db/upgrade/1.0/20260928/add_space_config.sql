-- ============================================================
-- 20260928: 空间（Space）配置项（space.*）
-- 管理后台「系统设置」可改，改完即时生效。
-- 幂等：ON CONFLICT (c_key) DO NOTHING，可重复执行。
-- 列名以 hallo-docs/db/table.sql 的 t_system_config 实际列为准：
--   c_key / c_value / c_comment / c_created_user_id / c_updated_user_id
--   （无 c_description、无 c_status 列）
-- 上线步骤：
--   1. 在 migrate_space_id.sql 之后执行本脚本（依赖 c_space_id 已就位）。
--   2. 必须重启 hallo-be（或在管理后台触发一次配置写入让缓存失效）space.* 才能读到：
--      SystemConfig 是进程内全量缓存，SQL 直插的键在重启/失效前读不到。
--      注意用 psql -v ON_ERROR_STOP=1 -f 执行，否则中途报错时末尾 COMMIT 会把失败
--      的整事务静默变成 ROLLBACK。
-- ============================================================

INSERT INTO t_system_config (c_key, c_value, c_comment, c_created_user_id, c_updated_user_id) VALUES
  ('space.create-permission',  'all', '空间自建权限：all=全体成员可自建（v1 仅此一种取值，v2 再扩展受限策略）', 0, 0),
  ('space.max-user-created',   '1',   '单个用户最多可自建空间数（v1 行为：注册送 1 个个人空间后即达上限）', 0, 0)
ON CONFLICT (c_key) DO NOTHING;
