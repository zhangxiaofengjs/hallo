import SockJS from 'sockjs-client'
import { Client, type StompSubscription } from '@stomp/stompjs'
import type { Message } from '@/types/message'

class WebSocketUtil {
  private stompClient: Client | null = null
  private messageSubscription: StompSubscription | null = null
  private topicSubscription: StompSubscription | null = null
  private eventsSubscription: StompSubscription | null = null
  private userUid: string | null = null
  private onMessage: ((message: Message) => void) | null = null
  private onEvent: ((event: any) => void) | null = null

  // 初始化WebSocket连接
  public init(
    userUid: string,
    onMessage: (message: Message) => void,
    onEvent: (event: any) => void,
  ): Promise<void> {
    return new Promise((resolve, reject) => {
      this.userUid = userUid
      this.onMessage = onMessage
      this.onEvent = onEvent

      // 通过 Vite 代理转发到后端，确保远程访问时也能正常连接
      const socket = new SockJS('/hallo/ws')
      this.stompClient = new Client({
        webSocketFactory: () => socket,
        debug: function (str) {
          console.log(str)
        },
        reconnectDelay: 5000,
        heartbeatIncoming: 5000,
        heartbeatOutgoing: 5000,
      })

      this.stompClient.onConnect = (frame) => {
        console.log('Connected: ' + frame)

        // 订阅用户个人队列
        if (this.stompClient && this.userUid) {
          this.messageSubscription = this.stompClient.subscribe(
            `/user/${this.userUid}/message`,
            (messageOutput) => {
              if (this.onMessage) {
                const message = JSON.parse(messageOutput.body) as Message
                this.onMessage(message)
              }
            }
          )
          // 订阅广播消息
          if (this.stompClient) {
            this.topicSubscription = this.stompClient.subscribe('/topic', (messageOutput) => {
              if (this.onMessage) {
                const message = JSON.parse(messageOutput.body) as Message //TODO 广播消息解析为独有格式
                this.onMessage(message)
              }
            })
          }
          // 订阅统一事件通道（好友变化、群组变化等）
          if (this.stompClient) {
            this.eventsSubscription = this.stompClient.subscribe(
              `/user/${this.userUid}/events`,
              (messageOutput) => {
                if (this.onEvent) {
                  const event = JSON.parse(messageOutput.body)
                  this.onEvent(event)
                }
              }
            )
          }
        }

        this.online(this.userUid!)
        resolve() // 连接成功时 resolve Promise
      }

      this.stompClient.onStompError = (frame) => {
        console.log('Broker reported error: ' + frame.headers['message'])
        console.log('Additional details: ' + frame.body)
        reject(new Error(`WebSocket connection failed: ${frame.headers['message']}`))
      }

      this.stompClient.activate()
    })
  }

  // 发送消息
  public sendMessage(message: Message) {
    if (this.stompClient && this.stompClient.connected) {
      const body = JSON.stringify(message)
      this.stompClient.publish({
        destination: '/server/send-message',
        body: body,
      })
    } else {
      console.error('STOMP client is not connected')
    }
  }

  // 发送已读回执
  public sendReadReceipt(fromUid: string, toUid: string, targetType: string, lastReadMessageId?: number) {
    if (this.stompClient && this.stompClient.connected) {
      this.stompClient.publish({
        destination: '/server/chat.read',
        body: JSON.stringify({
          type: 'READ',
          fromId: fromUid,
          toId: toUid,
          targetType: targetType,
          lastReadMessageId: lastReadMessageId,
        }),
      })
    }
  }

  public online(userUid: string) {
    if (this.stompClient && this.stompClient.connected) {
      this.stompClient.publish({
        destination: '/server/online',
        body: JSON.stringify({ fromId: userUid }),
      })
    } else {
      console.error('STOMP client is not connected')
    }
  }

  // 发送进入/离开聊天界面通知
  public sendViewNotification(chatUid: string, action: 'enter' | 'leave') {
    if (this.stompClient && this.stompClient.connected) {
      this.stompClient.publish({
        destination: '/server/chat.view',
        body: JSON.stringify({
          type: 'VIEW',
          fromId: this.userUid,
          toId: chatUid,
          content: action,
        }),
      })
    }
  }

  // 断开WebSocket连接
  public disconnect() {
    if (this.messageSubscription) {
      this.messageSubscription.unsubscribe()
    }
    if (this.topicSubscription) {
      this.topicSubscription.unsubscribe()
    }
    if (this.eventsSubscription) {
      this.eventsSubscription.unsubscribe()
    }
    if (this.stompClient) {
      this.stompClient.deactivate()
      this.stompClient = null
    }
    console.log('Disconnected')
  }
}

const webSocketService = new WebSocketUtil()
export default webSocketService
