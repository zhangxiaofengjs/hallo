import { MessageSegmentType, MessageStatus } from '@/enums/messageEnum'
import { UserEnum } from '@/enums/userEnum'
import router from '@/router'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
import type { Message } from '@/types/message'
import type { User } from '@/types/user'
import logService from '@/utils/logUtil'
import toolService from '@/utils/toolUtil'
import { resolveAvatarUrl } from './avatarUtil'
import { renderMarkdownSummary } from '@/utils/markdownRenderer'

const ICON_SIZE = 128
const RADIUS = 20 // 圆角半径，正方形头像四角微圆

class NotificationUtil {
  private supported: boolean
  private originalFavicon: string = ''
  private flashTimer: ReturnType<typeof setInterval> | null = null
  private badgedFavicon: string = ''
  private blankFavicon: string = ''
  /** 取消尚未完成的 applyUnread（异步生成 favicon 期间用户切回前台） */
  private flashGeneration = 0

  constructor() {
    this.supported = 'Notification' in window
    if (!this.supported) {
      logService.log('当前浏览器不支持桌面通知')
    }

    // 确保有 <link rel="icon"> 并缓存原始 favicon
    let el = document.querySelector<HTMLLinkElement>('link[rel="icon"]')
    if (!el) {
      el = document.createElement('link')
      el.rel = 'icon'
      el.href = '/favicon.ico'
      document.head.appendChild(el)
    }
    this.originalFavicon = el.href

    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible') {
        this.restore()
      }
    })
    window.addEventListener('focus', () => {
      if (document.visibilityState === 'visible') {
        this.restore()
      }
    })
  }

  /** 请求通知权限 */
  async requestPermission(): Promise<boolean> {
    if (!this.supported) return false

    if (Notification.permission === 'granted') return true
    if (Notification.permission === 'denied') return false

    try {
      const result = await Notification.requestPermission()
      return result === 'granted'
    } catch (error) {
      logService.log('请求通知权限失败:', error)
      return false
    }
  }

  /** 弹出桌面通知 */
  async show(sender: User, message: Message): Promise<void> {
    const isRecalled = message.status === MessageStatus.RECALLED
    // 标签页在后台时触发闪烁（撤回不增加未读，不触发）
    if (!isRecalled && this.isTabInBackground()) {
      this.applyUnread('新消息 - Hallo!')
    }

    if (!this.supported || Notification.permission !== 'granted') return

    const isGroup = message.to.type === UserEnum.GROUP
    const title = isGroup ? message.to.nickname || '群聊' : sender.nickname || '新消息'
    const body = isRecalled
      ? `${sender.nickname || '未知用户'} 撤回了一条消息`
      : isGroup
        ? `${sender.nickname || '未知'}：${this.formatBody(message)}`
        : this.formatBody(message)
    // 被 @ 的消息加上明显前缀
    const myUid = useLoginUserStore().user?.uid
    const isMentioned = (message.content ?? []).some((seg) => {
      if (seg.type === MessageSegmentType.MENTION_ALL) return true
      if (seg.type === MessageSegmentType.MENTION) return seg.userUid === myUid
      return false
    })
    const isAnnouncement = (message.content ?? []).some(
      (s) => s.type === MessageSegmentType.ANNOUNCEMENT
    )
    const isCheckin = (message.content ?? []).some((s) => s.type === MessageSegmentType.CHECKIN)
    const finalBody = isRecalled
      ? body
      : isAnnouncement
        ? `【公告】${body}`
        : isCheckin
          ? `【签到】${body}`
          : isMentioned
            ? `【提到你】${body}`
            : body
    const icon = await this.generateIcon(sender)

    let notification: Notification
    try {
      notification = new Notification(title, {
        icon,
        body: finalBody,
      })
    } catch {
      return
    }

    notification.onclick = () => {
      window.focus()
      // 后台管理页不响应通知导航，避免旧通知把管理页面切走
      if (router.currentRoute.value.name === 'system') {
        notification.close()
        return
      }
      // 消息列回复通知（含广播，broadcast 为运行时标志不落库）：只打开对应消息列面板
      // （Tab 不存在则新建，标题在根消息加载后校正），不跳转主会话
      if (message.threadId != null) {
        useSecondaryPanelStore().openThread(message, { focus: true })
      } else {
        const type = isGroup ? 'group' : 'user'
        const uid = isGroup ? message.to.uid : sender.uid
        router.push({ name: 'chat', params: { type, uid } })
      }
      notification.close()
    }
  }

  /**
   * 系统事件类桌面通知（群成员变动等，不走消息体）
   * 仅弹系统通知，不闪标签页图标（避免移出/拉群后图标一直闪）
   */
  async showEvent(title: string, body: string, onClick?: () => void): Promise<void> {
    const pageHidden = document.visibilityState !== 'visible' || !document.hasFocus()

    // 前台只靠 Toast 即可，避免与 Toast 叠两层
    if (!pageHidden) return

    if (!this.supported || Notification.permission !== 'granted') return

    let notification: Notification
    try {
      notification = new Notification(title, { body })
    } catch {
      return
    }

    notification.onclick = () => {
      window.focus()
      if (router.currentRoute.value.name === 'system') {
        notification.close()
        return
      }
      onClick?.()
      notification.close()
    }
  }

  /** 标签页在后台时：标题固定 + 图标闪烁（仅普通新消息，不含系统事件） */
  private async applyUnread(title: string): Promise<void> {
    if (!this.isTabInBackground()) {
      return
    }

    const gen = ++this.flashGeneration
    this.badgedFavicon = await this.badgeFavicon()
    if (gen !== this.flashGeneration || !this.isTabInBackground()) {
      return
    }
    this.blankFavicon = this.generateBlankFavicon()

    if (this.flashTimer !== null) {
      clearInterval(this.flashTimer)
    }
    document.title = title
    let visible = true
    this.flashTimer = setInterval(() => {
      visible = !visible
      this.setFavicon(visible ? this.badgedFavicon : this.blankFavicon)
    }, 800)
  }

  private isTabInBackground(): boolean {
    return document.visibilityState !== 'visible' && router.currentRoute.value.name !== 'system'
  }

  /** 回到前台：清除闪烁定时器、还原标题和 favicon */
  private restore(): void {
    this.flashGeneration++
    if (this.flashTimer !== null) {
      clearInterval(this.flashTimer)
      this.flashTimer = null
      document.title = (router.currentRoute.value.meta.title as string) || 'Hallo!'
      this.restoreFavicon()
    }
  }

  /** 生成带红点的 favicon，返回 data URL */
  private badgeFavicon(): Promise<string> {
    return new Promise((resolve) => {
      const src = this.originalFavicon || '/favicon.ico'

      const draw = (img: HTMLImageElement | null) => {
        const size = 32
        const canvas = document.createElement('canvas')
        canvas.width = size
        canvas.height = size
        const ctx = canvas.getContext('2d')!

        if (img) {
          ctx.drawImage(img, 0, 0, size, size)
        }

        // 右上角红色圆点
        const dotX = size - 6
        const dotY = 4
        const dotR = 5
        ctx.beginPath()
        ctx.arc(dotX, dotY, dotR, 0, Math.PI * 2)
        ctx.fillStyle = '#FF1744'
        ctx.fill()
        ctx.lineWidth = 1.5
        ctx.strokeStyle = '#ffffff'
        ctx.stroke()

        resolve(canvas.toDataURL())
      }

      const img = new Image()
      img.onload = () => draw(img)
      img.onerror = () => draw(null)
      img.src = src
    })
  }

  /** 生成透明空白 favicon */
  private generateBlankFavicon(): string {
    const canvas = document.createElement('canvas')
    canvas.width = 32
    canvas.height = 32
    return canvas.toDataURL()
  }

  /** 写入 favicon */
  private setFavicon(dataUrl: string): void {
    let faviconEl = document.querySelector<HTMLLinkElement>('link[rel="icon"]')
    if (!faviconEl) {
      faviconEl = document.createElement('link')
      faviconEl.rel = 'icon'
      document.head.appendChild(faviconEl)
    }
    faviconEl.href = dataUrl
  }

  /** 还原 favicon */
  private restoreFavicon(): void {
    if (!this.originalFavicon) return
    const faviconEl = document.querySelector<HTMLLinkElement>('link[rel="icon"]')
    if (faviconEl) {
      faviconEl.href = this.originalFavicon
    }
  }

  /**
   * Canvas 生成圆角正方形头像图标
   * 有头像 → 圆角裁剪；无头像 → 首字母 + 背景色
   */
  private generateIcon(sender: User): Promise<string> {
    return new Promise((resolve) => {
      const canvas = document.createElement('canvas')
      canvas.width = ICON_SIZE
      canvas.height = ICON_SIZE
      const ctx = canvas.getContext('2d')!

      const drawFallback = () => {
        const bgColor = toolService.getAvatarColor(sender.uid)
        ctx.beginPath()
        ctx.roundRect(0, 0, ICON_SIZE, ICON_SIZE, RADIUS)
        ctx.fillStyle = bgColor
        ctx.fill()

        const initial = (sender.nickname || '?').substring(0, 1)
        ctx.fillStyle = '#ffffff'
        ctx.font = `bold ${Math.round(ICON_SIZE * 0.5)}px sans-serif`
        ctx.textAlign = 'center'
        ctx.textBaseline = 'middle'
        ctx.fillText(initial, ICON_SIZE / 2, ICON_SIZE / 2)

        resolve(canvas.toDataURL())
      }

      // 与全站一致：默认头像（纯文件名）经 resolveAvatarUrl 解析为本地资源 URL，
      // 否则 img.src 指向相对路径 404，回落为字母图标而非真实头像
      const avatarUrl = resolveAvatarUrl(sender.avatar)
      if (!avatarUrl) {
        drawFallback()
        return
      }

      const img = new Image()
      img.onload = () => {
        // 圆角矩形裁剪区域
        ctx.beginPath()
        ctx.roundRect(0, 0, ICON_SIZE, ICON_SIZE, RADIUS)
        ctx.clip()

        // object-fit: cover 等效，zoom 越大裁得越多
        const zoom = 1.01
        const scale = Math.max(ICON_SIZE / img.width, ICON_SIZE / img.height) * zoom
        const dw = img.width * scale
        const dh = img.height * scale
        const dx = (ICON_SIZE - dw) / 2
        const dy = (ICON_SIZE - dh) / 2
        ctx.drawImage(img, dx, dy, dw, dh)

        try {
          resolve(canvas.toDataURL())
        } catch {
          // Canvas 被污染（跨域无 CORS），退回原始 URL
          resolve(avatarUrl)
        }
      }
      img.onerror = () => {
        drawFallback()
      }
      img.src = avatarUrl
    })
  }

  /** 按消息类型格式化通知正文 */
  private formatBody(message: Message): string {
    const segments = message.content ?? []
    if (segments.length === 0) {
      return '新消息'
    }

    // 从 segments 生成摘要
    const parts: string[] = []
    for (const seg of segments) {
      if (seg.type === MessageSegmentType.ANNOUNCEMENT) {
        parts.push(seg.content || '')
      } else if (seg.type === MessageSegmentType.CHECKIN) {
        parts.push(seg.title || '')
      } else if (seg.type === MessageSegmentType.FILE) {
        parts.push('[文件]')
      } else if (seg.type === MessageSegmentType.MENTION) {
        parts.push(`@${seg.nickname || seg.userUid}`)
      } else if (seg.type === MessageSegmentType.MENTION_ALL) {
        parts.push('@所有人')
      } else if (seg.type === MessageSegmentType.MARKDOWN) {
        // markdown 段：压成单行摘要（图片折叠为 [图片] 占位、保留位置，通知正文单行展示）
        parts.push(renderMarkdownSummary(seg.content))
      } else if (seg.type === MessageSegmentType.NOTICE) {
        parts.push(seg.content || '')
      }
    }

    const body = parts.join('')
    return body.length > 50 ? body.substring(0, 50) + '...' : body
  }
}

const notificationUtil = new NotificationUtil()
export default notificationUtil
