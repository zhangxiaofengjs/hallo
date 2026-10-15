# TURN/STUN 部署（WebRTC 语音通话跨网段中继）

> 场景：主叫在 `172.24.9.x`（服务器网段），被叫在 `10.16.1.x`（路由器 NAT 后面）。
> 两端 host 候选互不可达，ICE 15 秒后 `failed` 自动挂断。
> 解法：在**两端都能直接访问**的地址上部署 STUN + TURN；本环境为 `172.24.9.19:3478`（与聊天服务器同机）。

## 选型

| 方案 | 适用 | 说明 |
|---|---|---|
| **coturn（WSL2 / Linux VM）** | 生产、推荐 | BSD-3 许可证，免费可商用；功能完整。Windows 无原生二进制，需 WSL2 |
| **node-turn（Node.js）** | 内网小规模、快速上线 | MIT 免费；原生 Windows；无全局 bin，用自写 start.js 启动 |

## 方案 A：WSL2 + coturn（推荐）

### 前置检查

```powershell
wsl --status          # Server 2022 可直接 wsl --install
```

- Windows Server 2022：`wsl --install -d Ubuntu` 一键装
- Windows Server 2019/2016：需手动启用 WSL 功能 + 安装内核包，较繁琐，可改走方案 B

### 安装

```bash
wsl --install -d Ubuntu
wsl
# 进入 Ubuntu 后
sudo apt update && sudo apt install -y coturn
```

### 配置 `/etc/turnserver.conf`

```ini
listening-ip=172.24.9.19
listening-port=3478
relay-ip=172.24.9.19
realm=hallo
fingerprint
lt-cred-mech
user=hallo:换成真实密码
min-port=49152
max-port=65535
```

### 启动并开机自启

```bash
sudo sed -i 's/#TURNSERVER_ENABLED=1/TURNSERVER_ENABLED=1/' /etc/default/coturn
sudo systemctl start coturn
sudo systemctl enable coturn
sudo systemctl status coturn
```

## 方案 B：node-turn（原生 Windows，轻量）

### 安装

```powershell
# 先装 Node.js LTS（默认下一步）
# node-turn 要在 start.js 所在目录本地安装（require 不解析全局包），
# 仓库已带好 start.js + package.json，直接在本目录安装即可：
cd hallo-docs/ops/coturn
npm install
```

> 不要用 `npm install -g node-turn`：node-turn 没有全局可执行文件，且 `require('node-turn')`
> 不会去全局 node_modules 找，只有本地安装才生效。

### 启动脚本（仓库自带）`hallo-docs/ops/coturn/start.js`

```js
const Turn = require('node-turn')

const server = new Turn({
  listeningIps: ['172.24.9.19'],
  relayIps: ['172.24.9.19'],
  listeningPort: 3478,
  minPort: 49152,
  maxPort: 65535,
  authMech: 'long-term',
  credentials: { hallo: '换成真实密码' },
  realm: 'hallo',
  debugLevel: 'INFO',
})

server.start()
console.log('TURN server listening on 172.24.9.19:3478')
```

### 运行

```powershell
cd hallo-docs/ops/coturn
node start.js
```

> `credentials` 里的密码要与后端管理后台「系统设置 → 通话设置」里那台 coturn 的 `@用户名:密码` 保持一致。

### 注册为 Windows 服务（NSSM）

下载 [NSSM](https://nssm.cc/download)：

```powershell
nssm install node-turn "C:\Program Files\nodejs\node.exe" "D:\dev\hallo\hallo-docs\ops\coturn\start.js"
nssm set node-turn AppDirectory "D:\dev\hallo\hallo-docs\ops\coturn"
nssm start node-turn
```

## 防火墙放行（两种方案共用）

```powershell
netsh advfirewall firewall add rule name="TURN 3478 UDP" dir=in action=allow protocol=UDP localport=3478
netsh advfirewall firewall add rule name="TURN 3478 TCP" dir=in action=allow protocol=TCP localport=3478
netsh advfirewall firewall add rule name="TURN relay UDP" dir=in action=allow protocol=UDP localport=49152-65535
```

## 前端配置

### 后端管理（改配置不用重建前端）

ICE 配置由后端 SystemConfig 下发：管理后台「系统设置 → 通话设置」直接改，即时生效。

只配一个多行键 `webrtc.ice-servers`，**一行一台服务器**：

```
# 每行一台：host:port@用户名:密码（不需要账号密码的服务器省略 @ 之后即可）
172.24.9.19:3478@hallo:换成真实密码
stun:stun.l.google.com:19302
stun:stun1.l.google.com:19302
```

| 写法 | 生成的 ICE 服务器 |
|---|---|
| `172.24.9.19:3478@hallo:密码` | `stun:` + `turn:?transport=udp` + `turn:?transport=tcp`（TURN 两条带此凭据） |
| `172.24.9.19:3478` | 同上三条，但 TURN 不带凭据（仅 coturn 关闭鉴权时可用） |
| `stun:stun.l.google.com:19302` | 只一条 STUN |
| `turn:10.16.1.128:3478@user:pass` | 只 TURN，展开 udp + tcp |
| `turn:10.16.1.128:3478?transport=udp@user:pass` | 只一条，原样下发 |
| `turns:10.16.1.128:5349@user:pass` | 只一条 TLS |
| 空行、`#` 开头的行 | 忽略（可写注释） |

- 多台服务器写多行即可，**每行各带自己的用户名密码**，按行顺序下发给浏览器。
- 密码里可以有 `:` 和 `@`：第一个 `@` 切分地址与凭据，凭据里第一个 `:` 之前是用户名。
- 完全无外网时删掉两行公网 STUN，避免 gathering 阶段等公网超时。

前端通话时从 `GET /api/system/config/ice-config` 拉取后端解析好的 `iceServers`，结果缓存；
接口取不到时回退到前端内置的公网 STUN（`hallo-fe/src/composables/useWebRTC.ts` 的 `DEFAULT_ICE_SERVERS`）。
上线前需：
1. 执行 `hallo-docs/db/upgrade/20261014/add_webrtc_ice_servers.sql`（删除旧的四个 `webrtc.*` 键，写入 `webrtc.ice-servers`）
2. 部署更新后的后端（SystemConfig 键枚举已改）
3. 在管理后台把密码改成 coturn `turnserver.conf` 里 `user=hallo:密码` 的真实密码

## 验证清单

1. 被叫那台（路由器后 10.16.1.x）：`Test-NetConnection 172.24.9.19 -Port 3478`（TCP 通）
2. 两端打一次通话，浏览器 console `[ICE]` 日志应出现：
   - `(typ srflx)` 候选（本地的 172.24.9.19，有外网时还有 Google 的）
   - `(typ relay)` 候选（TURN 中继）
   - `iceConnection: connected` / `connection: connected`
3. 断外网再测一次：只要本地 coturn 在线，relay 候选照样连通

## 排障

| 现象 | 原因 | 处理 |
|---|---|---|
| 无 `(typ relay)` 候选 | TURN 端口不可达 / 凭据错 | 查防火墙 3478；核对管理后台「通话设置」里那行的用户名密码与 `turnserver.conf` |
| 有 relay 但 `connection: failed` | 中继端口段被拦 | 放行 UDP 49152-65535 |
| 本地 coturn 未启动 | 服务没起/崩 | `systemctl status coturn` 或看 node-turn console |
| WSL2 网络与 Windows 不通 | WSL 使用 NAT 网络 | 用 `--network host` 或检查 `wsl --set-default-version 2` |
