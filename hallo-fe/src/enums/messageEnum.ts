export enum SendStatus {
  SENDING = 0,
  SEND_SUCCESS = 1,
  SEND_FAIL = 2,
}

// 消息业务状态（与后端 c_status 一致)
export enum MessageStatus {
  NORMAL = 0,
  RECALLED = 1,
}

// 消息 Segment 类型
export enum MessageSegmentType {
  TEXT = 'text',
  IMAGE = 'image',
  FILE = 'file',
  MENTION = 'mention',
  MENTION_ALL = 'mention-all',
  CODE = 'code',
  LINK = 'link',
  ANNOUNCEMENT = 'announcement',
  CHECKIN = 'checkin',
  NOTICE = 'notice',
  MARKDOWN = 'markdown',
  QUOTE = 'quote',
  /** 前端合成：已撤回消息的占位段，后端不会下发 */
  RECALLED = 'recalled',
}
