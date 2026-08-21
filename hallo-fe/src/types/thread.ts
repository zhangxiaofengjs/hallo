/** 后端 t_user_opening_thread 行 */
export interface UserOpeningThread {
  id: number
  userId?: number
  chatType: string
  threadId: number
  /** 列表查询附带：该消息列是否有未读回复（关注者按已读游标计算；未关注恒为 false/null） */
  unread?: boolean
}
