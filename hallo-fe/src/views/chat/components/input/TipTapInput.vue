<template>
  <TipTapEditor
    ref="editorRef"
    :model-value="modelValue"
    :mention-users="mentionUsers"
    :chat-type="chatType"
    :placeholder="placeholder"
    @update:model-value="$emit('update:modelValue', $event)"
    @send="$emit('send')"
    @oversize-paste="
      (pastedText, combinedText) => $emit('oversize-paste', pastedText, combinedText)
    "
  />
</template>

<script lang="ts" setup>
  import { UserEnum } from '@/enums/userEnum'
  import { armImeInputGuard } from '@/editor/extensions/messageQuoteExtension'
  import type { MessageSegment } from '@/types/message'
  import type { User } from '@/types/user'
  import TipTapEditor from '@/views/chat/components/input/TipTapInput/TipTapEditor.vue'
  import { segmentsToEditableBlocks, segmentsToEditableDoc } from '@/views/chat/domain/segmentsToEditableMarkdown'
  import type { Editor } from '@tiptap/vue-3'
  import { ref } from 'vue'

  withDefaults(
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

  defineEmits<{
    'update:modelValue': [value: string]
    send: []
    'oversize-paste': [pastedText: string, combinedText: string]
  }>()

  const editorRef = ref<InstanceType<typeof TipTapEditor>>()

  const getSegments = (): MessageSegment[] => editorRef.value?.getSegments() ?? []
  const getText = () => editorRef.value?.getText() ?? ''
  const clearContent = () => editorRef.value?.clearContent()
  const focus = (position?: 'end') => {
    const editor = editorRef.value?.editor
    if (!editor) return
    if (position === 'end') {
      editor.commands.focus('end')
      // 文档以卡片结尾时末尾没有可输入位置，补一个空段落承接光标
      editor.commands.createParagraphNear()
      // 光标落在引用块后的空白段落时垫零宽守卫，规避 Chrome Windows 的 IME 提交丢失
      window.setTimeout(() => {
        if (!editor.isDestroyed) armImeInputGuard(editor)
      }, 0)
      return
    }
    editor.commands.focus()
  }
  const insertInlineImage = (file: File) => editorRef.value?.insertInlineImage(file)
  const insertInlineFile = (file: File) => editorRef.value?.insertInlineFile(file)
  const toggleCodeBlock = () => editorRef.value?.toggleCodeBlock()

  /** 插入消息段：'top' 插到文档最上方，缺省插到当前光标处 */
  const insertSegments = (segments: MessageSegment[], position?: 'top') => {
    const editor = editorRef.value?.editor
    if (!editor) return
    const blocks = segmentsToEditableBlocks(segments, editor)
    if (blocks.length === 0) return
    const at = position === 'top' ? 0 : editor.state.selection.from
    editor.chain().focus().insertContentAt(at, blocks).run()
  }

  /** 用消息段整体替换内容（撤回重编辑回填） */
  const setSegments = (segments: MessageSegment[]) => {
    const editor = editorRef.value?.editor
    if (!editor) return
    const doc = segmentsToEditableDoc(segments, editor)
    editor.commands.clearContent()
    if (doc) editor.commands.setContent(doc)
  }

  defineExpose<{
    getSegments: () => MessageSegment[]
    getText: () => string
    clearContent: () => void
    focus: (position?: 'end') => void
    insertInlineImage: (file: File) => void
    insertInlineFile: (file: File) => void
    insertSegments: (segments: MessageSegment[], position?: 'top') => void
    setSegments: (segments: MessageSegment[]) => void
    editor: Editor | null
    mentionPanel: boolean
    isCodeBlockActive: boolean
    selectionHasProtectedNode: boolean
    characterCount: number
    toggleCodeBlock: () => void
  }>({
    getSegments,
    getText,
    clearContent,
    focus,
    insertInlineImage,
    insertInlineFile,
    insertSegments,
    setSegments,
    get editor(): Editor | null {
      return editorRef.value?.editor ?? null
    },
    get mentionPanel() {
      return editorRef.value?.mentionPanel ?? false
    },
    get isCodeBlockActive() {
      return editorRef.value?.isCodeBlockActive ?? false
    },
    get selectionHasProtectedNode() {
      return editorRef.value?.selectionHasProtectedNode ?? false
    },
    get characterCount() {
      return editorRef.value?.characterCount ?? 0
    },
    toggleCodeBlock,
  })
</script>
