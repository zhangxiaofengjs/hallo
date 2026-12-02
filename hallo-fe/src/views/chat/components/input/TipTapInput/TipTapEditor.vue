<template>
  <div class="editor-container">
    <MarkdownPasteHint ref="markdownPasteHintRef" @convert="applyMarkdownPaste" />
    <editor-content :editor="editor" />
    <transition name="mention-fade">
      <MentionSuggestionPanel
        v-if="mentionPanel && listItems.length > 0"
        ref="mentionPanelComponentRef"
        class="mention-panel-position"
        :style="mentionPanelStyle"
        :items="listItems"
        :active-index="mentionIndex"
        @select="selectItem"
        @hover="mentionIndex = $event"
      />
    </transition>
    <image-editor-dialog
      v-model="showEditor"
      :image-url="editorImageUrl"
      :file-name="editorFileName"
      @save="handleEditorSave"
    />
  </div>
</template>

<script lang="ts" setup>
  import ImageEditorDialog from '@/components/ImageEditorDialog.vue'
  import { globalToast } from '@/composables/useToast'
  import { type EditResult } from '@/composables/useImageEditor'
  import type { MentionListItem, MentionSuggestionProps } from '@/editor/chatInputExtensions'
  import { buildInlineFileNodeData } from '@/editor/extensions/inlineFileExtension'
  import {
    buildInlineImageNodeData,
    type InlineImageStorage,
  } from '@/editor/extensions/inlineImageExtension'
  import {
    IME_INPUT_GUARD,
    messageQuoteNodeToSegment,
  } from '@/editor/extensions/messageQuoteExtension'
  import { MessageSegmentType } from '@/enums/messageEnum'
  import { UserEnum } from '@/enums/userEnum'
  import { MAX_FILES_PER_SEND } from '@/types/file'
  import MarkdownPasteHint from '@/views/chat/components/input/TipTapInput/MarkdownPasteHint.vue'
  import MentionSuggestionPanel from '@/views/chat/components/input/TipTapInput/MentionSuggestionPanel.vue'
  import type {
    CodeSegment,
    FileSegment,
    ImageSegment,
    LinkSegment,
    MentionAllSegment,
    MentionSegment,
    MessageSegment,
    TextSegment,
  } from '@/types/message'
  import type { User } from '@/types/user'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import { isImage } from '@/utils/fileUtil'
  import { MENTION_ALL_ID, MENTION_ALL_TEXT, TEXT_MARKS } from '@/utils/mentionUtil'
  import { useChatInputEditor } from '@/views/chat/composables/input/useChatInputEditor'
  import type { JSONContent } from '@tiptap/core'
  import type { Editor } from '@tiptap/vue-3'
  import { EditorContent } from '@tiptap/vue-3'
  import { computed, nextTick, onMounted, ref, watch } from 'vue'

  const STRUCTURAL_MARKDOWN_NODES = new Set([
    'heading',
    'bulletList',
    'orderedList',
    'blockquote',
    'table',
    'horizontalRule',
  ])

  const props = withDefaults(
    defineProps<{
      modelValue: string
      mentionUsers: User[]
      chatType: UserEnum
      placeholder?: string
    }>(),
    {
      placeholder: '',
    }
  )

  const emit = defineEmits<{
    'update:modelValue': [value: string]
    send: []
    'oversize-paste': [pastedText: string, combinedText: string]
  }>()

  const mentionPanel = ref(false)
  const mentionIndex = ref(0)
  const mentionPanelStyle = ref<{ left: string; top: string }>({ left: '0px', top: '0px' })
  const mentionFilter = ref('')
  const mentionCommand = ref<((item: MentionListItem) => void) | null>(null)
  const mentionRange = ref<{ from: number; to: number } | null>(null)

  const getFilteredItems = (query: string): MentionListItem[] => {
    const normalized = query.trim().toLowerCase()
    const items: MentionListItem[] = []
    if (
      props.chatType === UserEnum.GROUP &&
      (!normalized || MENTION_ALL_TEXT.toLowerCase().includes(normalized))
    ) {
      items.push({
        id: MENTION_ALL_ID,
        nickname: MENTION_ALL_TEXT,
        label: MENTION_ALL_TEXT,
        mentionAll: true,
      })
    }
    for (const user of props.mentionUsers) {
      if (
        !normalized ||
        (user.nickname || '').toLowerCase().includes(normalized) ||
        (user.account || '').toLowerCase().includes(normalized)
      ) {
        items.push({
          id: user.uid,
          uid: user.uid,
          nickname: user.nickname || user.uid,
          label: user.nickname || user.uid,
          account: user.account,
          avatar: resolveAvatarUrl(user.avatar),
        })
      }
    }
    return items
  }

  const listItems = computed(() => getFilteredItems(mentionFilter.value))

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
    mentionPanelStyle.value = {
      left: `${Math.max(4, coords.left - wrapperRect.left)}px`,
      top: `${coords.top - wrapperRect.top - panel.offsetHeight - 6}px`,
    }
  }

  const updateMention = (value: MentionSuggestionProps, resetIndex = false) => {
    mentionCommand.value = value.command
    mentionRange.value = value.range
    mentionFilter.value = value.query
    if (resetIndex) mentionIndex.value = 0
    mentionPanel.value = true
    nextTick(positionMentionPanel)
  }

  const handleMentionStart = (value: MentionSuggestionProps) => updateMention(value, true)
  const handleMentionUpdate = (value: MentionSuggestionProps) => updateMention(value)

  const selectItem = (item: MentionListItem) => {
    mentionCommand.value?.(item)
    closeMention()
  }

  const scrollMentionIntoView = () => {
    const panel = mentionPanelRef.value
    const active = panel?.querySelector<HTMLElement>('.mention-item-active')
    if (!panel || !active) return
    const panelTop = panel.getBoundingClientRect().top
    const panelBottom = panel.getBoundingClientRect().bottom
    const activeTop = active.getBoundingClientRect().top
    const activeBottom = active.getBoundingClientRect().bottom
    if (activeTop < panelTop) panel.scrollTop -= panelTop - activeTop
    else if (activeBottom > panelBottom) panel.scrollTop += activeBottom - panelBottom
  }

  watch(mentionIndex, () => {
    if (mentionPanel.value) nextTick(scrollMentionIntoView)
  })

  watch(mentionFilter, () => {
    if (mentionPanel.value) mentionIndex.value = 0
  })

  const handleMentionKeyDown = (event: KeyboardEvent) => {
    if (!mentionPanel.value) return false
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
      if (listItems.value.length > 0) selectItem(listItems.value[mentionIndex.value])
      else closeMention()
      return true
    }
    return false
  }

  const mentionPanelRef = ref<HTMLDivElement>()
  const mentionPanelComponentRef = ref<InstanceType<typeof MentionSuggestionPanel>>()
  const markdownPasteHintRef = ref<InstanceType<typeof MarkdownPasteHint>>()

  watch(
    mentionPanelComponentRef,
    (component) => {
      mentionPanelRef.value = component?.element
    },
    { immediate: true, flush: 'post' }
  )

  const {
    editor,
    characterCount,
    paste: { applyMarkdownPaste },
    commands: { toggleCodeBlock, isCodeBlockActive, selectionHasProtectedNode },
  } = useChatInputEditor({
    mentionUsers: computed(() => props.mentionUsers),
    placeholder: props.placeholder,
    onSend: () => emit('send'),
    onPasteFile: (file) => insertInlineMedia(file, isImage(file.type)),
    getMentionItems: getFilteredItems,
    onMentionQuery: (query) => {
      mentionFilter.value = query
    },
    onMentionStart: handleMentionStart,
    onMentionUpdate: handleMentionUpdate,
    onMentionExit: closeMention,
    onMentionKeyDown: handleMentionKeyDown,
    onMarkdownPasteDetected: () => markdownPasteHintRef.value?.show(),
    onOversizePaste: (pastedText, combinedText) => emit('oversize-paste', pastedText, combinedText),
  })

  const getSegments = (): MessageSegment[] => {
    if (!editor.value) return []
    const ed = editor.value
    const json = ed.getJSON()
    const segments: MessageSegment[] = []

    const processContent = (content: any[]) => {
      let textParts: string[] = []
      let currentMarks: string[] | undefined
      let previousTopLevelType: string | undefined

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
        if (
          node.type === 'paragraph' &&
          previousTopLevelType &&
          (previousTopLevelType === 'paragraph' ||
            STRUCTURAL_MARKDOWN_NODES.has(previousTopLevelType))
        ) {
          flushText()
          segments.push({ type: MessageSegmentType.TEXT, content: '\n' })
        }
        previousTopLevelType = node.type

        if (node.type === 'messageQuote') {
          flushText()
          segments.push(messageQuoteNodeToSegment(node.attrs ?? {}))
          continue
        }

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

        if (STRUCTURAL_MARKDOWN_NODES.has(node.type)) {
          flushText()
          const markdown = ed.markdown?.serialize({ type: 'doc', content: [node] }).trim()
          if (markdown) {
            const prefix = node.type === 'horizontalRule' ? '\n\n' : '\n'
            segments.push({
              type: MessageSegmentType.MARKDOWN,
              content: `${prefix}${markdown}\n`,
            })
          }
          continue
        }

        if (node.type === 'paragraph' && node.content) {
          // 以 hardBreak 为界把段落拆成若干“行内 run”：
          // run 里只要还有可见文字/ @，图片就是行内图（block=false）；
          // 只有图片（可带空白）的 run 视为独占一行的图片组（block=true，组内连续图片仍同行）。
          const processRun = (items: JSONContent[]) => {
            if (items.length === 0) return
            const textValue = (value: unknown) =>
              String(value ?? '')
                .split(IME_INPUT_GUARD)
                .join('')
            const hasVisibleText = items.some(
              (item) =>
                (item.type === 'text' && textValue(item.text).trim().length > 0) ||
                item.type === 'mention'
            )
            let mediaIndex = 0
            for (const item of items) {
              if (item.type === 'text') {
                const text = textValue(item.text)
                if (!text) continue
                const linkMark = (item.marks ?? []).find(
                  (m: { type?: string }) => m.type === 'link'
                )
                const linkHref = linkMark?.attrs?.href as string | undefined
                if (linkHref) {
                  flushText()
                  segments.push({
                    type: MessageSegmentType.LINK,
                    content: text,
                    href: linkHref,
                  } as LinkSegment)
                  continue
                }
                const marks = (item.marks ?? [])
                  .map((m: { type?: string }) => m.type ?? '')
                  .filter((t: string) => TEXT_MARKS.has(t))
                if (currentMarks === undefined) {
                  currentMarks = marks
                } else if (marks.join(',') !== currentMarks.join(',')) {
                  flushText()
                  currentMarks = marks
                }
                textParts.push(text)
              } else if (item.type === 'inlineImage' || item.type === 'inlineFile') {
                flushText()
                const attrs = item.attrs ?? {}
                const image = item.type === 'inlineImage'
                segments.push({
                  type: image ? MessageSegmentType.IMAGE : MessageSegmentType.FILE,
                  fileUid: attrs.tempId || '',
                  url: attrs.src || undefined,
                  fileName: attrs.fileName || undefined,
                  fileSize: attrs.fileSize,
                  mimeType: attrs.mimeType || undefined,
                  // 图片组第一张独占一行，组内后续图片 block=false 保持同行
                  block: image ? !hasVisibleText && mediaIndex === 0 : true,
                } as ImageSegment | FileSegment)
                if (image) mediaIndex += 1
              } else if (item.type === 'mention') {
                flushText()
                const uid = item.attrs?.id || ''
                if (uid === MENTION_ALL_ID) {
                  segments.push({ type: MessageSegmentType.MENTION_ALL } as MentionAllSegment)
                } else {
                  const member = props.mentionUsers.find((user) => user.uid === uid)
                  segments.push({
                    type: MessageSegmentType.MENTION,
                    userUid: uid,
                    nickname: member?.nickname,
                  } as MentionSegment)
                }
              }
            }
          }

          let run: JSONContent[] = []
          for (const item of node.content) {
            if (item.type === 'hardBreak') {
              processRun(run)
              run = []
              textParts.push('\n')
            } else {
              run.push(item)
            }
          }
          processRun(run)
          flushText()
        }
      }
    }

    if (json.content) {
      processContent(json.content)
    }
    return segments
  }

  const getText = () => (editor.value?.getText() ?? '').split(IME_INPUT_GUARD).join('')
  const clearContent = () => {
    const ed = editor.value
    if (!ed) return
    ed.state.doc.descendants((node) => {
      const src = node.attrs?.src
      if (
        (node.type.name === 'inlineImage' || node.type.name === 'inlineFile') &&
        typeof src === 'string' &&
        src.startsWith('blob:')
      ) {
        URL.revokeObjectURL(src)
      }
    })
    ed.commands.clearContent()
  }
  const focus = () => editor.value?.commands.focus()

  function countInlineMedia(ed: Editor): number {
    let count = 0
    ed.state.doc.descendants((node) => {
      if (node.type.name === 'inlineImage' || node.type.name === 'inlineFile') count++
      return true
    })
    return count
  }

  function insertInlineMedia(file: File, image: boolean) {
    const ed = editor.value
    if (!ed) return
    if (ed.isActive('codeBlock')) {
      globalToast.info(image ? '代码块内不能插入图片' : '代码块内不能插入文件')
      return
    }
    if (countInlineMedia(ed) >= MAX_FILES_PER_SEND) {
      globalToast.info(`一次最多发送 ${MAX_FILES_PER_SEND} 个文件`)
      return
    }
    const from = ed.state.selection.from
    ed.commands.insertContent(
      image ? buildInlineImageNodeData(file) : buildInlineFileNodeData(file)
    )
    ed.commands.setTextSelection(from + 1)
    ed.commands.focus()
  }

  const insertInlineImage = (file: File) => insertInlineMedia(file, true)
  const insertInlineFile = (file: File) => insertInlineMedia(file, false)

  function setImageEditHandler(
    handler: (info: { tempId: string; src: string; fileName: string; mimeType: string }) => void
  ) {
    if (editor.value) {
      ;(editor.value.storage as InlineImageStorage).onEdit = handler
    }
  }

  watch(
    () => JSON.stringify(editor.value?.getJSON()),
    (value) => {
      if (value !== undefined) emit('update:modelValue', value)
    }
  )

  watch(
    () => props.modelValue,
    (value) => {
      const ed = editor.value
      if (!ed) return
      if (value === JSON.stringify(ed.getJSON())) return
      if (!value) {
        ed.commands.clearContent()
        return
      }
      try {
        const doc = JSON.parse(value)
        if (doc && typeof doc === 'object' && doc.type) {
          ed.commands.setContent(doc)
          return
        }
      } catch {
        // 非 JSON 内容按纯文本回退
      }
      ed.commands.setContent({
        type: 'doc',
        content: [{ type: 'paragraph', content: [{ type: 'text', text: value }] }],
      })
    }
  )

  onMounted(() => {
    editor.value?.on('transaction', () => {
      if (mentionPanel.value) nextTick(positionMentionPanel)
    })
  })

  const showEditor = ref(false)
  const editorImageUrl = ref('')
  const editorFileName = ref('edited-image.png')
  const editingInlineTempId = ref<string | null>(null)

  function openEditor(url: string, fileName: string) {
    editingInlineTempId.value = null
    editorImageUrl.value = url
    editorFileName.value = fileName
    showEditor.value = true
  }

  function handleInlineImageEdit(info: {
    tempId: string
    src: string
    fileName: string
    mimeType: string
  }) {
    editingInlineTempId.value = info.tempId
    editorImageUrl.value = info.src
    editorFileName.value = info.fileName || 'image.png'
    showEditor.value = true
  }

  watch(
    editor,
    (ed) => {
      if (ed) setImageEditHandler(handleInlineImageEdit)
    },
    { immediate: true }
  )

  function handleEditorSave(result: EditResult) {
    if (editingInlineTempId.value) {
      const tempId = editingInlineTempId.value
      editingInlineTempId.value = null
      const ed = editor.value
      if (ed) {
        let targetPos: number | null = null
        ed.state.doc.descendants((node, pos) => {
          if (node.type.name === 'inlineImage' && node.attrs.tempId === tempId) {
            targetPos = pos
            return false
          }
          return true
        })
        if (targetPos !== null) {
          const oldAttrs = (ed.state.doc.nodeAt(targetPos)?.attrs ?? {}) as { src?: string }
          const newSrc = URL.createObjectURL(result.file)
          ed.view.dispatch(
            ed.state.tr.setNodeMarkup(targetPos, undefined, {
              ...oldAttrs,
              src: newSrc,
              fileName: result.file.name,
              fileSize: result.file.size,
              mimeType: result.file.type,
            })
          )
          if (oldAttrs.src?.startsWith('blob:')) URL.revokeObjectURL(oldAttrs.src)
        }
      }
      return
    }
    insertInlineImage(result.file)
  }

  defineExpose({
    get editor() {
      return editor.value ?? null
    },
    get mentionPanel() {
      return mentionPanel.value
    },
    get isCodeBlockActive() {
      return isCodeBlockActive.value
    },
    get selectionHasProtectedNode() {
      return selectionHasProtectedNode.value
    },
    get characterCount() {
      return characterCount.value
    },
    get toggleCodeBlock() {
      return () => toggleCodeBlock()
    },
    getSegments,
    getText,
    clearContent,
    focus,
    openEditor,
    insertInlineImage,
    insertInlineFile,
  })
</script>

<style scoped>
  .editor-container {
    position: relative;
    padding: 10px 0 10px 16px;
  }

  .mention-panel-position {
    position: absolute;
    z-index: 60;
  }

  .mention-fade-enter-active,
  .mention-fade-leave-active {
    transition: opacity 0.12s ease;
  }

  .mention-fade-enter-from,
  .mention-fade-leave-to {
    opacity: 0;
  }
</style>
