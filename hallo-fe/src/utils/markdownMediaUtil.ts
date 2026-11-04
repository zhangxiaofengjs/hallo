/**
 * markdown 源码里的行内媒体链接提取（图片 `![alt](url)` 与系统文件 `[文件名](/file/…)`）。
 *
 * 图片与文件折进 markdown 后都是行内链接形态，本质同属「媒体」：共用一个扫描器，按语法
 * （有无 `!` 前缀）与目标 URL（/file/ 前缀）区分用途，避免图片/文件各写一套提取逻辑。
 */
import { MessageSegmentType } from '@/enums/messageEnum'
import type { FileSegment, ImageSegment, MarkdownSegment, MessageSegment } from '@/types/message'
import { fileUidFromUrl, isFileUrl } from '@/utils/fileUtil'

export interface MarkdownMediaRef {
  image: boolean
  file: boolean
  url: string
  fileName: string
  start: number
  end: number
}

/**
 * 匹配 `[label](url "title"?)`，label 允许反斜杠转义字符（文件名里的 \ ] [）
 */
const MD_MEDIA_RE = /(!?)\[((?:\\.|[^\[\]\\])*)\]\((\S+?)(?:\s+["'][^)]*["'])?\)/g

/** 解码 markdown 链接 label/url 里的反斜杠转义（label 的 \[ \] \\、url 的 \( \) \\）。供扫描与编辑器还原共用 */
export const unescapeMarkdown = (value: string): string => value.replace(/\\([\\[\]()])/g, '$1')

/** 从 URL 末段取文件名（多用于无 alt/标签的 AI 图片/文件） */
export const fileNameFromUrl = (url: string): string => {
  const last = url.split(/[?#]/)[0].split('/').pop() || ''
  try {
    return decodeURIComponent(last)
  } catch {
    return last
  }
}

/** 在单行“非代码”部分内扫描媒体链接（代码段：反引号包裹字面量），记录其在整段源码中的区间 */
function scanMediaInLine(line: string, lineStart: number, refs: MarkdownMediaRef[]): void {
  const pieces = line.split('`')
  let pieceStart = 0
  for (let i = 0; i < pieces.length; i += 2) {
    MD_MEDIA_RE.lastIndex = 0
    let m: RegExpExecArray | null
    while ((m = MD_MEDIA_RE.exec(pieces[i])) !== null) {
      const url = unescapeMarkdown(m[3])
      if (!url) continue
      const abs = lineStart + pieceStart + m.index
      const image = m[1] === '!'
      refs.push({
        image,
        file: !image && isFileUrl(url),
        url,
        fileName: unescapeMarkdown(m[2]).trim() || fileNameFromUrl(url),
        start: abs,
        end: abs + m[0].length,
      })
    }
    pieceStart += pieces[i].length + 1 // +1 = 该片段后的反引号（末段多算一次无影响）
  }
}

/**
 * 提取 markdown 源码中所有会渲染为行内媒体/链接的记录（顺序即渲染顺序：跳过代码围栏与行内代码）。
 * 每条带源码区间，可据 start/end 精确切片。
 */
export function extractMarkdownMedia(source: string): MarkdownMediaRef[] {
  const refs: MarkdownMediaRef[] = []
  let inFence = false
  let lineStart = 0
  for (const line of (source ?? '').split('\n')) {
    if (/^\s*(`{3,}|~{3,})/.test(line)) {
      inFence = !inFence
      lineStart += line.length + 1
      continue
    }
    if (!inFence) scanMediaInLine(line, lineStart, refs)
    lineStart += line.length + 1
  }
  return refs
}

/** markdown 段是否含图片 */
export const markdownSegmentHasImage = (seg: MarkdownSegment): boolean =>
  extractMarkdownMedia(seg.content).some((r) => r.image)

/** markdown 段是否含系统文件链接（文件卡片） */
export const markdownSegmentHasFile = (seg: MarkdownSegment): boolean =>
  extractMarkdownMedia(seg.content).some((r) => r.file)

/**
 * 把 markdown 段里“会渲染成图”的每张图折叠成一个合成 IMAGE 段（仅供灯箱定位；fileUid 用 md: 前缀标识来源）
 */
export function markdownImageSegments(seg: MarkdownSegment): ImageSegment[] {
  return extractMarkdownMedia(seg.content)
    .filter((r) => r.image)
    .map((ref) => ({
      type: MessageSegmentType.IMAGE,
      fileUid: fileUidFromUrl(ref.url) || `md:${ref.url}`,
      url: ref.url,
      fileName: ref.fileName,
    }))
}

/**
 * 显示层展开：把 MARKDOWN 段里折入的系统文件链接拆成独立 FILE 伪段（渲染为原 MessageFileCard
 */
export function expandDisplaySegments(segments: MessageSegment[]): MessageSegment[] {
  if (!segments) return segments
  const out: MessageSegment[] = []
  let expanded = false
  for (const seg of segments) {
    if (seg.type === MessageSegmentType.MARKDOWN) {
      const md = seg as MarkdownSegment
      const files = extractMarkdownMedia(md.content).filter((r) => r.file)
      if (files.length > 0) {
        expanded = true
        let cursor = 0
        for (const f of files) {
          const piece = md.content.slice(cursor, f.start)
          if (piece.trim()) {
            out.push({ type: MessageSegmentType.MARKDOWN, content: piece })
          }
          out.push({
            type: MessageSegmentType.FILE,
            fileUid: fileUidFromUrl(f.url),
            url: f.url,
            fileName: f.fileName,
          } satisfies FileSegment)
          cursor = f.end
        }
        const tail = md.content.slice(cursor)
        if (tail.trim()) {
          out.push({ type: MessageSegmentType.MARKDOWN, content: tail })
        }
        continue
      }
    }
    out.push(seg)
  }
  // 无任何文件链接时原样返回，避免为纯文本/图片消息重建数组
  return expanded ? out : segments
}
