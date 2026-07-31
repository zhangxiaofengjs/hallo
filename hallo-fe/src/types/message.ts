import type { HttpResponse } from '.'
import type { User } from './user'
import { MessageType, SendStatus } from '@/enums/messageEnum'

// 后端交互返回值定义
export interface MessageResponse extends HttpResponse<Message[]> {}

// 消息请求参数
export interface MessageRequest {
  uid: string
  type: string
  /** 锚点消息ID，从此ID开始向前或向后加载。为null时从最新/最旧端开始。 */
  anchorId?: number | null
  /** true=向前（加载更新的消息），false=向后（加载更早的消息） */
  forward?: boolean
  /** 每次加载的消息条数，默认10 */
  limit?: number
}

// 消息撤回请求
export interface MessageRecallRequest {
  messageId: number
  fromUid: string
  type: string
  peerUid: string
}

/** 文件/图片附件元数据 */
export interface FileAttachment {
  fileUid?: string
  url: string
  fileName: string
  fileSize: number
  mimeType: string
}

// 消息类型
export interface Message {
  id: number
  uid?: string
  from: User
  to: User
  messageType: MessageType
  content: string
  quoteId?: number
  status?: number
  /** 消息时间戳（epoch 毫秒） */
  timestamp: number
  sendStatus?: SendStatus
  /** 文件信息（IMAGE/FILE 消息由服务端填充） */
  file?: FileAttachment
}
