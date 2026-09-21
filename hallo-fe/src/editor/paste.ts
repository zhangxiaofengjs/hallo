import { TEXT_MARKS } from '@/utils/mentionUtil'
import type { Mark, Node, Schema } from '@tiptap/pm/model'
import { Fragment, Slice } from '@tiptap/pm/model'
import type { Editor } from '@tiptap/vue-3'

const MARKDOWN_BLOCK_PASTE_RE =
  /(?:^|\n)[ \t]{0,3}(?:#{1,6}(?:\s|$)|>\s?|(?:[-+*]|\d+[.)])\s+|```|~~~|(?:(?:\*\s*){3,}|(?:-\s*){3,}|(?:_\s*){3,})$|(?:=+|-+)\s*$|\[[^\]\n]+\]:\s*\S+)|(?:^|\n)(?: {4}|\t)\S/m

const MARKDOWN_INLINE_PASTE_RE =
  /\*\*(?=\S)[\s\S]*?\S\*\*|__(?=\S)[\s\S]*?\S__|(?<!\*)\*(?=\S)[^*\n]*\S\*(?!\*)|(?<!_)_(?=\S)[^_\n]*\S_(?!_)|~~(?=\S)[^~\n]*\S~~|\+\+(?=\S)[^+\n]*\S\+\+|`+[^`\n]+`+|!?\[[^\]\n]+\](?:\([^)\n]+\)|\[[^\]\n]*\])|<(?:https?:\/\/|mailto:|[a-z][^>\n]*)>|<!--[\s\S]*?-->|[ \t]{2,}\n/i

const MARKDOWN_TABLE_PASTE_RE =
  /(?:^|\n)[ \t]*\|?[ \t]*:?-+:?[ \t]*(?:\|[ \t]*:?-+:?[ \t]*)+\|?[ \t]*(?:\n|$)/

const RICH_CLIPBOARD_HTML_RE =
  /<(?:a|b|strong|i|em|u|s|strike|del|code|pre|blockquote|ul|ol|li|h[1-6]|hr|img|table|figure|video|audio|picture|svg)\b/i

export const normalizePasteText = (raw: string) =>
  raw
    .replace(/\r\n/g, '\n')
    .replace(/\r/g, '\n')
    .replace(/^\n+|\n+$/g, '')

export const isMarkdownPaste = (text: string) =>
  MARKDOWN_BLOCK_PASTE_RE.test(text) ||
  MARKDOWN_INLINE_PASTE_RE.test(text) ||
  MARKDOWN_TABLE_PASTE_RE.test(text)

export const hasRichClipboardHtml = (html?: string | null) =>
  Boolean(html && RICH_CLIPBOARD_HTML_RE.test(html))

export const createPlainTextSlice = (
  text: string,
  schema: Schema,
  marks?: readonly Mark[]
) => {
  const nodes: Node[] = []
  text.split('\n').forEach((line, i) => {
    if (i > 0) nodes.push(schema.nodes.hardBreak.create())
    if (line) nodes.push(schema.text(line, marks))
  })
  return new Slice(Fragment.fromArray([schema.nodes.paragraph.create(null, nodes)]), 0, 0)
}

export const buildMarkdownPasteSlice = (
  text: string,
  schema: Schema,
  activeMarks: readonly Mark[],
  editor?: Editor
) => {
  const parsed = editor?.markdown?.parse(text)
  if (!parsed?.content?.length) return null
  const marks = activeMarks
    .filter((mark) => schema.marks[mark.type.name])
    .map((mark) => ({
      type: mark.type.name,
      attrs: mark.attrs,
    }))
  const mergeActiveMarks = (node: any): any => {
    if (node.type === 'text') {
      const nodeMarks = (node.marks ?? []).filter((mark: { type?: string }) =>
        schema.marks[mark.type ?? '']
      )
      for (const mark of marks) {
        if (!nodeMarks.some((item: { type?: string }) => item.type === mark.type)) {
          nodeMarks.push(mark)
        }
      }
      return { ...node, marks: nodeMarks }
    }
    return Array.isArray(node.content)
      ? { ...node, content: node.content.map(mergeActiveMarks) }
      : node
  }
  const content = parsed.content.map(mergeActiveMarks)
  if (content.some((node) => !schema.nodes[node.type])) return null
  return new Slice(
    Fragment.fromArray(content.map((node) => schema.nodeFromJSON(node))),
    0,
    0
  )
}

/**
 * 粘贴内容净化（纯函数，由 useChatInputEditor 的 transformPasted 调用，覆盖 HTML/纯文本粘贴与拖放）：
 */
export function sanitizePastedSlice(slice: Slice): Slice {
  const schema = slice.content.firstChild?.type.schema
  if (!schema || !slice.content.size) return slice
  const linkType = schema.marks.link
  const mentionType = schema.nodes.mention
  if (!linkType && !mentionType) return slice
  const sanitize = (frag: Fragment): Fragment => {
    const children: Node[] = []
    frag.forEach((child) => {
      if (mentionType && child.type === mentionType) {
        const label = child.attrs.label || child.attrs.id || ''
        children.push(schema.text(`@${label}`))
      } else if (child.isText) {
        if (linkType && child.marks.some((m) => m.type === linkType)) {
          const kept = child.marks.filter(
            (m) => m.type === linkType || !TEXT_MARKS.has(m.type.name)
          )
          children.push(child.mark(kept))
        } else {
          children.push(child)
        }
      } else if (child.content.size > 0) {
        children.push(child.copy(sanitize(child.content)))
      } else {
        children.push(child)
      }
    })
    return Fragment.fromArray(children)
  }
  return new Slice(sanitize(slice.content), slice.openStart, slice.openEnd)
}
