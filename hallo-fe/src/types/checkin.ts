// 群签到列表项
export interface Checkin {
  id: number
  title: string
  description: string | null
  /** 截止时间（epoch 毫秒，可空） */
  deadline: number | null
  /** 0-进行中 1-已结束 */
  status: number
  createdUserUid: string
  createdUserNickname: string
  createdUserAvatar: string
  /** 已完成人数（仅统计仍在群内的成员） */
  completedCount: number
  /** 群成员总数（分母，动态） */
  totalCount: number
  /** 当前登录人是否已签到 */
  joined: boolean
  /** 当前登录人是否发起人（可结束/催办） */
  editable: boolean
}

// 签到成员
export interface CheckinUser {
  uid: string
  nickname: string
  avatar: string
}

// 群签到详情（说明 + 截止时间 + 已签/未签双列名单）
export interface CheckinDetail {
  id: number
  title: string
  description: string | null
  /** 截止时间（epoch 毫秒，可空） */
  deadline: number | null
  /** 0-进行中 1-已结束 */
  status: number
  createdUserUid: string
  createdUserNickname: string
  createdUserAvatar: string
  /** 当前登录人是否已签到 */
  joined: boolean
  /** 当前登录人是否发起人（可结束/催办） */
  editable: boolean
  completedCount: number
  totalCount: number
  /** 已签到成员（按签到时间升序） */
  signedUsers: CheckinUser[]
  /** 未签到成员 */
  unsignedUsers: CheckinUser[]
}
