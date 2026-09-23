import { useToast } from '@/composables/useToast'
import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
import { UserEnum } from '@/enums/userEnum'
import messageService from '@/services/messageService'
import systemConfigService from '@/services/systemConfigService'
import { useLoginUserStore } from '@/stores/loginUserStore'
import type { Message, MessageReaction } from '@/types/message'
import { storeToRefs } from 'pinia'
import { onMounted, ref } from 'vue'

interface ReactionDeps {
  /** 取当前会话的全部消息（含置顶根消息），用于按 id 定位 */
  getMessages: () => Message[]
  /** 会话类型（USER/GROUP），用于反应 API 路由 */
  getChatType: () => UserEnum
  /** 原地变更消息后触发视图刷新 */
  notifyChange: (message: Message) => void
}

/**
 * 消息表情反应：加载可配置表情集、切换（乐观更新 + 服务端校准）、应用 WS 实时推送。
 * chat / thread 会话共用。
 */
export function useMessageReaction(deps: ReactionDeps) {
  const { getMessages, getChatType, notifyChange } = deps
  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const toast = useToast()

  /** 可配置的表情集合（系统配置 message.reactions，管理后台可改） */
  const reactions = ref<string[]>([])
  const loadReactions = async () => {
    try {
      reactions.value = await systemConfigService.getReactions()
    } catch {
      reactions.value = []
    }
  }
  onMounted(loadReactions)

  /** 乐观更新单条消息的反应状态（added=true 加，false 减） */
  const applyLocal = (message: Message, reaction: string, added: boolean) => {
    const list: MessageReaction[] = message.reactions ? [...message.reactions] : []
    const idx = list.findIndex((r) => r.reaction === reaction)
    const currentName = loginUser.value?.nickname?.trim()
    if (added) {
      if (idx >= 0) {
        const userNames = list[idx].userNames ?? []
        list[idx] = {
          ...list[idx],
          count: list[idx].count + 1,
          mine: true,
          userNames:
            currentName && !userNames.includes(currentName)
              ? [...userNames, currentName]
              : userNames,
        }
      } else {
        list.push({ reaction, count: 1, mine: true, userNames: currentName ? [currentName] : [] })
      }
    } else if (idx >= 0) {
      const count = list[idx].count - 1
      if (count <= 0) list.splice(idx, 1)
      else {
        const userNames = [...(list[idx].userNames ?? [])]
        const selfIndex = currentName ? userNames.indexOf(currentName) : -1
        if (selfIndex >= 0) userNames.splice(selfIndex, 1)
        list[idx] = {
          ...list[idx],
          count,
          mine: false,
          userNames,
        }
      }
    }
    message.reactions = list
  }

  /** 切换表情反应（已点→取消，未点→添加）：乐观更新 + 服务端校准，失败回滚 */
  const toggleReaction = async (message: Message, reaction: string) => {
    if (!message.id || message.id <= 0) return
    const added = !(message.reactions ?? []).some((r) => r.reaction === reaction && r.mine)
    applyLocal(message, reaction, added)
    notifyChange(message)
    try {
      const result = added
        ? await messageService.addReaction(message.id, getChatType(), reaction)
        : await messageService.removeReaction(message.id, getChatType(), reaction)
      message.reactions = result.reactions ?? []
      notifyChange(message)
    } catch (e) {
      applyLocal(message, reaction, !added)
      notifyChange(message)
      toast.error(e instanceof Error ? e.message : '操作失败')
    }
  }

  /** WS 事件：把反应变更应用到对应消息（计数对所有人生效；事件里的 mine 是操作者视角，非操作者保留自己原有的 mine） */
  const applyReactionEvent = (event: {
    eventType?: string
    messageId?: number
    reaction?: string
    reactions?: MessageReaction[]
    actorUid?: string
    added?: boolean
  }) => {
    if (event.eventType !== UserEventTypeEnum.MESSAGE_REACTION || !event.messageId) return
    const message = getMessages().find((m) => m.id === event.messageId)
    if (!message) return
    const prev = message.reactions ?? []
    const isActor = event.actorUid === loginUser.value?.uid
    message.reactions = (event.reactions ?? []).map((r) =>
      isActor ? r : { ...r, mine: prev.some((p) => p.reaction === r.reaction && p.mine) }
    )
    notifyChange(message)
  }

  return {
    reactions,
    toggleReaction,
    applyReactionEvent,
  }
}
