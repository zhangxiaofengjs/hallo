-- t_user_message: 主键改为 BIGINT，新增列
ALTER TABLE t_user_message ALTER COLUMN c_id TYPE BIGINT;
ALTER TABLE t_user_message ADD COLUMN IF NOT EXISTS c_message_type smallint NOT NULL DEFAULT 0;
ALTER TABLE t_user_message ADD COLUMN IF NOT EXISTS c_quote_id bigint;
ALTER TABLE t_user_message ADD COLUMN IF NOT EXISTS c_status smallint NOT NULL DEFAULT 0;

COMMENT ON COLUMN t_user_message.c_message_type IS '消息类型：0-文本, 1-图片, 2-文件, 3-视频, 4-语音';
COMMENT ON COLUMN t_user_message.c_quote_id IS '引用的消息ID';
COMMENT ON COLUMN t_user_message.c_status IS '消息状态：0-正常, 1-已撤回';

CREATE INDEX IF NOT EXISTS idx_user_message_from_to_time ON t_user_message (c_from_id, c_to_id, c_created_time DESC);
CREATE INDEX IF NOT EXISTS idx_user_message_quote_id ON t_user_message (c_quote_id);

CREATE TRIGGER trg_t_user_message_set_updated_time
    BEFORE UPDATE ON t_user_message
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_time();

-- t_group_message: 主键改为 BIGINT，新增列
ALTER TABLE t_group_message ALTER COLUMN c_id TYPE BIGINT;
ALTER TABLE t_group_message ADD COLUMN IF NOT EXISTS c_message_type smallint NOT NULL DEFAULT 0;
ALTER TABLE t_group_message ADD COLUMN IF NOT EXISTS c_quote_id bigint;
ALTER TABLE t_group_message ADD COLUMN IF NOT EXISTS c_status smallint NOT NULL DEFAULT 0;

COMMENT ON COLUMN t_group_message.c_message_type IS '消息类型：0-文本, 1-图片, 2-文件, 3-视频, 4-语音';
COMMENT ON COLUMN t_group_message.c_quote_id IS '引用的消息ID';
COMMENT ON COLUMN t_group_message.c_status IS '消息状态：0-正常, 1-已撤回';

CREATE INDEX IF NOT EXISTS idx_group_message_to_time ON t_group_message (c_to_id, c_created_time DESC);
CREATE INDEX IF NOT EXISTS idx_group_message_from_to_time ON t_group_message (c_from_id, c_to_id, c_created_time DESC);
CREATE INDEX IF NOT EXISTS idx_group_message_quote_id ON t_group_message (c_quote_id);

CREATE TRIGGER trg_t_group_message_set_updated_time
    BEFORE UPDATE ON t_group_message
    FOR EACH ROW
    EXECUTE FUNCTION set_updated_time();
