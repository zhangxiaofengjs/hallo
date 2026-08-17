import { MessageSegmentType, SendStatus } from '@/enums/messageEnum'
import type { HttpResponse } from '.'
import type { User } from './user'

// ── Segment 类型（消息内容的构建单元）─────────────────────

export interface TextSegment {
  type: MessageSegmentType.TEXT
  content: string
}

export interface ImageSegment {
  type: MessageSegmentType.IMAGE
  fileUid: string
  /** 文件访问URL（由服务端补充） */
  url?: string
  /** 文件名 */
  fileName?: string
  /** 文件大小（字节） */
  fileSize?: number
  /** MIME 类型 */
  mimeType?: string
}

export interface FileSegment {
  type: MessageSegmentType.FILE
  fileUid: string
  /** 文件访问URL（由服务端补充） */
  url?: string
  /** 文件名 */
  fileName?: string
  /** 文件大小（字节） */
  fileSize?: number
  /** MIME 类型 */
  mimeType?: string
}

export interface MentionSegment {
  type: MessageSegmentType.MENTION
  userUid: string
  /** 显示昵称（发送时填充，随消息持久化；气泡/通知用它避免回退显示 UID） */
  nickname?: string
}

export interface MentionAllSegment {
  type: MessageSegmentType.MENTION_ALL
}

export interface AnnouncementSegment {
  type: MessageSegmentType.ANNOUNCEMENT
  /** 关联的公告ID */
  announcementId?: number
  /** 公告内容快照 */
  content?: string
  /** 0-正常 1-已删除 */
  deleted?: number
}

export type MessageSegment =
  | TextSegment
  | ImageSegment
  | FileSegment
  | MentionSegment
  | MentionAllSegment
  | AnnouncementSegment

// ── 后端交互返回值定义 ──────────────────────────────────

export interface MessageResponse extends HttpResponse<Message[]> {}

// 消息请求参数
export interface MessageRequest {
  uid: string
  type: string
  /** 锚点消息ID，从此ID开始向前或向后加载。为null时从最新/最旧端开始。 */
  anchorId?: number | null
  /** true=向前（加载更新的消息），false=向后（加载更早的消息） */
  forward?: boolean
  /** 每次加载的消息条数，默认20 */
  limit?: number
}

// 消息撤回请求
export interface MessageRecallRequest {
  messageId: number
  fromUid: string
  type: string
  peerUid: string
}

// ── Message ────────────────────────────────────────────────

// 消息类型
export interface Message {
  id: number
  uid?: string
  from: User
  to: User
  content: MessageSegment[]
  quoteId?: number
  status?: number
  read?: number
  /** 消息时间戳（epoch 毫秒） */
  timestamp: number
  sendStatus?: SendStatus
}
