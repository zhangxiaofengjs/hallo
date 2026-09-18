BEGIN;

CREATE EXTENSION IF NOT EXISTS pg_trgm;

ALTER TABLE t_user_message
  ADD COLUMN IF NOT EXISTS c_search_text text NOT NULL DEFAULT '';
ALTER TABLE t_group_message
  ADD COLUMN IF NOT EXISTS c_search_text text NOT NULL DEFAULT '';

COMMENT ON COLUMN t_user_message.c_search_text IS '消息搜索索引文本(语义分段用US分隔)';
COMMENT ON COLUMN t_group_message.c_search_text IS '消息搜索索引文本(语义分段用US分隔)';

-- 老数据用 JSONB 原文做兼容回填：图片链接整体剥掉，其他链接只保留显示文本，
-- 避免命中原图 URL、上传 ID 或外部链接地址；通话结果提示不进入搜索索引；
-- 新消息由 MessageSearchText 生成规范化索引文本。本迁移按 c_content 重建所有行。
UPDATE t_user_message SET
  c_search_text = COALESCE((
    SELECT string_agg(
      CASE
        WHEN seg.value->>'type' = 'markdown' THEN regexp_replace(
          regexp_replace(
            seg.value->>'content',
            '!\[[^\]]*\]\([^)]*\)',
            '',
            'g'
          ),
          '\[([^\]]*)\]\([^)]*\)',
          '\1',
          'g'
        )
        WHEN seg.value->>'type' = 'announcement' THEN seg.value->>'content'
        WHEN seg.value->>'type' = 'notice'
          AND seg.value->>'content' NOT LIKE '通话%' THEN seg.value->>'content'
        WHEN seg.value->>'type' = 'mention' THEN seg.value->>'nickname'
        WHEN seg.value->>'type' = 'mention-all' THEN '@所有人'
      END, chr(31) ORDER BY ord)
    FROM jsonb_array_elements(c_content) WITH ORDINALITY AS seg(value, ord)
  ), '');

UPDATE t_group_message SET
  c_search_text = COALESCE((
    SELECT string_agg(
      CASE
        WHEN seg.value->>'type' = 'markdown' THEN regexp_replace(
          regexp_replace(
            seg.value->>'content',
            '!\[[^\]]*\]\([^)]*\)',
            '',
            'g'
          ),
          '\[([^\]]*)\]\([^)]*\)',
          '\1',
          'g'
        )
        WHEN seg.value->>'type' = 'announcement' THEN seg.value->>'content'
        WHEN seg.value->>'type' = 'notice'
          AND seg.value->>'content' NOT LIKE '通话%' THEN seg.value->>'content'
        WHEN seg.value->>'type' = 'mention' THEN seg.value->>'nickname'
        WHEN seg.value->>'type' = 'mention-all' THEN '@所有人'
      END, chr(31) ORDER BY ord)
    FROM jsonb_array_elements(c_content) WITH ORDINALITY AS seg(value, ord)
  ), '');

CREATE INDEX IF NOT EXISTS idx_user_message_search_text_trgm
  ON t_user_message USING gin (c_search_text gin_trgm_ops);
CREATE INDEX IF NOT EXISTS idx_group_message_search_text_trgm
  ON t_group_message USING gin (c_search_text gin_trgm_ops);

COMMIT;
