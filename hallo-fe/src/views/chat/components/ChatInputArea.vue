<template>
  <div ref="inputAnchorRef" class="chat-input-wrapper px-3 pb-3 pt-1">
    <v-sheet class="chat-input-card" rounded="lg" border>
      <!-- 待发送文件预览 -->
      <PendingFilePreview
        v-if="pendingFiles.length > 0"
        :files="pendingFiles"
        @remove="(index: number) => $emit('file-remove', index)"
        @edit="openEditorFromPending"
      />

      <!-- 多行输入框 -->
      <v-textarea
        ref="textareaRef"
        v-model="inputText"
        auto-grow
        rows="1"
        max-rows="5"
        hide-details
        variant="plain"
        placeholder="输入消息"
        class="chat-textarea px-4"
        bg-color="transparent"
        :maxlength="MAX_TEXT_LENGTH"
        @keydown.enter.exact.prevent="$emit('send')"
        @paste="handlePaste"
      />

      <!-- 底部工具栏 -->
      <div class="d-flex align-center px-3 pb-2">
        <!-- 文件选择器 -->
        <v-btn
          icon="mdi-file-plus-outline"
          density="comfortable"
          size="28px"
          variant="text"
          color="grey-darken-1"
          class="toolbar-btn icon-hover-primary"
          @click="toggleFilePicker"
        />
        <input
          ref="fileInputRef"
          type="file"
          multiple
          style="display: none"
          @change="onFileSelected"
        />

        <!-- 表情按钮 -->
        <v-btn
          icon="mdi-emoticon-outline"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="toolbar-btn ml-1 icon-hover-primary"
          @click="showEmojiPicker = true"
        />

        <v-spacer />

        <!-- 发送按钮 -->
        <v-btn
          icon="mdi-send"
          color="grey-darken-1"
          density="compact"
          variant="text"
          class="send-btn icon-hover-primary"
          @click="$emit('send')"
        />
      </div>

      <!-- 上传进度条 -->
      <v-progress-linear
        v-if="uploading"
        :model-value="uploadProgress"
        color="primary"
        height="2"
        class="upload-bar"
      />
    </v-sheet>

    <!-- 表情选择器 -->
    <EmojiPicker
      v-model="showEmojiPicker"
      floating
      :anchor="inputAnchorRef"
      @select="onEmojiSelect"
    />

    <!-- 图片编辑器 -->
    <image-editor-dialog
      v-model="showEditor"
      :image-url="editorImageUrl"
      :file-name="editorFileName"
      @save="handleEditorSave"
    />
  </div>
</template>

<script lang="ts" setup>
  import EmojiPicker from '@/components/EmojiPickerComponent.vue'
  import ImageEditorDialog from '@/components/ImageEditorDialog.vue'
  import { type EditResult } from '@/composables/useImageEditor'
  import PendingFilePreview from '@/views/chat/components/file/PendingFilePreview.vue'
  import type { PendingFile } from '@/types/file'
  import { computed, nextTick, ref, watch } from 'vue'

  const MAX_TEXT_LENGTH = 5000

  const props = defineProps<{
    modelValue: string
    pendingFiles: PendingFile[]
    uploading: boolean
    uploadProgress: number
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: string]
    send: []
    'file-add': [files: FileList | File[]]
    'file-remove': [index: number]
  }>()

  // ========== v-model 双向绑定 ==========
  const inputText = computed({
    get: () => props.modelValue,
    set: (val: string) => emit('update:modelValue', val),
  })

  // ========== 文件选择器 ==========
  const fileInputRef = ref<HTMLInputElement>()

  const toggleFilePicker = () => {
    fileInputRef.value?.click()
  }

  const onFileSelected = (event: Event) => {
    const input = event.target as HTMLInputElement
    const files = input.files
    if (files && files.length > 0) {
      emit('file-add', files)
    }
    input.value = ''
  }

  // ========== 粘贴文件 ==========
  const handlePaste = (event: ClipboardEvent) => {
    const items = event.clipboardData?.items
    if (!items) return
    for (let i = 0; i < items.length; i++) {
      if (items[i].kind === 'file') {
        event.preventDefault()
        const file = items[i].getAsFile()
        if (file) {
          emit('file-add', [file])
        }
        return
      }
    }
  }

  // ========== 表情插入 ==========
  const showEmojiPicker = ref(false)
  // 悬浮表情面板的定位锚点（聊天输入框容器）
  const inputAnchorRef = ref<HTMLElement | null>(null)
  const textareaRef = ref<any>()

  const getTextareaEl = (): HTMLTextAreaElement | null => {
    return (textareaRef.value?.$el as HTMLElement)?.querySelector('textarea') || null
  }

  const onEmojiSelect = (emoji: string) => {
    const textarea = getTextareaEl()
    if (textarea) {
      const start = textarea.selectionStart
      const end = textarea.selectionEnd
      const text = props.modelValue
      const newText = text.slice(0, start) + emoji + text.slice(end)
      inputText.value = newText
      nextTick(() => {
        textarea.selectionStart = textarea.selectionEnd = start + emoji.length
        textarea.focus()
      })
    } else {
      inputText.value = props.modelValue + emoji
    }
  }

  // ========== 有新文件时自动聚焦输入框 ==========
  watch(
    () => props.pendingFiles.length,
    (newLen, oldLen) => {
      if (newLen > oldLen) {
        nextTick(() => getTextareaEl()?.focus())
      }
    }
  )

  // ========== 图片编辑器 ==========
  const showEditor = ref(false)
  const editorImageUrl = ref('')
  const editorFileName = ref('edited-image.png')
  const editorPendingIndex = ref(-1)

  /** 从待发送列表打开编辑器 */
  function openEditorFromPending(index: number) {
    const pf = props.pendingFiles[index]
    if (!pf) return
    editorPendingIndex.value = index
    editorImageUrl.value = pf.previewUrl
    editorFileName.value = pf.file.name
    showEditor.value = true
  }

  /** 外部调用（如灯箱）打开编辑器 */
  function openEditor(url: string, fileName: string) {
    editorPendingIndex.value = -1
    editorImageUrl.value = url
    editorFileName.value = fileName
    showEditor.value = true
  }

  /** 编辑器保存回调 */
  function handleEditorSave(result: EditResult) {
    if (editorPendingIndex.value >= 0) {
      // 替换待发送列表中的文件
      const idx = editorPendingIndex.value
      if (idx < props.pendingFiles.length) {
        const oldUrl = props.pendingFiles[idx].previewUrl
        if (oldUrl) URL.revokeObjectURL(oldUrl)
        props.pendingFiles[idx] = {
          file: result.file,
          previewUrl: URL.createObjectURL(result.file),
        }
      }
    } else {
      // 灯箱来源：将编辑结果添加到待发送文件列表
      emit('file-add', [result.file])
    }
  }

  defineExpose({ openEditor, focusInput: () => getTextareaEl()?.focus() })
</script>

<style scoped>
  .chat-input-wrapper {
    background: transparent;
  }

  .chat-input-card {
    box-shadow: 0 1px 3px rgba(0, 0, 0, 0.08);
    transition:
      box-shadow 0.2s,
      border-color 0.2s;
  }

  .chat-input-card:focus-within {
    border-color: rgb(var(--v-theme-primary));
    box-shadow: 0 0 0 2px rgba(var(--v-theme-primary), 0.12);
  }

  /* 彻底干掉 v-textarea(variant="plain") 内部所有自带效果 */
  .chat-textarea :deep(.v-field) {
    box-shadow: none !important;
    background: transparent !important;
    border: none !important;
    outline: none !important;
  }

  .chat-textarea :deep(.v-field::before),
  .chat-textarea :deep(.v-field::after) {
    display: none !important;
    content: none !important;
    opacity: 0 !important;
  }

  .chat-textarea :deep(.v-field__overlay) {
    display: none !important;
    opacity: 0 !important;
  }

  .chat-textarea :deep(.v-field__outline) {
    display: none !important;
  }

  .chat-textarea :deep(.v-field__input) {
    mask-image: none;
    -webkit-mask-image: none;
    padding-top: 6px;
    padding-bottom: 2px;
  }

  .chat-textarea :deep(textarea) {
    line-height: 1.5;
    font-size: 16px;
  }

  .toolbar-btn {
    width: 34px;
    height: 34px;
  }

  .send-btn {
    width: 32px;
    height: 32px;
    border-radius: 50% !important;
  }

  .upload-bar {
    border-radius: 0 0 12px 12px;
    overflow: hidden;
  }
</style>
