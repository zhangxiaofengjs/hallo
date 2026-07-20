ALTER TABLE t_user_message ADD COLUMN IF NOT EXISTS c_read smallint NOT NULL DEFAULT 0;

COMMENT ON COLUMN t_user_message.c_read IS '是否已读：0-未读, 1-已读';
