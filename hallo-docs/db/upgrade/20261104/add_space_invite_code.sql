-- 空间邀请码：注册时填写邀请码可自动加入空间。
-- 可重复执行（IF NOT EXISTS）。

ALTER TABLE t_space ADD COLUMN IF NOT EXISTS c_invite_code varchar(6);
ALTER TABLE t_space ADD COLUMN IF NOT EXISTS c_invite_expires_time timestamp;

-- 旧版本曾按更长邀请码建列；新规则固定 6 位，先清掉不符合新格式的旧码，
-- 避免收窄列长度时失败（这些码在应用层同样会被判定为无效）。
UPDATE t_space
SET c_invite_code = NULL,
    c_invite_expires_time = NULL
WHERE c_invite_code IS NOT NULL
  AND c_invite_code !~ '^[A-Za-z0-9]{6}$';

ALTER TABLE t_space
  ALTER COLUMN c_invite_code TYPE varchar(6);

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'uq_space_invite_code'
  ) THEN
    ALTER TABLE t_space ADD CONSTRAINT uq_space_invite_code UNIQUE (c_invite_code);
  END IF;
END $$;

COMMENT ON COLUMN t_space.c_invite_code IS '空间邀请码：注册时填写后自动加入该空间';
COMMENT ON COLUMN t_space.c_invite_expires_time IS '空间邀请码有效期截止时间';
