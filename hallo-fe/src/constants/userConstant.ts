import { UserGroupEnum, UserRoleEnum, UserStatusEnum } from '@/enums/userEnum'

// 数组检索，常用于显示下拉框内容
export const USER_STATUS_LIST = [
  { label: '在线', value: UserStatusEnum.ONLINE },
  { label: '离线', value: UserStatusEnum.OFFLINE },
  { label: '离开', value: UserStatusEnum.AWAY },
  { label: '忙碌', value: UserStatusEnum.BUSY },
]

export const USER_ROLE_LIST = [
  { label: '普通用户', value: UserRoleEnum.USER },
  { label: '管理员', value: UserRoleEnum.ADMIN },
]

// 对象检索，常用于表格或详情页等
export const USER_STATUS_MAP: Record<
  UserStatusEnum,
  {
    label: string
    color: string
  }
> = {
  [UserStatusEnum.ONLINE]: { label: '在线', color: 'success' },
  [UserStatusEnum.OFFLINE]: { label: '离线', color: 'grey' },
  [UserStatusEnum.AWAY]: { label: '离开', color: 'warning' },
  [UserStatusEnum.BUSY]: { label: '忙碌', color: 'secondary' },
  [UserStatusEnum.CANCELED]: { label: '注销', color: 'error' },
}

export const USER_ROLE_MAP: Record<UserRoleEnum, string> = {
  [UserRoleEnum.USER]: '普通用户',
  [UserRoleEnum.ADMIN]: '管理员',
}

export const USER_GROUP_TYPE_MAP: Record<UserGroupEnum, string> = {
  [UserGroupEnum.FAVORITE]: '收藏',
  [UserGroupEnum.GROUP]: '群组',
  [UserGroupEnum.FRIEND]: '联系人',
}
