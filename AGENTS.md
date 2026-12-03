# AGENTS.md

This file provides guidance to opencode (and other coding agents) when working with code in this repository.

## 项目概览

Hallo 是一个实时聊天应用，后端 Spring Boot 3 / Java 17，前端 Vue 3 / TypeScript / Vite。支持单聊和群聊，通过 WebSocket（STOMP over SockJS）实现实时通信，JWT 认证，MyBatis 访问 PostgreSQL 数据库。

## 常用命令

### 后端（`hallo-be/`）

```bash
# 构建
cd hallo-be && mvn clean package

# 运行（端口 8080，context-path 为 /hallo）
cd hallo-be && mvn spring-boot:run

# 运行测试
cd hallo-be && mvn test
```

### 前端（`hallo-fe/`）

```bash
# 安装依赖
cd hallo-fe && npm install

# 开发服务器（端口 5173；Vite 代理 /api → localhost:8080/hallo，/hallo → localhost:8080 含 WS，/file → localhost:8080/hallo）
cd hallo-fe && npm run dev

# 生产构建
cd hallo-fe && npm run build

# 代码检查
cd hallo-fe && npx eslint src/

# 类型检查
cd hallo-fe && npx vue-tsc -b
```

## 架构总览

### 后端（`hallo-be/`）—— 在 `com.hallo` 下按功能分**包**

- `api/<业务>/`：一个业务一个包（auth、chat、group、message、file、user、system…），控制器、服务、mapper 都留在本包内。
- `api/common/`：纯数据定义（DTO、枚举、常量）。
- `api/shared/`：核心实体仓储（repository + mapper）。
- `fw/`：框架基础设施（安全、WebSocket、JWT、MyBatis、AOP、异常、通用工具）。
- `batch/`：Quartz 批处理框架，与 `api/` 同级。
- 放置规则：只被某个业务层使用的类放该业务层下；跨层共享的能力才下沉到 `api/shared/` 或 `fw/`。

关键模式：

- **API 响应包装**：标注了 `@SafeResponse` 的控制器方法，其返回值会通过 AOP 自动包装为 `HttpResponse` 统一响应格式。
- **认证流程**：JWT token 放在 `Authorization: Bearer <token>` 请求头中。`JwtInterceptor` 对所有路径（除 `/api/**`、`/ws/**`、`/static/**` 和头像路径外）进行 token 校验。
- **WebSocket**：客户端通过 SockJS 连接 `/hallo/ws`，STOMP 消息路由到 `@MessageMapping` 处理方法。个人消息推送到 `/user/{uid}/message`，事件推送到 `/user/{uid}/events`，广播消息推送到 `/topic`。
- **计划任务（批处理）**：`batch/` 是基于 Quartz（RAMJobStore）的作业框架；作业定义持久化在 `t_batch_job_definitions`，启动时由 `BatchJobRecoveryConfig` 按定义表重建触发器，执行记录写 `t_batch_job_execution_logs`。作业类继承 `BaseBatchJob`，其全限定名存于定义表 `c_job_class`。后台管理接口在 `api/system/batch`（`/api/system/batch/job/*`，仅全局 admin），前端面板 `views/system/batch/BatchJobManagePanel.vue`、服务 `services/systemBatchService.ts`。

## 分层依赖规则（后端硬约束）

- **禁止跨业务层直接引用**：`api/` 下各业务模块（auth/chat/group/user/space/message/…）之间不得直接依赖对方的类（service/mapper/dto），`components/` 下的类也不得引用 `api/` 各业务层的类。
- **例外**：`api/common/`（DTO/枚举/常量等纯数据定义）与 `api/shared/`（核心实体仓储 repository + mapper）可被任意层引用；`fw/` 与 `batch/` 是框架基础设施（`batch/` 与 `api/` 同级，为 Quartz 批处理框架），可被任意层引用。反向不允许：`batch/` 不得引用 `api/` 下的业务层。
- **类放使用方那一层**：只被某业务层使用的帮助类，就放在该业务层下，不要放到 `components/`。例：只被 `chat` 调用的通知类放在 `api/chat/` 而非 `api/components/`。
- 新增依赖时先自查 import：若引用了别的业务包，先停下来换成 shared 仓储或下沉到使用方层。

### 前端（`hallo-fe/`）—— Vue 3 + Vite + Vuetify 3 + Pinia

按职责分目录，新代码跟随现有分层：

- `views/`：页面与业务视图，按功能分子目录（login、layout、sidebar、chat、system、user…）；只服务某个视图的组件、composable 放在该视图目录内。
- `components/`：跨视图复用的通用组件。
- `composables/`：可复用的组合式逻辑。
- `services/`：接口封装，统一走 `httpUtil.ts`（Axios，base 为 `/api`，自动携带 Bearer token，统一错误处理），不直接发请求。
- `stores/`：Pinia 状态；`types/`、`enums/`：类型与枚举；`utils/`：纯工具函数。
- 启动顺序在 `main.ts`：Vue → Pinia → Vuetify（中文 locale）→ Router。

关键模式：

- **WebSocket**：`websocketUtil.ts` 管理单一 STOMP 连接；`websocketStore.ts` 协调连接/断开与登录状态的联动。
- **路由守卫**：`router.beforeEach` 根据 `sessionUids`（有效会话列表）校验聊天路由，对已失效的 URL 重定向到 `/`。
- **状态持久化**：登录用户、token 和会话 uid 列表持久化到 localStorage，刷新后立即可用。
- **API 自动导入**：`unplugin-auto-import` 自动导入 Vue / Vue Router / Pinia 的组合式 API（`ref`、`computed` 等），无需手动 import；**模板组件不自动导入**（未启用 `unplugin-vue-components`），Vue 组件仍需显式 import。
- **弹窗状态**：弹窗开关属于 UI 状态——能由领域状态派生的不存（通话、屏幕分享由 `state` 计算），否则放进该弹窗操作的领域 store，开关字段统一叫 `dialogVisible`，打开方法按有无载荷命名（`openDialog()` / `open(user, source)`，如 `themeStore`、`userCardStore`）；没有对应领域 store 的（修改密码、心情/签名）才单独建 `xxxDialogStore`，暴露 `visible` + `open()`。弹窗实例统一在 `MainLayoutView` 渲染，关闭由 `v-model` 写回。
- **确认弹窗**：删除、移除这类阻断式确认统一用 `useShowYesNoDialog`（`composables/useComDialog`），不在模板里手写 `v-dialog`；`danger` 让确认按钮用 error 色，`onConfirm` 返回 Promise 时按钮进入 loading、成功后才关闭，抛错则保持打开（提示由调用方给出）。它命令式挂到 `#app`，不适用上一条的渲染位置约定。

### 规格文档

hallo-docs/db - 数据库DDL（`table.sql` 为全量建表脚本）
hallo-docs/db/upgrade - 按日期（`YYYYMMDD`）归档的数据库升级脚本
hallo-docs/ops - 发布用脚本

## 注释规范

注释只解释**当前**代码「做什么、为什么」，不承载改动历史。

- 该写：非直观的原因、不变量与约束、调用方约定、易踩的坑、外部依赖的限制。
- 不该写：原来的实现、某次重构或修复的来龙去脉、评审与提交上下文、未来计划（「以后可能…」）。
- 不复述代码（`// 把 visible 置为 true`），也不用注释弥补糟糕的命名。
- 历史信息交给 git commit message 和 PR 描述，不进源码。
- Java、TypeScript、Vue、XML、SQL 一视同仁；注释简短，一两句说清即可。

## 修改前的确认

用户提出修改要求时，先给出评估，等用户确认后再动代码。

评估针对本次改动，至少包含：

- **改什么**：涉及哪些文件、大致方案。
- **收益**：解决什么问题，能带来什么简化或改善。
- **代价与风险**：行为变化、兼容性、维护成本，以及新增的抽象或耦合。
- **替代方案**：有更简单或更稳妥的做法时一并列出，并给出推荐。

评估要具体，不写泛泛的「有利有弊」。用户确认后才开始编辑；等待期间不要顺手改代码。用户明确说「直接改」「不用评估」时才跳过这一步。
