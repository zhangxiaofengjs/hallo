import { globalToast } from '@/composables/useToast'
import {
  createChatInputExtensions,
  MAX_TEXT_LENGTH,
  type MentionListItem,
  type MentionSuggestionProps,
} from '@/editor/chatInputExtensions'
import { buildLineCodeBlockTr } from '@/editor/lineCodeBlock'
import { IME_INPUT_GUARD } from '@/editor/extensions/messageQuoteExtension'
import {
  buildMarkdownPasteSlice,
  createPlainTextSlice,
  hasRichClipboardHtml,
  isMarkdownPaste,
  normalizePasteText,
  sanitizePastedSlice,
} from '@/editor/paste'
import { useLoginUserStore } from '@/stores/loginUserStore'
import type { User } from '@/types/user'
import { useEditor } from '@tiptap/vue-3'
import { storeToRefs } from 'pinia'
import { computed, onBeforeUnmount, onMounted, ref, type Ref } from 'vue'

interface PendingMarkdownPaste {
  from: number
  to: number
  text: string
}

export interface UseChatInputEditorOptions {
  mentionUsers: Ref<User[]>
  placeholder?: string
  onSend: () => void
  onPasteFile: (file: File) => void
  getMentionItems: (query: string) => MentionListItem[]
  onMentionQuery: (query: string) => void
  onMentionStart: (props: MentionSuggestionProps) => void
  onMentionUpdate: (props: MentionSuggestionProps) => void
  onMentionExit: () => void
  onMentionKeyDown: (event: KeyboardEvent) => boolean
  onMarkdownPasteDetected?: () => void
  onOversizePaste?: (pastedText: string, combinedText: string) => void
}

export function useChatInputEditor(options: UseChatInputEditorOptions) {
  const {
    mentionUsers,
    placeholder,
    onSend,
    onPasteFile,
    getMentionItems,
    onMentionQuery,
    onMentionStart,
    onMentionUpdate,
    onMentionExit,
    onMentionKeyDown,
    onMarkdownPasteDetected,
    onOversizePaste,
  } = options

  const { user: loginUser } = storeToRefs(useLoginUserStore())
  const characterCount = ref(0)
  let pendingMarkdownPaste: PendingMarkdownPaste | null = null

  const readCharacterCount = (ed = editor.value): number => {
    const storage = ed?.storage as { characterCount?: { characters?: () => number } } | undefined
    const raw = storage?.characterCount?.characters?.() ?? ed?.getText().length ?? 0
    const guards = ed?.getText().split(IME_INPUT_GUARD).length ?? 1
    return Math.max(0, raw - (guards - 1))
  }

  const clearPendingMarkdownPaste = () => {
    pendingMarkdownPaste = null
  }

  const showMarkdownPasteHint = (paste: PendingMarkdownPaste) => {
    pendingMarkdownPaste = paste
    onMarkdownPasteDetected?.()
  }

  const handlePaste = (event: ClipboardEvent) => {
    const items = event.clipboardData?.items
    if (items) {
      for (let i = 0; i < items.length; i++) {
        if (items[i].kind === 'file') {
          event.preventDefault()
          const file = items[i].getAsFile()
          if (file) onPasteFile(file)
          return true
        }
      }
    }

    let text = event.clipboardData?.getData('text/plain')
    const ed = editor.value
    if (!text || !ed) return false

    text = normalizePasteText(text)
    const currentChars = readCharacterCount(ed)
    const { from, to } = ed.state.selection
    const selectedLen =
      from === to ? 0 : (ed.state.doc.textBetween(from, to, void 0, ' ') ?? '').length
    if (currentChars - selectedLen + text.length <= MAX_TEXT_LENGTH) return false

    event.preventDefault()
    if (onOversizePaste) {
      const before = ed.state.doc.textBetween(0, from, '\n', '\n')
      const after = ed.state.doc.textBetween(to, ed.state.doc.content.size, '\n', '\n')
      onOversizePaste(text, `${before}${text}${after}`)
      return true
    }
    const keep = Math.max(0, MAX_TEXT_LENGTH - currentChars + selectedLen)
    const truncated = keep > 0 ? text.slice(0, keep) : ''
    if (truncated) {
      const tr = ed.state.tr
      tr.insertText(truncated, from, to)
      ed.view.dispatch(tr)
    }
    globalToast.warning(`消息不能超过 ${MAX_TEXT_LENGTH} 字，粘贴内容已截断`)
    return true
  }

  const editor = useEditor({
    enablePasteRules: ['link'],
    editorProps: {
      handleKeyDown: (_view, event) => {
        if (event.isComposing) return false
        if (onMentionKeyDown(event)) return true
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
          const inTable = editor.value?.isActive('table') ?? false
          const inHeading = editor.value?.isActive('heading') ?? false
          const isDigit = (digit: string) =>
            event.code === `Digit${digit}` || event.code === `Numpad${digit}` || event.key === digit
          if (isDigit('7')) {
            event.preventDefault()
            if (inTable || inHeading) return true
            editor.value?.chain().focus().toggleBulletList().run()
            return true
          }
          if (isDigit('8')) {
            event.preventDefault()
            if (inTable || inHeading) return true
            editor.value?.chain().focus().toggleBlockquote().run()
            return true
          }
          if (isDigit('9')) {
            event.preventDefault()
            if (inTable || inHeading) return true
            editor.value?.chain().focus().setHorizontalRule().run()
            return true
          }
        }
        if (
          (event.ctrlKey || event.metaKey) &&
          event.altKey &&
          /^[1-6]$/.test(event.key) &&
          (editor.value?.isActive('table') ?? false)
        ) {
          event.preventDefault()
          return true
        }
        if (event.key.toLowerCase() === 'c' && event.altKey && (event.ctrlKey || event.metaKey)) {
          event.preventDefault()
          if (editor.value?.isActive('table') || editor.value?.isActive('heading')) return true
          toggleCodeBlock()
          return true
        }
        if (event.key === 'Enter' && !event.ctrlKey && !event.altKey && !event.metaKey) {
          const inCodeBlock = editor.value?.isActive('codeBlock') ?? false
          const inTable = editor.value?.isActive('table') ?? false
          if (event.shiftKey) {
            if (inCodeBlock) {
              event.preventDefault()
              editor.value?.commands.newlineInCode()
              return true
            }
            if (inTable) {
              event.preventDefault()
              editor.value?.chain().focus().splitBlock().run()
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
          event.preventDefault()
          onSend()
          return true
        }
        return false
      },
      handlePaste: (view, event) => {
        if (handlePaste(event)) return true
        const plainPaste =
          (view as unknown as { input?: { shiftKey?: boolean } }).input?.shiftKey === true
        const text = event.clipboardData?.getData('text/plain')
        const html = event.clipboardData?.getData('text/html')
        if (plainPaste || !text || hasRichClipboardHtml(html)) return false
        const plainText = normalizePasteText(text)
        if (!isMarkdownPaste(plainText)) return false
        event.preventDefault()
        const from = view.state.selection.from
        view.dispatch(
          view.state.tr
            .replaceSelection(createPlainTextSlice(plainText, view.state.schema))
            .scrollIntoView()
            .setMeta('paste', true)
        )
        showMarkdownPasteHint({
          from,
          to: view.state.selection.from,
          text: plainText,
        })
        return true
      },
      clipboardTextParser: (text, context, _plainText, view) => {
        return createPlainTextSlice(normalizePasteText(text), view.state.schema, context.marks())
      },
      transformPasted: (slice) => sanitizePastedSlice(slice),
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
    },
    extensions: createChatInputExtensions({
      mentionUsers,
      loginUser,
      placeholder,
      getMentionItems,
      onMentionQuery,
      onMentionStart,
      onMentionUpdate,
      onMentionExit,
    }),
  })

  const toggleCodeBlock = () => {
    const ed = editor.value
    if (!ed) return
    ed.commands.focus()
    const tr = buildLineCodeBlockTr(ed.state)
    if (!tr) return
    ed.view.dispatch(tr)
  }

  const isCodeBlockActive = computed(() => editor.value?.isActive('codeBlock') ?? false)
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

  const applyMarkdownPaste = () => {
    const ed = editor.value
    const pending = pendingMarkdownPaste
    if (!ed || !pending) return false
    if (ed.state.doc.textBetween(pending.from, pending.to, '\n', '\n') !== pending.text) {
      clearPendingMarkdownPaste()
      return false
    }
    const slice = buildMarkdownPasteSlice(
      pending.text,
      ed.state.schema,
      ed.state.doc.resolve(pending.from).marks(),
      ed
    )
    if (!slice) {
      clearPendingMarkdownPaste()
      return false
    }
    clearPendingMarkdownPaste()
    ed.view.dispatch(ed.state.tr.replaceRange(pending.from, pending.to, slice).scrollIntoView())
    ed.commands.focus()
    return true
  }

  onMounted(() => {
    const ed = editor.value
    characterCount.value = readCharacterCount(ed)
    ed?.on('transaction', ({ transaction }) => {
      characterCount.value = readCharacterCount(ed)
      if (pendingMarkdownPaste && transaction.docChanged) clearPendingMarkdownPaste()
    })
  })

  onBeforeUnmount(clearPendingMarkdownPaste)

  return {
    editor,
    characterCount,
    paste: { applyMarkdownPaste },
    commands: { toggleCodeBlock, isCodeBlockActive, selectionHasProtectedNode },
  }
}
