-- ============================================================
-- 20260902: 新增 AI 机器人配置（ai.*）
-- 管理后台「系统设置 → AI设置」可改，改完即时生效（热更新 ChatClient 缓存），无需重启。
-- 已安装环境请先跑本脚本；新装环境 table.sql 已含同批数据，ON CONFLICT DO NOTHING 幂等。
-- 上线步骤：
--   1. 执行本脚本；或直接在后端管理后台「系统设置 → AI设置」编辑。
--   2. 需重新编译/部署 hallo-be（SystemConfig 键枚举已更新）。
--   3. 准备大模型：本机跑 llama.cpp --server（默认 http://127.0.0.1:8080/v1），
--      也可指向任一 OpenAI 兼容端点（Ollama/vLLM/云平台）。
-- ============================================================

ALTER TABLE t_system_config
    ALTER COLUMN c_value TYPE TEXT;

INSERT INTO t_system_config (c_key, c_value, c_comment, c_created_user_id, c_updated_user_id) VALUES
  ('ai.enabled',              'true',                                                 '是否启用 AI 机器人功能', 0, 0),
  ('ai.base-url',             'http://127.0.0.1:8080/v1',                             'OpenAI 兼容接口地址', 0, 0),
  ('ai.api-key',              '',                                                     '接口密钥(本地模型可留空)', 0, 0),
  ('ai.model',                'llama3',                                               '模型名称', 0, 0),
  ('ai.system-prompt',        '你是一个友好的聊天助手，请用简洁的中文回复。',           '系统提示词', 0, 0),
  ('ai.max-context-messages', '20',                                                   '携带历史消息条数', 0, 0),
  ('ai.timeout-seconds',      '60',                                                   '请求超时秒数', 0, 0),
  ('ai.tools', '[{"name":"query_attendance","description":"根据日期查询出勤记录工具","url":"http://localhost:8000/hsys/pub/api/attendance/access","method":"POST","headers":{"hsys-api-user":"hallo-pub","hsys-api-token":"hIsdI*2&32398972"},"parameters":[{"name":"date","type":"string","description":"日期，格式 YYYY-MM-DD，可空，空的时候为今天","required":false}],"requestBody":{"email":"${__CURRENT_USER_MAIL__}","date":"${date}"},"resultFields":["name","date","start","end"]},{"name":"query_tel","description":"根据指定姓名，场所等信息查询系统内分机号码。当没有指定条件时可以提醒用户指定姓名或者场所（如:9F)","url":"http://localhost:8000/hsys/pub/api/tel","method":"POST","headers":{"hsys-api-user":"hallo-pub","hsys-api-token":"hIsdI*2&32398972"},"parameters":[{"name":"keyword","type":"string","description":"姓名或者场所关键字, 可空，空的时候返回所有的分机号码","required":false}],"requestBody":{"keyword":"${keyword}"},"resultFields":["number","userName","place","comment"]}]', 'AI 工具定义(JSON数组)', 0, 0)
ON CONFLICT (c_key) DO NOTHING;
