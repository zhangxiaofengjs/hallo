-- =====================================================================================
-- V12 清空全部历史消息（不保留历史兼容，整表清空）
-- -------------------------------------------------------------------------------------
-- 背景：发送端内容形态统一为「文本折进 markdown、对象只留 @/文件」后，库中历史消息的
--       内容形态（text/link/code/image 元素、旧渲染依赖）已无兼容价值。本方案不做逐行
--       转换/删除，直接清空两张消息表全部历史，让后续消息从空库起即为 canonical 形态。
--
-- 取代：同目录 20260903/ 下的两个脚本已删除（convert_image_segments_to_markdown.sql、
--       delete_legacy_text_link_code_segments.sql）——整表清空完全覆盖它们的用途。
--
-- 范围：
--   1. t_user_message / t_group_message：清空全部行（含消息列回复，根消息与回复同表，
--      c_thread_id 不设外键，TRUNCATE 无需 CASCADE）。
--   2. 指向消息的三张游标/关联表一并清空，避免悬空引用：
--        t_thread_follow            —— 用户关注的消息列（c_thread_id / 已读游标）
--        t_group_message_read       —— 群成员最后已读消息游标
--        t_user_opening_thread      —— 正在打开的消息列（UI 状态）
--      文件本体（磁盘 + t_file）不在此次清理范围：旧图旧文件成为无消息引用的孤儿，
--      属服务器既有现状，如需要可另出清理脚本。
--
-- 注意：
--   1. 事务内执行（TRUNCATE 在 PostgreSQL 中支持事务回滚）。执行前请自行备份。
--   2. RESTART IDENTITY：消息自增主键从 1 重新计数。
--   3. 部署顺序：本脚本在升级后端代码**之前**运行——新后端不再注册 text/link/code/image
--      段的反序列化类型，若库中仍有这类历史行，读取会抛“无法解析子类型”。
--   4. 群公告(t_group_announcement)属独立表不受影响；公告消息卡片会随 t_group_message 清空。
-- =====================================================================================

BEGIN;

-- 预览（注释掉不执行）：清空前的行数
-- SELECT 't_user_message'  AS tbl, count(*) AS rows FROM t_user_message
-- UNION ALL SELECT 't_group_message', count(*) FROM t_group_message;
-- SELECT 't_thread_follow', count(*) FROM t_thread_follow
-- UNION ALL SELECT 't_group_message_read', count(*) FROM t_group_message_read
-- UNION ALL SELECT 't_user_opening_thread', count(*) FROM t_user_opening_thread;

TRUNCATE TABLE t_user_message, t_group_message RESTART IDENTITY;

-- 指向已删消息的游标/关联表一并清空（无消息可跟/可读时保持初始空态）
TRUNCATE TABLE t_thread_follow, t_group_message_read, t_user_opening_thread;

COMMIT;
