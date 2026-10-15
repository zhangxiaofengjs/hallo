-- ============================================================
-- 20261014: WebRTC ICE 配置改为「一个键、多行、多服务器」
-- 原 webrtc.turn-url / turn-username / turn-credential / stun-urls 四个键废弃。
--
-- 新键 webrtc.ice-servers（多行，一行一台服务器）：
--   [stun:|turn:|turns:]host:port[?transport=udp|tcp][@用户名:密码]
--   无前缀          → 同时生成 stun: 与 turn:?transport=udp/tcp 三条
--   不带 @ / @ 后为空 → 该服务器不带凭据
--   空行与 # 开头的行 → 忽略（可写注释）
-- 每台服务器各带自己的用户名密码，按行顺序下发给浏览器。
-- ============================================================

DELETE FROM t_system_config
 WHERE c_key IN ('webrtc.turn-url', 'webrtc.turn-username', 'webrtc.turn-credential', 'webrtc.stun-urls');

INSERT INTO t_system_config (c_key, c_value, c_comment, c_created_user_id, c_updated_user_id) VALUES
  ('webrtc.ice-servers',
   E'# 每行一台：host:port@用户名:密码（不需要账号密码的服务器省略 @ 之后即可）\n172.24.8.205:3478@hallo:换成真实密码\nstun:stun.l.google.com:19302\nstun:stun1.l.google.com:19302',
   'ICE 服务器(每行一台，格式 [stun:|turn:|turns:]host:port[?transport=udp|tcp][@用户名:密码]，无前缀则同时生成 STUN 与 TURN，空行与 # 开头的行忽略)',
   0, 0)
ON CONFLICT (c_key) DO NOTHING;

-- 上线步骤：
--   1. 执行本脚本（旧四键会被删除，值已按旧默认值迁移：本地 coturn + 两个公网 STUN）
--   2. 部署更新后的后端（SystemConfig 键枚举已改，需重新编译/部署 hallo-be）
--   3. 在管理后台「系统设置 → 通话设置」把密码改成 coturn turnserver.conf 里 user=hallo:密码 的真实密码
--   4. 前端无需重建：运行时自动从 /api/system/config/ice-config 拉取
