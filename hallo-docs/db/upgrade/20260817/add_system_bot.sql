-- ============================================================
-- 系统机器人用户: hallobot（webhook MSG_SEND 缺省 sender 时的消息承担者）
-- 无密码不可登录；created/updated_user_id 沿用系统标记 0
-- ============================================================
INSERT INTO t_user (c_account, c_nickname, c_avatar, c_role, c_status, c_created_user_id, c_updated_user_id)
SELECT 'hallobot', 'Mr.H-Bot', 'hallobot.jpg', 0, 0, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM t_user WHERE c_account = 'hallobot');