import { MessageSegmentType } from '@/enums/messageEnum'
import type {
  CodeSegment,
  FileSegment,
  ImageSegment,
  LinkSegment,
  MarkdownSegment,
  MessageSegment,
  TextSegment,
} from '@/types/message'

/**
 * 发送端序列化：把编辑器产出的结构化段（TEXT/LINK/CODE/行内 IMAGE/FILE/MENTION…）归一为
 * 「文本进 markdown、对象留节点」的统一内容形态（与 AI 消息的 MARKDOWN 段同构）。
 */

/**
 * 行内语义字符（任意位置都会触发 markdown 语法）：反斜杠/代码/强调/删除线/HTML/链接图片。
 */
const MD_INLINE_ESCAPE_RE = /([\\`*_~<])/g

/**
 * URL/邮箱片段：marked 的 GFM 自动链接会把整段（含 `_` `*` `~` 等）作为一个 link token 消费，
 * 片段内转义会令反斜杠泄漏进渲染后的链接文本与 href（如 `172\.24\.1\.225`），故整段原样保留。
 */
const URL_SPAN_RE =
  /(?:https?:\/\/|www\.)[^\s<]+|[A-Za-z0-9._+-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+/gi

/** 行内对象段类型：md 文本段与它们紧邻时，边界空格需要保护 */
const INLINE_OBJECT_TYPES = new Set<MessageSegmentType>([
  MessageSegmentType.MENTION,
  MessageSegmentType.MENTION_ALL,
  MessageSegmentType.IMAGE,
  MessageSegmentType.FILE,
])

/** 可并入 markdown 的段类型（IMAGE/FILE 保持独立段，MARKDOWN 原样并入，见 toMarkdownSegments） */
const MD_MERGE_TYPES = new Set<MessageSegmentType>([
  MessageSegmentType.TEXT,
  MessageSegmentType.LINK,
])

/** 把纯横向空白（空格/制表符）替换成等长的 NBSP（markdown 会忽略段首/尾空白，需保住可见空格） */
const NBSP = ' '

/** 转义普通文本（非 URL 片段）：行内字符任意位置转义；行首块级字符仅行首转义 */
function escapePlainLine(text: string): string {
  let escaped = text
    .replace(MD_INLINE_ESCAPE_RE, '\\$1')
    .replace(/\[/g, '\\[')
    .replace(/\]/g, '\\]')
  escaped = escaped.replace(/^(\s{0,3})([#>]|[-|:=]|\+(?!\+))/, '$1\\$2')
  // 有序列表行首 `1. `：数字后紧跟的点若不转义会被当列表
  return escaped.replace(/^(\s*\d+)(\.)/, '$1\\.')
}

/**
 * 转义单行文本里的 markdown 特殊字符。调用方需先按 \n 拆分，逐行处理，
 * 这样行首语义（如 `#`、`1. `、`> `）同样被前导转义覆盖。
 * URL/邮箱片段整段保留（见 URL_SPAN_RE），其余按行内/行首语义转义。
 */
function escapeTextLine(line: string): string {
  let out = ''
  let last = 0
  for (const m of line.matchAll(URL_SPAN_RE)) {
    out += escapePlainLine(line.slice(last, m.index)) + m[0]
    last = m.index + m[0].length
  }
  return out + escapePlainLine(line.slice(last))
}

/**
 * 样式 mark 包裹。嵌套顺序固定为 bold(外) > italic > strike > underline(内)，
 * 因此从内到外依次包裹即可得到 `**++x++**` 这类结构（下划线最深，渲染端先识别 ++）。
 * 逐行处理：marker 不跨 \n，避免语法跨行失效。
 */
const MARK_WRAPPERS: ReadonlyArray<readonly [string, string]> = [
  ['underline', '++'],
  ['strike', '~~'],
  ['italic', '*'],
  ['bold', '**'],
]

function inlineCodeToMarkdown(content: string): string {
  let maxRun = 0
  for (const match of content.matchAll(/`+/g)) {
    maxRun = Math.max(maxRun, match[0].length)
  }
  const fence = '`'.repeat(maxRun + 1)
  return `${fence}${content}${fence}`
}

function styleTextRun(content: string, marks?: string[]): string {
  const active = new Set(marks ?? [])
  return content
    .split('\n')
    .map((line) => {
      if (line === '') return ''
      if (active.has('code')) return inlineCodeToMarkdown(line)
      let md = escapeTextLine(line)
      // 内→外：先包最内层的 underline，最后包 bold（成为最外层）
      for (const [mark, marker] of MARK_WRAPPERS) {
        if (active.has(mark)) md = marker + md + marker
      }
      return md
    })
    .join('\n')
}

/**
 * 把链接段序列化为 markdown 行内链接。
 */
function linkToMarkdown(link: LinkSegment): string {
  const label = escapeTextLine(link.content || link.href || '')
  const href = (link.href || '').replace(/([\\()])/g, '\\$1')
  return `[${label}](${href})`
}

/**
 * 把已上传（含真实 url）的图片/文件段序列化为 markdown 行内链接（仅撤回重编辑等
 * 需要还原成编辑器 markdown 的场景使用；发送路径保持独立段）。
 */
export function mediaToMarkdown(media: ImageSegment | FileSegment, image: boolean): string {
  const label = (media.fileName || '').replace(/([\\[\]])/g, '\\$1')
  const url = (media.url || '').replace(/([\\()])/g, '\\$1')
  return `${image ? '!' : ''}[${label}](${url})`
}

/** 仅在字面首/尾是空白时才需要保护（被样式 marker 包着时空格在 marker 内，markdown 不会忽略） */
function protectLeading(str: string): string {
  const m = str.match(/^[ \t]+/)
  return m ? NBSP.repeat(m[0].length) + str.slice(m[0].length) : str
}
function protectTrailing(str: string): string {
  const m = str.match(/[ \t]+$/)
  return m ? str.slice(0, str.length - m[0].length) + NBSP.repeat(m[0].length) : str
}

/**
 * 选一个不会与代码内容冲突的围栏长度：内容里「仅含反引号（可带行首缩进）」的行会终止围栏，
 * 围栏长度必须大于内容中任何这种行的连续反引号数，保证代码里的 ``` 不提前闭合。
 */
function codeFenceFor(content: string): string {
  let maxRun = 0
  for (const line of content.split('\n')) {
    const m = line.match(/^[ \t]{0,3}(`+)[ \t]*$/)
    if (m) maxRun = Math.max(maxRun, m[1].length)
  }
  return '`'.repeat(Math.max(3, maxRun + 1))
}

/** CODE 段 → markdown 围栏片段（仅尾部空行裁掉，避免正文末尾多出一空行） */
function codeToMarkdown(code: CodeSegment): string {
  const content = code.content.replace(/\n+$/, '')
  const fence = codeFenceFor(content)
  const lang =
    code.language && /^[A-Za-z0-9_#+.-]+$/.test(code.language.trim()) ? code.language.trim() : ''
  return `${fence}${lang ? ` ${lang}` : ''}\n${content}\n${fence}`
}

/**
 * 把编辑器段数组归一为「文本 markdown、对象留节点」。
 * @param segments 发送前的输入段（建议已先过 trimBoundaryWhitespace）
 */
export function toMarkdownSegments(segments: MessageSegment[]): MessageSegment[] {
  const result: MessageSegment[] = []
  let buffer: string[] = []
  // 上一条是否为行内对象：决定本段 md 文本前缘空格是否需要保护
  let prevIsInlineObject = false

  const flush = (nextType: MessageSegmentType | undefined) => {
    if (buffer.length === 0) return
    const raw = buffer.join('')
    buffer = []

    // 全空白段：若含横向空白，整段转 NBSP 保住可见空格；纯换行则丢弃（无实际内容）
    if (/^[ \t\n]*$/.test(raw)) {
      if (/[^\n]/.test(raw)) {
        result.push({ type: MessageSegmentType.MARKDOWN, content: raw.replace(/[ \t]/g, NBSP) })
        prevIsInlineObject = false
      }
      return
    }

    let text = raw
    if (prevIsInlineObject) text = protectLeading(text)
    if (nextType !== undefined && INLINE_OBJECT_TYPES.has(nextType)) {
      text = protectTrailing(text)
    }
    result.push({ type: MessageSegmentType.MARKDOWN, content: text })
    // 刚压入的是 md 文本段，不再是“紧邻行内对象”
    prevIsInlineObject = false
  }

  for (const seg of segments) {
    if (seg.type === MessageSegmentType.CODE) {
      // 代码块：并入 markdown 围栏（块级）。围栏前补空行与上一段文字隔开
      const code = seg as CodeSegment
      if (buffer.length > 0) {
        const tail = buffer.join('')
        const trailingNl = tail.length - tail.replace(/\n+$/, '').length
        if (trailingNl < 2) buffer.push('\n'.repeat(2 - trailingNl))
      }
      buffer.push(codeToMarkdown(code), '\n\n')
      prevIsInlineObject = false
      continue
    }
    if (seg.type === MessageSegmentType.IMAGE || seg.type === MessageSegmentType.FILE) {
      const media = seg as ImageSegment | FileSegment
      if (media.url) {
        flush(seg.type)
        result.push(media)
        prevIsInlineObject = media.block !== true
      }
      continue
    }
    if (seg.type === MessageSegmentType.MARKDOWN) {
      const md = seg as MarkdownSegment
      if (md.content) buffer.push(md.content)
      continue
    }
    if (!MD_MERGE_TYPES.has(seg.type)) {
      flush(seg.type)
      result.push(seg)
      prevIsInlineObject = INLINE_OBJECT_TYPES.has(seg.type)
      continue
    }
    if (seg.type === MessageSegmentType.LINK) {
      buffer.push(linkToMarkdown(seg as LinkSegment))
    } else {
      const text = seg as TextSegment
      if (text.content) buffer.push(styleTextRun(text.content, text.marks))
    }
  }
  flush(undefined)
  return result
}
