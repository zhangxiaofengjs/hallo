import type { Message } from '@/types/message'

/** AI 流式气泡的 uid 前缀：流式回复在入库前是前端临时消息，用此前缀与真实消息区分 */
export const STREAM_UID_PREFIX = 'stream-'

/** 是否为 AI 流式气泡（uid 以 stream- 开头） */
export function isStreamingMessage(message: Message): boolean {
  return (message.uid ?? '').startsWith(STREAM_UID_PREFIX)
}
