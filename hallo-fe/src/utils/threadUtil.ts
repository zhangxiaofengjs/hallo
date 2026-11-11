import { MessageStatus } from '@/enums/messageEnum'
import type { MessageSegment } from '@/types/message'
import { getSearchSummaryText } from '@/utils/messageTextUtil'

/**
 * 消息列标题后缀（根消息内容摘要，取搜索摘要文本的前 2 个码点）。
 *
 * 直接复用搜索结果摘要：markdown 取纯文本、图片/文件/引用/@ 等按摘要占位。
 *
 * 方案 A：仅基于已加载的根消息 content 计算，不发起任何额外请求。
 */
export const buildThreadTitleSuffix = (segments: MessageSegment[], status?: number): string => {
  if (status === MessageStatus.RECALLED) return '已撤回'
  if (!segments || segments.length === 0) return ''
  const text = getSearchSummaryText(segments).trim()
  if (!text) return ''
  // 按 Unicode 码点截取，避免 emoji 等代理对字符被切断
  return Array.from(text).slice(0, 2).join('')
}

/**
 * 主会话名截断：超过 maxChars 个字符时取前 maxChars 个码点并追加省略号
 * （默认 5：如「一个非常长的群组名」→「一个非常长...」，用于 Tab 标题；
 *  消息列面板头部传 14，避免超长群组名顶走关注按钮）。
 * 仅作用于标题中的会话名部分，内容前缀不受影响。
 */
export const truncateThreadTitleName = (name: string | undefined | null, maxChars = 5): string => {
  const trimmed = (name ?? '').trim()
  const chars = Array.from(trimmed)
  return chars.length > maxChars ? `${chars.slice(0, maxChars).join('')}...` : trimmed
}
