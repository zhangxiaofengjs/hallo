import { RECALL_WINDOW_MS } from '@/constants/messageConstant'
import { MessageStatus, MessageType } from '@/enums/messageEnum'
import { type Message } from '@/types/message'
import type { User } from '@/types/user'
import errorService from '@/utils/logUtil'
import { resolveAttachment } from '@/views/chat/composables/file/useFileUpload'
import { type Ref } from 'vue'

interface UseMessageRecallOptions {
  /** 当前登录用户 */
  loginUser: () => User | null | undefined
  /** 当前会话对方（联系人或群组） */
  peerUser: () => User | undefined
  /** 消息输入框 ref */
  messageInput: Ref<string>
  /** 添加待发送文件 */
  addPendingFiles: (files: File[]) => void
  /** 发送撤回请求（websocketStore.sendRecallRequest） */
  sendRecallRequest: (payload: {
    messageId: number
    fromUid: string
    type: string
    peerUid: string
  }) => void
}

export function useMessageRecall(options: UseMessageRecallOptions) {
  const { loginUser, peerUser, messageInput, addPendingFiles, sendRecallRequest } = options

  /** 判断是否自己的消息、已落库、在撤回时间窗口内 */
  function isOwnMessageWithinWindow(message: Message): boolean {
    const user = loginUser()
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
  function canReEdit(message: Message): boolean {
    if (!isOwnMessageWithinWindow(message)) return false
    if (message.status !== MessageStatus.RECALLED) return false
    return (
      message.messageType === MessageType.TEXT ||
      message.messageType === MessageType.IMAGE ||
      message.messageType === MessageType.FILE
    )
  }

  /** 发送撤回请求 */
  function recallMessage(message: Message) {
    const user = loginUser()
    const peer = peerUser()
    if (!user || !peer) return
    // 防御性检查：只能撤回自己发送的、在时间窗口内的、未被撤回的消息
    if (!isOwnMessageWithinWindow(message)) return
    if (message.status === MessageStatus.RECALLED) return
    sendRecallRequest({
      messageId: message.id,
      fromUid: user.uid,
      type: peer.type,
      peerUid: peer.uid,
    })
  }

  /** 重新编辑已撤回的消息：文本恢复到输入框，文件重新加入待发送列表 */
  async function reEditMessage(message: Message) {
    if (message.messageType === MessageType.IMAGE || message.messageType === MessageType.FILE) {
      const attachment = resolveAttachment(message)
      if (!attachment) {
        errorService.error(new Error('文件已过期，无法重新发送'))
        return
      }
      try {
        const response = await fetch(attachment.url)
        if (!response.ok) throw new Error('文件下载失败')
        const blob = await response.blob()
        const file = new File([blob], attachment.fileName, { type: attachment.mimeType })
        addPendingFiles([file])
      } catch (error) {
        errorService.error(error)
      }
      return
    }
    messageInput.value = message.content
  }

  return {
    isOwnMessageWithinWindow,
    canRecall,
    canReEdit,
    recallMessage,
    reEditMessage,
  }
}
