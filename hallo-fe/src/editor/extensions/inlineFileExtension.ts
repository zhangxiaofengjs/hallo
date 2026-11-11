import { isFileUrl } from '@/utils/fileUtil'
import toolService from '@/utils/toolUtil'
import InlineFileNodeView from '@/editor/extensions/InlineFileNodeView.vue'
import { mergeAttributes, Node } from '@tiptap/core'
import { VueNodeViewRenderer } from '@tiptap/vue-3'

/**
 * 行内文件节点：把待发送/还原的普通文件（非图片）作为行内文字混排在消息流中（与行内图片同构）。
 */
export function buildInlineFileNodeData(file: File) {
  return {
    type: 'inlineFile',
    attrs: {
      tempId: toolService.getUuid(),
      src: URL.createObjectURL(file),
      fileName: file.name,
      fileSize: file.size,
      mimeType: file.type,
    },
  }
}

export const InlineFile = Node.create({
  name: 'inlineFile',
  priority: 1100,
  group: 'inline',
  inline: true,
  atom: true,
  selectable: true,
  draggable: true,

  addAttributes() {
    return {
      tempId: { default: null },
      src: { default: null },
      fileName: { default: null },
      fileSize: { default: null },
      mimeType: { default: null },
    }
  },

  parseHTML() {
    return [{ tag: 'span[data-type="inline-file"]' }]
  },

  renderHTML({ HTMLAttributes }) {
    return [
      'span',
      mergeAttributes(HTMLAttributes, {
        'data-type': 'inline-file',
        class: 'inline-file-node',
      }),
      [
        'span',
        { class: 'inline-file-label', contenteditable: 'false' },
        HTMLAttributes.fileName || '',
      ],
    ]
  },

  markdownTokenName: 'link',
  parseMarkdown(token, h) {
    const href = token.href || ''
    if (isFileUrl(href)) {
      return h.createNode('inlineFile', {
        src: href,
        fileName: (token.text || '').replace(/\\([[\]()\\])/g, '$1') || '文件',
        tempId: toolService.getUuid(),
      })
    }
    // 非文件链接：本扩展 priority 高于 Link，'link' token 只会走到本 handler（无回退），
    // 必须在此自行处理，否则链接内容会丢失。逻辑与 Link.parseMarkdown 等价
    return h.applyMark('link', h.parseInline(token.tokens || []), {
      href: token.href,
      title: token.title || null,
    })
  },
  renderMarkdown(node) {
    const src = node.attrs?.src ? String(node.attrs.src) : ''
    const label = (node.attrs?.fileName ? String(node.attrs.fileName) : '文件').replace(
      /([\\[\]])/g,
      '\\$1'
    )
    return `[${label}](${src.replace(/([\\()])/g, '\\$1')})`
  },

  addNodeView() {
    return VueNodeViewRenderer(InlineFileNodeView)
  },
})
