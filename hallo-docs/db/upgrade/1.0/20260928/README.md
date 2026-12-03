# 20260928 空间（Space）隔离 — 数据库迁移说明

> 本目录脚本为**空间隔离**发版的数据库变更。**应用启动不会自动执行 DDL**，必须由 DBA/部署人员手动执行。
> 隔离口径（Ruling 15）：无 RLS / 无角色 / 无 GUC，隔离全在应用层（入口空间校验 + 全 DML 显式 `c_space_id` 谓词）。

## 执行顺序

```
add_space_tables.sql  →  init_data.sql  →  migrate_space_id.sql  →  add_space_config.sql  →  add_space_admin_fields.sql
```

- `add_space_tables.sql`：建 `t_space` / `t_user_space`（幂等，`IF NOT EXISTS`）。
- `init_data.sql`（`hallo-docs/db/init_data.sql`）：初始数据（admin、hallobot、系统配置）。**必须早于 `migrate_space_id.sql`**——迁移要为 `__DEFAULT__` 空间选 owner（取 `t_user` 最小 `c_id`），用户行须已存在。
- `migrate_space_id.sql`：14 张业务表加 `c_space_id` + 回填 + 约束/索引重建（**重量级 DDL，见下**）。
- `add_space_config.sql`：写入 `space.create-permission` / `space.max-user-created` 配置键。
- `add_space_admin_fields.sql`：`t_space` 加配额/用量/锁定 4 列 + 写入 `space.default-quota-bytes` 配置键（幂等；用量统计任务后续补，本次只加字段）。

> 全新空库：先跑 `hallo-docs/db/table.sql`（已含空间表与 `c_space_id` 列），再按上面顺序跑本目录脚本（`add_space_tables`/`migrate` 对空库是幂等空操作）。
> 既有库升级：库已有基础表与数据，直接按上面顺序跑（`init_data.sql` 若已初始化过可跳过，但**首次**必须跑）。

## 关键注意事项

### ① 执行顺序（见上）
`init_data.sql` 必须早于 `migrate_space_id.sql`；`add_space_tables.sql` 也必须早于 `migrate_space_id.sql`。

### ② `add_space_config.sql` 后必须重启 hallo-be
`SystemConfig` 是**进程内缓存**，不会自动装载新配置。写完 `space.*` 配置键后必须重启后端，否则 `space.max-user-created` 等不生效。

### ③ `migrate_space_id.sql` 是重量级 DDL，务必照此执行
- **大锁窗**：单事务内含 14 张表全表 `UPDATE` + `SET NOT NULL` + 7 个唯一约束与 7 个索引重建，全程持有 `ACCESS EXCLUSIVE`；`t_user_message`/`t_group_message` 数据量大时锁窗可达分钟级，**低峰期执行**，先确认无长事务/长查询连着这几张表。
- **必须加 `-v ON_ERROR_STOP=1`**：
  ```
  psql -v ON_ERROR_STOP=1 -f migrate_space_id.sql
  ```
  否则中途报错时 psql 仍会执行末尾 `COMMIT`，把已失败的整事务静默变 `ROLLBACK`，你看到"脚本跑完了"但迁移实际没生效。
- **重跑安全但耗时**：重跑会把 7 个唯一索引全部重建（幂等，不做增量跳过）。

### ④ T2 re-review 备注
- **search_path 已钉死**：`migrate_space_id.sql` 文件头已加 `SET search_path = public;`，保证脚本内 regnamespace 守卫（发现阶段）与表名解析（执行阶段）同源，避免非 public 默认 search_path 下两者指向不同 schema。
- **`ENABLE TRIGGER USER` 会全开用户触发器**：4.0/6.1 用它在回填窗口内禁用/恢复触发器；如需精确恢复，可改为 `ENABLE TRIGGER trg_*`（只开目标触发器）。
- **`t_message_reaction` 旧约束真名**：PG 自动名超 63 字节会被截断（真名 `t_message_reaction_c_user_id_c_chat_type_c_message_id_c_rea_key`），脚本按 `conkey` 列集兜底删除，不依赖假设的完整名。

## `c_space_id` 列特性（后续 ALTER 无重写型锁风险）
- `c_space_id` 只加 `NOT NULL`，**不设任何 DEFAULT**（故意不留隐藏默认值：应用漏列 `INSERT` 时由 `NOT NULL` 直接拒绝，跨空间写入无处遁形）。
- 因为**无非常数 DEFAULT**，后续对 `c_space_id` 的 `ALTER`（如加约束、改类型）不会触发 PG 的"重写表"型锁（`ADD COLUMN ... DEFAULT 非常数` 才会重写），锁风险可控。
