import type { Message, MessageRecallRequest } from '@/types/message'
import type { User } from '@/types/user'
import { Client, type StompSubscription } from '@stomp/stompjs'
import SockJS from 'sockjs-client'

// ============ 消息发送载荷（最小传输结构） ============
// 发送请求只携带 uid + from/to + content + 消息列字段(threadId/broadcast)：uid 用于服务端回显时关联乐观占位消息，
// id/timestamp/status 由服务端生成或覆盖，sendStatus 为前端本地状态，均不上送；
// threadId/broadcast 仅在消息列回复时携带（threadId 指向根消息，broadcast 决定推送范围，均不落库）；
// nickname/avatar 由后端按缓存/DB 补齐，前端不上送（避免携带过期或不可信的用户信息）

/** 传输消息中的最小用户结构（对齐后端 MessageUserRef） */
interface TransportUser {
  id?: number
  uid: string
  type: string
}

/** 将完整 User 裁剪为传输所需字段（昵称/头像由后端取） */
const toTransportUser = (u: User): TransportUser => ({
  // id 为后端落库所需（fromId / toId），前端 TS 类型未声明，运行时由后端序列化携带
  id: (u as { id?: number }).id,
  uid: u.uid,
  type: u.type,
})

/** 最小发送载荷：uid + from/to + content + 消息列字段（其余字段由服务端生成/覆盖） */
const toTransportMessage = (message: Message) => ({
  uid: message.uid,
  from: toTransportUser(message.from),
  to: toTransportUser(message.to),
  content: message.content,
  // 消息列回复：threadId 指向根消息；broadcast 决定推送范围（仅传输，不落库）
  threadId: message.threadId,
  broadcast: message.broadcast,
})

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
    onEvent: (event: any) => void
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
      const body = JSON.stringify(toTransportMessage(message))
      this.stompClient.publish({
        destination: '/server/send-message',
        body: body,
      })
    } else {
      console.error('STOMP client is not connected')
    }
  }

  // 发送已读回执
  public sendReadReceipt(
    fromUid: string,
    toUid: string,
    targetType: string,
    lastReadMessageId?: number
  ) {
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

  // 撤回消息
  public sendRecallRequest(request: MessageRecallRequest) {
    if (this.stompClient && this.stompClient.connected) {
      this.stompClient.publish({
        destination: '/server/chat.recall',
        body: JSON.stringify(request),
      })
    } else {
      console.error('STOMP client is not connected')
    }
  }

  public online(userUid: string) {
    if (this.stompClient && this.stompClient.connected) {
      this.stompClient.publish({
        destination: '/server/online',
        body: JSON.stringify({ userUid }),
      })
    } else {
      console.error('STOMP client is not connected')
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
