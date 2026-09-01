// 用户状态
export enum UserStatusEnum {
  ONLINE = 0,
  OFFLINE = 1,
  AWAY = 2,
  BUSY = 3,
  CANCELED = 4,
}

// 联系人列表组类型
export enum UserGroupEnum {
  FAVORITE = 'favorite', // 收藏
  GROUP = 'group', // 群组
  FRIEND = 'friend', // 好友
}

export enum UserEnum {
  GROUP = 'group', // 群组
  USER = 'user', // 好友
}

export enum UserRoleEnum {
  USER = 0, // 普通用户
  ADMIN = 1, // 管理员
}

// 群内角色
export enum GroupRoleEnum {
  MEMBER = 0, // 普通成员
  ADMIN = 1, // 管理员
  OWNER = 2, // 群主
}
