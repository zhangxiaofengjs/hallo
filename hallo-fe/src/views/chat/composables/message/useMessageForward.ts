import { useToast } from '@/composables/useToast'
import { SendStatus } from '@/enums/messageEnum'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useWebSocketStore } from '@/stores/websocketStore'
import type { Message } from '@/types/message'
import type { User } from '@/types/user'
import { convertMentionsToText } from '@/utils/mentionUtil'
import { toMarkdownSegments } from '@/views/chat/domain/segmentToMarkdown'
import toolService from '@/utils/toolUtil'
import { storeToRefs } from 'pinia'
import { ref } from 'vue'

interface UseMessageForwardOptions {
  /** 当前会话：转发给该会话时本地立即展示 */
  currentUser: () => User | undefined
  /** 群成员 uid → 昵称 映射（转发时把 @成员/@所有人 段转成普通文本） */
  memberNameMap: () => Record<string, string>
  /** 转发给当前会话后：面板本地展示（主面板 push + 滚到底；消息列面板无需本地展示） */
  onForwardedToSelf?: (forwarded: Message) => void
}

export function useMessageForward(options: UseMessageForwardOptions) {
  const { currentUser, memberNameMap, onForwardedToSelf } = options
  const toast = useToast()
  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const websocketStore = useWebSocketStore()

  const showForwardDialog = ref(false)
  const forwardingMessage = ref<Message | null>(null)

  /** 转发（MessageItem 已守卫可转发性） */
  const handleForward = (message: Message) => {
    forwardingMessage.value = message
    showForwardDialog.value = true
  }

  const handleForwardConfirm = async (targets: User[]) => {
    const original = forwardingMessage.value
    forwardingMessage.value = null
    if (!original || !loginUser.value || targets.length === 0) {
      return
    }

    let successCount = 0
    for (const target of targets) {
      try {
        const forwarded: Message = {
          id: 0,
          uid: toolService.getUuid(),
          from: loginUser.value,
          to: target,
          // @成员/@所有人 段转成普通文本（目标会话不一定有原成员，转发不应携带 @ 提醒语义）；
          content: toMarkdownSegments(
            convertMentionsToText(original.content ?? [], memberNameMap())
          ),
          timestamp: Date.now(),
          sendStatus: SendStatus.SENDING,
        }
        await websocketStore.sendMessage(forwarded)
        // 转发给当前会话时，本地立即展示
        if (target.uid === currentUser()?.uid) {
          onForwardedToSelf?.(forwarded)
        }
        successCount++
      } catch (error) {
        console.error('转发失败', error)
      }
    }

    if (successCount > 0) {
      toast.success(`已转发给 ${successCount} 个会话`)
    } else {
      toast.error('转发失败，请重试')
    }
  }

  return {
    showForwardDialog,
    handleForward,
    handleForwardConfirm,
  }
}
