// 群公告
export interface Announcement {
  id: number
  content: string
  // 是否置顶 0-否 1-是
  pinned: number
  createdUserUid: string
  createdUserNickname: string
  createdUserAvatar: string
  updatedTime: string
  // 当前用户是否已读 0-未读 1-已读
  read: number
  // 当前用户是否可编辑 0-否 1-是
  editable: number
  // 已读人数
  readCount: number
  // 群成员总数
  userCount: number
  // 是否已编辑 0-否 1-是
  edited: number
}

// 公告已读状态明细
export interface AnnouncementReadUser {
  uid: string
  nickname: string
  avatar: string
  readTime: string | null
}

export interface AnnouncementReadStatus {
  totalUsers: number
  readCount: number
  unreadCount: number
  readUsers: AnnouncementReadUser[]
  unreadUsers: AnnouncementReadUser[]
}
