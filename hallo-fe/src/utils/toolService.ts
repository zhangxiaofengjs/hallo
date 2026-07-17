import { UserEnum, UserStatusEnum } from '@/enums/userEnum'
import type { User } from '@/types/user'
import { v4 as uuidv4 } from 'uuid'

class ToolService {
  constructor() {}

  public getAvatarColor(uid: string): string {
    if (!uid || uid.length < 3) {
      return '#9370DB'
    }
    // uid的前三个字母的ASCII值生成颜色，注意要取模确保在0-255范围内
    const asciiSum = uid
      .substring(0, 3)
      .split('')
      .reduce((acc, char) => acc + char.charCodeAt(0), 0)
    const color = `rgb(${asciiSum % 256}, ${(asciiSum * 2) % 256}, ${(asciiSum * 3) % 256})`
    return color
  }

  /**
   * 取得状态指示的小圆点颜色
   * @param user
   */
  public getStatusColor(user: User): string {
    if (user.type === UserEnum.GROUP) {
      return '#00000000'
    }

    switch (user.status) {
      case UserStatusEnum.ONLINE:
        return 'success'
      case UserStatusEnum.AWAY:
        return 'warning'
      case UserStatusEnum.BUSY:
        return 'error'
      case UserStatusEnum.OFFLINE:
      default:
        return '#a1a1a1'
    }
  }

  public getUuid(): string {
    return uuidv4()
  }

  /**
   * 将文本中的URL转换为可点击的链接标签
   * @param text
   */
  public linkifyContent(text: string): string {
    if (!text) return ''
    const urlRegex = /(https?:\/\/[^\s<>]+)/g
    return text.replace(urlRegex, '<a href="$1" target="_blank" rel="noopener noreferrer" class="content-link">$1</a>')
  }
}

export default new ToolService()
