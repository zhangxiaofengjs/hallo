import { TEXT_MARKS } from '@/utils/mentionUtil'
import type { Node } from '@tiptap/pm/model'
import { Fragment, Slice } from '@tiptap/pm/model'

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
