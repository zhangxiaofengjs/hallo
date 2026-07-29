# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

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

### 后端（`hallo-be/`）—— 在 `com.hallo` 下按功能分层

```
api/
  auth/          — 登录控制器、JWT token 服务
  chat/          — WebSocket STOMP 控制器（ChatController）：
                     发送/接收消息、输入状态提示、已读回执、
                     上线/离线、聊天界面进入/离开追踪
  common/        — 共享 DTO（Message、User）和枚举（EventType、MessageType、UserType）
  file/          — 文件上传/下载；LocalFileStorageService 写入磁盘
  group/         — 群组 CRUD、成员管理、群公告
  message/       — 通过 MyBatis mapper 进行消息持久化与查询（用户消息和群消息）
  shared/        — 核心实体的仓库层 mapper（User、Group、File、SystemConfig）
  system/user/   — 管理员用户管理
  user/          — 用户资料、好友列表、联系人
fw/
  config/        — SecurityConfig（CORS，放行 /api/**、/ws/**；其余路径需 JWT 认证）、
                   WebSocketConfig（STOMP over SockJS 端点 /ws，应用前缀 /server，
                   简单消息代理 /topic + /user）、JwtUtil、PasswordEncoder、MybatisConfig
  annotation/    — @SafeResponse（通过 AOP 自动包装 API 响应）
  aop/           — SafeResponseAspect
  context/       — LoginUserContext（ThreadLocal）、SecurityContext
  exception/     — BizException
  typehandler/   — MyBatis 枚举类型处理器
  util/          — FWString、FWPinyinUtil、FWPath、FWLogUtil
```

关键模式：
- **API 响应包装**：标注了 `@SafeResponse` 的控制器方法，其返回值会通过 AOP 自动包装为 `HttpResponse` 统一响应格式。
- **认证流程**：JWT token 放在 `Authorization: Bearer <token>` 请求头中。`JwtInterceptor` 对所有路径（除 `/api/**`、`/ws/**`、`/static/**` 和头像路径外）进行 token 校验。
- **WebSocket**：客户端通过 SockJS 连接 `/hallo/ws`，STOMP 消息路由到 `@MessageMapping` 处理方法。个人消息推送到 `/user/{uid}/message`，事件推送到 `/user/{uid}/events`，广播消息推送到 `/topic`。

### 前端（`hallo-fe/`）—— Vue 3 + Vite + Vuetify 3 + Pinia

```
src/
  main.ts              — 应用启动：Vue → Pinia → Vuetify（zhHans 中文 locale）→ Router
  App.vue              — 根组件：监听登录状态，自动连接 WebSocket，token 自动登录
  router/index.ts      — 路由：/login、/（主布局，含命名视图）、/system
  stores/
    loginUserStore.ts  — Pinia store：user、loginToken、sessionUids（持久化到 localStorage）
    websocketStore.ts  — WebSocket 连接生命周期管理
  utils/
    httpUtil.ts        — Axios 单例：base 为 /api，自动携带 Bearer token，统一错误处理
    websocketUtil.ts   — STOMP 客户端：通过 SockJS 连接，订阅个人消息/广播/事件
    dateUtil.ts, fileUtil.ts, chatTimeUtil.ts, downloadUtil.ts, ...
  views/
    login/             — LoginView 登录页
    layout/            — MainLayoutView 主布局（联系人列表 + 聊天面板）
    chat/              — ChatView、ContactListView、ChatPanelView
      components/      — ChatInputArea、消息气泡、群组对话框、文件预览
      composables/     — useMessageDisplay、useFileUpload、useAnnouncements、useUsers
    homepage/          — HomePageView 空白首页
    system/            — SystemView、UserManagePanel（后台管理）
    user/              — UserInfoView、UserStatusView、AvatarPickerDialog
  services/            — 基于 Axios 的 API 调用：loginService、userService、groupService、
                          messageService、fileService
  types/               — TypeScript 接口定义：User、Message、Login、Announcement、Error
  enums/               — eventTypeEnum、messageEnum、userEnum、websocketEnum
```

关键模式：
- **API 层**：所有 HTTP 请求统一走 `httpUtil.ts`（Axios，base 为 `/api`，自动携带 Bearer token）。各 service 模块封装具体接口。
- **WebSocket**：`websocketUtil.ts` 管理单一 STOMP 连接；`websocketStore.ts` 协调连接/断开与登录状态的联动。
- **路由守卫**：`router.beforeEach` 根据 `sessionUids`（有效会话列表）校验聊天路由，对已失效的 URL 重定向到 `/`。
- **状态持久化**：登录用户、token 和会话 uid 列表持久化到 localStorage，刷新后立即可用。
- **组件自动导入**：`unplugin-vue-components` 和 `unplugin-auto-import`（自动导入 Vue、Vue Router、Pinia API），无需手动 import。

## 数据库

PostgreSQL，地址 `localhost:5432/hallo`（账号密码见 `application.yml`）。MyBatis XML mapper 文件位于 `src/main/resources/mapper/`，目录结构与 Java 包结构对应。

## 配置文件

| 文件 | 说明 |
|------|------|
| `hallo-be/src/main/resources/application.yml` | 服务端口、数据库连接、日志级别、文件存储路径 |
| `hallo-be/pom.xml` | Maven 依赖：Spring Boot 3.5.16、MyBatis、PostgreSQL、JWT、WebSocket、Apache POI、Pinyin |
| `hallo-fe/vite.config.ts` | Vite 插件、`@` 路径别名、开发服务器代理至后端 |
| `hallo-fe/tsconfig.app.json` | TypeScript 配置，继承 `@vue/tsconfig/tsconfig.dom.json` |

## VS Code 启动配置

- **启动后端SpringBoot**：启动 `com.hallo.App`（Java，需安装 Spring Boot 扩展）
- **启动前台Vue**：启动 Chrome 并打开 `http://localhost:5173`（需安装 Debugger for Chrome 扩展；请先在 `hallo-fe/` 下执行 `npm run dev`）
