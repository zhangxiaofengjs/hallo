export enum SendStatus {
  SENDING = 0,
  SEND_SUCCESS = 1,
  SEND_FAIL = 2,
}

export enum MessageType {
  TEXT = 0,
  IMAGE = 1,
  FILE = 2,
  VIDEO = 3,
  AUDIO = 4,
}

// 消息业务状态（与后端 c_status 一致)
export enum MessageStatus {
  NORMAL = 0,
  RECALLED = 1,
}

// 撤回时间窗口：1小时（毫秒）
export const RECALL_WINDOW_MS = 1 * 60 * 60 * 1000
