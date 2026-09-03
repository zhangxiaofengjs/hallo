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

INSERT INTO t_system_config (c_key, c_value, c_comment, c_created_user_id, c_updated_user_id) VALUES
  ('ai.enabled',              'true',                                                 '是否启用 AI 机器人功能', 0, 0),
  ('ai.base-url',             'http://127.0.0.1:8080/v1',                             'OpenAI 兼容接口地址', 0, 0),
  ('ai.api-key',              '',                                                     '接口密钥(本地模型可留空)', 0, 0),
  ('ai.model',                'llama3',                                               '模型名称', 0, 0),
  ('ai.system-prompt',        '你是一个友好的聊天助手，请用简洁的中文回复。',           '系统提示词', 0, 0),
  ('ai.max-context-messages', '20',                                                   '携带历史消息条数', 0, 0),
  ('ai.timeout-seconds',      '60',                                                   '请求超时秒数', 0, 0)
ON CONFLICT (c_key) DO NOTHING;