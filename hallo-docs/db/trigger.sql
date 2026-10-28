
-- ============================================================
-- 触发器：所有表的自动更新 c_updated_time
-- ============================================================
-- t_user
CREATE TRIGGER trg_t_user_set_updated_time
BEFORE UPDATE ON t_user
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_user_friend
CREATE TRIGGER trg_t_user_friend_set_updated_time
BEFORE UPDATE ON t_user_friend
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_group
CREATE TRIGGER trg_t_group_set_updated_time
BEFORE UPDATE ON t_group
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_user_group
CREATE TRIGGER trg_t_user_group_set_updated_time
BEFORE UPDATE ON t_user_group
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_user_message
CREATE TRIGGER trg_t_user_message_set_updated_time
BEFORE UPDATE ON t_user_message
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_group_message
CREATE TRIGGER trg_t_group_message_set_updated_time
BEFORE UPDATE ON t_group_message
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_group_announcement
CREATE TRIGGER trg_t_group_announcement_set_updated_time
BEFORE UPDATE ON t_group_announcement
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_group_announcement_read
CREATE TRIGGER trg_t_group_announcement_read_set_updated_time
BEFORE UPDATE ON t_group_announcement_read
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_file
CREATE TRIGGER trg_t_file_set_updated_time
BEFORE UPDATE ON t_file
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_group_message_read
CREATE TRIGGER trg_t_group_message_read_set_updated_time
BEFORE UPDATE ON t_group_message_read
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_webhook_event
CREATE TRIGGER trg_t_webhook_event_set_updated_time
BEFORE UPDATE ON t_webhook_event
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_webhook_token
CREATE TRIGGER trg_t_webhook_token_set_updated_time
BEFORE UPDATE ON t_webhook_token
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_voice_call
CREATE TRIGGER trg_t_voice_call_set_updated_time
BEFORE UPDATE ON t_voice_call
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_screen_share
CREATE TRIGGER trg_t_screen_share_set_updated_time
BEFORE UPDATE ON t_screen_share
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_batch_job_definitions
CREATE TRIGGER trg_t_batch_job_definitions_set_updated_time
BEFORE UPDATE ON t_batch_job_definitions
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_batch_job_execution_logs
CREATE TRIGGER trg_t_batch_job_execution_logs_set_updated_time
BEFORE UPDATE ON t_batch_job_execution_logs
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_user_scheduled_task
CREATE TRIGGER trg_t_user_scheduled_task_set_updated_time
BEFORE UPDATE ON t_user_scheduled_task
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_document_node
CREATE TRIGGER trg_t_document_node_set_updated_time
BEFORE UPDATE ON t_document_node
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_group_checkin
CREATE TRIGGER trg_t_group_checkin_set_updated_time
BEFORE UPDATE ON t_group_checkin
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();

-- t_group_checkin_record
CREATE TRIGGER trg_t_group_checkin_record_set_updated_time
BEFORE UPDATE ON t_group_checkin_record
FOR EACH ROW
EXECUTE FUNCTION set_updated_time();
