import type { Editor } from '@tiptap/vue-3'
import { ref, type Ref } from 'vue'

export interface UseChatToolbarOptions {
  /** 编辑器实例（表情定位、@ 插入依赖） */
  editor: Ref<Editor | undefined>
  /** 光标是否位于代码块内（代码块内禁用 @ 按钮） */
  isCodeBlockActive: Ref<boolean>
  /** 选择文件后回调（file-add） */
  onFileAdd: (files: FileList | File[]) => void
}

/**
 * 下方的工具栏：文件选择器、表情选择器、@ 成员按钮。
 * 发送按钮在模板里直接 emit，格式工具栏开关在 useTextFormatToolbar 中维护。
 */
export function useChatToolbar(options: UseChatToolbarOptions) {
  const { editor, isCodeBlockActive, onFileAdd } = options

  // ========== 文件选择器 ==========
  const fileInputRef = ref<HTMLInputElement>()

  const toggleFilePicker = () => {
    fileInputRef.value?.click()
  }

  const onFileSelected = (event: Event) => {
    const input = event.target as HTMLInputElement
    const files = input.files
    if (files && files.length > 0) {
      onFileAdd(files)
    }
    input.value = ''
  }

  // ========== 表情插入 ==========
  const showEmojiPicker = ref(false)
  const inputAnchorRef = ref<HTMLElement | null>(null)
  /** 记录打开时输入框内光标的位置，表情面板在输入框上方跟随光标弹出 */
  const emojiPickerPos = ref<{ x: number; y: number } | null>(null)

  const openEmojiPicker = () => {
    // 用 TipTap 测量光标在视口中的坐标（coordsAtPos 返回视口坐标）
    if (editor.value) {
      const from = editor.value.state.selection.from
      const coords = editor.value.view.coordsAtPos(from)
      if (coords && coords.left != null && coords.top != null) {
        emojiPickerPos.value = { x: coords.left, y: coords.top }
      }
    }
    showEmojiPicker.value = true
  }

  const onEmojiSelect = (emoji: string) => {
    if (editor.value) {
      editor.value.commands.focus()
      editor.value.commands.insertContent(emoji)
    }
  }

  // ========== @ 成员按钮：聚焦编辑器并插入 @，触发 TipTap Mention 的 suggestion 面板；代码块内禁用 ==========
  const insertMentionChar = () => {
    if (!editor.value) return
    if (isCodeBlockActive.value) return
    editor.value.commands.focus()
    editor.value.commands.insertContent('@')
  }

  return {
    fileInputRef,
    toggleFilePicker,
    onFileSelected,
    showEmojiPicker,
    inputAnchorRef,
    emojiPickerPos,
    openEmojiPicker,
    onEmojiSelect,
    insertMentionChar,
  }
}
