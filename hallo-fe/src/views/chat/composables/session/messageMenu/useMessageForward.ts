import { useContactSelectDialog } from '@/composables/useContactSelectDialog'
import { useToast } from '@/composables/useToast'
import { SendStatus } from '@/enums/messageEnum'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useWebSocketStore } from '@/stores/websocketStore'
import type { Message } from '@/types/message'
import type { User } from '@/types/user'
import { convertMentionsToText } from '@/utils/mentionUtil'
import toolService from '@/utils/toolUtil'
import { toMarkdownSegments } from '@/views/chat/domain/segmentToMarkdown'
import { storeToRefs } from 'pinia'

/** 消息转发：选目标 → 逐条发送 → 汇总提示 */
export function useMessageForward() {
  const toast = useToast()
  const selectContacts = useContactSelectDialog()
  const websocketStore = useWebSocketStore()
  const { user: loginUser } = storeToRefs(useLoginUserStore())

  const forwardMessage = async (original: Message) => {
    const sender = loginUser.value
    if (!sender) return
    const toUsers = await selectContacts({ mode: 'forward', excludeUids: [sender.uid] })
    if (!toUsers?.length) return

    const sent: Message[] = []
    const failed: User[] = []
    for (const toUser of toUsers) {
      try {
        const forwarded: Message = {
          id: 0,
          uid: toolService.getUuid(),
          from: sender,
          to: toUser,
          // @成员/@所有人 段转成普通文本（目标会话不一定有原成员，转发不应携带 @ 提醒语义）
          content: toMarkdownSegments(convertMentionsToText(original.content ?? [])),
          timestamp: Date.now(),
          sendStatus: SendStatus.SENDING,
        }
        await websocketStore.sendMessage(forwarded)
        sent.push(forwarded)
      } catch (error) {
        failed.push(toUser)
        console.error('转发失败', error)
      }
    }

    // 点名收件人，部分失败时点名未成功的会话，避免只报数量掩盖丢件
    const namesOf = (users: User[]) => users.map((user) => user.nickname || user.uid).join('、')
    if (sent.length === 0) {
      toast.error('转发失败，请重试')
    } else if (failed.length > 0) {
      toast.warning(
        `已转发给 ${namesOf(sent.map((message) => message.to))}，${namesOf(failed)} 转发失败`
      )
    } else {
      toast.success(`已转发给 ${namesOf(sent.map((message) => message.to))}`)
    }
  }

  return { forwardMessage }
}
