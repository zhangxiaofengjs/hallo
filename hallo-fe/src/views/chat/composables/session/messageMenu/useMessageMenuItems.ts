import { MessageSegmentType, MessageStatus } from '@/enums/messageEnum'
import type { Message } from '@/types/message'
import { useMessageCopy } from '@/views/chat/composables/session/messageMenu/useMessageCopy'
import { useMessageForward } from '@/views/chat/composables/session/messageMenu/useMessageForward'
import { useMessageQuote } from '@/views/chat/composables/session/messageMenu/useMessageQuote'
import { useMessageRecall } from '@/views/chat/composables/session/messageMenu/useMessageRecall'
import { useMessageReply } from '@/views/chat/composables/session/messageMenu/useMessageReply'
import type { SessionContext } from '@/views/chat/composables/session/sessionContext'
import type { MessageMenuItem } from '@/views/chat/types/messageActionMenu'
import { isDivider } from '@/views/chat/types/messageActionMenu'

interface UseMessageMenuItemsOptions {
  ctx: SessionContext
}

/**
 * 单条消息的右键菜单：条目声明、可用性过滤与分隔线归一化都在这里。
 */
export function useMessageMenuItems(options: UseMessageMenuItemsOptions) {
  const { ctx } = options
  const { canRecall, recall } = useMessageRecall()
  const { forwardMessage } = useMessageForward()
  const { quoteMessage } = useMessageQuote()
  const { copyMessage } = useMessageCopy()
  const { replyMessage } = useMessageReply()

  const definitions: MessageMenuItem[] = [
    {
      id: 'quote',
      icon: 'mdi-format-quote-close',
      title: '引用',
      order: 10,
      when: (message) => message.id > 0,
      run: (message) => quoteMessage(message, ctx),
    },
    {
      id: 'reply',
      icon: 'mdi-message-reply-text-outline',
      title: '新话题',
      order: 20,
      // 已落库且本身不是消息列回复（回复不能再次开新话题）
      when: (message) => message.id > 0 && !message.threadId,
      run: replyMessage,
    },
    {
      id: 'forward',
      icon: 'mdi-share',
      title: '转发',
      order: 30,
      // 未落库或已撤回不可转发
      when: (message) => message.id > 0 && message.status !== MessageStatus.RECALLED,
      // 转发到当前会话时由 forwardMessage 按面板上下文本地补一条（消息列无 peer，不回显）
      run: (message) => forwardMessage(message),
    },
    {
      id: 'recall',
      icon: 'mdi-arrow-u-left-top-bold',
      title: '撤回',
      order: 40,
      when: (message) => canRecall(message),
      run: (message) => recall(message),
    },
    { id: 'divider-copy', order: 45 },
    {
      id: 'copy',
      icon: 'mdi-content-copy',
      title: '复制',
      order: 50,
      when: (message) => message.id > 0,
      run: copyMessage,
    },
  ]
  const orderedDefinitions = [...definitions].sort((a, b) => (a.order ?? 0) - (b.order ?? 0))

  /** 过滤不可用的动作后，丢掉开头、结尾与相邻重复的分隔线 */
  const getContextMenuItems = (message: Message): MessageMenuItem[] => {
    // 已撤回没有可执行动作；公告/签到卡片有自身点击交互，不提供右键菜单
    if (message.status === MessageStatus.RECALLED) return []
    const hasSelfAction = (message.content ?? []).some(
      (s) => s.type === MessageSegmentType.ANNOUNCEMENT || s.type === MessageSegmentType.CHECKIN
    )
    if (hasSelfAction) return []

    const visible = orderedDefinitions.filter((entry) => isDivider(entry) || entry.when(message))
    return visible.filter((entry, index) => {
      if (!isDivider(entry)) return true
      const prev = visible[index - 1]
      const next = visible[index + 1]
      return !!prev && !!next && !isDivider(prev)
    })
  }

  return { getContextMenuItems }
}
