import type { Message } from '@/types/message'
import type { ShareSignalEvent } from '@/types/screenShare'
import type { VoiceCallEvent } from '@/types/voiceCall'
import toolService from '@/utils/toolUtil'
import { Client, TickerStrategy, type StompSubscription } from '@stomp/stompjs'
import SockJS from 'sockjs-client'

// ============ 事件类型 ============

// 通用系统事件（后端统一推送的事件对象结构）
export interface WsEvent {
  eventType: string
  [key: string]: unknown
}

// 支持的公共广播频道（对应后端 PublicEndPoint 成员）
export const PUBLIC_TOPICS = {
  SYSTEM_SHUTDOWN: '/topic/system.shutdown',
} as const

/** 受支持的公共广播频道联合类型 */
export type PublicTopic = (typeof PUBLIC_TOPICS)[keyof typeof PUBLIC_TOPICS]

/** 公共广播消息（按频道判别的联合：topic 与 data 一一对应） */
export type PublicTopicEvent = {
  topic: PublicTopic
  data: unknown
}

type WsHandler = {
  messageHandler: (data: Message) => void
  eventHandler: (data: WsEvent) => void
  voiceCallHandler: (data: VoiceCallEvent) => void
  shareHandler: (data: ShareSignalEvent) => void
  /** 公共广播（/topic/**）消息：topic 与 data 按频道一一对应 */
  topicHandler: (event: PublicTopicEvent) => void
  connectedHandler: () => void
  /** 连接意外断开（非显式 disconnect()）时回调 */
  connectionClosedHandler?: () => void
}

/**
 * SockJS 构造参数。
 * sockjs-client 运行时本就支持 `headers`（浏览器端全部走 XHR 传输，
 * 见 lib/transport/browser/abstract-xhr.js 里对 opts.headers 的 setRequestHeader），
 * 但 @types/sockjs-client 的 Options 只声明了 timeout，这里就地补齐。
 * 以变量而非对象字面量传入，避开 TS 的多余属性检查。
 */
interface SockJSOptions {
  timeout?: number
  headers?: Record<string, string>
}

const CONNECTION_TIMEOUT_MS = 10000
const HEARTBEAT_INTERVAL_MS = 15000

class WebSocketClient {
  private stompClient: Client | null = null
  private subscriptions = new Set<StompSubscription>()
  private userUid: string | null = null
  private token: string | null = null
  /** 握手用的空间：仅用于建连 URL 的 spaceUid 参数；切空间由后端 HTTP 端点翻转会话 */
  private spaceUid: string | null = null
  /**
   * 客户端自生成的会话 id：同一账号可开多个 WS 会话，HTTP 侧切空间要指明翻哪一个，
   * 而 STOMP 会话 id 客户端无从得知，故握手时随 URL 带入，后端据此定位会话
   */
  private clientId: string | null = null
  private handler: WsHandler | null = null
  /** 连接代际：旧连接的回调不会覆盖新连接状态 */
  private generation = 0
  /** 显式断开标志：手动 disconnect() 时忽略随后的关闭回调 */
  private manualClose = false

  constructor() {
    // 进入 bfcache 或刷新前主动告别，避免 SockJS 流式会话在服务端残留。
    // 这里不增加 generation，也不标记 manualClose，让 close 回调继续驱动重连。
    window.addEventListener('pagehide', () => {
      void this.stompClient?.deactivate()
    })
  }

  public get connected(): boolean {
    return this.stompClient?.connected === true
  }

  /** 当前连接的客户端会话 id；未连接时为 null */
  public get clientSessionId(): string | null {
    return this.clientId
  }

  public async init(
    userUid: string,
    token: string,
    spaceUid: string,
    handler: WsHandler
  ): Promise<void> {
    const generation = ++this.generation
    this.userUid = userUid
    this.token = token
    this.spaceUid = spaceUid
    this.clientId = toolService.getUuid()
    this.handler = handler
    this.manualClose = false

    this.clearSubscriptions()

    // 上一次尝试若已结束但 client 仍残留，先摘除回调并强制收尾，避免并发连接
    const previous = this.stompClient
    if (previous) {
      previous.onWebSocketClose = () => {}
      previous.onWebSocketError = () => {}
      await previous.deactivate({ force: true })
    }
    if (generation !== this.generation) {
      return
    }

    return new Promise((resolve, reject) => {
      // 本次尝试是否已成功建立连接，用于区分连接失败和建立后断开
      let connected = false
      // Promise 只允许 settle 一次，避免重复 reject
      let settled = false
      let closedNotified = false
      let connectTimer: ReturnType<typeof window.setTimeout> | null = null

      const sockJsOptions: SockJSOptions = {
        // sockjs-client 会把该值作为 Math.max 的下限，避免过早回退到 xhr_streaming。
        timeout: 5000,
      }

      // 连接时不会读取到header，因此把token、spaceUid和clientSessionId作为参数传递过去握手
      const client = new Client({
        webSocketFactory: () =>
          new SockJS(
            `/hallo/ws?token=${encodeURIComponent(this.token || '')}&spaceUid=${encodeURIComponent(this.spaceUid || '')}&clientSessionId=${encodeURIComponent(this.clientId || '')}`,
            null,
            sockJsOptions
          ),
        debug: (str) => console.log(str),
        // 内置自动重连关闭，由 websocketStore 统一控制次数和手动重连
        reconnectDelay: 0,
        connectionTimeout: CONNECTION_TIMEOUT_MS,
        heartbeatIncoming: HEARTBEAT_INTERVAL_MS,
        heartbeatOutgoing: HEARTBEAT_INTERVAL_MS,
        // 后台标签页会节流主线程定时器，改用 Worker 保持心跳准时发送。
        heartbeatStrategy: TickerStrategy.Worker,
      })

      this.stompClient = client

      const isCurrent = () => generation === this.generation && !this.manualClose

      const clearConnectTimer = () => {
        if (connectTimer != null) {
          clearTimeout(connectTimer)
          connectTimer = null
        }
      }

      const fail = (message: string) => {
        if (settled) return
        settled = true
        clearConnectTimer()
        reject(new Error(message))
      }

      const succeed = () => {
        if (settled) return
        settled = true
        clearConnectTimer()
        resolve()
      }

      const notifyClosed = () => {
        if (!isCurrent() || closedNotified) return
        closedNotified = true
        if (!connected) fail('WebSocket 连接失败')
        this.handler?.connectionClosedHandler?.()
      }

      // 兜底超时：即使底层没有及时触发 close/error，也不能永久卡在 CONNECTING
      connectTimer = window.setTimeout(() => {
        if (settled || connected || !isCurrent()) return
        void client.deactivate({ force: true })
        fail('WebSocket 连接超时')
      }, CONNECTION_TIMEOUT_MS)

      // 意外断线回调给 store，由 store 统一驱动重连状态机
      client.onWebSocketClose = () => {
        if (!isCurrent()) return
        notifyClosed()
      }

      // 连接建立失败或底层错误同样视为断线
      client.onWebSocketError = () => {
        if (!isCurrent()) return
        notifyClosed()
      }

      // STOMP 协议错误视为连接失败，并主动结束底层连接
      client.onStompError = (frame) => {
        if (!isCurrent()) return
        console.warn('Broker reported error:', frame.headers['message'], frame.body)
        notifyClosed()
        void client.deactivate({ force: true })
      }

      client.onConnect = (frame) => {
        if (!isCurrent()) {
          void client.deactivate({ force: true })
          return
        }

        connected = true
        this.clearSubscriptions()

        // 个人消息订阅
        this.subscriptions.add(
          client.subscribe(`/user/${this.userUid}/message`, (message) => {
            this.handler?.messageHandler(JSON.parse(message.body) as Message)
          })
        )
        // 公共广播只处理系统停机，其他 topic 暂时不进入业务层
        this.subscriptions.add(
          client.subscribe('/topic/**', (message) => {
            const topic = message.headers.destination ?? '/topic/**'
            if (topic !== PUBLIC_TOPICS.SYSTEM_SHUTDOWN) return
            try {
              this.handler?.topicHandler({
                topic,
                data: JSON.parse(message.body),
              })
            } catch {
              // Ignore malformed public messages.
            }
          })
        )
        // 个人事件订阅
        this.subscriptions.add(
          client.subscribe(`/user/${this.userUid}/events`, (message) => {
            this.handler?.eventHandler(JSON.parse(message.body) as WsEvent)
          })
        )
        // 语音通话信令订阅
        this.subscriptions.add(
          client.subscribe(`/user/${this.userUid}/voice`, (message) => {
            this.handler?.voiceCallHandler(JSON.parse(message.body) as VoiceCallEvent)
          })
        )
        // 屏幕分享信令订阅
        this.subscriptions.add(
          client.subscribe(`/user/${this.userUid}/screenshare`, (message) => {
            this.handler?.shareHandler(JSON.parse(message.body) as ShareSignalEvent)
          })
        )

        console.log('Connected: ' + frame)
        // 先解析 Promise，让 store 更新连接状态，再通知订阅者做重连对账
        succeed()
        queueMicrotask(() => {
          if (isCurrent() && client.connected) {
            this.handler?.connectedHandler()
          }
        })
      }

      client.activate()
    })
  }

  /** 返回是否真正提交到 STOMP client，避免连接失效时静默丢消息 */
  public send(destination: string, body: object, headers?: Record<string, string>): boolean {
    if (!this.stompClient?.connected) {
      return false
    }
    this.stompClient.publish({
      destination,
      body: JSON.stringify(body),
      headers,
    })
    return true
  }

  /** 主动断开，不触发重连回调 */
  public disconnect(): void {
    this.generation++
    this.manualClose = true
    this.clearSubscriptions()
    this.clientId = null

    const client = this.stompClient
    this.stompClient = null
    if (client) {
      void client.deactivate()
    }
  }

  /** 清理当前连接订阅；底层已关闭时忽略 unsubscribe 异常 */
  private clearSubscriptions(): void {
    this.subscriptions.forEach((subscription) => {
      try {
        subscription.unsubscribe()
      } catch {
        // The underlying connection may already be closed.
      }
    })
    this.subscriptions.clear()
  }
}

const webSocketClient = new WebSocketClient()
export default webSocketClient
