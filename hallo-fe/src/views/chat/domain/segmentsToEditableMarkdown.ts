import { MessageSegmentType } from '@/enums/messageEnum'
import type { MarkdownSegment, MentionSegment, MessageSegment } from '@/types/message'
import { toMarkdownSegments } from '@/views/chat/domain/segmentToMarkdown'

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
 * 把已撤回消息的存储段还原成可编辑的 markdown 串（供编辑器 md→doc 解析回填）。
 * 保留原样式/代码块/行内图位置，与展示层同一 markdown 方言。
 *
 * @param segments 消息存储段
 * @param memberNameMap 群成员 uid → 昵称（历史消息无昵称时把 uid 解析回昵称）
 */
export function segmentsToEditableMarkdown(
  segments: MessageSegment[],
  memberNameMap?: Record<string, string>
): string {
  // 先把存储段归一为「文本 markdown、对象留节点」：历史旧格式（TEXT/LINK/CODE/含真实 url 的
  // IMAGE/FILE 节点段）会被折进 markdown（文件折成 `[文件名](/file/…)`，还原时由行内文件节点
  // 按 /file/ 链接识别成 chip），已规范化的消息原样通过。
  const normalized = toMarkdownSegments(segments)

  // 合成一个 markdown 串：MARKDOWN 段原文保留，@ 标记恢复成短代码 token（与展示层同款
  // `[@ id="…" label="…"]`，渲染端解析回节点），保持图文/@ 在文本流中的原始交错位置
  const mdParts: string[] = []
  for (const seg of normalized) {
    if (seg.type === MessageSegmentType.MENTION) {
      const mention = seg as MentionSegment
      // 先用段内昵称（新消息已随消息持久化），历史消息无昵称时用群成员表把 uid 解析回昵称
      const nickname = mention.nickname || memberNameMap?.[mention.userUid] || mention.userUid
      mdParts.push(toMentionToken(mention.userUid, nickname))
    } else if (seg.type === MessageSegmentType.MENTION_ALL) {
      mdParts.push(toMentionToken(MENTION_ALL_ID, '所有人'))
    } else if (seg.type === MessageSegmentType.MARKDOWN) {
      mdParts.push((seg as MarkdownSegment).content)
    }
    // toMarkdownSegments 之后仍残留的 IMAGE/FILE 均为无 url 的异常数据（无法上传），直接丢弃
  }

  // 只裁掉文末空行（避免解析出多余空段落）；行尾空格/文字原样保留
  return mdParts.join('').replace(/\n+$/, '')
}