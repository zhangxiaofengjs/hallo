import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
import type { Message } from '@/types/message'

/**
 * 新话题：在右侧面板打开该消息的消息列（已存在则复用并聚焦输入区）。
 * 消息列面板里对根消息点「新话题」会命中当前 Tab，等价于聚焦本面板。
 */
export function useMessageReply() {
  const secondaryPanelStore = useSecondaryPanelStore()

  const replyMessage = (message: Message) =>
    secondaryPanelStore.openThread(message, { focus: true })

  return { replyMessage }
}
