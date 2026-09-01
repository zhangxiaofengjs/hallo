import type { Node } from '@tiptap/pm/model'
import { Fragment } from '@tiptap/pm/model'
import type { EditorState, Transaction } from '@tiptap/pm/state'
import { TextSelection } from '@tiptap/pm/state'
import { MENTION_ALL_ID, MENTION_ALL_TEXT } from '@/utils/mentionUtil'

// ========== 行级代码块切换（仅转换选区覆盖的行或光标所在行） ==========
// 与 StarterKit 内置 toggleCodeBlock（整段转换）不同：本实现把段落按 hardBreak 切成行，
// 只把选区覆盖（或光标所在）的行在 段落<->代码块 之间转换，其余行保持原样。
// 选区跨多个父块时返回 null（放弃转换，避免整段误伤）；代码块不会包含 mention 等非文本内容。
export function buildLineCodeBlockTr(state: EditorState): Transaction | null {
  const { selection } = state
  const tr = state.tr
  const schema = state.schema

  const placeCursorAtTarget = (pStart: number, blocks: Node[], targetType: string) => {
    let blockStart = pStart
    for (const b of blocks) {
      if (b.type.name === targetType) break
      blockStart += b.nodeSize
    }
    tr.setSelection(TextSelection.create(tr.doc, blockStart + 1))
  }

  /** 把行内节点转成代码块里的字面文本：hardBreak→换行，mention→@名字（成员退化为普通文本），其余取文本 */
  const inlineText = (n: Node): string => {
    if (n.type.name === 'hardBreak') return '\n'
    if (n.type.name === 'mention') {
      const id = n.attrs?.id
      if (id === MENTION_ALL_ID) return `@${MENTION_ALL_TEXT}`
      return `@${n.attrs?.label || id || ''}`
    }
    return n.textContent ?? ''
  }

  if (!selection.empty) {
    const $from = selection.$from
    const $to = selection.$to
    // 仅支持单个父块内的选区（草稿通常为单段落；跨块选区直接放弃）
    if ($from.parent !== $to.parent) return null
    const parent = $from.parent
    const pStart = $from.before()
    const pEnd = $from.after()
    const fromOff = $from.parentOffset
    const toOff = $to.parentOffset

    if (parent.type.name === 'paragraph') {
      // 收集 hardBreak 索引与偏移，把段落切成行
      const hbIdx: number[] = []
      const hbOff: number[] = []
      let acc = 0
      for (let i = 0; i < parent.childCount; i++) {
        const child = parent.child(i)
        if (child.type.name === 'hardBreak') {
          hbIdx.push(i)
          hbOff.push(acc)
        }
        acc += child.nodeSize
      }
      const lineCount = hbIdx.length + 1
      const lineStartOff = (k: number) => (k === 0 ? 0 : hbOff[k - 1] + 1)
      const lineEndOff = (k: number) => (k === hbIdx.length ? acc : hbOff[k])

      // 选区覆盖的行范围 [k0, k1]
      let k0 = -1
      let k1 = -1
      for (let k = 0; k < lineCount; k++) {
        if (lineStartOff(k) < toOff && lineEndOff(k) > fromOff) {
          if (k0 === -1) k0 = k
          k1 = k
        }
      }
      if (k0 === -1) return null

      const hbBefore = k0 === 0 ? -1 : hbIdx[k0 - 1]
      const hbAfter = k1 >= hbIdx.length ? -1 : hbIdx[k1]
      const firstIdx = hbBefore + 1
      const lastIdx = hbAfter === -1 ? parent.childCount : hbAfter

      // 覆盖的行允许 text / hardBreak / mention；mention 转成代码块时退化为普通文本（@名字）
      for (let i = firstIdx; i < lastIdx; i++) {
        const c = parent.child(i)
        if (c.type.name !== 'text' && c.type.name !== 'hardBreak' && c.type.name !== 'mention')
          return null
      }

      const beforeChildren: Node[] = []
      const afterChildren: Node[] = []
      let coveredText = ''
      for (let i = 0; i < parent.childCount; i++) {
        if (i === hbBefore || i === hbAfter) continue
        if (i < firstIdx) beforeChildren.push(parent.child(i))
        else if (i >= lastIdx) afterChildren.push(parent.child(i))
        else coveredText += inlineText(parent.child(i))
      }
      // 掐掉首尾残留的 hardBreak（行首/行尾空行不产生空段落）
      while (beforeChildren.length > 0 && beforeChildren[0].type.name === 'hardBreak') {
        beforeChildren.shift()
      }
      while (
        afterChildren.length > 0 &&
        afterChildren[afterChildren.length - 1].type.name === 'hardBreak'
      ) {
        afterChildren.pop()
      }
      const hasBefore = beforeChildren.length > 0
      const hasAfter = afterChildren.length > 0

      const blocks: Node[] = []
      if (hasBefore) blocks.push(schema.nodes.paragraph.create(null, beforeChildren))
      blocks.push(
        schema.nodes.codeBlock.create(null, coveredText ? schema.text(coveredText) : null)
      )
      if (hasAfter) blocks.push(schema.nodes.paragraph.create(null, afterChildren))
      tr.replaceWith(pStart, pEnd, Fragment.from(blocks))
      placeCursorAtTarget(pStart, blocks, 'codeBlock')
      return tr
    }

    if (parent.type.name === 'codeBlock') {
      // 代码块内选中行 → 转回普通段落
      const text = parent.textContent
      const nlIdx: number[] = []
      for (let i = 0; i < text.length; i++) if (text[i] === '\n') nlIdx.push(i)
      const lineCount = nlIdx.length + 1
      const lineStart = (k: number) => (k === 0 ? 0 : nlIdx[k - 1] + 1)
      const lineEnd = (k: number) => (k === nlIdx.length ? text.length : nlIdx[k])

      let k0 = -1
      let k1 = -1
      for (let k = 0; k < lineCount; k++) {
        if (lineStart(k) < toOff && lineEnd(k) > fromOff) {
          if (k0 === -1) k0 = k
          k1 = k
        }
      }
      if (k0 === -1) return null

      const coveredLines = text.slice(lineStart(k0), lineEnd(k1)).split('\n')
      const beforeText = (k0 > 0 ? text.slice(0, nlIdx[k0 - 1]) : '').replace(/^\n+/, '')
      const afterText = (k1 < nlIdx.length ? text.slice(nlIdx[k1] + 1) : '').replace(/\n+$/, '')
      const hasBefore = beforeText.length > 0
      const hasAfter = afterText.length > 0

      const paraContent: Node[] = []
      coveredLines.forEach((ln, li) => {
        if (ln) paraContent.push(schema.text(ln))
        if (li < coveredLines.length - 1) paraContent.push(schema.nodes.hardBreak.create())
      })

      const blocks: Node[] = []
      if (hasBefore)
        blocks.push(
          schema.nodes.codeBlock.create(
            { ...parent.attrs },
            beforeText ? schema.text(beforeText) : null
          )
        )
      blocks.push(schema.nodes.paragraph.create(null, paraContent))
      if (hasAfter)
        blocks.push(
          schema.nodes.codeBlock.create(
            { ...parent.attrs },
            afterText ? schema.text(afterText) : null
          )
        )
      tr.replaceWith(pStart, pEnd, Fragment.from(blocks))
      placeCursorAtTarget(pStart, blocks, 'paragraph')
      return tr
    }

    return null
  }

  // ---- 无选区：光标所在行 ----
  const $pos = selection.$head
  const parent = $pos.parent
  const pStart = $pos.before()
  const pEnd = $pos.after()

  if (parent.type.name === 'paragraph') {
    const cursorOff = $pos.pos - $pos.start()
    let hbBefore = -1
    let hbAfter = parent.childCount
    let acc = 0
    for (let i = 0; i < parent.childCount; i++) {
      const child = parent.child(i)
      const off = acc
      acc += child.nodeSize
      if (child.type.name !== 'hardBreak') continue
      if (off < cursorOff) hbBefore = i
      if (off >= cursorOff && hbAfter === parent.childCount) hbAfter = i
    }
    const lineStartIdx = hbBefore + 1
    const lineEndIdx = hbAfter

    // 光标所在行允许 text / mention；mention 转成代码块时退化为普通文本
    for (let i = lineStartIdx; i < lineEndIdx; i++) {
      const t = parent.child(i).type.name
      if (t !== 'text' && t !== 'mention') return null
    }

    const beforeChildren: Node[] = []
    const afterChildren: Node[] = []
    let lineText = ''
    for (let i = 0; i < parent.childCount; i++) {
      if (i === hbBefore || i === hbAfter) continue
      if (i < lineStartIdx) beforeChildren.push(parent.child(i))
      else if (i >= lineEndIdx) afterChildren.push(parent.child(i))
      else lineText += inlineText(parent.child(i))
    }

    while (beforeChildren.length > 0 && beforeChildren[0].type.name === 'hardBreak') {
      beforeChildren.shift()
    }
    while (
      afterChildren.length > 0 &&
      afterChildren[afterChildren.length - 1].type.name === 'hardBreak'
    ) {
      afterChildren.pop()
    }
    const hasBefore = beforeChildren.length > 0
    const hasAfter = afterChildren.length > 0

    const blocks: Node[] = []
    if (hasBefore) blocks.push(schema.nodes.paragraph.create(null, beforeChildren))
    blocks.push(schema.nodes.codeBlock.create(null, lineText ? schema.text(lineText) : null))
    if (hasAfter) blocks.push(schema.nodes.paragraph.create(null, afterChildren))
    tr.replaceWith(pStart, pEnd, Fragment.from(blocks))
    return tr
  }

  if (parent.type.name === 'codeBlock') {
    // 代码块内光标所在行 → 转回普通段落
    const text = parent.textContent
    const cur = $pos.parentOffset
    const nlBefore = text.lastIndexOf('\n', cur - 1)
    const nlAfter = text.indexOf('\n', cur)
    const lineStartOff = nlBefore === -1 ? 0 : nlBefore + 1
    const lineEndOff = nlAfter === -1 ? text.length : nlAfter
    const lineText = text.slice(lineStartOff, lineEndOff)
    const beforeText = (nlBefore !== -1 ? text.slice(0, nlBefore) : '').replace(/^\n+/, '')
    const afterText = (nlAfter !== -1 ? text.slice(lineEndOff + 1) : '').replace(/\n+$/, '')
    const hasBefore = beforeText.length > 0
    const hasAfter = afterText.length > 0

    const blocks: Node[] = []
    if (hasBefore)
      blocks.push(
        schema.nodes.codeBlock.create(
          { ...parent.attrs },
          beforeText ? schema.text(beforeText) : null
        )
      )
    blocks.push(schema.nodes.paragraph.create(null, lineText ? schema.text(lineText) : null))
    if (hasAfter)
      blocks.push(
        schema.nodes.codeBlock.create(
          { ...parent.attrs },
          afterText ? schema.text(afterText) : null
        )
      )
    tr.replaceWith(pStart, pEnd, Fragment.from(blocks))
    return tr
  }

  return null
}
