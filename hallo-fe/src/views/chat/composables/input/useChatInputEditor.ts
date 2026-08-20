import { globalToast } from '@/composables/useToast'
import { MessageSegmentType } from '@/enums/messageEnum'
import { useLoginUserStore } from '@/stores/loginUserStore'
import type {
  CodeSegment,
  LinkSegment,
  MentionAllSegment,
  MentionSegment,
  MessageSegment,
  TextSegment,
} from '@/types/message'
import type { User } from '@/types/user'
import { resolveAvatarUrl } from '@/utils/avatarUtil'
import { MENTION_ALL_TEXT } from '@/utils/mentionUtil'
import CharacterCount from '@tiptap/extension-character-count'
import Mention from '@tiptap/extension-mention'
import Placeholder from '@tiptap/extension-placeholder'
import Strike from '@tiptap/extension-strike'
import type { Node } from '@tiptap/pm/model'
import { Fragment, Slice } from '@tiptap/pm/model'
import type { EditorState, Transaction } from '@tiptap/pm/state'
import { TextSelection } from '@tiptap/pm/state'
import StarterKit from '@tiptap/starter-kit'
import { useEditor } from '@tiptap/vue-3'
import { storeToRefs } from 'pinia'
import { computed, nextTick, onMounted, ref, watch, type Ref } from 'vue'
import { LinkWithPasteRespect } from './linkExtension'

const MAX_TEXT_LENGTH = 5000
const MENTION_ALL_ID = 'all'
/** 支持的 inline 文字样式（对应 ProseMirror mark type），序列化时仅保留这些 */
const TEXT_MARKS = new Set(['bold', 'italic', 'strike', 'underline'])

/**
 * 归一化剪贴板纯文本：统一换行符为 \n，并去掉首尾的空行。
 * 复制来源（文件/编辑器/网页）常带结尾换行，若保留会在粘贴后多出空行；中间空行保留（用户可见内容）。
 * 正常粘贴（clipboardTextParser）与超限截断（handlePaste）共用，保证两条路径的空行行为一致。
 */
const normalizePasteText = (raw: string) =>
  raw.replace(/\r\n/g, '\n').replace(/\r/g, '\n').replace(/^\n+|\n+$/g, '')

interface MentionListItem {
  id: string
  label?: string
  nickname: string
  account?: string
  avatar?: string
  uid?: string
  mentionAll?: boolean
}

export interface UseChatInputEditorOptions {
  /** 父级草稿（存 TipTap JSON 字符串），编辑器与父级双向同步 */
  modelValue: Ref<string>
  /** 可 @ 的成员列表（仅群聊传入） */
  mentionUsers: Ref<User[]>
  /** 是否允许 @所有人（仅群聊） */
  enableMentionAll: Ref<boolean>
  placeholder: Ref<string>
  /** 发送消息（Enter / 代码块内 Enter） */
  onSend: () => void
  /** 编辑器内容变化 → 父级草稿（存 JSON 字符串） */
  onUpdateModelValue: (json: string) => void
  /** 粘贴文件时回调 */
  onFileAdd: (files: File[] | FileList) => void
}

/**
 * ChatInputArea 的 TipTap 编辑器核心：编辑器实例、@ 成员选择器、文字样式命令、
 * 行级代码块、段序列化（JSON → MessageSegment[]）、草稿同步等。
 * 上/下方工具栏的 UI 状态见 useChatFormatToolbar / useChatToolbar。
 */
export function useChatInputEditor(options: UseChatInputEditorOptions) {
  const {
    modelValue,
    mentionUsers,
    enableMentionAll,
    placeholder,
    onSend,
    onUpdateModelValue,
    onFileAdd,
  } = options

  // 当前登录用户（用于判断 @ 是否指向自己，渲染时与 @所有人 保持相同样式）
  const { user: loginUser } = storeToRefs(useLoginUserStore())

  // ========== @ 成员选择器 ==========
  const mentionPanel = ref(false)
  const mentionIndex = ref(0)
  const mentionPanelRef = ref<HTMLDivElement>()
  const mentionPanelStyle = ref<{ left: string; top: string }>({ left: '0px', top: '0px' })
  const mentionFilter = ref('')
  const mentionCommand = ref<((item: MentionListItem) => void) | null>(null)
  const mentionRange = ref<{ from: number; to: number } | null>(null)

  /** 按查询词过滤可 @ 成员（含 @所有人），与 suggestion.items 共用同一套过滤逻辑 */
  const getFilteredItems = (q: string): MentionListItem[] => {
    const query = q.trim().toLowerCase()
    const items: MentionListItem[] = []
    if (enableMentionAll.value && (!query || MENTION_ALL_TEXT.toLowerCase().includes(query))) {
      items.push({
        id: MENTION_ALL_ID,
        nickname: MENTION_ALL_TEXT,
        label: MENTION_ALL_TEXT,
        mentionAll: true,
      })
    }
    for (const u of mentionUsers.value) {
      if (
        !query ||
        (u.nickname || '').toLowerCase().includes(query) ||
        (u.account || '').toLowerCase().includes(query)
      ) {
        items.push({
          id: u.uid,
          uid: u.uid,
          nickname: u.nickname || u.uid,
          label: u.nickname || u.uid,
          account: u.account,
          avatar: resolveAvatarUrl(u.avatar),
        })
      }
    }
    return items
  }

  const listItems = computed<MentionListItem[]>(() => getFilteredItems(mentionFilter.value))

  const closeMention = () => {
    mentionPanel.value = false
    mentionFilter.value = ''
    mentionIndex.value = 0
    mentionCommand.value = null
    mentionRange.value = null
  }

  const positionMentionPanel = () => {
    if (!mentionPanel.value || !mentionPanelRef.value || !editor.value || !mentionRange.value)
      return
    const coords = editor.value.view.coordsAtPos(mentionRange.value.from)
    if (!coords) return

    const panel = mentionPanelRef.value
    const wrapper = panel.parentElement
    if (!wrapper) return

    const wrapperRect = wrapper.getBoundingClientRect()
    const left = coords.left - wrapperRect.left
    const top = coords.top - wrapperRect.top - panel.offsetHeight - 6

    mentionPanelStyle.value = {
      left: `${Math.max(4, left)}px`,
      top: `${top}px`,
    }
  }

  const selectItem = (item: MentionListItem) => {
    if (mentionCommand.value) {
      mentionCommand.value(item)
    }
    closeMention()
  }

  /** 键盘/鼠标切换高亮项时，把活动项滚动到面板可视区域内（成员较多面板可滚动） */
  const scrollMentionIntoView = () => {
    const panel = mentionPanelRef.value
    if (!panel) return
    const active = panel.querySelector<HTMLElement>('.mention-item-active')
    if (!active) return
    const panelTop = panel.getBoundingClientRect().top
    const panelBottom = panel.getBoundingClientRect().bottom
    const activeTop = active.getBoundingClientRect().top
    const activeBottom = active.getBoundingClientRect().bottom
    if (activeTop < panelTop) {
      panel.scrollTop -= panelTop - activeTop
    } else if (activeBottom > panelBottom) {
      panel.scrollTop += activeBottom - panelBottom
    }
  }

  watch(mentionIndex, () => {
    if (mentionPanel.value) {
      nextTick(scrollMentionIntoView)
    }
  })

  /** 输入过滤词后高亮回到第一项：否则原高亮项可能因列表变短越界，蓝色焦点丢失 */
  watch(mentionFilter, () => {
    if (!mentionPanel.value) return
    mentionIndex.value = 0
  })

  // ========== 粘贴（文件 / 文本超限截断） ==========
  const handlePaste = (event: ClipboardEvent) => {
    const items = event.clipboardData?.items
    if (items) {
      for (let i = 0; i < items.length; i++) {
        if (items[i].kind === 'file') {
          event.preventDefault()
          const file = items[i].getAsFile()
          if (file) {
            onFileAdd([file])
          }
          return true
        }
      }
    }
    // 纯文本粘贴会使总字数超过 MAX_TEXT_LENGTH 时：截断到剩余额度后插入，并给出提示。
    let text = event.clipboardData?.getData('text/plain')
    const ed = editor.value
    if (text && ed) {
      // 统一换行符并去掉首尾空行，保证截断路径与正常粘贴的空行行为一致
      text = normalizePasteText(text)
      // 与 CharacterCount 同一套计数（textBetween + text.length），保证和 limit 判断一致
      const charCount = (
        ed.storage as unknown as {
          characterCount?: { characters?: () => number }
        }
      ).characterCount
      const currentChars = charCount?.characters ? charCount.characters() : ed.getText().length
      // 粘贴会替换当前选区（无选区时 selectedLen = 0），以"替换后的净字数"判断是否超限：
      // 净字数 = 当前总字数 - 被替换选区字数 + 粘贴文本长度。若仍按 当前总字数 + 粘贴长度 判断，
      const { from, to } = ed.state.selection
      const selectedLen =
        from === to ? 0 : (ed.state.doc.textBetween(from, to, void 0, ' ') ?? '').length
      if (currentChars - selectedLen + text.length > MAX_TEXT_LENGTH) {
        event.preventDefault()
        const keep = Math.max(0, MAX_TEXT_LENGTH - currentChars + selectedLen)
        const truncated = keep > 0 ? text.slice(0, keep) : ''
        if (truncated) {
          // 当 HTML（<div> 被当标签吞掉、&lt; 解码等），实际字数 < 截断额度，导致截断后还能继续输入。
          const tr = ed.state.tr
          tr.insertText(truncated, from, to)
          ed.view.dispatch(tr)
        }
        globalToast.warning(`消息不能超过 ${MAX_TEXT_LENGTH} 字，粘贴内容已截断`)
        return true
      }
    }
    return false
  }

  // ========== TipTap Editor ==========
  const editor = useEditor({
    editorProps: {
      handleKeyDown: (_view, event) => {
        // 中文输入法组合期间（选字/换行确认）不拦截，交给浏览器处理
        if (event.isComposing) return false
        if (mentionPanel.value) {
          if (event.key === 'Escape') {
            event.preventDefault()
            closeMention()
            return true
          }
          if (event.key === 'ArrowUp' || event.key === 'ArrowDown') {
            if (listItems.value.length > 0) {
              event.preventDefault()
              const dir = event.key === 'ArrowDown' ? 1 : -1
              mentionIndex.value =
                (mentionIndex.value + dir + listItems.value.length) % listItems.value.length
              return true
            }
          }
          if (event.key === 'Enter' && !event.shiftKey) {
            event.preventDefault()
            if (listItems.value.length > 0) {
              selectItem(listItems.value[mentionIndex.value])
            } else {
              closeMention()
            }
            return true
          }
        }
        // 选区覆盖 @ 成员或链接时禁用文字样式快捷键（@ 与链接都不支持样式 mark，
        // 避免"部分变粗"以及"编辑时能加粗、发出去却丢样式"的假象）。
        // 同时禁用行级代码块切换 Ctrl+Alt+C（代码块是纯文本，@ 成员/链接塞进去会丢失）。
        // 删除线的新快捷键是 Ctrl+Alt+S（Ctrl+Shift+S 已让给浏览器网页截图）
        if (selectionHasProtectedNode.value) {
          const k = event.key.toLowerCase()
          const mod = event.ctrlKey || event.metaKey
          if (
            mod &&
            (k === 'b' ||
              k === 'i' ||
              k === 'u' ||
              (k === 's' && event.altKey) ||
              (k === 'c' && event.altKey))
          ) {
            event.preventDefault()
            return true
          }
        }
        // Ctrl+Alt+C / ⌘⌥C：行级代码块切换（仅转换选区覆盖的行或光标所在行），
        // 覆盖 StarterKit 内置 keymap（内置命令会把整个父块变成代码块）
        if (event.key.toLowerCase() === 'c' && event.altKey && (event.ctrlKey || event.metaKey)) {
          event.preventDefault()
          toggleCodeBlock()
          return true
        }
        if (event.key === 'Enter' && !event.ctrlKey && !event.altKey && !event.metaKey) {
          const inCodeBlock = editor.value?.isActive('codeBlock') ?? false
          // Shift+Enter：普通文本交给默认 hardBreak；代码块内用 newlineInCode 在块内插入换行
          // （splitBlock 会把代码块拆成两个块，不能用来换行）
          if (event.shiftKey) {
            if (inCodeBlock) {
              event.preventDefault()
              editor.value?.commands.newlineInCode()
              return true
            }
            return false
          }
          // 纯 Enter：代码块内同样发送消息（与普通文本一致，换行统一用 Shift+Enter）
          event.preventDefault()
          onSend()
          return true
        }
        return false
      },
      handlePaste: (_view, event) => {
        return handlePaste(event)
      },
      // 自定义纯文本粘贴解析：保留中间空行，且不引入段落边界。
      // PM 默认按 \n+ 切分会把连续空行吞掉（"第一行\n\n\n第二行" 只剩两段，空行消失）；
      // 而本应用消息序列化（getSegments）把段落边界当作无（段与段之间不产换行），只有 hardBreak 才产 \n，
      // 所以多段落结构反而会在发送时丢换行。这里归一化后按 \n 拆成"同一段落内 text + hardBreak"，
      // 序列化精确得到字面 \n：中间空行保留、首尾空行剔除，且与 handlePaste 的截断路径（insertText 字面 \n）完全一致。
      clipboardTextParser: (text, context, _plainText, view) => {
        const { schema } = view.state
        const marks = context.marks()
        const nodes: Node[] = []
        normalizePasteText(text)
          .split('\n')
          .forEach((line, i) => {
            if (i > 0) nodes.push(schema.nodes.hardBreak.create())
            if (line) nodes.push(schema.text(line, marks))
          })
        return new Slice(Fragment.fromArray([schema.nodes.paragraph.create(null, nodes)]), 0, 0)
      },
      // 粘贴来自网页的链接时，Chromium 会把计算样式内联进 <a>（如 text-decoration: underline），
      // 被 Underline 等扩展的 style parse 规则解析成文字样式 mark。链接不参与文字样式（见 selectionHasProtectedNode），
      // 这里在插入前去掉链接文本上的 bold/italic/strike/underline mark——避免"编辑时能看见、发出去却丢"的假象，
      // 也避免输入框内链接自带下划线。非链接的正文样式原样保留。
      transformPasted: (slice) => {
        const schema = slice.content.firstChild?.type.schema
        if (!schema || !slice.content.size) return slice
        const linkType = schema.marks.link
        if (!linkType) return slice
        const stripStylesFromLinks = (frag: Fragment): Fragment => {
          const children: Node[] = []
          frag.forEach((child) => {
            if (child.isText) {
              if (child.marks.some((m) => m.type === linkType)) {
                const kept = child.marks.filter(
                  (m) => m.type === linkType || !TEXT_MARKS.has(m.type.name)
                )
                children.push(child.mark(kept))
              } else {
                children.push(child)
              }
            } else if (child.content.size > 0) {
              children.push(child.copy(stripStylesFromLinks(child.content)))
            } else {
              children.push(child)
            }
          })
          return Fragment.fromArray(children)
        }
        return new Slice(stripStylesFromLinks(slice.content), slice.openStart, slice.openEnd)
      },
      // 粘贴网址（被识别成链接）后继续输入：新内容不应并入链接，应为普通文本。
      // ProseMirror 默认继承光标处的 marks，link mark 会顺着输入一直延续；这里在链接边界处
      // （光标任一侧不在链接内）手动插入不带 link mark 的文本，只有光标在链接正中间才保留继承
      handleTextInput: (view, from, to, text) => {
        const link = view.state.schema.marks.link
        if (!link) return false
        const $from = view.state.doc.resolve(from)
        if (!$from.marks().some((m) => m.type === link)) return false
        const $to = view.state.doc.resolve(to)
        const beforeInLink =
          from > $from.start() && view.state.doc.rangeHasMark(from - 1, from, link)
        const afterInLink = to < $to.end() && view.state.doc.rangeHasMark(to, to + 1, link)
        if (beforeInLink && afterInLink) return false
        const marks = $from.marks().filter((m) => m.type !== link)
        const tr = view.state.tr
        tr.setStoredMarks(marks)
        tr.insertText(text, from, to)
        view.dispatch(tr)
        return true
      },
      // 从网页复制链接粘贴时，剪贴板 HTML 常为 <a href="网址">页面标题</a>，ProseMirror 粘贴解析会
      // 保留 <a> 为 link mark（文字=标题、href=网址）。发送时拆成 LINK segment（content=标题, href=网址），
      // 气泡渲染为带页面标题的可点链接——因此不再改写 <a>，标题原样保留。
    },
    extensions: [
      // 加粗/斜体/下划线/代码块均由 StarterKit v3.29 内置（含 markdown 输入规则），不再单独注册；
      // 删除线单独注册（见下方 Strike），以便去掉与网页截图冲突的 Mod-Shift-s 快捷键
      StarterKit.configure({
        code: false,
        horizontalRule: false,
        blockquote: false,
        heading: false,
        bulletList: false,
        orderedList: false,
        listItem: false,
        paragraph: {
          HTMLAttributes: { class: 'chat-paragraph' },
        },
        // 删除线不在 StarterKit 里注册，改用下方自定义 Strike（快捷键从 Mod-Shift-s 改为 Mod-Alt-s）：
        // Ctrl+Shift+S 会被浏览器/网页截图占用，编辑器不该拦截
        strike: false,
        // 链接：StarterKit 内置 link 在此禁用，改用下方 LinkWithPasteRespect（自定义粘贴规则，
        // 避免"链接+正文"粘贴时正文被误加链接；linkOnPaste/autolink 等配置见其注册处）
        link: false,
        dropcursor: false,
        // 关闭 StarterKit 自带的 trailingNode：它会在文档以 codeBlock 等非文本块结尾时自动追加空段落，
        // 导致"行转代码块"后下方多出一行空内容。本输入框 Enter 即发送、结构由 toggle 自行管理，无需该保证。
        trailingNode: false,
      }),
      // markdownLinks 关闭避免 [text](url) 被悄悄转成链接。"粘贴后继续输入"的问题由 handleTextInput 处理。
      // openOnClick 关闭：输入框内的链接点击不跳转（避免编辑时误点打开新标签页），点进去只是放光标
      LinkWithPasteRespect.configure({
        linkOnPaste: false,
        autolink: false,
        markdownLinks: false,
        openOnClick: false,
      }),
      // 删除线：保留 toggleStrike 命令与 ~~xx~~ markdown 输入规则，但把快捷键从 Mod-Shift-s 改为
      // Mod-Alt-s —— 否则编辑框聚焦时按 Ctrl+Shift+S 会被拦截成删除线，网页截图等浏览器快捷键无法触发
      Strike.extend({
        addKeyboardShortcuts() {
          return { 'Mod-Alt-s': () => this.editor.commands.toggleStrike() }
        },
      }),
      Placeholder.configure({
        placeholder: () => placeholder.value,
      }),
      CharacterCount.configure({
        limit: MAX_TEXT_LENGTH,
      }),
      Mention.configure({
        HTMLAttributes: { class: 'mention-node' },
        renderHTML({ options, node }) {
          const uid = node.attrs.id || ''
          if (uid === MENTION_ALL_ID) {
            return [
              'span',
              { ...options.HTMLAttributes, 'data-type': 'mention', 'data-mention-all': 'true' },
              `@${MENTION_ALL_TEXT}`,
            ]
          }
          const member = mentionUsers.value.find((u) => u.uid === uid)
          const label = node.attrs.label || member?.nickname || uid
          // @自己 与 @所有人 同色（与消息气泡里的 mention-self 保持一致）
          const isSelf = uid === loginUser.value?.uid
          return [
            'span',
            {
              ...options.HTMLAttributes,
              'data-type': 'mention',
              ...(isSelf ? { 'data-mention-self': 'true' } : {}),
            },
            `@${label}`,
          ]
        },
        suggestion: {
          char: '@',
          // @ 前无需空格，任意位置都可触发成员选择
          allowedPrefixes: null,
          items: ({ query }) => {
            mentionFilter.value = query
            return getFilteredItems(query)
          },
          allow: ({ editor: ed, range }) => {
            // 聚焦在代码块内时不触发 @ 面板：代码块只能含纯文本，插入 @ 成员会退化为普通文本
            if (ed.isActive('codeBlock')) return false
            if (range.to > range.from + 200) {
              ed.commands.deleteRange(range)
              return false
            }
            return true
          },
          render: () => ({
            onStart: (props) => {
              mentionCommand.value = props.command
              mentionRange.value = props.range
              mentionFilter.value = props.query
              mentionPanel.value = true
              mentionIndex.value = 0
              nextTick(() => positionMentionPanel())
            },
            onUpdate: (props) => {
              // 重新抓取 command/range：避免选中时用 onStart 的旧 range 只替换 @、残留检索文本
              mentionCommand.value = props.command
              mentionRange.value = props.range
              mentionFilter.value = props.query
              nextTick(() => positionMentionPanel())
            },
            onExit: () => {
              closeMention()
            },
          }),
        },
      }),
    ],
  })

  // ========== 文字样式切换（工具栏按钮） ==========
  const toggleBold = () => editor.value?.chain().focus().toggleBold().run()
  const toggleItalic = () => editor.value?.chain().focus().toggleItalic().run()
  const toggleStrike = () => editor.value?.chain().focus().toggleStrike().run()
  const toggleUnderline = () => editor.value?.chain().focus().toggleUnderline().run()
  // ========== 行级代码块切换（仅转换选区覆盖的行或光标所在行） ==========
  // 与 StarterKit 内置 toggleCodeBlock（整段转换）不同：本实现把段落按 hardBreak 切成行，
  // 只把选区覆盖（或光标所在）的行在 段落<->代码块 之间转换，其余行保持原样。
  // 选区跨多个父块时返回 null（放弃转换，避免整段误伤）；代码块不会包含 mention 等非文本内容。
  const buildLineCodeBlockTr = (state: EditorState): Transaction | null => {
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

  /** 行级代码块切换：选中行/光标所在行 在 段落<->代码块 间转换；选区跨块时不做任何事 */
  const toggleCodeBlock = () => {
    const ed = editor.value
    if (!ed) return
    ed.commands.focus()
    const tr = buildLineCodeBlockTr(ed.state)
    if (!tr) return
    ed.view.dispatch(tr)
  }

  /** 光标是否位于代码块内：代码块中不支持加粗/斜体等文字样式 mark，对应按钮禁用（editor.state 是响应式 ref，选区变化自动更新） */
  const isCodeBlockActive = computed(() => editor.value?.isActive('codeBlock') ?? false)
  /** 选区是否覆盖 @ 成员或链接：这两者都不支持文字样式 mark（@ 成员避免"部分变粗"；
   *  链接避免"编辑时能加粗、发出去却丢样式"的假象——序列化时链接段的其他样式 mark 会被丢弃），
   *  跨它们选中时禁用样式/代码块按钮与快捷键 */
  const selectionHasProtectedNode = computed(() => {
    const ed = editor.value
    if (!ed) return false
    const { from, to } = ed.state.selection
    let hit = false
    ed.state.doc.nodesBetween(from, to, (node) => {
      if (hit) return false
      if (node.type.name === 'mention') {
        hit = true
        return false
      }
      if (node.isText && node.marks.some((m) => m.type.name === 'link')) {
        hit = true
        return false
      }
      return true
    })
    return hit
  })

  // ========== 从编辑器 JSON 提取 MessageSegment[] ==========
  const getSegments = (): MessageSegment[] => {
    if (!editor.value) return []
    const json = editor.value.getJSON()
    const segments: MessageSegment[] = []

    const processContent = (content: any[]) => {
      // 段落内累积的文本样式片段（跨段落共享，供 flushText 输出）
      let textParts: string[] = []
      let currentMarks: string[] | undefined

      /** 把累积的文本片段输出为一个 TEXT 段（携带当前样式），并重置累积器 */
      const flushText = () => {
        if (textParts.length > 0) {
          const textSeg: TextSegment = {
            type: MessageSegmentType.TEXT,
            content: textParts.join(''),
          }
          if (currentMarks && currentMarks.length > 0) {
            textSeg.marks = currentMarks
          }
          segments.push(textSeg)
          textParts = []
          currentMarks = undefined
        }
      }

      for (const node of content) {
        // 代码块：块级节点，独立成段（保留多行文本与可选语言）
        if (node.type === 'codeBlock') {
          flushText()
          const codeSeg: CodeSegment = {
            type: MessageSegmentType.CODE,
            content: (node.content ?? [])
              .map((t: any) => (typeof t.text === 'string' ? t.text : ''))
              .join(''),
          }
          if (node.attrs?.language) {
            codeSeg.language = node.attrs.language
          }
          segments.push(codeSeg)
          continue
        }

        if (node.type === 'paragraph' && node.content) {
          for (const item of node.content) {
            if (item.type === 'text') {
              // 链接段：linkOnPaste 打上的 link mark 优先于文字样式，独立成 LINK segment
              const linkMark = (item.marks ?? []).find((m: { type?: string }) => m.type === 'link')
              const linkHref = linkMark?.attrs?.href as string | undefined
              if (linkHref && item.text) {
                flushText()
                segments.push({
                  type: MessageSegmentType.LINK,
                  content: item.text,
                  href: linkHref,
                } as LinkSegment)
                continue
              }
              const marks = (item.marks ?? [])
                .map((m: { type?: string }) => m.type ?? '')
                .filter((t: string) => TEXT_MARKS.has(t))
              // 相邻文本样式不一致时拆成独立 TEXT 段，避免不同样式被合并丢失
              if (currentMarks === undefined) {
                currentMarks = marks
              } else if (marks.join(',') !== currentMarks.join(',')) {
                flushText()
                currentMarks = marks
              }
              textParts.push(item.text || '')
            } else if (item.type === 'hardBreak') {
              textParts.push('\n')
            } else if (item.type === 'mention') {
              flushText()
              const uid = item.attrs?.id || ''
              if (uid === MENTION_ALL_ID) {
                segments.push({ type: MessageSegmentType.MENTION_ALL } as MentionAllSegment)
              } else {
                const member = mentionUsers.value.find((u) => u.uid === uid)
                segments.push({
                  type: MessageSegmentType.MENTION,
                  userUid: uid,
                  nickname: member?.nickname,
                } as MentionSegment)
              }
            }
          }
          flushText()
        }
      }
    }

    if (json.content) {
      processContent(json.content)
    }
    return segments
  }

  // ========== modelValue sync（编辑器 → 父级草稿，存 TipTap JSON 以保留 @ 成员节点） ==========
  watch(
    () => JSON.stringify(editor.value?.getJSON()),
    (val) => {
      if (val !== undefined) {
        onUpdateModelValue(val)
      }
    }
  )

  // ========== 草稿恢复（切换会话时父级 modelValue → 编辑器） ==========
  watch(
    () => modelValue.value,
    (val) => {
      const ed = editor.value
      if (!ed) return
      // 与编辑器当前 JSON 一致则跳过，避免 v-model 回环
      if (val === JSON.stringify(ed.getJSON())) return
      if (!val) {
        ed.commands.clearContent()
        return
      }
      try {
        const doc = JSON.parse(val)
        // 完整 TipTap JSON 文档：恢复时保留 @ 成员节点及其样式
        if (doc && typeof doc === 'object' && doc.type) {
          ed.commands.setContent(doc)
          return
        }
      } catch {
        // 非法 JSON（旧格式纯文本草稿），回退为纯文本
      }
      ed.commands.setContent({
        type: 'doc',
        content: [{ type: 'paragraph', content: [{ type: 'text', text: val }] }],
      })
    }
  )

  // ========== 面板跟随定位（文本输入时） ==========
  onMounted(() => {
    editor.value?.on('transaction', () => {
      if (mentionPanel.value) {
        nextTick(() => positionMentionPanel())
      }
    })
  })

  // ========== 对外工具 ==========
  const getText = () => editor.value?.getText() ?? ''
  const clearContent = () => editor.value?.commands.clearContent()
  const focus = () => editor.value?.commands.focus()

  return {
    editor,
    // @ 选择器
    mentionPanel,
    mentionIndex,
    mentionPanelRef,
    mentionPanelStyle,
    listItems,
    selectItem,
    // 文字样式命令
    toggleBold,
    toggleItalic,
    toggleStrike,
    toggleUnderline,
    toggleCodeBlock,
    isCodeBlockActive,
    selectionHasProtectedNode,
    // 序列化 / 工具
    getSegments,
    getText,
    clearContent,
    focus,
  }
}
