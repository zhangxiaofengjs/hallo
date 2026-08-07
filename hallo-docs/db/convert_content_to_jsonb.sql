-- ============================================================
-- V9: c_content 从 text 改为 jsonb，删除 c_message_type
-- 支持混合内容消息（文字 + 图片 + 文件 + @提及 在同一消息中）
-- 新格式：直接存 segments 数组
-- ============================================================

BEGIN;

-- 1. 添加临时 jsonb 列
ALTER TABLE t_user_message ADD COLUMN IF NOT EXISTS c_content_jsonb jsonb;
ALTER TABLE t_group_message ADD COLUMN IF NOT EXISTS c_content_jsonb jsonb;

-- 2. 转换历史 TEXT 消息（c_message_type = 0）
UPDATE t_user_message
SET c_content_jsonb = jsonb_build_array(
    jsonb_build_object('type', 'text', 'content', c_content)
)
WHERE c_message_type = 0 AND c_content IS NOT NULL AND c_content <> '';

UPDATE t_group_message
SET c_content_jsonb = jsonb_build_array(
    jsonb_build_object('type', 'text', 'content', c_content)
)
WHERE c_message_type = 0 AND c_content IS NOT NULL AND c_content <> '';

-- 3. 转换历史 IMAGE 消息（c_message_type = 1）
--    旧格式: {"fileUid": "xxx"}；LIKE '{%' 防御非法 JSON（回退到文本段）
UPDATE t_user_message
SET c_content_jsonb = jsonb_build_array(
    jsonb_build_object('type', 'image', 'fileUid', c_content::jsonb ->> 'fileUid')
)
WHERE c_message_type = 1 AND c_content IS NOT NULL AND c_content <> '' AND c_content LIKE '{%';

UPDATE t_group_message
SET c_content_jsonb = jsonb_build_array(
    jsonb_build_object('type', 'image', 'fileUid', c_content::jsonb ->> 'fileUid')
)
WHERE c_message_type = 1 AND c_content IS NOT NULL AND c_content <> '' AND c_content LIKE '{%';

-- 4. 转换历史 FILE 消息（c_message_type = 2）
UPDATE t_user_message
SET c_content_jsonb = jsonb_build_array(
    jsonb_build_object('type', 'file', 'fileUid', c_content::jsonb ->> 'fileUid')
)
WHERE c_message_type = 2 AND c_content IS NOT NULL AND c_content <> '' AND c_content LIKE '{%';

UPDATE t_group_message
SET c_content_jsonb = jsonb_build_array(
    jsonb_build_object('type', 'file', 'fileUid', c_content::jsonb ->> 'fileUid')
)
WHERE c_message_type = 2 AND c_content IS NOT NULL AND c_content <> '' AND c_content LIKE '{%';

-- 5. 兜底：其他类型（VIDEO=3, AUDIO=4 等）作为空文本处理
UPDATE t_user_message
SET c_content_jsonb = jsonb_build_array(
    jsonb_build_object('type', 'text', 'content', c_content)
)
WHERE c_content_jsonb IS NULL AND c_content IS NOT NULL AND c_content <> '';

UPDATE t_group_message
SET c_content_jsonb = jsonb_build_array(
    jsonb_build_object('type', 'text', 'content', c_content)
)
WHERE c_content_jsonb IS NULL AND c_content IS NOT NULL AND c_content <> '';

-- 6. 最终兜底：完全空的消息
UPDATE t_user_message
SET c_content_jsonb = jsonb_build_array(
    jsonb_build_object('type', 'text', 'content', '')
)
WHERE c_content_jsonb IS NULL;

UPDATE t_group_message
SET c_content_jsonb = jsonb_build_array(
    jsonb_build_object('type', 'text', 'content', '')
)
WHERE c_content_jsonb IS NULL;

-- 7. 删除旧列和 c_message_type，重命名新列
ALTER TABLE t_user_message DROP COLUMN c_content;
ALTER TABLE t_user_message DROP COLUMN c_message_type;
ALTER TABLE t_user_message RENAME COLUMN c_content_jsonb TO c_content;
ALTER TABLE t_user_message ALTER COLUMN c_content SET NOT NULL;

ALTER TABLE t_group_message DROP COLUMN c_content;
ALTER TABLE t_group_message DROP COLUMN c_message_type;
ALTER TABLE t_group_message RENAME COLUMN c_content_jsonb TO c_content;
ALTER TABLE t_group_message ALTER COLUMN c_content SET NOT NULL;

-- 8. 添加 GIN 索引（支持未来按 segment type 查询）
CREATE INDEX IF NOT EXISTS idx_user_message_content_gin
    ON t_user_message USING gin (c_content jsonb_path_ops);

CREATE INDEX IF NOT EXISTS idx_group_message_content_gin
    ON t_group_message USING gin (c_content jsonb_path_ops);

-- 8. 旧文件/图片消息从 t_file 补全 url/fileName/fileSize/mimeType
DO $$
DECLARE
    rec record;
    new_content jsonb;
    elem jsonb;
    file_rec record;
    updated_count integer := 0;
BEGIN
    -- 单聊消息
    FOR rec IN
        SELECT c_id, c_content
        FROM t_user_message
        WHERE jsonb_path_exists(c_content, '$[*].type ? (@ == "file" || @ == "image")')
    LOOP
        new_content := '[]'::jsonb;
        FOR elem IN SELECT * FROM jsonb_array_elements(rec.c_content)
        LOOP
            IF elem->>'type' IN ('file', 'image') AND elem->>'fileUid' IS NOT NULL THEN
                SELECT c_file_name, c_file_size, c_mime_type, c_relative_path
                INTO file_rec
                FROM t_file
                WHERE c_uid = elem->>'fileUid';

                IF FOUND THEN
                    elem := elem || jsonb_build_object(
                        'url', '/file/' || file_rec.c_relative_path,
                        'fileName', file_rec.c_file_name,
                        'fileSize', file_rec.c_file_size,
                        'mimeType', file_rec.c_mime_type
                    );
                END IF;
            END IF;
            new_content := new_content || elem;
        END LOOP;

        UPDATE t_user_message SET c_content = new_content WHERE c_id = rec.c_id;
        updated_count := updated_count + 1;
    END LOOP;
    RAISE NOTICE 't_user_message: enriched % messages', updated_count;

    -- 群聊消息
    updated_count := 0;
    FOR rec IN
        SELECT c_id, c_content
        FROM t_group_message
        WHERE jsonb_path_exists(c_content, '$[*].type ? (@ == "file" || @ == "image")')
    LOOP
        new_content := '[]'::jsonb;
        FOR elem IN SELECT * FROM jsonb_array_elements(rec.c_content)
        LOOP
            IF elem->>'type' IN ('file', 'image') AND elem->>'fileUid' IS NOT NULL THEN
                SELECT c_file_name, c_file_size, c_mime_type, c_relative_path
                INTO file_rec
                FROM t_file
                WHERE c_uid = elem->>'fileUid';

                IF FOUND THEN
                    elem := elem || jsonb_build_object(
                        'url', '/file/' || file_rec.c_relative_path,
                        'fileName', file_rec.c_file_name,
                        'fileSize', file_rec.c_file_size,
                        'mimeType', file_rec.c_mime_type
                    );
                END IF;
            END IF;
            new_content := new_content || elem;
        END LOOP;

        UPDATE t_group_message SET c_content = new_content WHERE c_id = rec.c_id;
        updated_count := updated_count + 1;
    END LOOP;
    RAISE NOTICE 't_group_message: enriched % messages', updated_count;
END;
$$;

-- 9. 更新列注释
COMMENT ON COLUMN t_user_message.c_content IS '消息内容(JSONB segments数组)';
COMMENT ON COLUMN t_group_message.c_content IS '消息内容(JSONB segments数组)';

-- 10. 验证
DO $$
DECLARE
    bad_count bigint;
BEGIN
    SELECT COUNT(*) INTO bad_count FROM t_user_message
    WHERE jsonb_typeof(c_content) <> 'array';
    IF bad_count > 0 THEN
        RAISE EXCEPTION 't_user_message: % rows have invalid jsonb content (not an array)', bad_count;
    END IF;

    SELECT COUNT(*) INTO bad_count FROM t_group_message
    WHERE jsonb_typeof(c_content) <> 'array';
    IF bad_count > 0 THEN
        RAISE EXCEPTION 't_group_message: % rows have invalid jsonb content (not an array)', bad_count;
    END IF;
END;
$$;

COMMIT;
