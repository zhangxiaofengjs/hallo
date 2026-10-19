-- ============================================================
-- 初始管理员账号: admin / 123，c_role=1(ADMIN)
-- 密码需要通过项目 PasswordEncoder.encode("123") 生成后替换
-- ============================================================
INSERT INTO t_user (c_account, c_password, c_nickname, c_role, c_created_user_id, c_updated_user_id)
VALUES ('admin', '$2a$10$OJUPac6mO1rsX34HNwUCGODQ3DoH5s.7KGiyv9StKAZCaXsWwvlZi', 'Admin', 1, 0, 0);

-- 系统机器人: hallobot（webhook MSG_SEND 缺省 sender 时的消息承担者，无密码不可登录）
INSERT INTO t_user (c_account, c_nickname, c_avatar, c_role, c_status, c_created_user_id, c_updated_user_id)
VALUES ('hallobot', 'Ms.Ha-Bot', 'hallobot.jpg', 0, 0, 0, 0);

INSERT INTO t_system_config (c_key, c_value, c_comment, c_created_user_id, c_updated_user_id) VALUES
  ('file.upload-dir',  'c:/hallo/files',       '文件上传根目录',     0, 0),
  ('file.max-size',    '104857600',             '最大文件大小，默认100MB', 0, 0),
  ('file.retain-days', '180',                   '文件保留天数',     0, 0),
  ('register.allow',   'true',                  '是否允许用户自注册', 0, 0),
  ('webrtc.ice-servers', E'# 每行一台：host:port@用户名:密码（不需要账号密码的服务器省略 @ 之后即可）\n172.24.8.205:3478@hallo:换成真实密码\n10.16.1.128:3478@hallo:换成真实密码\nstun:stun.l.google.com:19302\nstun:stun1.l.google.com:19302', 'ICE 服务器(每行一台，格式 [stun:|turn:|turns:]host:port[?transport=udp|tcp][@用户名:密码]，无前缀则同时生成 STUN 与 TURN，空行与 # 开头的行忽略)', 0, 0),
  ('ai.enabled',          'true',                                             '是否启用 AI 机器人功能', 0, 0),
  ('ai.base-url',         'http://127.0.0.1:8080',                         'OpenAI 兼容接口地址，不需要 v1 后缀', 0, 0),
  ('ai.api-key',          '',                                                 '接口密钥(本地模型可留空)', 0, 0),
  ('ai.model',            'qwen2.5',                                           '模型名称', 0, 0),
  ('ai.system-prompt',    '你是一个友好的聊天助手，请用简洁的中文回复。',       '系统提示词', 0, 0),
  ('ai.max-context-messages', '20',                                           '携带历史消息条数', 0, 0),
  ('ai.timeout-seconds',  '60',                                               '请求超时秒数', 0, 0),
  ('message.reactions', '👍,❤️,😂,😮,😢', '消息可配置的表情反应集合(逗号分隔)', 0, 0),
  ('ai.tools', '[{"name":"query_attendance","description":"根据日期查询出勤记录工具","url":"http://localhost:8000/hsys/pub/api/attendance/access","method":"POST","headers":{"hsys-api-user":"hallo-pub","hsys-api-token":"hIsdI*2&32398972"},"parameters":[{"name":"date","type":"string","description":"日期，格式 YYYY-MM-DD，可空，空的时候为今天","default":"${__NOW__}","required":false}],"requestBody":{"email":"${__CURRENT_USER_MAIL__}","date":"${date}"},"resultFields":["name","date","start","end"]},{"name":"query_tel","description":"根据指定姓名，场所等信息查询系统内分机号码。当没有指定条件时可以提醒用户指定姓名或者场所（如:9F)","url":"http://localhost:8000/hsys/pub/api/tel","method":"POST","headers":{"hsys-api-user":"hallo-pub","hsys-api-token":"hIsdI*2&32398972"},"parameters":[{"name":"keyword","type":"string","description":"姓名或者场所关键字, 可空，空的时候返回所有的分机号码","required":false}],"requestBody":{"keyword":"${keyword}"},"resultFields":["number","userName","place","comment"]},{"name":"open_scheduled_task_form","description":"直接新建计划任务：当用户想要新增一个定时提醒 / 计划任务时调用。把用户描述的事件内容填到 requirement；用户已说明时间规则时转成 Quartz cron 表达式填到 cronExpression（不重复用 7 段：秒 分 时 日 月 周 年，如 0 0 9 25 10 ? 2026；每天 / 每周 / 每月循环用 6 段：秒 分 时 日 月 周）。用户没提重复规则时按不重复处理；用户没说时间时先询问用户，不要调用本工具。调用后会直接保存任务，并以秘书口吻回复「好的，提醒已经保存，我将会在今天/日期 时间(时区)，提醒您：提醒内容」。","handler":"open_scheduled_task_form","parameters":[{"name":"requirement","type":"string","description":"事件内容，到点要提醒用户做什么","required":true},{"name":"cronExpression","type":"string","description":"Quartz cron 表达式：不重复（只提醒一次）用 7 段（秒 分 时 日 月 周 年），例 0 0 9 25 10 ? 2026；每天 / 每周 / 每月循环用 6 段（秒 分 时 日 月 周）。用户没说时间时先询问用户，不要调用本工具","required":false}]},{"name":"open_scheduled_task_list","description":"打开『计划任务一览』画面：当用户想查看、修改或删除已设定的计划任务 / 提醒时调用。","handler":"open_scheduled_task_list","parameters":[]}]', 'AI 工具定义(JSON数组)', 0, 0)
ON CONFLICT (c_key) DO NOTHING;