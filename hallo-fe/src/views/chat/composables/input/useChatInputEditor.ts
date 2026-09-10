import { globalToast } from '@/composables/useToast'
import { buildLineCodeBlockTr } from '@/editor/lineCodeBlock'
import { sanitizePastedSlice } from '@/editor/pasteSanitize'
import { LinkWithPasteRespect } from '@/editor/extensions/linkWithPasteRespect'
import { UserEnum } from '@/enums/userEnum'
import { useLoginUserStore } from '@/stores/loginUserStore'
import type { User } from '@/types/user'
import { resolveAvatarUrl } from '@/utils/avatarUtil'
import { isImage } from '@/utils/fileUtil'
import { MENTION_ALL_ID, MENTION_ALL_TEXT } from '@/utils/mentionUtil'
import { buildInlineImageNodeData, InlineImage, type InlineImageStorage } from '@/editor/extensions/inlineImageExtension'
import { buildInlineFileNodeData, InlineFile } from '@/editor/extensions/inlineFileExtension'
import { MAX_FILES_PER_SEND } from '@/types/file'
import CharacterCount from '@tiptap/extension-character-count'
import Mention from '@tiptap/extension-mention'
import Placeholder from '@tiptap/extension-placeholder'
import Strike from '@tiptap/extension-strike'
import { Markdown } from '@tiptap/markdown'
import { Extension, markInputRule } from '@tiptap/core'
import type { Node } from '@tiptap/pm/model'
import { Fragment, Slice } from '@tiptap/pm/model'
import StarterKit from '@tiptap/starter-kit'
import { useEditor } from '@tiptap/vue-3'
import type { Editor } from '@tiptap/vue-3'
import { storeToRefs } from 'pinia'
import { computed, nextTick, onMounted, ref, watch, type Ref } from 'vue'

const MAX_TEXT_LENGTH = 5000

const InlineMarkInputRules = Extension.create({
  name: 'inlineMarkInputRules',
  addInputRules() {
    return [
      markInputRule({
        find: /(\*\*(?!\s+\*\*)((?:[^*]+))\*\*)$/,
        type: this.editor.schema.marks.bold,
      }),
      markInputRule({
        find: /(?<!\*)(\*(?!\s+\*)((?:[^*\n]+))\*(?!\s+\*))$/,
        type: this.editor.schema.marks.italic,
      }),
      markInputRule({
        find: /(~~(?!\s+~~)((?:[^~]+))~~(?!\s+~~))$/,
        type: this.editor.schema.marks.strike,
      }),
      markInputRule({
        find: /(\+\+(?!\s+\+\+)((?:[^+]+))\+\+(?!\s+\+\+))$/,
        type: this.editor.schema.marks.underline,
      }),
    ]
  },
})

/**
 * 归一化剪贴板纯文本：统一换行符为 \n，并去掉首尾的空行。
 * 复制来源（文件/编辑器/网页）常带结尾换行，若保留会在粘贴后多出空行；中间空行保留（用户可见内容）。
 * 正常粘贴（clipboardTextParser）与超限截断（handlePaste）共用，保证两条路径的空行行为一致。
 */
const normalizePasteText = (raw: string) =>
  raw
    .replace(/\r\n/g, '\n')
    .replace(/\r/g, '\n')
    .replace(/^\n+|\n+$/g, '')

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
  chatType: Ref<UserEnum>
  /** 发送消息（Enter / 代码块内 Enter） */
  onSend: () => void
  /** 编辑器内容变化 → 父级草稿（存 JSON 字符串） */
  onUpdateModelValue: (json: string) => void
  /** 输入区占位文案（默认「请输入消息」） */
  placeholder?: string
  /** @ 选择器面板元素（由 TipTapInput 模板 ref 提供，定位测量用）。 */
  mentionPanelRef: Ref<HTMLDivElement | undefined>
}

/**
 * TipTapInput 的 TipTap 编辑器核心：编辑器实例、@ 成员选择器、文字样式命令、行级代码块、草稿同步等。
 * 段序列化（getSegments）与 getText/clearContent/focus 已在 TipTapInput 内联（唯一调用方即其组件）。
 * 上下工具栏 UI 见 components/input/ChatInputArea/TopFormatToolbar.vue 与 BottomToolbar.vue
 * （TipTapInput 是其上属组件 ChatInputArea 的编辑器表面，实时状态经 defineExpose 上抛喂给两条工具栏）。
 */
export function useChatInputEditor(options: UseChatInputEditorOptions) {
  const {
    modelValue,
    mentionUsers,
    chatType,
    onSend,
    onUpdateModelValue,
    mentionPanelRef,
    placeholder,
  } = options

  // 当前登录用户（用于判断 @ 是否指向自己，渲染时与 @所有人 保持相同样式）
  const { user: loginUser } = storeToRefs(useLoginUserStore())

  // ========== @ 成员选择器 ==========
  const mentionPanel = ref(false)
  const mentionIndex = ref(0)
  const mentionPanelStyle = ref<{ left: string; top: string }>({ left: '0px', top: '0px' })
  const mentionFilter = ref('')
  const mentionCommand = ref<((item: MentionListItem) => void) | null>(null)
  const mentionRange = ref<{ from: number; to: number } | null>(null)

  /** 按查询词过滤可 @ 成员（含 @所有人），与 suggestion.items 共用同一套过滤逻辑 */
  const getFilteredItems = (q: string): MentionListItem[] => {
    const query = q.trim().toLowerCase()
    const items: MentionListItem[] = []
    if (
      chatType.value === UserEnum.GROUP &&
      (!query || MENTION_ALL_TEXT.toLowerCase().includes(query))
    ) {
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
            // 图片 / 文件都插到光标处：图片显缩略图、文件显文件名 chip，走同一条媒体插入路径
            insertInlineMedia(file, isImage(file.type))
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
        if ((event.ctrlKey || event.metaKey) && event.shiftKey && !event.altKey) {
          const isDigit = (digit: string) =>
            event.code === `Digit${digit}` || event.code === `Numpad${digit}` || event.key === digit
          if (isDigit('7')) {
            event.preventDefault()
            editor.value?.chain().focus().toggleBulletList().run()
            return true
          }
          if (isDigit('8')) {
            event.preventDefault()
            editor.value?.chain().focus().toggleBlockquote().run()
            return true
          }
          if (isDigit('9')) {
            event.preventDefault()
            editor.value?.chain().focus().setHorizontalRule().run()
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
          // Shift+Enter：普通文本新建段落，列表继续新增列表项，引用块内新建段落，
          // 代码块用 newlineInCode 在块内换行（splitBlock 会把代码块拆成两个块）。
          if (event.shiftKey) {
            if (inCodeBlock) {
              event.preventDefault()
              editor.value?.commands.newlineInCode()
              return true
            }
            if (editor.value?.isActive('bulletList')) {
              event.preventDefault()
              editor.value?.chain().focus().splitListItem('listItem').run()
              return true
            }
            if (editor.value?.isActive('blockquote')) {
              event.preventDefault()
              editor.value?.chain().focus().splitBlock().run()
              return true
            }
            event.preventDefault()
            editor.value?.chain().focus().splitBlock().run()
            return true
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
      // 粘贴纯文本时先按 Markdown 解析，让多行列表/引用/分割线都能生成对应节点；
      // breaks:true 会把普通单换行解析为 hardBreak，因此仍保留原有换行语义。
      // Markdown 解析不可用时回退到旧的纯文本 + hardBreak 逻辑。
      clipboardTextParser: (text, context, _plainText, view) => {
        const { schema } = view.state
        const normalized = normalizePasteText(text)
        const parsed = editor.value?.markdown?.parse(normalized)
        if (parsed?.content?.length) {
          const activeMarks = context.marks().map((mark) => ({
            type: mark.type.name,
            attrs: mark.attrs,
          }))
          const mergeActiveMarks = (node: any): any => {
            if (node.type === 'text') {
              const marks = [...(node.marks ?? [])]
              for (const mark of activeMarks) {
                if (!marks.some((item) => item.type === mark.type)) marks.push(mark)
              }
              return { ...node, marks }
            }
            return Array.isArray(node.content)
              ? { ...node, content: node.content.map(mergeActiveMarks) }
              : node
          }
          return new Slice(
            Fragment.fromArray(
              parsed.content.map((node) => schema.nodeFromJSON(mergeActiveMarks(node)))
            ),
            0,
            0
          )
        }
        const marks = context.marks()
        const nodes: Node[] = []
        normalized
          .split('\n')
          .forEach((line, i) => {
            if (i > 0) nodes.push(schema.nodes.hardBreak.create())
            if (line) nodes.push(schema.text(line, marks))
          })
        return new Slice(Fragment.fromArray([schema.nodes.paragraph.create(null, nodes)]), 0, 0)
      },
      // 粘贴净化（@ 成员节点退化为普通文本、链接去文字样式 mark）：纯函数见 src/editor/pasteSanitize.ts
      transformPasted: (slice) => sanitizePastedSlice(slice),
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
        heading: false,
        orderedList: false,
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
      // 行内文件节点（文件名 chip）。markdownTokenName 同为 'link'，靠 priority 1100（> Link 的 1000）
      // 成为 'link' token 的第一个 handler（MarkdownManager 按 priority 降序注册、只取第一个 handler）：
      // md→doc 还原时 /file/ 链接被它解析成文件节点，其余链接由它转交 Link 的 mark 结果（无回退 handler）。
      InlineMarkInputRules,
      InlineFile,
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
        placeholder: () => placeholder ?? '请输入消息',
      }),
      CharacterCount.configure({
        limit: MAX_TEXT_LENGTH,
      }),
      InlineImage,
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
      }).extend({
        renderMarkdown(node) {
          const uid = node.attrs?.id || ''
          if (uid === MENTION_ALL_ID) return `@${MENTION_ALL_TEXT}`
          const member = mentionUsers.value.find((u) => u.uid === uid)
          const label = node.attrs?.label || member?.nickname || uid
          return label ? `@${label}` : ''
        },
      }),
      // 撤回重编辑的 markdown→编辑器还原（md 解析为 doc）：breaks:true 使单个 \n 还原为
      // hardBreak（与消息序列化「字面 \n」一致）。平时编辑器不产 markdown，仅此还原路径用到。
      Markdown.configure({ markedOptions: { breaks: true } }),
    ],
  })

  // ========== 行内媒体（图片缩略图 / 文件 chip）==========
  /** 当前文档内行内 图片+文件 节点数（单条消息媒体上限，插入前软校验、发送时再权威校验） */
  const countInlineMedia = (ed: Editor): number => {
    let count = 0
    ed.state.doc.descendants((node) => {
      if (node.type.name === 'inlineImage' || node.type.name === 'inlineFile') count++
      return true
    })
    return count
  }

  /**
   * 在光标处插入一个行内媒体（图片→缩略图 / 文件→文件名 chip，本质同属文件媒体，走同一条插入路径）。
   * 本地 blob 预览；发送时由发送管线 fetch(blob) 上传。图片/文件仅节点构建与代码块内提示文案不同。
   * 达到单条消息媒体上限时给出提示、不插入。
   */
  const insertInlineMedia = (file: File, image: boolean) => {
    const ed = editor.value
    if (!ed) return
    // 代码块内不能放行内媒体（代码块 schema 只允许文本），给出提示而不是静默失败
    if (ed.isActive('codeBlock')) {
      globalToast.info(image ? '代码块内不能插入图片' : '代码块内不能插入文件')
      return
    }
    if (countInlineMedia(ed) >= MAX_FILES_PER_SEND) {
      globalToast.info(`一次最多发送 ${MAX_FILES_PER_SEND} 个文件`)
      return
    }
    const from = ed.state.selection.from
    ed.commands.insertContent(image ? buildInlineImageNodeData(file) : buildInlineFileNodeData(file))
    ed.commands.setTextSelection(from + 1)
    ed.commands.focus()
  }

  /** 插入图片（对外保留原方法名；内部同一条媒体插入路径） */
  const insertInlineImage = (file: File) => insertInlineMedia(file, true)

  /** 插入文件 chip（对外保留原方法名；内部同一条媒体插入路径） */
  const insertInlineFile = (file: File) => insertInlineMedia(file, false)

  /** 挂接行内图片的编辑回调（NodeView 铅笔按钮 → TipTapInput 的图片编辑对话框） */
  const setImageEditHandler = (
    handler: (info: { tempId: string; src: string; fileName: string; mimeType: string }) => void,
  ) => {
    if (editor.value) {
      ;(editor.value.storage as InlineImageStorage).onEdit = handler
    }
  }

  // ========== 行级代码块切换（仅转换选区覆盖的行或光标所在行） ==========
  // 事务构建（纯函数）见 src/editor/lineCodeBlock.ts；此处仅包一层 focus + dispatch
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

  return {
    editor,
    mentionPanel,
    mentionIndex,
    mentionPanelStyle,
    listItems,
    selectItem,
    toggleCodeBlock,
    isCodeBlockActive,
    selectionHasProtectedNode,
    insertInlineImage,
    insertInlineFile,
    setImageEditHandler,
  }
}
