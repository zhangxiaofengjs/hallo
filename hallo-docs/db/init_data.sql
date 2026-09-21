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
  ('webrtc.turn-url',  '172.24.9.19:3478',      'TURN 服务器地址(host:port，留空则只用公网 STUN)', 0, 0),
  ('webrtc.turn-username', 'hallo',             'TURN 用户名',      0, 0),
  ('webrtc.turn-credential', '换成真实密码',     'TURN 密码',        0, 0),
  ('webrtc.stun-urls', 'stun:stun.l.google.com:19302,stun:stun1.l.google.com:19302', '备选公网 STUN(逗号分隔，可留空)', 0, 0),
  ('ai.enabled',          'true',                                             '是否启用 AI 机器人功能', 0, 0),
  ('ai.base-url',         'http://127.0.0.1:8080',                         'OpenAI 兼容接口地址，不需要 v1 后缀', 0, 0),
  ('ai.api-key',          '',                                                 '接口密钥(本地模型可留空)', 0, 0),
  ('ai.model',            'qwen2.5',                                           '模型名称', 0, 0),
  ('ai.system-prompt',    '你是一个友好的聊天助手，请用简洁的中文回复。',       '系统提示词', 0, 0),
  ('ai.max-context-messages', '20',                                           '携带历史消息条数', 0, 0),
  ('ai.timeout-seconds',  '60',                                               '请求超时秒数', 0, 0),
  ('message.reactions', '👍,❤️,😂,😮,😢', '消息可配置的表情反应集合(逗号分隔)', 0, 0),
  ('ai.tools', '[{"name":"query_attendance","description":"根据日期查询出勤记录工具","url":"http://localhost:8000/hsys/pub/api/attendance/access","method":"POST","headers":{"hsys-api-user":"hallo-pub","hsys-api-token":"hIsdI*2&32398972"},"parameters":[{"name":"date","type":"string","description":"日期，格式 YYYY-MM-DD，可空，空的时候为今天","required":false}],"requestBody":{"email":"${__CURRENT_USER_MAIL__}","date":"${date}"},"resultFields":["name","date","start","end"]},{"name":"query_tel","description":"根据指定姓名，场所等信息查询系统内分机号码。当没有指定条件时可以提醒用户指定姓名或者场所（如:9F)","url":"http://localhost:8000/hsys/pub/api/tel","method":"POST","headers":{"hsys-api-user":"hallo-pub","hsys-api-token":"hIsdI*2&32398972"},"parameters":[{"name":"keyword","type":"string","description":"姓名或者场所关键字, 可空，空的时候返回所有的分机号码","required":false}],"requestBody":{"keyword":"${keyword}"},"resultFields":["number","userName","place","comment"]}]', 'AI 工具定义(JSON数组)', 0, 0)
ON CONFLICT (c_key) DO NOTHING;