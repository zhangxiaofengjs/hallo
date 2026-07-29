-- ============================================================
-- 初始管理员账号: admin / 123，c_role=1(ADMIN)
-- 密码需要通过项目 PasswordEncoder.encode("123") 生成后替换
-- ============================================================
INSERT INTO t_user (c_account, c_password, c_nickname, c_role, c_created_user_id, c_updated_user_id)
VALUES ('admin', '$2a$10$OJUPac6mO1rsX34HNwUCGODQ3DoH5s.7KGiyv9StKAZCaXsWwvlZi', 'Admin', 1, 0, 0);
