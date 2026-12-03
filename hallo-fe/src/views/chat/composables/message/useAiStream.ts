import { MessageSegmentType } from '@/enums/messageEnum'
import { UserEnum } from '@/enums/userEnum'
import type { MarkdownSegment, Message } from '@/types/message'
import type { User } from '@/types/user'
import { STREAM_UID_PREFIX } from '@/views/chat/domain/streamingMessage'
import { ref, type Ref } from 'vue'

// AI 流式回复首 token 到达前的固定占位文案（尾部三点动画由 MessageSegments 渲染）
const AI_THINKING_PLACEHOLDER = '让我想一想'

export interface AiStream {
  /** 当前 AI 流式的临时消息（最多一条），供时间线合并渲染 */
  message: Ref<Message | null>
  /**
   * AI 流式事件入口。内部维护当前活动流 activeStreamId，并对 PART/END 做活动流匹配守卫；
   * 统一负责占位文案注入、msg 组装与临时气泡的增删改（key 以 stream- 前缀区分、不加时间分割线）。
   * start 时需传入被展示消息的 from/to（如 bot 与会话用户）。
   */
  handle: (
    streamId: string,
    phase: 'start' | 'part' | 'end',
    from?: User,
    to?: User,
    content?: string
  ) => void
  /** 切换会话/卸载：丢弃当前活动流与临时气泡 */
  reset: () => void
}

/**
 * AI对话的临时流式消息的处理，作为一个特殊的消息放在消息区的最后。此处保持的message就是指那个消息
 */
export function useAiStream(): AiStream {
  const message = ref<Message | null>(null)
  let activeStreamId: string | null = null

  const handle: AiStream['handle'] = (streamId, phase, from, to, content) => {
    const streamKey = `${STREAM_UID_PREFIX}${streamId}`
    if (phase === 'start') {
      if (!from || !to) return
      activeStreamId = streamId
      if (message.value?.uid === streamKey) return
      message.value = {
        id: 0,
        uid: streamKey,
        from: {
          id: from.id ?? 0,
          uid: from.uid ?? '',
          nickname: from.nickname,
          avatar: from.avatar,
          type: UserEnum.USER,
        },
        to: {
          uid: to.uid ?? '',
          type: to.type,
          id: to.id,
        },
        content: [{ type: MessageSegmentType.MARKDOWN, content: AI_THINKING_PLACEHOLDER }],
        timestamp: Date.now(),
      }
    } else if (phase === 'part') {
      if (streamId !== activeStreamId) return
      if (!content) return
      const seg = message.value?.content[0] as MarkdownSegment | undefined
      if (seg) seg.content = content
    } else if (phase === 'end') {
      if (streamId !== activeStreamId) return
      message.value = null
      activeStreamId = null
    }
  }

  const reset = () => {
    activeStreamId = null
    message.value = null
  }

  return { message, handle, reset }
}
