import toolService from '@/utils/toolUtil'
import { mergeAttributes, Node } from '@tiptap/core'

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
    return ({ node, editor, getPos }) => {
      const dom = document.createElement('span')
      dom.className = 'inline-image-node'
      dom.dataset.type = 'inline-image'

      const img = document.createElement('img')
      img.className = 'inline-image-thumb'
      img.draggable = true
      img.src = node.attrs.src
      dom.appendChild(img)

      // 注意：wrapper 不能设 contenteditable=false —— 浏览器（尤其 Chrome）不渲染与
      // contenteditable=false 行内元素相邻的光标（插入图片后看不见光标）。
      // 与 mention 节点一致：wrapper 保持可编辑，仅按钮区设 contenteditable=false 防编辑，
      // mousedown.prevent 阻止按钮点击把编辑器光标/选区移走。
      const actions = document.createElement('span')
      actions.className = 'inline-image-actions'
      actions.setAttribute('contenteditable', 'false')

      const editBtn = document.createElement('button')
      editBtn.type = 'button'
      editBtn.className = 'inline-image-btn'
      editBtn.title = '编辑图片'
      editBtn.textContent = '✎'
      editBtn.addEventListener('mousedown', (e) => e.preventDefault())
      editBtn.addEventListener('click', () => {
        ;(editor.storage as InlineImageStorage).onEdit?.({
          tempId: node.attrs.tempId,
          src: node.attrs.src,
          fileName: node.attrs.fileName || 'image.png',
          mimeType: node.attrs.mimeType || '',
        })
      })
      actions.appendChild(editBtn)

      const delBtn = document.createElement('button')
      delBtn.type = 'button'
      delBtn.className = 'inline-image-btn'
      delBtn.title = '删除'
      delBtn.textContent = '✕'
      delBtn.addEventListener('mousedown', (e) => e.preventDefault())
      delBtn.addEventListener('click', () => {
        const pos = getPos()
        if (typeof pos === 'number' && pos >= 0) {
          editor.view.dispatch(editor.state.tr.delete(pos, pos + node.nodeSize))
        }
        // 节点已删除，本地预览 URL 不再被引用，回收
        const src = node.attrs.src
        if (typeof src === 'string' && src.startsWith('blob:')) {
          URL.revokeObjectURL(src)
        }
      })
      actions.appendChild(delBtn)

      dom.appendChild(actions)

      return {
        dom,
        // 编辑图片替换 src 后（setNodeMarkup），主动同步 <img>
        update(nextNode) {
          if (nextNode.type.name !== 'inlineImage') return false
          if (nextNode.attrs.src !== node.attrs.src) {
            img.src = nextNode.attrs.src
          }
          node = nextNode
          return true
        },
        // 忽略 PM 对子 DOM 的变更接管：按钮/缩略图都由本视图自行维护
        ignoreMutation: () => true,
      }
    }
  },
})
