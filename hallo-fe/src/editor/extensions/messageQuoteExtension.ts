import { MessageSegmentType } from '@/enums/messageEnum'
import type { MessageSegment, QuoteSegment } from '@/types/message'
import MessageQuoteNodeView from '@/editor/extensions/MessageQuoteNodeView.vue'
import { normalizeQuoteContent } from '@/utils/messageTextUtil'
import { Node } from '@tiptap/core'
import { VueNodeViewRenderer } from '@tiptap/vue-3'

/** Chrome Windows 在引用块后的空白段落会漏掉 IME 提交，用零宽字符稳定输入上下文 */
export const IME_INPUT_GUARD = '\u200b'

/**
 * 输入框内的只读引用卡片节点。
 *
 * <p>快照（发送者/时间/结构化内容段）直接存在节点 attrs 里：
 * - 显示不需要查询原消息，原消息删除/撤回后仍可展示；
 * - 发送时 `TipTapEditor.getSegments()` 把它转成 QUOTE 段，不并入 markdown；
 * - 撤回重编辑时由存储的 QUOTE 段还原成该节点。
 */
export const MessageQuote = Node.create({
  name: 'messageQuote',
  group: 'block',
  atom: true,
  selectable: true,
  draggable: false,

  addAttributes() {
    return {
      messageId: { default: null },
      fromUid: { default: null },
      fromNickname: { default: null },
      fromAvatar: { default: null },
      timestamp: { default: null },
      content: { default: () => [] as MessageSegment[] },
    }
  },

  parseHTML() {
    return [
      {
        tag: 'div[data-type="message-quote"]',
        getAttrs: (element) => {
          const el = element as HTMLElement
          const messageId = Number(el.getAttribute('data-message-id'))
          const timestamp = Number(el.getAttribute('data-timestamp'))
          let content: unknown = []
          const rawContent = el.getAttribute('data-content') || ''
          try {
            content = rawContent ? JSON.parse(rawContent) : []
          } catch {
            content = []
          }
          return {
            messageId: Number.isFinite(messageId) && messageId > 0 ? messageId : null,
            fromUid: el.getAttribute('data-from-uid') || '',
            fromNickname: el.getAttribute('data-from-nickname') || '',
            fromAvatar: el.getAttribute('data-from-avatar') || null,
            timestamp: Number.isFinite(timestamp) ? timestamp : 0,
            content: normalizeQuoteContent(content),
          }
        },
      },
    ]
  },

  renderHTML({ node }) {
    return [
      'div',
      {
        'data-type': 'message-quote',
        'data-message-id': node.attrs.messageId ?? '',
        'data-from-uid': node.attrs.fromUid ?? '',
        'data-from-nickname': node.attrs.fromNickname ?? '',
        'data-from-avatar': node.attrs.fromAvatar ?? '',
        'data-timestamp': node.attrs.timestamp ?? 0,
        'data-content': JSON.stringify(node.attrs.content ?? []),
      },
    ]
  },

  addNodeView() {
    return VueNodeViewRenderer(MessageQuoteNodeView)
  },
})

/** QUOTE 段 → 编辑器只读引用节点（插入引用 / 撤回重编辑共用） */
export function quoteSegmentToNode(segment: QuoteSegment) {
  return {
    type: 'messageQuote',
    attrs: {
      messageId: segment.messageId && segment.messageId > 0 ? segment.messageId : null,
      fromUid: segment.fromUid || '',
      fromNickname: segment.fromNickname || segment.fromUid || '',
      fromAvatar: segment.fromAvatar ?? null,
      timestamp: segment.timestamp || 0,
      content: normalizeQuoteContent(segment.content),
    },
  }
}

/** 旧草稿/旧快照里可能残留 TEXT 段；发往后端前转成转义后的 MARKDOWN（后端已无 TEXT 类型） */
const escapePlainText = (text: string) =>
  text
    .replace(/([\\`*_~<>])/g, '\\$1')
    .replace(/\[/g, '\\[')
    .replace(/\]/g, '\\]')

function normalizeForTransport(content: unknown): MessageSegment[] {
  return normalizeQuoteContent(content).map((segment) => {
    if (segment.type === MessageSegmentType.TEXT) {
      return { type: MessageSegmentType.MARKDOWN, content: escapePlainText(segment.content) }
    }
    if (segment.type === MessageSegmentType.QUOTE) {
      return { ...segment, content: normalizeForTransport(segment.content) }
    }
    return segment
  })
}

/** 编辑器引用节点 attrs → QUOTE 段（TipTapEditor.getSegments 用） */
export function messageQuoteNodeToSegment(attrs: Record<string, unknown>): QuoteSegment {
  const messageId = Number(attrs.messageId)
  return {
    type: MessageSegmentType.QUOTE,
    messageId: Number.isFinite(messageId) && messageId > 0 ? messageId : undefined,
    fromUid: String(attrs.fromUid ?? ''),
    fromNickname: String(attrs.fromNickname ?? ''),
    fromAvatar: attrs.fromAvatar ? String(attrs.fromAvatar) : undefined,
    timestamp: Number(attrs.timestamp) || 0,
    content: normalizeForTransport(attrs.content),
  }
}
