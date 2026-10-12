import { MessageSegmentType, MessageStatus } from '@/enums/messageEnum'
import type { MarkdownSegment, MentionSegment, MessageSegment } from '@/types/message'
import { markdownSegmentHasFile, markdownSegmentHasImage } from '@/utils/markdownMediaUtil'
import { renderMarkdownToPlainText } from '@/utils/markdownRenderer'

/**
 * 消息列标题后缀（根消息内容摘要，文本取前 2 个字符）。
 * 优先级：文本（前 2 个码点）→ 无文本时按段顺序取第一个特殊段（图片/文件/@所有人/@昵称）→ 空串。
 * 按段顺序而非固定标签优先级：如「@某人 @所有人」取「@某人」（内容开头）。
 * 「图片」「文件」来自折进 markdown 的行内图/文件链接：纯图/纯文件 md 消息剥码后无文本，
 * 需借段内图/文件链接判定（纯文件链接经 renderMarkdownToPlainText 剥掉文件名后判无文本）。
 *
 * 方案 A：仅基于已加载的根消息 content 计算，不发起任何额外请求。
 */
export const buildThreadTitleSuffix = (
  segments: MessageSegment[],
  status?: number
): string => {
  if (status === MessageStatus.RECALLED) return '已撤回'
  if (!segments || segments.length === 0) return ''
  // 文本类内容统一为 markdown 段：剥码取纯文本（人类消息已按 md 存储，标题摘要需还原成文本；内嵌图不产出文本）
  const text = segments
    .filter((s) => s.type === MessageSegmentType.MARKDOWN)
    .map((s) => renderMarkdownToPlainText((s as MarkdownSegment).content))
    .join('')
    .trim()
  if (text) {
    // 按 Unicode 码点截取，避免 emoji 等代理对字符被切断
    return Array.from(text).slice(0, 2).join('')
  }
  // 无文本：按段顺序取第一个特殊段作标签
  for (const s of segments) {
    if (s.type === MessageSegmentType.MARKDOWN && markdownSegmentHasImage(s as MarkdownSegment)) {
      return '[图片]'
    }
    // 文件已折进 markdown（renderMarkdownToPlainText 已把文件链接剥掉，能走到这里说明该 md 无正文
    // 文本，纯文件消息）；历史 FILE 节点段兜底仍识别
    if (
      s.type === MessageSegmentType.MARKDOWN &&
      markdownSegmentHasFile(s as MarkdownSegment)
    ) {
      return '[文件]'
    }
    if (s.type === MessageSegmentType.FILE) return '[文件]'
    if (s.type === MessageSegmentType.MENTION_ALL) return '@所有人'
    if (s.type === MessageSegmentType.MENTION) {
      const m = s as MentionSegment
      return '@' + (m.nickname || m.userUid || '')
    }
  }
  return ''
}

/**
 * 主会话名截断：超过 maxChars 个字符时取前 maxChars 个码点并追加省略号
 * （默认 5：如「一个非常长的群组名」→「一个非常长...」，用于 Tab 标题；
 *  消息列面板头部传 14，避免超长群组名顶走关注按钮）。
 * 仅作用于标题中的会话名部分，内容前缀不受影响。
 */
export const truncateThreadTitleName = (
  name: string | undefined | null,
  maxChars = 5
): string => {
  const trimmed = (name ?? '').trim()
  const chars = Array.from(trimmed)
  return chars.length > maxChars ? `${chars.slice(0, maxChars).join('')}...` : trimmed
}
