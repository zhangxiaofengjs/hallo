-- ============================================================================
-- 空间（Space）隔离迁移：14 张业务表加 c_space_id + 回填 + 约束/索引重建
-- ============================================================================
-- 执行者：DBA / 部署人员手动执行（应用启动不会跑本脚本）
-- 前置：必须先执行 add_space_tables.sql（建 t_space / t_user_space）
-- 顺序：add_space_tables.sql → migrate_space_id.sql（本文件）→ add_space_config.sql
-- 事务：整文件单事务，任一步失败整体回滚
-- 权限：需目标表 owner（superuser 最稳）——4.0/6.1 的 ALTER TABLE ... DISABLE/ENABLE
--       TRIGGER USER 要求 owner 或 superuser 权限
-- 幂等：可重复执行（ADD COLUMN IF NOT EXISTS / DROP ... IF EXISTS /
--       CREATE INDEX IF NOT EXISTS / ON CONFLICT DO NOTHING / UPDATE ... IS NULL）
--
-- ⚠ 运维提示（本脚本是重量级 DDL，务必照此执行）：
--   * 锁窗：单事务内含 14 张表的全表 UPDATE + SET NOT NULL + 7 个唯一约束与 7 个索引
--     重建，全程持有 ACCESS EXCLUSIVE；t_user_message / t_group_message 数据量大时锁窗
--     可达分钟级，请低峰期执行，并先确认没有长事务/长查询正连着这几张表。
--   * 必须加 -v ON_ERROR_STOP=1：
--       psql -v ON_ERROR_STOP=1 -f migrate_space_id.sql
--     否则中途报错时 psql 仍会执行末尾的 COMMIT，把已经失败的整事务静默变成 ROLLBACK，
--     而你看到的是"脚本跑完了"——迁移实际没生效。
--   * 重跑安全但耗时：重跑会把 7 个唯一索引全部重建（幂等，不做增量跳过）。
--
-- 隔离口径（Ruling 15）：无 RLS / 无角色 / 无 GUC，隔离全在应用层（入口空间校验
--   + 全 DML 显式 c_space_id 谓词）。c_space_id 只加 NOT NULL、**不设任何 DEFAULT**：
--   故意不留隐藏默认值，应用漏列 INSERT 时由 NOT NULL 直接拒绝，跨空间写入无处遁形。
--   代价是业务 DML 必须全显式带 c_space_id（见 plan Task 4）。
--
-- 旧 UNIQUE 自动名核对（PG: ChooseIndexName → makeObjectName。标识符上限 63 字节，
--   name2 = 下划线连接的旧列名串过长时**只削 name2**（表名 name1 与 label "_key" 永不
--   被削），所以 t_message_reaction 的真名是被截到 63 字节的截断名，不是全名）：
--   t_user_group_c_user_id_c_group_id_key                        (37 字节，未截断)
--   t_group_message_read_c_user_id_c_group_id_key                (45 字节，未截断)
--   t_thread_follow_c_user_id_c_chat_type_c_thread_id_key         (53 字节，未截断)
--   t_user_opening_thread_c_user_id_c_chat_type_c_thread_id_key   (59 字节，未截断)
--   t_message_reaction_c_user_id_c_chat_type_c_message_id_c_rea_key (63 字节，已截断)
--   t_group_announcement_read_c_announcement_id_c_user_id_key     (57 字节，未截断)
--   t_user_friend —— 原本就没有 UNIQUE 约束（仅主键 t_user_friend_pkey），本脚本为新增
--
--   t_message_reaction 逐字节复算：name1=t_message_reaction(18)、label="key"(3)，
--     可用字符 availchars = 63 - 1(分隔符) - 4("key"+前导下划线) = 58；
--     name2 = c_user_id_c_chat_type_c_message_id_c_reaction (45)，
--     18+45 > 58 故逐字节削 name2（45→40，长的那个分量才削）：45,44,43,42,41,40，
--     40 字节处为 c_user_id_c_chat_type_c_message_id_c_rea；
--     18 + 1 + 40 + 1 + 3 = 63，恰好吃满 63 字节上限。
--     （全名 68 字节 > 63，PG 不可能生成；注意结尾是 c_rea_key，不是 c_re_key。）
-- ============================================================================

-- 钉死 search_path：脚本内的 regnamespace 守卫（发现阶段）与表名解析（执行阶段）
-- 必须同源，否则非 public 默认 search_path 下守卫与执行会指向不同 schema
SET search_path = public;

BEGIN;

-- ----------------------------------------------------------------------------
-- 1) 建默认空间 + 回填成员（既有数据全部归入共享默认空间）
--    注：t_user 为空（全新空库）时不会产生 __DEFAULT__ 空间行，这是预期行为——
--    届时 14 表也无数据，NOT NULL 照常成立；新用户注册时由应用建个人空间（plan Task 6）。
--    拥有者只由 t_user_space.c_role=2 表达，t_space 不再冗余 c_owner_id：
--    下面对 c_role 的判定直接查 t_user_space，既单一事实源，也保住了重复执行的幂等性
--    （首次执行选出最小 c_id 的用户当 owner，其后重跑仍认这个 owner，不会另立一个）。
-- ----------------------------------------------------------------------------
INSERT INTO t_space (c_uid, c_name)
SELECT '__DEFAULT__', '__DEFAULT__'
ON CONFLICT (c_uid) DO NOTHING;

INSERT INTO t_user_space (c_user_id, c_space_id, c_role)
SELECT u.c_id,
       s.c_id,
       CASE
         WHEN u.c_id = (SELECT owner.c_id FROM t_user owner ORDER BY owner.c_id LIMIT 1)
           THEN 2                                        -- 该空间的首个 owner
         ELSE 1                                          -- 已有 owner 时其余一律 admin
       END
FROM t_user u, t_space s
WHERE s.c_uid = '__DEFAULT__'
  AND NOT EXISTS (SELECT 1 FROM t_user_space us WHERE us.c_user_id = u.c_id AND us.c_space_id = s.c_id);

-- ----------------------------------------------------------------------------
-- 3) 14 张业务表加 c_space_id（先可空）
-- ----------------------------------------------------------------------------
ALTER TABLE t_user_friend             ADD COLUMN IF NOT EXISTS c_space_id INTEGER;
ALTER TABLE t_group                   ADD COLUMN IF NOT EXISTS c_space_id INTEGER;
ALTER TABLE t_user_group              ADD COLUMN IF NOT EXISTS c_space_id INTEGER;
ALTER TABLE t_user_message            ADD COLUMN IF NOT EXISTS c_space_id INTEGER;
ALTER TABLE t_group_message           ADD COLUMN IF NOT EXISTS c_space_id INTEGER;
ALTER TABLE t_group_announcement      ADD COLUMN IF NOT EXISTS c_space_id INTEGER;
ALTER TABLE t_group_announcement_read ADD COLUMN IF NOT EXISTS c_space_id INTEGER;
ALTER TABLE t_group_message_read      ADD COLUMN IF NOT EXISTS c_space_id INTEGER;
ALTER TABLE t_thread_follow           ADD COLUMN IF NOT EXISTS c_space_id INTEGER;
ALTER TABLE t_user_opening_thread     ADD COLUMN IF NOT EXISTS c_space_id INTEGER;
ALTER TABLE t_message_reaction        ADD COLUMN IF NOT EXISTS c_space_id INTEGER;
ALTER TABLE t_file                    ADD COLUMN IF NOT EXISTS c_space_id INTEGER;
ALTER TABLE t_voice_call              ADD COLUMN IF NOT EXISTS c_space_id INTEGER;
ALTER TABLE t_screen_share            ADD COLUMN IF NOT EXISTS c_space_id INTEGER;

-- ----------------------------------------------------------------------------
-- 4) 回填：既有行统一归入默认空间
--    4.0 先摘掉 BEFORE UPDATE 触发器（trigger.sql 的 set_updated_time）：它无条件把
--        c_updated_time 盖成 CURRENT_TIMESTAMP。回填是"结构补齐"不是业务更新，不应该
--        改写既有行的审计时间（回填后 c_updated_time 应保持原值，便于事后追溯"这行是
--        什么时候被业务改过的"）。DISABLE TRIGGER USER 只关用户自定义触发器，系统
--        约束用的内部触发器不受影响；开关与回填同处一个事务，中途失败会连同开关一起
--        回滚，不会漏在关闭状态；整文件单事务故可重跑。
--        注：t_thread_follow / t_user_opening_thread / t_message_reaction 三个表本身
--        没有 set_updated_time 触发器，一并逐表列出只是语句整齐，对无触发器的表
--        执行是无副作用的 no-op。
--        注：DISABLE TRIGGER USER 只接受单表名，不能多表逗号列表，故逐表执行。
-- ----------------------------------------------------------------------------
ALTER TABLE t_user_friend             DISABLE TRIGGER USER;
ALTER TABLE t_group                   DISABLE TRIGGER USER;
ALTER TABLE t_user_group              DISABLE TRIGGER USER;
ALTER TABLE t_user_message            DISABLE TRIGGER USER;
ALTER TABLE t_group_message           DISABLE TRIGGER USER;
ALTER TABLE t_group_announcement      DISABLE TRIGGER USER;
ALTER TABLE t_group_announcement_read DISABLE TRIGGER USER;
ALTER TABLE t_group_message_read      DISABLE TRIGGER USER;
ALTER TABLE t_thread_follow           DISABLE TRIGGER USER;
ALTER TABLE t_user_opening_thread     DISABLE TRIGGER USER;
ALTER TABLE t_message_reaction        DISABLE TRIGGER USER;
ALTER TABLE t_file                    DISABLE TRIGGER USER;
ALTER TABLE t_voice_call              DISABLE TRIGGER USER;
ALTER TABLE t_screen_share            DISABLE TRIGGER USER;
ALTER TABLE t_user                    DISABLE TRIGGER USER;

UPDATE t_user_friend             SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;
UPDATE t_group                   SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;
UPDATE t_user_group              SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;
UPDATE t_user_message            SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;
UPDATE t_group_message           SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;
UPDATE t_group_announcement      SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;
UPDATE t_group_announcement_read SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;
UPDATE t_group_message_read      SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;
UPDATE t_thread_follow           SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;
UPDATE t_user_opening_thread     SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;
UPDATE t_message_reaction        SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;
UPDATE t_file                    SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;
UPDATE t_voice_call              SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;
UPDATE t_screen_share            SET c_space_id = (SELECT c_id FROM t_space WHERE c_uid = '__DEFAULT__') WHERE c_space_id IS NULL;

-- ----------------------------------------------------------------------------
-- 5) 锁列：只设 NOT NULL，不设 DEFAULT
-- ----------------------------------------------------------------------------
ALTER TABLE t_user_friend             ALTER COLUMN c_space_id SET NOT NULL;
ALTER TABLE t_group                   ALTER COLUMN c_space_id SET NOT NULL;
ALTER TABLE t_user_group              ALTER COLUMN c_space_id SET NOT NULL;
ALTER TABLE t_user_message            ALTER COLUMN c_space_id SET NOT NULL;
ALTER TABLE t_group_message           ALTER COLUMN c_space_id SET NOT NULL;
ALTER TABLE t_group_announcement      ALTER COLUMN c_space_id SET NOT NULL;
ALTER TABLE t_group_announcement_read ALTER COLUMN c_space_id SET NOT NULL;
ALTER TABLE t_group_message_read      ALTER COLUMN c_space_id SET NOT NULL;
ALTER TABLE t_thread_follow           ALTER COLUMN c_space_id SET NOT NULL;
ALTER TABLE t_user_opening_thread     ALTER COLUMN c_space_id SET NOT NULL;
ALTER TABLE t_message_reaction        ALTER COLUMN c_space_id SET NOT NULL;
ALTER TABLE t_file                    ALTER COLUMN c_space_id SET NOT NULL;
ALTER TABLE t_voice_call              ALTER COLUMN c_space_id SET NOT NULL;
ALTER TABLE t_screen_share            ALTER COLUMN c_space_id SET NOT NULL;

-- ----------------------------------------------------------------------------
-- 6.1 恢复触发器：回填全部完成，立即恢复 set_updated_time，
--     之后的约束/索引重建不写数据、不触发，窗口到此结束。
--     ENABLE TRIGGER USER 只接受单表名，故逐表执行（与 4.0 对称）。
-- ----------------------------------------------------------------------------
ALTER TABLE t_user_friend             ENABLE TRIGGER USER;
ALTER TABLE t_group                   ENABLE TRIGGER USER;
ALTER TABLE t_user_group              ENABLE TRIGGER USER;
ALTER TABLE t_user_message            ENABLE TRIGGER USER;
ALTER TABLE t_group_message           ENABLE TRIGGER USER;
ALTER TABLE t_group_announcement      ENABLE TRIGGER USER;
ALTER TABLE t_group_announcement_read ENABLE TRIGGER USER;
ALTER TABLE t_group_message_read      ENABLE TRIGGER USER;
ALTER TABLE t_thread_follow           ENABLE TRIGGER USER;
ALTER TABLE t_user_opening_thread     ENABLE TRIGGER USER;
ALTER TABLE t_message_reaction        ENABLE TRIGGER USER;
ALTER TABLE t_file                    ENABLE TRIGGER USER;
ALTER TABLE t_voice_call              ENABLE TRIGGER USER;
ALTER TABLE t_screen_share            ENABLE TRIGGER USER;
ALTER TABLE t_user                    ENABLE TRIGGER USER;

-- ----------------------------------------------------------------------------
-- 7) 列注释（与 table.sql 空库路径逐字一致，避免两条路径 pg_description 漂移）
-- ----------------------------------------------------------------------------
COMMENT ON COLUMN t_user_friend.c_space_id             IS '所属空间ID(t_space.c_id)';
COMMENT ON COLUMN t_group.c_space_id                   IS '所属空间ID(t_space.c_id)';
COMMENT ON COLUMN t_user_group.c_space_id              IS '所属空间ID(t_space.c_id)';
COMMENT ON COLUMN t_user_message.c_space_id            IS '所属空间ID(t_space.c_id)';
COMMENT ON COLUMN t_group_message.c_space_id           IS '所属空间ID(t_space.c_id)';
COMMENT ON COLUMN t_group_announcement.c_space_id      IS '所属空间ID(t_space.c_id)';
COMMENT ON COLUMN t_group_announcement_read.c_space_id IS '所属空间ID(t_space.c_id)';
COMMENT ON COLUMN t_group_message_read.c_space_id      IS '所属空间ID(t_space.c_id)';
COMMENT ON COLUMN t_thread_follow.c_space_id           IS '所属空间ID(t_space.c_id)';
COMMENT ON COLUMN t_user_opening_thread.c_space_id     IS '所属空间ID(t_space.c_id)';
COMMENT ON COLUMN t_message_reaction.c_space_id        IS '所属空间ID(t_space.c_id)';
COMMENT ON COLUMN t_file.c_space_id                    IS '所属空间ID(t_space.c_id)';
COMMENT ON COLUMN t_voice_call.c_space_id              IS '所属空间ID(t_space.c_id)';
COMMENT ON COLUMN t_screen_share.c_space_id            IS '所属空间ID(t_space.c_id)';

-- ----------------------------------------------------------------------------
-- 8) 复合 UNIQUE 重建（7 处）
--    新列组 = 旧列组 + c_space_id 前导：既有数据全部同空间，故不会新增唯一性冲突。
--    旧名按 PG 实际生成名逐条 DROP；IF EXISTS 只做幂等保护。名字若与库中实际不一致，
--    IF EXISTS 会静默落空、留下旧列组的 UNIQUE 继续禁止"跨空间同名用户/群"——所以
--    8.0 先按旧列集（不看名字）兜底清理，8.2 的字面名 DROP 只是可读记录，
--    8.3 的守卫块再复核一次"确实没有旧列组的 UNIQUE 了"。
-- ----------------------------------------------------------------------------
-- 8.0 兜底清理：按 conkey 匹配的旧列集动态 DROP，名字无关。
--     为什么需要这层：旧名由 makeObjectName 截断生成（t_message_reaction 被截到 63
--     字节），字面名写对一个字节就会整条 DROP 失效。与其赌名字，不如直接问目录"这张表
--     上有没有列集正好等于旧列组的 UNIQUE"，有就删。只删白名单里的 (表, 旧列集)。
DO $$
DECLARE
    spec  text;      -- 每项形如 '表名=列1,列2'
    tbl   text;
    cols  text[];
    cname text;
BEGIN
    FOREACH spec IN ARRAY ARRAY[
        't_user_group=c_user_id,c_group_id',
        't_group_message_read=c_user_id,c_group_id',
        't_thread_follow=c_user_id,c_chat_type,c_thread_id',
        't_user_opening_thread=c_user_id,c_chat_type,c_thread_id',
        't_message_reaction=c_user_id,c_chat_type,c_message_id,c_reaction',
        't_group_announcement_read=c_announcement_id,c_user_id'
    ] LOOP
        tbl  := split_part(spec, '=', 1);
        cols := string_to_array(split_part(spec, '=', 2), ',');
        FOR cname IN
            SELECT con.conname
              FROM pg_constraint con
              JOIN pg_class rel ON rel.oid = con.conrelid
                                 AND rel.relnamespace = 'public'::regnamespace
             WHERE con.contype = 'u'
               AND rel.relname = tbl
               AND (SELECT array_agg(a.attname::text ORDER BY a.attname::text)
                      FROM unnest(con.conkey) k(attnum)
                      JOIN pg_attribute a ON a.attrelid = con.conrelid AND a.attnum = k.attnum)
                   = (SELECT array_agg(x ORDER BY x) FROM unnest(cols) x)
        LOOP
            EXECUTE format('ALTER TABLE %I DROP CONSTRAINT %I', tbl, cname);
            RAISE NOTICE '8.0 兜底清理旧列组 UNIQUE：%.%', tbl, cname;
        END LOOP;
    END LOOP;
END $$;

-- 8.1 t_user_friend：新增前置重复检查（原本无 UNIQUE，重复关系会让新约束建不起来）
--     按新约束的列集口径（c_space_id + 用户 + 好友）分组：同一对好友在两个空间各存一条
--     是合法数据，不能按 (c_user_id, c_friend_id) 误杀。
DO $$
DECLARE dup_count bigint;
BEGIN
    SELECT count(*) INTO dup_count FROM (
        SELECT 1 FROM t_user_friend
         GROUP BY c_space_id, c_user_id, c_friend_id
        HAVING count(*) > 1
    ) d;
    IF dup_count > 0 THEN
        RAISE EXCEPTION 't_user_friend 存在 % 组重复好友关系（同空间内），请先清理再建 uq_user_friend', dup_count;
    END IF;
END $$;

-- 8.2 逐处 DROP 旧约束 → ADD 具名新约束
--     PG 的 ADD CONSTRAINT 没有 IF NOT EXISTS，故新名也先 DROP IF EXISTS，保证可重跑。
-- t_user_friend 无旧约束，直接新增
ALTER TABLE t_user_friend DROP CONSTRAINT IF EXISTS uq_user_friend;
ALTER TABLE t_user_friend
    ADD CONSTRAINT uq_user_friend UNIQUE (c_space_id, c_user_id, c_friend_id);

-- t_user_group：旧名 t_user_group_c_user_id_c_group_id_key
ALTER TABLE t_user_group DROP CONSTRAINT IF EXISTS t_user_group_c_user_id_c_group_id_key;
ALTER TABLE t_user_group DROP CONSTRAINT IF EXISTS uq_user_group;
ALTER TABLE t_user_group
    ADD CONSTRAINT uq_user_group UNIQUE (c_space_id, c_user_id, c_group_id);

-- t_group_message_read：旧名 t_group_message_read_c_user_id_c_group_id_key
ALTER TABLE t_group_message_read DROP CONSTRAINT IF EXISTS t_group_message_read_c_user_id_c_group_id_key;
ALTER TABLE t_group_message_read DROP CONSTRAINT IF EXISTS uq_group_message_read;
ALTER TABLE t_group_message_read
    ADD CONSTRAINT uq_group_message_read UNIQUE (c_space_id, c_user_id, c_group_id);

-- t_thread_follow：旧名 t_thread_follow_c_user_id_c_chat_type_c_thread_id_key
ALTER TABLE t_thread_follow DROP CONSTRAINT IF EXISTS t_thread_follow_c_user_id_c_chat_type_c_thread_id_key;
ALTER TABLE t_thread_follow DROP CONSTRAINT IF EXISTS uq_thread_follow;
ALTER TABLE t_thread_follow
    ADD CONSTRAINT uq_thread_follow UNIQUE (c_space_id, c_user_id, c_chat_type, c_thread_id);

-- t_user_opening_thread：旧名 t_user_opening_thread_c_user_id_c_chat_type_c_thread_id_key
ALTER TABLE t_user_opening_thread DROP CONSTRAINT IF EXISTS t_user_opening_thread_c_user_id_c_chat_type_c_thread_id_key;
ALTER TABLE t_user_opening_thread DROP CONSTRAINT IF EXISTS uq_user_opening_thread;
ALTER TABLE t_user_opening_thread
    ADD CONSTRAINT uq_user_opening_thread UNIQUE (c_space_id, c_user_id, c_chat_type, c_thread_id);

-- t_message_reaction：旧名被 PG 截断到 63 字节（结尾 c_rea_key，不是 c_re_key）
--   t_message_reaction_c_user_id_c_chat_type_c_message_id_c_rea_key
ALTER TABLE t_message_reaction DROP CONSTRAINT IF EXISTS t_message_reaction_c_user_id_c_chat_type_c_message_id_c_rea_key;
ALTER TABLE t_message_reaction DROP CONSTRAINT IF EXISTS uq_message_reaction;
ALTER TABLE t_message_reaction
    ADD CONSTRAINT uq_message_reaction UNIQUE (c_space_id, c_user_id, c_chat_type, c_message_id, c_reaction);

-- t_group_announcement_read：旧名 t_group_announcement_read_c_announcement_id_c_user_id_key
ALTER TABLE t_group_announcement_read DROP CONSTRAINT IF EXISTS t_group_announcement_read_c_announcement_id_c_user_id_key;
ALTER TABLE t_group_announcement_read DROP CONSTRAINT IF EXISTS uq_group_announcement_read;
ALTER TABLE t_group_announcement_read
    ADD CONSTRAINT uq_group_announcement_read UNIQUE (c_space_id, c_announcement_id, c_user_id);

-- 8.3 守卫：按列集核对，不得残留任何旧列组的 UNIQUE（漏删 = 同名用户/群跨空间冲突）
--     只认 public schema（relnamespace），避免同名影子表/临时表误判
DO $$
DECLARE leftover text;
BEGIN
    SELECT string_agg(t, ' | ' ORDER BY t) INTO leftover FROM (
        SELECT 't_user_group.' || con.conname AS t
          FROM pg_constraint con JOIN pg_class rel ON rel.oid = con.conrelid
                                                AND rel.relnamespace = 'public'::regnamespace
         WHERE rel.relname = 't_user_group' AND con.contype = 'u'
           AND (SELECT array_agg(a.attname::text ORDER BY a.attname::text)
                  FROM unnest(con.conkey) k(attnum)
                  JOIN pg_attribute a ON a.attrelid = con.conrelid AND a.attnum = k.attnum)
               = (SELECT array_agg(x ORDER BY x) FROM unnest(ARRAY['c_user_id','c_group_id']) x)
        UNION ALL
        SELECT 't_group_message_read.' || con.conname
          FROM pg_constraint con JOIN pg_class rel ON rel.oid = con.conrelid
                                                AND rel.relnamespace = 'public'::regnamespace
         WHERE rel.relname = 't_group_message_read' AND con.contype = 'u'
           AND (SELECT array_agg(a.attname::text ORDER BY a.attname::text)
                  FROM unnest(con.conkey) k(attnum)
                  JOIN pg_attribute a ON a.attrelid = con.conrelid AND a.attnum = k.attnum)
               = (SELECT array_agg(x ORDER BY x) FROM unnest(ARRAY['c_user_id','c_group_id']) x)
        UNION ALL
        SELECT 't_thread_follow.' || con.conname
          FROM pg_constraint con JOIN pg_class rel ON rel.oid = con.conrelid
                                                AND rel.relnamespace = 'public'::regnamespace
         WHERE rel.relname = 't_thread_follow' AND con.contype = 'u'
           AND (SELECT array_agg(a.attname::text ORDER BY a.attname::text)
                  FROM unnest(con.conkey) k(attnum)
                  JOIN pg_attribute a ON a.attrelid = con.conrelid AND a.attnum = k.attnum)
               = (SELECT array_agg(x ORDER BY x) FROM unnest(ARRAY['c_user_id','c_chat_type','c_thread_id']) x)
        UNION ALL
        SELECT 't_user_opening_thread.' || con.conname
          FROM pg_constraint con JOIN pg_class rel ON rel.oid = con.conrelid
                                                AND rel.relnamespace = 'public'::regnamespace
         WHERE rel.relname = 't_user_opening_thread' AND con.contype = 'u'
           AND (SELECT array_agg(a.attname::text ORDER BY a.attname::text)
                  FROM unnest(con.conkey) k(attnum)
                  JOIN pg_attribute a ON a.attrelid = con.conrelid AND a.attnum = k.attnum)
               = (SELECT array_agg(x ORDER BY x) FROM unnest(ARRAY['c_user_id','c_chat_type','c_thread_id']) x)
        UNION ALL
        SELECT 't_message_reaction.' || con.conname
          FROM pg_constraint con JOIN pg_class rel ON rel.oid = con.conrelid
                                                AND rel.relnamespace = 'public'::regnamespace
         WHERE rel.relname = 't_message_reaction' AND con.contype = 'u'
           AND (SELECT array_agg(a.attname::text ORDER BY a.attname::text)
                  FROM unnest(con.conkey) k(attnum)
                  JOIN pg_attribute a ON a.attrelid = con.conrelid AND a.attnum = k.attnum)
               = (SELECT array_agg(x ORDER BY x) FROM unnest(ARRAY['c_user_id','c_chat_type','c_message_id','c_reaction']) x)
        UNION ALL
        SELECT 't_group_announcement_read.' || con.conname
          FROM pg_constraint con JOIN pg_class rel ON rel.oid = con.conrelid
                                                AND rel.relnamespace = 'public'::regnamespace
         WHERE rel.relname = 't_group_announcement_read' AND con.contype = 'u'
           AND (SELECT array_agg(a.attname::text ORDER BY a.attname::text)
                  FROM unnest(con.conkey) k(attnum)
                  JOIN pg_attribute a ON a.attrelid = con.conrelid AND a.attnum = k.attnum)
               = (SELECT array_agg(x ORDER BY x) FROM unnest(ARRAY['c_announcement_id','c_user_id']) x)
    ) s;
    IF leftover IS NOT NULL THEN
        RAISE EXCEPTION '仍存在旧列组的 UNIQUE 约束（迁移中止，隔离口径不符）：%', leftover;
    END IF;
END $$;

-- ----------------------------------------------------------------------------
-- 9) 主路径 B-tree 索引重建（7 处）：DROP 旧 → CREATE 带 c_space_id 前导
--    不动的：GIN jsonb / GIN trgm（倒排结构加前导无收益）、
--            idx_user_account（账号全局唯一）、idx_*_uid（uuid 全局唯一）、
--            idx_*_active（按 c_status 的部分索引）
-- ----------------------------------------------------------------------------
-- 消息主路径：会话列表 / 历史 / 消息列
DROP INDEX IF EXISTS idx_user_message_from_to_time;
CREATE INDEX IF NOT EXISTS idx_user_message_from_to_time
  ON t_user_message (c_space_id, c_from_id, c_to_id, c_created_time DESC);
DROP INDEX IF EXISTS idx_user_message_thread_id;
CREATE INDEX IF NOT EXISTS idx_user_message_thread_id
  ON t_user_message (c_space_id, c_thread_id);

DROP INDEX IF EXISTS idx_group_message_to_time;
CREATE INDEX IF NOT EXISTS idx_group_message_to_time
  ON t_group_message (c_space_id, c_to_id, c_created_time DESC);
DROP INDEX IF EXISTS idx_group_message_from_to_time;
CREATE INDEX IF NOT EXISTS idx_group_message_from_to_time
  ON t_group_message (c_space_id, c_from_id, c_to_id, c_created_time DESC);
DROP INDEX IF EXISTS idx_group_message_thread_id;
CREATE INDEX IF NOT EXISTS idx_group_message_thread_id
  ON t_group_message (c_space_id, c_thread_id);

-- 文件：按 上传者 + 相对路径 查
DROP INDEX IF EXISTS idx_file_user_path;
CREATE INDEX IF NOT EXISTS idx_file_user_path
  ON t_file (c_space_id, c_user_id, c_relative_path);

-- 消息列：按 会话类型 + 根消息id 查关注关系
DROP INDEX IF EXISTS idx_thread_follow_thread_id;
CREATE INDEX IF NOT EXISTS idx_thread_follow_thread_id
  ON t_thread_follow (c_space_id, c_chat_type, c_thread_id);

-- ----------------------------------------------------------------------------
-- 10) 迁移后守卫：结构不符即中止（fail-closed），不留下半迁移状态
-- ----------------------------------------------------------------------------
-- 10.1 14 张表都有 c_space_id，且 NOT NULL、无 DEFAULT
DO $$
DECLARE bad text; n int;
BEGIN
    SELECT count(*) INTO n
      FROM pg_attribute a JOIN pg_class rel ON rel.oid = a.attrelid
                                          AND rel.relnamespace = 'public'::regnamespace
     WHERE a.attname = 'c_space_id' AND a.attnum > 0 AND NOT a.attisdropped
       AND rel.relname = ANY (ARRAY['t_user_friend','t_group','t_user_group','t_user_message',
                                    't_group_message','t_group_announcement','t_group_announcement_read',
                                    't_group_message_read','t_thread_follow','t_user_opening_thread',
                                    't_message_reaction','t_file','t_voice_call','t_screen_share']);
    SELECT string_agg(rel.relname, ', ' ORDER BY rel.relname) INTO bad
      FROM pg_attribute a JOIN pg_class rel ON rel.oid = a.attrelid
                                          AND rel.relnamespace = 'public'::regnamespace
     WHERE a.attname = 'c_space_id' AND a.attnum > 0 AND NOT a.attisdropped
       AND rel.relname = ANY (ARRAY['t_user_friend','t_group','t_user_group','t_user_message',
                                    't_group_message','t_group_announcement','t_group_announcement_read',
                                    't_group_message_read','t_thread_follow','t_user_opening_thread',
                                    't_message_reaction','t_file','t_voice_call','t_screen_share'])
       AND (a.attnotnull IS NOT TRUE OR a.atthasdef);
    IF n <> 14 OR bad IS NOT NULL THEN
        RAISE EXCEPTION 'c_space_id 结构不符（需 14 表齐备 / NOT NULL / 无 DEFAULT）：命中 % 张，异常列：%', n, coalesce(bad, '(无)');
    END IF;
END $$;

-- 10.2 Ruling 15：业务表一律不得启用 RLS（隔离只在应用层）
DO $$
DECLARE bad text;
BEGIN
    SELECT string_agg(relname, ', ' ORDER BY relname) INTO bad
      FROM pg_class
     WHERE relnamespace = 'public'::regnamespace
       AND relname = ANY (ARRAY['t_user_friend','t_group','t_user_group','t_user_message',
                                't_group_message','t_group_announcement','t_group_announcement_read',
                                't_group_message_read','t_thread_follow','t_user_opening_thread',
                                't_message_reaction','t_file','t_voice_call','t_screen_share'])
       AND (relrowsecurity OR relforcerowsecurity);
    IF bad IS NOT NULL THEN
        RAISE EXCEPTION 'Ruling 15：无 RLS 方案，业务表不得启用行级安全：%', bad;
    END IF;
END $$;

COMMIT;
