import { RECALL_WINDOW_MS } from '@/constants/messageConstant'
import { useToast } from '@/composables/useToast'
import { MessageStatus } from '@/enums/messageEnum'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useWebSocketStore } from '@/stores/websocketStore'
import { type Message } from '@/types/message'

export function useMessageRecall() {
  const websocketStore = useWebSocketStore()
  const loginUserStore = useLoginUserStore()
  const toast = useToast()

  /** 判断是否自己的消息、已落库、在撤回时间窗口内 */
  function isOwnMessageWithinWindow(message: Message): boolean {
    const user = loginUserStore.user
    if (!user || message.from.uid !== user.uid) return false
    if (message.id <= 0) return false
    const elapsed = Date.now() - new Date(message.timestamp).getTime()
    return elapsed < RECALL_WINDOW_MS
  }

  /** 右键菜单中是否显示"撤回"选项 */
  function canRecall(message: Message): boolean {
    if (!isOwnMessageWithinWindow(message)) return false
    return message.status !== MessageStatus.RECALLED
  }

  /** 撤回后的消息是否显示"重新编辑"链接 */
  function canReedit(message: Message): boolean {
    if (!isOwnMessageWithinWindow(message)) return false
    return message.status === MessageStatus.RECALLED
  }

  /** 发送撤回请求 */
  function recall(message: Message) {
    // 防御性检查：只能撤回自己发送的、在时间窗口内的、未被撤回的消息
    if (!isOwnMessageWithinWindow(message)) return
    if (message.status === MessageStatus.RECALLED) return
    if (message.threadId == null && (message.replyCount ?? 0) > 0) {
      toast.error('已被回复过的根消息不支持撤回')
      return
    }
    websocketStore.sendRecallRequest({
      messageId: message.id,
      type: message.to.type,
    })
  }

  return {
    canRecall,
    canReedit,
    recall,
  }
}
