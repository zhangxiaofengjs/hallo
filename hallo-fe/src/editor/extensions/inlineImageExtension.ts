import toolService from '@/utils/toolUtil'
import InlineImageNodeView from '@/editor/extensions/InlineImageNodeView.vue'
import { mergeAttributes, Node } from '@tiptap/core'
import { VueNodeViewRenderer } from '@tiptap/vue-3'

/** 行内图片编辑请求（NodeView 的铅笔按钮 → TipTapInput 的图片编辑对话框） */
export interface InlineImageEditInfo {
  tempId: string
  src: string
  fileName: string
  mimeType: string
}

/** 行内图片节点的 storage 回调（TipTapInput 挂接图片编辑对话框） */
export interface InlineImageStorage {
  onEdit?: (info: InlineImageEditInfo) => void
}

/**
 * 生成一个行内图片节点的 JSON 结构（编辑器插入 / 撤回重编辑恢复共用）。
 * 图片在编辑期内只持有本地 blob 预览（src），真实上传发生在发送时（见 ChatPanelView.sendMessage）。
 */
export function buildInlineImageNodeData(file: File) {
  return {
    type: 'inlineImage',
    attrs: {
      tempId: toolService.getUuid(),
      src: URL.createObjectURL(file),
      fileName: file.name,
      fileSize: file.size,
      mimeType: file.type,
    },
  }
}

/**
 * 行内图片节点：把图片插入文字流中（图文混排）。
 */
export const InlineImage = Node.create<Record<string, never>, InlineImageStorage>({
  name: 'inlineImage',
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
    return [{ tag: 'span[data-type="inline-image"]' }]
  },

  renderHTML({ HTMLAttributes }) {
    return [
      'span',
      mergeAttributes(HTMLAttributes, {
        'data-type': 'inline-image',
        class: 'inline-image-node',
      }),
      ['img', { src: HTMLAttributes.src, class: 'inline-image-thumb', draggable: 'true' }],
    ]
  },

  markdownTokenName: 'image',
  parseMarkdown(token, h) {
    return h.createNode('inlineImage', {
      src: token.href || '',
      fileName: token.text || null,
      tempId: toolService.getUuid(),
    })
  },
  renderMarkdown(node) {
    const src = node.attrs?.src ? String(node.attrs.src) : ''
    const alt = node.attrs?.fileName ? String(node.attrs.fileName) : ''
    return `![${alt}](${src})`
  },

  addStorage() {
    return { onEdit: undefined }
  },

  addNodeView() {
    return VueNodeViewRenderer(InlineImageNodeView)
  },
})
