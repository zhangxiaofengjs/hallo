import type { Message } from '@/types/message'
import type { ShareSignalEvent } from '@/types/screenShare'
import type { VoiceCallEvent } from '@/types/voiceCall'
import { Client, type StompSubscription } from '@stomp/stompjs'
import SockJS from 'sockjs-client'

// ============ 事件类型 ============

// 通用系统事件（后端统一推送的事件对象结构）
export interface WsEvent {
  eventType: string
  [key: string]: unknown
}

type WsHandler = {
  messageHandler: (data: Message) => void
  eventHandler: (data: WsEvent) => void
  voiceCallHandler: (data: VoiceCallEvent) => void
  shareHandler: (data: ShareSignalEvent) => void
  connectedHandler: () => void
}

class WebSocketClient {
  private stompClient: Client | null = null
  private subscriptions = new Set<StompSubscription>()
  private userUid: string | null = null
  private token: string | null = null
  private handler: WsHandler | null = null

  public init(userUid: string, token: string, handler: WsHandler): Promise<void> {
    return new Promise((resolve, reject) => {
      this.userUid = userUid
      this.token = token
      this.handler = handler

      this.stompClient = new Client({
        webSocketFactory: () =>
          new SockJS(`/hallo/ws?token=${encodeURIComponent(this.token || '')}`),
        debug: function (str) {
          console.log(str)
        },
        reconnectDelay: 5000,
        heartbeatIncoming: 5000,
        heartbeatOutgoing: 5000,
      })

      this.stompClient.onConnect = (frame) => {
        console.log('Connected: ' + frame)

        if (this.stompClient && this.userUid) {
          this.subscriptions.add(
            this.stompClient.subscribe(`/user/${this.userUid}/message`, (m) => {
              const message = JSON.parse(m.body) as Message
              this.handler?.messageHandler(message)
            })
          )
          this.subscriptions.add(
            this.stompClient.subscribe('/topic', (m) => {
              const message = JSON.parse(m.body) as Message
              this.handler?.messageHandler(message)
            })
          )
          this.subscriptions.add(
            this.stompClient.subscribe(`/user/${this.userUid}/events`, (m) => {
              const event = JSON.parse(m.body) as WsEvent
              this.handler?.eventHandler(event)
            })
          )
          this.subscriptions.add(
            this.stompClient.subscribe(`/user/${this.userUid}/voice`, (m) => {
              const event = JSON.parse(m.body) as VoiceCallEvent
              this.handler?.voiceCallHandler(event)
            })
          )
          this.subscriptions.add(
            this.stompClient.subscribe(`/user/${this.userUid}/screenshare`, (m) => {
              const event = JSON.parse(m.body) as ShareSignalEvent
              this.handler?.shareHandler(event)
            })
          )
        }

        this.send('/server/online', { userUid: this.userUid! })
        this.handler?.connectedHandler()
        resolve()
      }

      this.stompClient.onStompError = (frame) => {
        console.log('Broker reported error: ' + frame.headers['message'])
        console.log('Additional details: ' + frame.body)
        reject(new Error(`WebSocket connection failed: ${frame.headers['message']}`))
      }

      this.stompClient.activate()
    })
  }

  public send(destination: string, body: object) {
    if (this.stompClient?.connected) {
      this.stompClient.publish({ destination, body: JSON.stringify(body) })
    }
  }

  public disconnect() {
    this.subscriptions.forEach((sub) => sub.unsubscribe())
    this.subscriptions.clear()
    if (this.stompClient) {
      this.stompClient.deactivate()
      this.stompClient = null
    }
    console.log('Disconnected')
  }
}

const webSocketClient = new WebSocketClient()
export default webSocketClient
