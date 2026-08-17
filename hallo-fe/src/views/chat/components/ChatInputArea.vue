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

      <!-- TipTap 编辑器（含 @ 高亮） -->
      <div class="editor-container">
        <editor-content :editor="editor" />
        <!-- @ 选择器面板 -->
        <transition name="mention-fade">
          <div
            v-if="mentionPanel && listItems.length > 0"
            ref="mentionPanelRef"
            class="mention-panel"
            :style="mentionPanelStyle"
            @mousedown.prevent
          >
            <div
              v-for="(item, i) in listItems"
              :key="item.id"
              class="mention-item"
              :class="{ 'mention-item-active': i === mentionIndex }"
              @mousedown.prevent="selectItem(item)"
              @mouseenter="mentionIndex = i"
            >
              <template v-if="item.mentionAll">
                <v-icon icon="mdi-account-group-outline" size="22" class="mention-item-icon" />
                <span class="mention-item-name">{{ item.nickname }}</span>
              </template>
              <template v-else>
                <v-avatar size="22" class="mention-item-avatar" :color="toolService.getAvatarColor(item.uid ?? '')">
                  <v-img v-if="item.avatar" :src="item.avatar" />
                  <span v-else class="mention-avatar-text">{{ (item.nickname || '?').slice(0, 1) }}</span>
                </v-avatar>
                <span class="mention-item-name">{{ item.nickname }}</span>
                <span class="mention-item-account">@{{ item.account }}</span>
              </template>
            </div>
          </div>
        </transition>
      </div>

      <!-- 底部工具栏 -->
      <div class="toolbar-divider d-flex align-center px-3 pt-1 pb-1">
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
          @click="openEmojiPicker"
        />

        <!-- @ 成员选择按钮（仅群聊） -->
        <v-btn
          v-if="enableMentionAll"
          icon="mdi-at"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="toolbar-btn ml-1 icon-hover-primary"
          @click="insertMentionChar"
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
      :position="emojiPickerPos"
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
import { MessageSegmentType } from '@/enums/messageEnum'
import type { PendingFile } from '@/types/file'
import type { MentionAllSegment, MentionSegment, MessageSegment } from '@/types/message'
import type { User } from '@/types/user'
import { resolveAvatarUrl } from '@/utils/avatarUtil'
import { MENTION_ALL_TEXT } from '@/utils/mentionUtil'
import toolService from '@/utils/toolUtil'
import { useLoginUserStore } from '@/stores/loginUserStore'
import PendingFilePreview from '@/views/chat/components/file/PendingFilePreview.vue'
import CharacterCount from '@tiptap/extension-character-count'
import Mention from '@tiptap/extension-mention'
import Placeholder from '@tiptap/extension-placeholder'
import StarterKit from '@tiptap/starter-kit'
import { Editor, EditorContent, useEditor } from '@tiptap/vue-3'
import { storeToRefs } from 'pinia'
import { computed, nextTick, onMounted, ref, watch } from 'vue'

const MAX_TEXT_LENGTH = 5000
const MENTION_ALL_ID = 'all'

interface MentionListItem {
  id: string
  label?: string
  nickname: string
  account?: string
  avatar?: string
  uid?: string
  mentionAll?: boolean
}

const props = withDefaults(
  defineProps<{
    modelValue: string
    pendingFiles: PendingFile[]
    uploading: boolean
    uploadProgress: number
    mentionUsers: User[]
    enableMentionAll?: boolean
    placeholder?: string
  }>(),
  {
    mentionUsers: () => [],
    enableMentionAll: false,
    placeholder: '输入消息',
  },
)

const emit = defineEmits<{
  'update:modelValue': [value: string]
  send: []
  'file-add': [files: FileList | File[]]
  'file-remove': [index: number]
}>()

// 当前登录用户（用于判断 @ 是否指向自己，渲染时与 @所有人 保持相同样式）
const { user: loginUser } = storeToRefs(useLoginUserStore())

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
  if (!items) return false
  for (let i = 0; i < items.length; i++) {
    if (items[i].kind === 'file') {
      event.preventDefault()
      const file = items[i].getAsFile()
      if (file) {
        emit('file-add', [file])
      }
      return true
    }
  }
  return false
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
  if (props.enableMentionAll && (!query || MENTION_ALL_TEXT.toLowerCase().includes(query))) {
    items.push({ id: MENTION_ALL_ID, nickname: MENTION_ALL_TEXT, label: MENTION_ALL_TEXT, mentionAll: true })
  }
  for (const u of props.mentionUsers) {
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
  if (!mentionPanel.value || !mentionPanelRef.value || !editor.value || !mentionRange.value) return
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

/** @ 按钮：聚焦编辑器并插入 @，触发 TipTap Mention 的 suggestion 面板 */
const insertMentionChar = () => {
  if (!editor.value) return
  editor.value.commands.focus()
  editor.value.commands.insertContent('@')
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
      if (event.key === 'Enter' && !event.shiftKey && !event.ctrlKey && !event.altKey && !event.metaKey) {
        event.preventDefault()
        emit('send')
        return true
      }
      return false
    },
    handlePaste: (_view, event) => {
      return handlePaste(event)
    },
  },
  extensions: [
    StarterKit.configure({
      bold: false,
      italic: false,
      strike: false,
      code: false,
      codeBlock: false,
      horizontalRule: false,
      blockquote: false,
      heading: false,
      bulletList: false,
      orderedList: false,
      listItem: false,
      paragraph: {
        HTMLAttributes: { class: 'chat-paragraph' },
      },
      dropcursor: false,
    }),
    Placeholder.configure({
      placeholder: () => props.placeholder,
    }),
    CharacterCount.configure({
      limit: MAX_TEXT_LENGTH,
    }),
    Mention.configure({
      HTMLAttributes: { class: 'mention-node' },
      renderHTML({ options, node }) {
        const uid = node.attrs.id || ''
        if (uid === MENTION_ALL_ID) {
          return ['span', { ...options.HTMLAttributes, 'data-type': 'mention', 'data-mention-all': 'true' }, `@${MENTION_ALL_TEXT}`]
        }
        const member = props.mentionUsers.find((u) => u.uid === uid)
        const label = node.attrs.label || member?.nickname || uid
        // @自己 与 @所有人 同色（与消息气泡里的 mention-self 保持一致）
        const isSelf = uid === loginUser.value?.uid
        return ['span', { ...options.HTMLAttributes, 'data-type': 'mention', ...(isSelf ? { 'data-mention-self': 'true' } : {}) }, `@${label}`]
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

// ========== 从编辑器 JSON 提取 MessageSegment[] ==========
const getSegments = (): MessageSegment[] => {
  if (!editor.value) return []
  const json = editor.value.getJSON()
  const segments: MessageSegment[] = []

  const processContent = (content: any[]) => {
    for (const node of content) {
      if (node.type === 'paragraph' && node.content) {
        let textParts: string[] = []
        for (const item of node.content) {
          if (item.type === 'text') {
            textParts.push(item.text || '')
          } else if (item.type === 'hardBreak') {
            textParts.push('\n')
          } else if (item.type === 'mention') {
            if (textParts.length > 0) {
              segments.push({ type: MessageSegmentType.TEXT, content: textParts.join('') })
              textParts = []
            }
            const uid = item.attrs?.id || ''
            if (uid === MENTION_ALL_ID) {
              segments.push({ type: MessageSegmentType.MENTION_ALL } as MentionAllSegment)
            } else {
              const member = props.mentionUsers.find((u) => u.uid === uid)
              segments.push({
                type: MessageSegmentType.MENTION,
                userUid: uid,
                nickname: member?.nickname,
              } as MentionSegment)
            }
          }
        }
        if (textParts.length > 0) {
          segments.push({ type: MessageSegmentType.TEXT, content: textParts.join('') })
        }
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
      emit('update:modelValue', val)
    }
  },
)

// ========== 草稿恢复（切换会话时父级 modelValue → 编辑器） ==========
watch(
  () => props.modelValue,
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
  },
)

// ========== 面板跟随定位（文本输入时） ==========
onMounted(() => {
  editor.value?.on('transaction', () => {
    if (mentionPanel.value) {
      nextTick(() => positionMentionPanel())
    }
  })
})

// ========== 有新文件时自动聚焦编辑器 ==========
watch(
  () => props.pendingFiles.length,
  (newLen, oldLen) => {
    if (newLen > oldLen) {
      nextTick(() => editor.value?.commands.focus())
    }
  },
)

// ========== 图片编辑器 ==========
const showEditor = ref(false)
const editorImageUrl = ref('')
const editorFileName = ref('edited-image.png')
const editorPendingIndex = ref(-1)

function openEditorFromPending(index: number) {
  const pf = props.pendingFiles[index]
  if (!pf) return
  editorPendingIndex.value = index
  editorImageUrl.value = pf.previewUrl
  editorFileName.value = pf.file.name
  showEditor.value = true
}

function openEditor(url: string, fileName: string) {
  editorPendingIndex.value = -1
  editorImageUrl.value = url
  editorFileName.value = fileName
  showEditor.value = true
}

function handleEditorSave(result: EditResult) {
  if (editorPendingIndex.value >= 0) {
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
    emit('file-add', [result.file])
  }
}

defineExpose<{
  getSegments: () => MessageSegment[]
  getText: () => string
  clearContent: () => void
  focusInput: () => void
  openEditor: (url: string, fileName: string) => void
  editor: Editor | null
}>({
  getSegments,
  getText: () => editor.value?.getText() ?? '',
  clearContent: () => editor.value?.commands.clearContent(),
  focusInput: () => editor.value?.commands.focus(),
  openEditor,
  get editor(): Editor | null {
    return editor.value ?? null
  },
})
</script>

<style scoped>
.chat-input-wrapper {
  background: transparent;
  position: relative;
}

.editor-container {
  position: relative;
  padding: 10px 16px;
}

.mention-panel {
  position: absolute;
  z-index: 60;
  width: fit-content;
  min-width: 160px;
  max-width: 240px;
  max-height: 150px;
  overflow-y: auto;
  background: rgb(var(--v-theme-surface));
  border: 1px solid rgba(var(--v-theme-on-surface), 0.12);
  border-radius: 8px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.12);
  padding: 4px;
}

.mention-empty-panel {
  min-height: 40px;
}

.mention-item {
  display: flex;
  align-items: center;
  padding: 4px 8px;
  border-radius: 6px;
  cursor: pointer;
  font-size: 13px;
  white-space: nowrap;
}

.mention-item-active {
  background: rgba(var(--v-theme-primary), 0.08);
}

.mention-item-icon {
  margin-right: 6px;
  color: rgb(var(--v-theme-primary));
  flex-shrink: 0;
}

.mention-item-avatar {
  margin-right: 6px;
  flex-shrink: 0;
}

.mention-item-name {
  font-weight: 500;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
}

.mention-item-account {
  margin-left: 4px;
  font-size: 11px;
  color: rgba(var(--v-theme-on-surface), 0.45);
  flex-shrink: 0;
}

.mention-avatar-text {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  background: rgba(var(--v-theme-on-surface), 0.08);
}

.mention-empty {
  padding: 10px;
  text-align: center;
  font-size: 13px;
  color: rgba(var(--v-theme-on-surface), 0.45);
}

.mention-fade-enter-active,
.mention-fade-leave-active {
  transition: opacity 0.12s ease;
}

.mention-fade-enter-from,
.mention-fade-leave-to {
  opacity: 0;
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

.toolbar-divider {
  border-top: 1px solid rgba(var(--v-theme-on-surface), 0.1);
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

<style>
.chat-input-wrapper .ProseMirror {
  outline: none;
  min-height: 24px;
  max-height: 180px;
  overflow-y: auto;
  font-size: 16px;
  line-height: 1.5;
  white-space: pre-wrap;
  word-break: break-word;
}

.chat-input-wrapper .ProseMirror > * + * {
  margin-top: 0.25em;
}

.chat-input-wrapper .ProseMirror p.is-editor-empty:first-child::before {
  content: attr(data-placeholder);
  float: left;
  color: rgba(var(--v-theme-on-surface), 0.6);
  pointer-events: none;
  height: 0;
}

.chat-input-wrapper .ProseMirror .mention-node {
  color: rgb(var(--v-theme-primary));
  background: rgba(var(--v-theme-primary), 0.1);
  border-radius: 2px;
  font-weight: 500;
  padding: 0 1px;
}

.chat-input-wrapper .ProseMirror .mention-node[data-mention-all="true"],
.chat-input-wrapper .ProseMirror .mention-node[data-mention-self="true"] {
  background: #fff3e0;
  color: #e65100;
}

.v-theme--dark .chat-input-wrapper .ProseMirror .mention-node[data-mention-all="true"],
.v-theme--dark .chat-input-wrapper .ProseMirror .mention-node[data-mention-self="true"] {
  background: rgba(255, 152, 0, 0.18);
  color: #ffb74d;
}

.chat-input-wrapper .ProseMirror p {
  margin: 0;
}

.chat-input-wrapper .ProseMirror p.chat-paragraph {
  margin: 0;
}
</style>
