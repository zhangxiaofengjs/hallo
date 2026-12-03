-- ============================================================
-- 20261028: 空间用量统计作业 + 空间配额告警
-- 每周一 01:00 汇总各空间的文件占用与表占用估算，回填 t_space：
--   c_used_file_bytes = SUM(t_file.c_file_size) 按 c_space_id 聚合；
--   c_used_db_bytes   = 各空间行数 / 该表总行数 × pg_total_relation_size（含索引与 TOAST，估算值）。
-- 统计后对用量（文件+表）达到 space.quota-warn-percent 的空间，
-- 以 hallobot 私聊通知空间拥有者/管理员与全局管理员（每周一次）。
-- 前置：已执行 20261015/batch_job.sql（建 t_batch_job_definitions）。
-- 幂等：作业与配置均已存在时不重复插入，可重复执行。
-- 执行后需重启 hallo-be：BatchJobRecoveryConfig 在启动时按定义表注册作业，
-- SystemConfig 为进程内缓存，新配置键需重启后生效。
-- ============================================================

INSERT INTO t_batch_job_definitions (
  c_job_name,
  c_job_group,
  c_job_class,
  c_description,
  c_cron_expression,
  c_status,
  c_created_user_id,
  c_updated_user_id
)
SELECT 'SPACE_USAGE_STAT',
  'SPACE',
  'com.hallo.api.schedule.job.SpaceUsageStatJob',
  '空间用量统计：按空间汇总文件占用与表占用估算，回填 t_space',
  '0 0 1 ? * MON',
  'ACTIVE',
  0,
  0
WHERE NOT EXISTS (
  SELECT 1
  FROM t_batch_job_definitions
  WHERE c_job_name = 'SPACE_USAGE_STAT'
    AND c_job_group = 'SPACE'
);

-- 若此前已按旧包名写入过，重新指向新包名（幂等）
UPDATE t_batch_job_definitions
SET c_job_class = 'com.hallo.api.schedule.job.SpaceUsageStatJob',
  c_updated_user_id = 0
WHERE c_job_name = 'SPACE_USAGE_STAT'
  AND c_job_group = 'SPACE'
  AND c_job_class <> 'com.hallo.api.schedule.job.SpaceUsageStatJob';

-- 空间用量告警阈值（百分比），默认 90；幂等
INSERT INTO t_system_config (c_key, c_value, c_comment, c_created_user_id, c_updated_user_id)
VALUES ('space.quota-warn-percent', '90', '空间用量告警阈值(百分比)，默认90', 0, 0)
ON CONFLICT (c_key) DO NOTHING;
