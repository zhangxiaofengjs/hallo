import { isSystemFileUrl } from '@/utils/fileUtil'
import { fileNameFromUrl, unescapeMarkdown } from '@/utils/markdownMediaUtil'
import toolService from '@/utils/toolUtil'
import { mergeAttributes, Node } from '@tiptap/core'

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
    if (isSystemFileUrl(href)) {
      return h.createNode('inlineFile', {
        src: href,
        fileName: unescapeMarkdown(token.text || '') || fileNameFromUrl(href),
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
    const label = (
      node.attrs?.fileName ? String(node.attrs.fileName) : fileNameFromUrl(src)
    ).replace(/([\\[\]])/g, '\\$1')
    return `[${label}](${src.replace(/([\\()])/g, '\\$1')})`
  },

  addNodeView() {
    return ({ node, editor, getPos }) => {
      const dom = document.createElement('span')
      dom.className = 'inline-file-node'
      dom.dataset.type = 'inline-file'

      // 文件名文字：contenteditable=false 防止光标落入、逐字编辑文件 chip；
      // wrapper 本身保持可编辑（与行内图片一致，保证插入后光标可见，见 inlineImageExtension 注释）。
      const label = document.createElement('span')
      label.className = 'inline-file-label'
      label.setAttribute('contenteditable', 'false')
      const fileName = node.attrs.fileName || fileNameFromUrl(node.attrs.src || '')
      label.textContent = fileName
      // 文件名超长会被省略号截断，title 保证悬停可看全名
      label.title = fileName
      dom.appendChild(label)

      // ✕ 删除按钮：常显（非 hover 才出现）、与文件名同一行，落在 chip 背景色内部 —— 样式见 ChatInputArea.vue
      const delBtn = document.createElement('button')
      delBtn.type = 'button'
      delBtn.className = 'inline-file-btn'
      delBtn.title = '删除'
      delBtn.setAttribute('aria-label', '删除文件')
      delBtn.setAttribute('contenteditable', 'false')
      delBtn.textContent = '✕'
      delBtn.addEventListener('mousedown', (e) => e.preventDefault())
      delBtn.addEventListener('click', () => {
        const pos = getPos()
        if (typeof pos === 'number' && pos >= 0) {
          editor.view.dispatch(editor.state.tr.delete(pos, pos + node.nodeSize))
        }
        const src = node.attrs.src
        if (typeof src === 'string' && src.startsWith('blob:')) {
          URL.revokeObjectURL(src)
        }
      })
      dom.appendChild(delBtn)

      return {
        dom,
        update(nextNode) {
          if (nextNode.type.name !== 'inlineFile') return false
          if (nextNode.attrs.fileName !== node.attrs.fileName) {
            const nextName = nextNode.attrs.fileName || fileNameFromUrl(nextNode.attrs.src || '')
            label.textContent = nextName
            label.title = nextName
          }
          node = nextNode
          return true
        },
        ignoreMutation: () => true,
      }
    }
  },
})
