-- 让系统机器人成为所有空间的普通成员。
-- 原因：成员搜索/添加好友只列出当前空间 t_user_space 中的用户；机器人不在空间里时，
-- 用户无法在「添加好友」里找到它。
-- 可重复执行。

INSERT INTO t_user_space (
  c_user_id,
  c_space_id,
  c_role,
  c_created_user_id,
  c_updated_user_id
)
SELECT bot.c_id,
       s.c_id,
       0,
       0,
       0
FROM t_user bot
CROSS JOIN t_space s
WHERE bot.c_account = 'hallobot'
  AND NOT EXISTS (
    SELECT 1
    FROM t_user_space us
    WHERE us.c_user_id = bot.c_id
      AND us.c_space_id = s.c_id
  );
