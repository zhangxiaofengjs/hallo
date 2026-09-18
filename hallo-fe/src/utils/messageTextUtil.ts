import { MessageSegmentType } from '@/enums/messageEnum'
import type { MessageSegment } from '@/types/message'
import { renderMarkdownToPlainText } from '@/utils/markdownRenderer'

/**
 * 把消息内容段拍平成纯文本（搜索结果摘要用）。
 * - text/code/link → content
 * - mention → @昵称；mention-all → @所有人
 * - image/file → [图片]/[文件] + 文件名
 * - announcement → [公告] + 内容
 */
export function segmentToPlainText(
  segments: MessageSegment[] | undefined,
  canonicalSearchText?: string
): string {
  if (canonicalSearchText) {
    return canonicalSearchText.replace(/\u001F/g, '\n')
  }
  if (!segments) return ''
  return segments
    .map((s) => {
      switch (s.type) {
        case MessageSegmentType.MARKDOWN:
          return renderMarkdownToPlainText(s.content)
        case MessageSegmentType.TEXT:
        case MessageSegmentType.CODE:
        case MessageSegmentType.LINK:
          return s.content
        case MessageSegmentType.MENTION:
          return `@${s.nickname || s.userUid}`
        case MessageSegmentType.MENTION_ALL:
          return '@所有人'
        case MessageSegmentType.IMAGE:
          return s.fileName ? `[图片] ${s.fileName}` : '[图片]'
        case MessageSegmentType.FILE:
          return s.fileName ? `[文件] ${s.fileName}` : '[文件]'
        case MessageSegmentType.ANNOUNCEMENT:
          return s.content ? `[公告] ${s.content}` : '[公告]'
        default:
          return ''
      }
    })
    .filter((t) => t.length > 0)
    .join(' ')
}

// —— 搜索结果摘要关键词高亮（XSS 安全：先 HTML 转义，再对转义后的关键词做不区分大小写替换）——

function escapeHtml(s: string): string {
  return s.replace(
    /[&<>"']/g,
    (c) =>
      ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c] as string
  )
}

function escapeRegExp(s: string): string {
  return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

/**
 * 把纯文本中的关键词包成 <mark>（返回 HTML 片段，供 v-html 渲染）。
 * 先对整段文本转义，再对转义后的关键词做不区分大小写替换，避免注入。
 */
export function highlightKeyword(text: string, keyword: string): string {
  const escaped = escapeHtml(text)
  const trimmed = keyword.trim()
  if (!trimmed) return escaped
  const re = new RegExp(escapeRegExp(escapeHtml(trimmed)), 'gi')
  return escaped.replace(re, (m) => `<mark>${m}</mark>`)
}
