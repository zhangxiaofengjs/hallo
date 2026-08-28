-- ============================================================
-- 20260827: 新增 WebRTC 语音通话 ICE 配置（webrtc.*）
-- 管理后台「系统设置 → 通话设置」可改，改完即时生效，无需重建前端。
-- 前端优先级：后端 /api/system/config/ice-config > Vite 环境变量默认。
-- ============================================================

INSERT INTO t_system_config (c_key, c_value, c_comment, c_created_user_id, c_updated_user_id) VALUES
  ('webrtc.turn-url',       '172.24.9.19:3478',                                              'TURN 服务器地址(host:port，留空则只用公网 STUN)', 0, 0),
  ('webrtc.turn-username',  'hallo',                                                         'TURN 用户名', 0, 0),
  ('webrtc.turn-credential','换成真实密码',                                                    'TURN 密码', 0, 0),
  ('webrtc.stun-urls',      'stun:stun.l.google.com:19302,stun:stun1.l.google.com:19302',     '备选公网 STUN(逗号分隔，可留空)', 0, 0)
ON CONFLICT (c_key) DO NOTHING;

-- 上线步骤：
--   1. 把 webrtc.turn-credential 的 '换成真实密码' 改成 coturn turnserver.conf 里 user=hallo:密码 的真实密码
--      （或直接在后端管理后台「系统设置 → 通话设置」里改）。
--   2. 重启后端（SystemConfig 键枚举已更新，需重新编译/部署 hallo-be）。
--   3. 前端无需重建：运行时自动从 /api/system/config/ice-config 拉取。
