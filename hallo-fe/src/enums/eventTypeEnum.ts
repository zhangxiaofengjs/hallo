/**
 * WebSocket 事件类型枚举（与后端 EventType 对应）
 */
export enum EventTypeEnum {
  FRIEND_REMOVED = 'FRIEND_REMOVED',
  FRIEND_ADDED = 'FRIEND_ADDED',
  RECALL_FAILED = 'RECALL_FAILED',
  USER_ONLINE = 'USER_ONLINE',
  USER_OFFLINE = 'USER_OFFLINE',
}
