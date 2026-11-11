import { quoteSegmentToNode } from '@/editor/extensions/messageQuoteExtension'
import { MessageSegmentType } from '@/enums/messageEnum'
import type {
  FileSegment,
  ImageSegment,
  MarkdownSegment,
  MentionSegment,
  MessageSegment,
  QuoteSegment,
} from '@/types/message'
import { mediaToMarkdown, toMarkdownSegments } from '@/views/chat/domain/segmentToMarkdown'
import type { Editor, JSONContent } from '@tiptap/core'

/** @ 全员标记的 uid 短码（与展示层同款） */
const MENTION_ALL_ID = 'all'

/** 清洗 token 内的引号/括号/换行，避免破坏 `[@ id="…" label="…"]` 语法 */
function cleanTokenValue(value: string): string {
  return (value ?? '').replace(/["'[\]\\\r\n]/g, ' ')
}

/** @ 标记 → 短代码 token（渲染端解析回节点） */
function toMentionToken(userUid: string, label: string): string {
  return `[@ id="${cleanTokenValue(userUid)}" label="${cleanTokenValue(label)}"]`
}

/**
 * 把已撤回消息的存储段还原成编辑器文档（供撤回重编辑回填）。
 *
 * <p>正文按与展示层同一套 markdown 方言解析回编辑器节点（保留样式/代码块/行内图位置），
 * 引用段还原成只读引用卡片节点；发送时再重新序列化为 QUOTE 段。
 *
 * @param segments 消息存储段
 * @param editor 目标编辑器（用于 markdown → 编辑器节点解析）
 * @param memberNameMap 群成员 uid → 昵称（历史消息无昵称时把 uid 解析回昵称）
 */
export function segmentsToEditableDoc(
  segments: MessageSegment[],
  editor: Editor,
  memberNameMap?: Record<string, string>
): JSONContent | null {
  // 先把存储段归一为「文本 markdown、对象留节点」：历史旧格式（TEXT/LINK/CODE/含真实 url 的
  // IMAGE/FILE 节点段）会被折进 markdown（文件折成 `[文件名](/file/…)`，还原时由行内文件节点
  // 按 /file/ 链接识别成 chip），已规范化的消息原样通过。
  const normalized = toMarkdownSegments(segments)

  const blocks: JSONContent[] = []
  // 连续 markdown 片段合并后一次解析，保证段间距/列表等跨段结构不被打断
  let mdBuffer: string[] = []
  const flushMarkdown = () => {
    const markdown = mdBuffer.join('').replace(/\n+$/, '')
    mdBuffer = []
    if (!markdown) return
    const doc = editor.markdown?.parse(markdown)
    if (doc?.content) blocks.push(...doc.content)
  }

  for (const seg of normalized) {
    if (seg.type === MessageSegmentType.QUOTE) {
      flushMarkdown()
      blocks.push(quoteSegmentToNode(seg as QuoteSegment))
      continue
    }
    if (seg.type === MessageSegmentType.IMAGE || seg.type === MessageSegmentType.FILE) {
      // 媒体段还原成 markdown 链接，交给编辑器解析回行内图片/文件节点（保留原位置与换行）
      const media = seg as ImageSegment | FileSegment
      if (media.url) {
        if (media.block) mdBuffer.push('\n')
        mdBuffer.push(mediaToMarkdown(media, seg.type === MessageSegmentType.IMAGE))
        if (media.block) mdBuffer.push('\n')
      }
      continue
    }
    if (seg.type === MessageSegmentType.MENTION) {
      const mention = seg as MentionSegment
      // 先用段内昵称（新消息已随消息持久化），历史消息无昵称时用群成员表把 uid 解析回昵称
      const nickname = mention.nickname || memberNameMap?.[mention.userUid] || mention.userUid
      mdBuffer.push(toMentionToken(mention.userUid, nickname))
    } else if (seg.type === MessageSegmentType.MENTION_ALL) {
      mdBuffer.push(toMentionToken(MENTION_ALL_ID, '所有人'))
    } else if (seg.type === MessageSegmentType.MARKDOWN) {
      mdBuffer.push((seg as MarkdownSegment).content)
    }
    // toMarkdownSegments 之后仍残留的 IMAGE/FILE 均为无 url 的异常数据（无法上传），直接丢弃
  }
  flushMarkdown()

  // 文档以引用卡片结尾时补一个空段落，保证重编辑后仍有可输入位置
  if (blocks.length > 0 && blocks[blocks.length - 1].type === 'messageQuote') {
    blocks.push({ type: 'paragraph' })
  }

  return blocks.length > 0 ? { type: 'doc', content: blocks } : null
}
