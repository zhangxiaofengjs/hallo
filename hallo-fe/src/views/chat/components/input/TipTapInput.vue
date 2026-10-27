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
  import type { MessageSegment } from '@/types/message'
  import type { User } from '@/types/user'
  import TipTapEditor from '@/views/chat/components/input/TipTapInput/TipTapEditor.vue'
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
  const focus = () => editorRef.value?.focus()
  const openEditor = (url: string, fileName: string) => editorRef.value?.openEditor(url, fileName)
  const insertInlineImage = (file: File) => editorRef.value?.insertInlineImage(file)
  const insertInlineFile = (file: File) => editorRef.value?.insertInlineFile(file)
  const toggleCodeBlock = () => editorRef.value?.toggleCodeBlock()

  defineExpose<{
    getSegments: () => MessageSegment[]
    getText: () => string
    clearContent: () => void
    focus: () => void
    openEditor: (url: string, fileName: string) => void
    insertInlineImage: (file: File) => void
    insertInlineFile: (file: File) => void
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
    openEditor,
    insertInlineImage,
    insertInlineFile,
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
