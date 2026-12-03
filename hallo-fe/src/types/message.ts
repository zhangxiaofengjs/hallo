import { MessageSegmentType, SendStatus } from '@/enums/messageEnum'
import type { CheckinUser } from './checkin'
import type { HttpResponse } from '.'
import type { User } from './user'

// ── Segment 类型（消息内容的构建单元）─────────────────────

export interface TextSegment {
  type: MessageSegmentType.TEXT
  content: string
  /** 文字样式标记：bold / italic / strike / underline，缺省或空数组为纯文本 */
  marks?: string[]
}

/** Markdown 消息片段：内容按 Markdown 渲染（标题/列表/表格/代码块高亮等） */
export interface MarkdownSegment {
  type: MessageSegmentType.MARKDOWN
  /** Markdown 源码 */
  content: string
}

/** 图片/文件段共有的媒体字段 */
interface MediaSegmentBase {
  fileUid: string
  /** 文件访问URL（由服务端补充） */
  url?: string
  /** 文件名 */
  fileName?: string
  /** 文件大小（字节） */
  fileSize?: number
  /** MIME 类型 */
  mimeType?: string
  /** 是否独占一行（true=前面另起一行；连续同组图片仍在同一行） */
  block?: boolean
}

export interface ImageSegment extends MediaSegmentBase {
  type: MessageSegmentType.IMAGE
}

export interface FileSegment extends MediaSegmentBase {
  type: MessageSegmentType.FILE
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

export interface CodeSegment {
  type: MessageSegmentType.CODE
  /** 代码块文本（保留换行） */
  content: string
  /** 代码语言（可选，如 js/python），缺省为纯文本代码块 */
  language?: string
}

export interface LinkSegment {
  type: MessageSegmentType.LINK
  /** 显示文字（通常即网址本身） */
  content: string
  /** 跳转目标 URL */
  href: string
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

export interface CheckinSegment {
  type: MessageSegmentType.CHECKIN
  /** 关联的签到ID */
  checkinId?: number
  /** 签到标题 */
  title?: string
  /** 说明（选填） */
  description?: string | null
  /** 截止时间（epoch 毫秒，可空） */
  deadline?: number | null
  /** 0-进行中 1-已结束 */
  status?: number
  /** 已完成人数（进行中为占位，结束为终态快照） */
  completedCount?: number
  /** 群成员总数（分母，动态） */
  totalCount?: number
  /** 已签到成员（前端缓存：卡片可见时详情拉取写入，供卡片下方头像行渲染） */
  signedUsers?: CheckinUser[]
}

/** 系统通知消息片段（由发布方生成展示文案，居中渲染为系统提示） */
export interface NoticeSegment {
  type: MessageSegmentType.NOTICE
  /** 展示文案，如"未接来电" */
  content: string
}

/**
 * 引用消息片段：被引用消息内容的快照，渲染时不再查询原消息。
 * `messageId` 仅用于定位/跳转，原消息删除/撤回后引用仍可显示。
 */
export interface QuoteSegment {
  type: MessageSegmentType.QUOTE
  /** 被引用消息 id（仅用于定位/跳转；缺省表示原消息未入库） */
  messageId?: number
  /** 被引用消息发送者 uid */
  fromUid: string
  /** 被引用消息发送者昵称（发送时快照） */
  fromNickname: string
  /** 被引用消息发送者头像（发送时快照，可空） */
  fromAvatar?: string
  /** 被引用消息时间（epoch 毫秒） */
  timestamp: number
  /** 引用内容快照（结构化消息段：TEXT/IMAGE/QUOTE；旧版 markdown 字符串由后端/归一化兼容） */
  content: MessageSegment[]
}

/** 已撤回消息的占位段：渲染时按 status 合成，不来自 message.content */
export interface RecalledSegment {
  type: MessageSegmentType.RECALLED
}

export type MessageSegment =
  | TextSegment
  | MarkdownSegment
  | ImageSegment
  | FileSegment
  | MentionSegment
  | MentionAllSegment
  | CodeSegment
  | LinkSegment
  | AnnouncementSegment
  | CheckinSegment
  | NoticeSegment
  | QuoteSegment

// ── 后端交互返回值定义 ──────────────────────────────────

/** 消息表情反应计数（每种表情一条） */
export interface MessageReaction {
  reaction: string
  count: number
  /** 当前登录用户是否点过该表情 */
  mine?: boolean
  userNames?: string[]
}

export type MessageResponse = HttpResponse<Message[]>

export interface MessageSearchRequest {
  keyword: string
  fromUid?: string
  limit?: number
  startTime?: string
  endTime?: string
}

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
  /** 消息列根消息ID：非 null 时加载该消息列的回复（此时 uid 不使用） */
  rootId?: number | null
}

// 消息撤回请求
export interface MessageRecallRequest {
  messageId: number
  type: string
}

// ── Message ────────────────────────────────────────────────

// 消息类型
export interface Message {
  id: number
  uid?: string
  from: User
  to: User
  content: MessageSegment[]
  /** Backend canonical search summary; only returned by search endpoints. */
  searchText?: string
  /** 消息列根消息 id：null = 根消息；非 null = 消息列回复（指向根消息） */
  threadId?: number
  /** 仅回复发送时有效：是否临时广播到主会话（仅传输，不落库） */
  broadcast?: boolean
  /** 消息列回复推送时按接收者标记：该接收者是否关注此消息列（关注才弹桌面通知；未关注仅同步回复数/红点） */
  follow?: boolean
  status?: number
  read?: number
  /** 消息时间戳（epoch 毫秒） */
  timestamp: number
  sendStatus?: SendStatus
  /** 根消息的回复数（主会话消息查询附带） */
  replyCount?: number
  /** 根消息的消息列是否有未读回复（仅主会话消息查询附带：关注者视角，非关注者/无未读为 false） */
  threadUnread?: boolean
  /** 根消息最近回复的参与者（最多 3 个） */
  threadParticipants?: User[]
  /** 该消息的表情反应（每种表情一条，含 mine；消息查询附带，无反应时为空数组） */
  reactions?: MessageReaction[]
}
