-- ============================================================
-- 用户计划任务：AI 本地工具（机器人聊天里打开新建 / 一览画面）
--
-- ai.tools 追加两个 handler 工具，后端按 handler 找到本地实现（不走 HTTP）：
--   open_scheduled_task_form  → 推 SCHEDULED_TASK_FORM_OPEN（带 requirement / cronExpression 预填）
--   open_scheduled_task_list  → 推 SCHEDULED_TASK_LIST_OPEN
--
-- 用文本拼接（不用 jsonb 的 ||，jsonb 会重排键、丢掉既有格式）：只在末尾的 ] 前插入一项，
-- 其余原文保持不变；按工具名判重，可重复执行。
-- 执行后 AI 配置即时生效（改 ai.tools 会触发 ChatClient 缓存重建），无需重启。
-- ============================================================

-- 1. 打开新建画面
UPDATE t_system_config
   SET c_value = CASE
         WHEN json_array_length(c_value::json) = 0
           THEN '[' || '{"name": "open_scheduled_task_form", "description": "打开『新建计划任务』画面：当用户想要新增一个定时提醒 / 计划任务时调用。把用户描述的事件内容填到 requirement；用户已说明时间规则时转成 Quartz cron 表达式填到 cronExpression（不重复用 7 段：秒 分 时 日 月 周 年，如 0 0 9 25 10 ? 2026；每天 / 每周 / 每月循环用 6 段：秒 分 时 日 月 周）。用户没提重复规则时按不重复处理，没说时间就留空。调用后由用户在画面上确认保存。", "handler": "open_scheduled_task_form", "parameters": [{"name": "requirement", "type": "string", "description": "事件内容，到点要提醒用户做什么", "required": true}, {"name": "cronExpression", "type": "string", "description": "Quartz cron 表达式：不重复（只提醒一次）用 7 段（秒 分 时 日 月 周 年），例 0 0 9 25 10 ? 2026；每天 / 每周 / 每月循环用 6 段（秒 分 时 日 月 周）。用户没说时间就留空", "required": false}]}' || ']'
         ELSE regexp_replace(c_value, ']\s*$',
           ',' || '{"name": "open_scheduled_task_form", "description": "打开『新建计划任务』画面：当用户想要新增一个定时提醒 / 计划任务时调用。把用户描述的事件内容填到 requirement；用户已说明时间规则时转成 Quartz cron 表达式填到 cronExpression（不重复用 7 段：秒 分 时 日 月 周 年，如 0 0 9 25 10 ? 2026；每天 / 每周 / 每月循环用 6 段：秒 分 时 日 月 周）。用户没提重复规则时按不重复处理，没说时间就留空。调用后由用户在画面上确认保存。", "handler": "open_scheduled_task_form", "parameters": [{"name": "requirement", "type": "string", "description": "事件内容，到点要提醒用户做什么", "required": true}, {"name": "cronExpression", "type": "string", "description": "Quartz cron 表达式：不重复（只提醒一次）用 7 段（秒 分 时 日 月 周 年），例 0 0 9 25 10 ? 2026；每天 / 每周 / 每月循环用 6 段（秒 分 时 日 月 周）。用户没说时间就留空", "required": false}]}' || ']')
       END
 WHERE c_key = 'ai.tools'
   AND c_value NOT LIKE '%open_scheduled_task_form%';

-- 2. 打开一览画面
UPDATE t_system_config
   SET c_value = CASE
         WHEN json_array_length(c_value::json) = 0
           THEN '[' || '{"name": "open_scheduled_task_list", "description": "打开『计划任务一览』画面：当用户想查看、修改或删除已设定的计划任务 / 提醒时调用。", "handler": "open_scheduled_task_list", "parameters": []}' || ']'
         ELSE regexp_replace(c_value, ']\s*$',
           ',' || '{"name": "open_scheduled_task_list", "description": "打开『计划任务一览』画面：当用户想查看、修改或删除已设定的计划任务 / 提醒时调用。", "handler": "open_scheduled_task_list", "parameters": []}' || ']')
       END
 WHERE c_key = 'ai.tools'
   AND c_value NOT LIKE '%open_scheduled_task_list%';

UPDATE t_system_config
   SET c_value = replace(
         replace(
           c_value,
           '打开『新建计划任务』画面：当用户想要新增一个定时提醒 / 计划任务时调用。把用户描述的事件内容填到 requirement；用户已说明时间规则时转成 Quartz cron 表达式填到 cronExpression（不重复用 7 段：秒 分 时 日 月 周 年，如 0 0 9 25 10 ? 2026；每天 / 每周 / 每月循环用 6 段：秒 分 时 日 月 周）。用户没提重复规则时按不重复处理，没说时间就留空。调用后由用户在画面上确认保存。',
           '直接新建计划任务：当用户想要新增一个定时提醒 / 计划任务时调用。把用户描述的事件内容填到 requirement；用户已说明时间规则时转成 Quartz cron 表达式填到 cronExpression（不重复用 7 段：秒 分 时 日 月 周 年，如 0 0 9 25 10 ? 2026；每天 / 每周 / 每月循环用 6 段：秒 分 时 日 月 周）。用户没提重复规则时按不重复处理；用户没说时间时先询问用户，不要调用本工具。调用后会直接保存任务，并回复「提醒已经保存：提醒内容」。'
         ),
         '用户没说时间就留空',
         '用户没说时间时先询问用户，不要调用本工具'
       )
 WHERE c_key = 'ai.tools'
   AND c_value LIKE '%open_scheduled_task_form%';
