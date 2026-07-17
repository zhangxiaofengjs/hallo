ALTER TABLE t_user ADD COLUMN IF NOT EXISTS c_nickname_initial VARCHAR(10);
ALTER TABLE t_user ADD COLUMN IF NOT EXISTS c_nickname_key VARCHAR(120);

COMMENT ON COLUMN t_user.c_nickname_initial IS '昵称首字母/分组标识(A-Z/あ-わ/#)';
COMMENT ON COLUMN t_user.c_nickname_key IS '昵称全拼/排序键';
