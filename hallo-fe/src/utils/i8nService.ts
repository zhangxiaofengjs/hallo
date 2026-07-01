import { UserGroupEnum, UserStatusEnum } from '@/enums/userEnum'

class I8nService {
  constructor() {}

  public getI8n(key: string): string {
    return key
  }

  TEXT_MAP = {
    [UserStatusEnum.ONLINE]: '在线',
    [UserStatusEnum.OFFLINE]: '离线',
    [UserStatusEnum.AWAY]: '离开',
    [UserStatusEnum.BUSY]: '忙碌',
    [UserStatusEnum.CANCELED]: '已注销',
    [UserGroupEnum.FAVORITE]: '收藏',
    [UserGroupEnum.GROUP]: '分组',
    [UserGroupEnum.FRIEND]: '联系人',
  } as const

  /**
   * 根据状态获取中文表示文本
   * @param status 用户状态
   * @returns 对应的中文文本
   */
  text = (status: undefined | null | UserStatusEnum | UserGroupEnum): string => {
    if (status === undefined || status === null) {
      return ''
    }
    return this.TEXT_MAP[status] || ''
  }
}

export default new I8nService()
