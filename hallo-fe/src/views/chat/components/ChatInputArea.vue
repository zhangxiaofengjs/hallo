<template>
  <div ref="inputAnchorRef" class="chat-input-wrapper px-3 pb-3 pt-1">
    <!-- 待发送文件预览：位于整个输入框上方 -->
    <PendingFilePreview
      v-if="pendingFiles.length > 0"
      class="mb-2"
      :files="pendingFiles"
      @remove="(index: number) => $emit('file-remove', index)"
      @edit="openEditorFromPending"
    />

    <v-sheet class="chat-input-card" rounded="lg" border>
      <!-- 文字样式工具栏：点击切换 加粗/斜体/删除线/下划线；可由底部开关隐藏 -->
      <transition name="format-toolbar">
        <!-- 用 v-if 而非 v-show：d-flex 带 !important，会盖过 v-show 的内联 display:none 导致默认隐藏失效 -->
        <div v-if="showFormatToolbar" class="format-toolbar d-flex align-center px-2">
          <v-tooltip :text="formatTooltips.bold" color="primary" location="top">
            <template #activator="{ props }">
              <v-btn
                v-bind="props"
                icon="mdi-format-bold"
                density="comfortable"
                variant="text"
                color="grey-darken-1"
                class="format-btn icon-hover-primary"
                :class="{ 'format-btn-active': editor?.isActive('bold') }"
                :disabled="isCodeBlockActive || selectionHasProtectedNode"
                @click="toggleBold"
              />
            </template>
          </v-tooltip>
          <v-tooltip :text="formatTooltips.italic" color="primary" location="top">
            <template #activator="{ props }">
              <v-btn
                v-bind="props"
                icon="mdi-format-italic"
                density="comfortable"
                variant="text"
                color="grey-darken-1"
                class="format-btn icon-hover-primary"
                :class="{ 'format-btn-active': editor?.isActive('italic') }"
                :disabled="isCodeBlockActive || selectionHasProtectedNode"
                @click="toggleItalic"
              />
            </template>
          </v-tooltip>
          <v-tooltip :text="formatTooltips.strike" color="primary" location="top">
            <template #activator="{ props }">
              <v-btn
                v-bind="props"
                icon="mdi-format-strikethrough"
                density="comfortable"
                variant="text"
                color="grey-darken-1"
                class="format-btn icon-hover-primary"
                :class="{ 'format-btn-active': editor?.isActive('strike') }"
                :disabled="isCodeBlockActive || selectionHasProtectedNode"
                @click="toggleStrike"
              />
            </template>
          </v-tooltip>
          <v-tooltip :text="formatTooltips.underline" color="primary" location="top">
            <template #activator="{ props }">
              <v-btn
                v-bind="props"
                icon="mdi-format-underline"
                density="comfortable"
                variant="text"
                color="grey-darken-1"
                class="format-btn icon-hover-primary"
                :class="{ 'format-btn-active': editor?.isActive('underline') }"
                :disabled="isCodeBlockActive || selectionHasProtectedNode"
                @click="toggleUnderline"
              />
            </template>
          </v-tooltip>
          <v-tooltip :text="formatTooltips.code" color="primary" location="top">
            <template #activator="{ props }">
              <v-btn
                v-bind="props"
                icon="mdi-code-tags"
                density="comfortable"
                variant="text"
                color="grey-darken-1"
                class="format-btn icon-hover-primary"
                :class="{ 'format-btn-active': editor?.isActive('codeBlock') }"
                :disabled="selectionHasProtectedNode"
                @click="toggleCodeBlock"
              />
            </template>
          </v-tooltip>
        </div>
      </transition>

      <!-- TipTap 编辑器（含 @ 高亮） -->
      <div class="editor-container">
        <editor-content :editor="editor" />
        <!-- @ 选择器面板 -->
        <transition name="mention-fade">
          <div
            v-if="mentionPanel && listItems.length > 0"
            ref="mentionPanelRef"
            class="mention-panel h-scrollbar"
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
                <v-avatar
                  size="22"
                  class="mention-item-avatar"
                  :color="toolService.getAvatarColor(item.uid ?? '')"
                >
                  <v-img v-if="item.avatar" :src="item.avatar" />
                  <span v-else class="mention-avatar-text">
                    {{ (item.nickname || '?').slice(0, 1) }}
                  </span>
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
          title="上传文件"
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
          :class="{ 'format-toggle-active': showEmojiPicker }"
          title="表情"
          @click="openEmojiPicker"
        />

        <!-- 文字样式工具栏开关（无 tooltip） -->
        <v-btn
          icon="mdi-format-text"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="toolbar-btn ml-1 icon-hover-primary"
          title="文本"
          :class="{ 'format-toggle-active': showFormatToolbar }"
          @click="showFormatToolbar = !showFormatToolbar"
        />

        <!-- @ 成员选择按钮（仅群聊）；聚焦在代码块内时禁用：代码块只能含纯文本，不能插入 @ 成员 -->
        <v-btn
          v-if="chatType === UserEnum.GROUP"
          icon="mdi-at"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="toolbar-btn ml-1 icon-hover-primary"
          :class="{ 'format-toggle-active': mentionPanel }"
          title="提及某成员"
          :disabled="isCodeBlockActive"
          @click="insertMentionChar"
        />

        <!-- 语音通话按钮（仅单聊） -->
        <v-btn
          v-if="chatType !== UserEnum.GROUP"
          icon="mdi-phone"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="toolbar-btn ml-1 icon-hover-primary"
          @click="$emit('start-voice-call')"
        />

        <<<<<<< HEAD
        <!-- 屏幕分享按钮（仅单聊） -->
        <v-btn
          v-if="chatType !== UserEnum.GROUP"
          icon="mdi-monitor-share"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="toolbar-btn ml-1 icon-hover-primary"
          title="分享屏幕"
          @click="$emit('start-screen-share')"
        />

        ======= >>>>>>> main
        <!-- 同时发送到主会话（仅消息列回复输入区显示） -->
        <v-checkbox
          v-if="showBroadcastToggle"
          v-model="broadcastChecked"
          label="同时发送到主会话"
          density="compact"
          hide-details
          color="primary"
          class="broadcast-checkbox ml-2"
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
  import { UserEnum } from '@/enums/userEnum'
  import type { PendingFile } from '@/types/file'
  import type { MessageSegment } from '@/types/message'
  import type { User } from '@/types/user'
  import toolService from '@/utils/toolUtil'
  import PendingFilePreview from '@/views/chat/components/file/PendingFilePreview.vue'
  import { useChatInputEditor } from '@/views/chat/composables/input/useChatInputEditor'
  import { useChatToolbar } from '@/views/chat/composables/input/useChatToolbar'
  import { useTextFormatToolbar } from '@/views/chat/composables/input/useTextFormatToolbar'
  import { Editor, EditorContent } from '@tiptap/vue-3'
  import { computed, nextTick, ref, toRef, watch } from 'vue'

  const props = withDefaults(
    defineProps<{
      modelValue: string
      pendingFiles: PendingFile[]
      uploading: boolean
      uploadProgress: number
      mentionUsers: User[]
      chatType?: UserEnum
      /** 是否显示「同时发送到主会话」勾选框（消息列回复输入区专用） */
      showBroadcastToggle?: boolean
      /** 广播勾选状态（v-model:broadcast） */
      broadcast?: boolean
    }>(),
    {
      mentionUsers: () => [],
      chatType: UserEnum.USER,
      showBroadcastToggle: false,
      broadcast: false,
    }
  )

  const emit = defineEmits<{
    'update:modelValue': [value: string]
    send: []
    'file-add': [files: FileList | File[]]
    'file-remove': [index: number]
    'start-voice-call': []
    'start-screen-share': []
    'update:broadcast': [value: boolean]
  }>()

  // 广播勾选（双向绑定：本地状态变更即通知父组件）
  const broadcastChecked = computed({
    get: () => props.broadcast,
    set: (value: boolean) => emit('update:broadcast', value),
  })

  // ========== TipTap 编辑器核心（编辑器实例/@ 选择器/样式命令/段序列化/草稿同步） ==========
  const {
    editor,
    mentionPanel,
    mentionIndex,
    mentionPanelStyle,
    listItems,
    selectItem,
    toggleBold,
    toggleItalic,
    toggleStrike,
    toggleUnderline,
    toggleCodeBlock,
    isCodeBlockActive,
    selectionHasProtectedNode,
    getSegments,
    getText,
    clearContent,
    focus,
  } = useChatInputEditor({
    modelValue: toRef(props, 'modelValue'),
    mentionUsers: toRef(props, 'mentionUsers'),
    chatType: toRef(props, 'chatType'),
    onSend: () => emit('send'),
    onUpdateModelValue: (json) => emit('update:modelValue', json),
    onFileAdd: (files) => emit('file-add', files),
  })

  // ========== 上方文字样式工具栏 ==========
  const { formatTooltips, showFormatToolbar } = useTextFormatToolbar()

  // ========== 下方工具栏（文件/表情/@ 按钮） ==========
  const {
    toggleFilePicker,
    onFileSelected,
    showEmojiPicker,
    inputAnchorRef,
    emojiPickerPos,
    openEmojiPicker,
    onEmojiSelect,
    insertMentionChar,
  } = useChatToolbar({
    editor,
    isCodeBlockActive,
    onFileAdd: (files) => emit('file-add', files),
  })

  // ========== 有新文件时自动聚焦编辑器 ==========
  watch(
    () => props.pendingFiles.length,
    (newLen, oldLen) => {
      if (newLen > oldLen) {
        nextTick(() => focus())
      }
    }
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
    getText,
    clearContent,
    focusInput: () => focus(),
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
    padding: 10px 0 10px 16px;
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
    /* 底部工具栏（表情/文件/发送）不再铺灰色背景，仅保留一条细分隔线 */
    background: transparent;
    border-top: 1px solid rgba(var(--v-theme-on-surface), 0.08);
    border-radius: 0 0 12px 12px;
  }

  .toolbar-btn {
    width: 34px;
    height: 34px;
  }

  .format-toolbar {
    /* 仅顶部文字样式工具栏保留浅灰底色 */
    background: rgba(var(--v-theme-on-surface), 0.03);
    border-bottom: 1px solid rgba(var(--v-theme-on-surface), 0.06);
    border-radius: 12px 12px 0 0;
  }

  .broadcast-checkbox {
    /* 默认 v-checkbox 根节点 min-height 40px（56-16px，compact 密度），会撑高工具栏行高
       → 压到与发送键同高 32px，保证副面板输入区与主面板等高 */
    max-width: 160px;
    min-width: 0; /* 允许收缩，触发 label 省略，避免文字侵入发送按钮 */
    min-height: 32px;
    margin: 0;

    :deep(.v-input__control),
    :deep(.v-selection-control) {
      min-height: 32px;
    }

    :deep(.v-label) {
      font-size: 12px;
      color: rgba(var(--v-theme-on-surface), 0.75);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      min-width: 0;
    }
  }

  .format-btn {
    width: 30px;
    height: 30px;
    margin: 2px;
  }

  .format-btn-active {
    background: rgba(var(--v-theme-primary), 0.12) !important;
    color: rgb(var(--v-theme-primary)) !important;
  }

  /* 顶部格式工具栏显隐过渡（底部开关控制） */
  .format-toolbar-enter-active,
  .format-toolbar-leave-active {
    transition: opacity 0.15s ease;
  }
  .format-toolbar-enter-from,
  .format-toolbar-leave-to {
    opacity: 0;
  }

  /* 格式工具栏开关：顶部栏显示时高亮为主色，收起时恢复灰色 */
  .format-toggle-active {
    color: rgb(var(--v-theme-primary)) !important;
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
    /* 斜体 skew 的绘制溢出可能撑出横向滚动条，隐藏之 */
    overflow-x: hidden;
    padding-right: 16px;
    font-size: 16px;
    line-height: 1.5;
    white-space: pre-wrap;
    word-break: break-word;
    scrollbar-width: thin;
    scrollbar-color: #ccc transparent;
  }
  .chat-input-wrapper .ProseMirror::-webkit-scrollbar {
    width: 6px;
  }
  .chat-input-wrapper .ProseMirror::-webkit-scrollbar-track {
    background: transparent;
  }
  .chat-input-wrapper .ProseMirror::-webkit-scrollbar-thumb {
    background-color: #ccc;
    border-radius: 2px;
  }
  .chat-input-wrapper .ProseMirror::-webkit-scrollbar-thumb:hover {
    background-color: #999;
  }

  .chat-input-wrapper .ProseMirror > * + * {
    margin-top: 0.25em;
  }

  /* 斜体：CJK 字体无斜体字形且 Chromium 不合成，用 skew 强制倾斜；inline-block 让 transform 对内联元素生效 */
  .chat-input-wrapper .ProseMirror em {
    font-style: italic;
    display: inline-block;
    font-synthesis: style;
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

  .chat-input-wrapper .ProseMirror .mention-node[data-mention-all='true'],
  .chat-input-wrapper .ProseMirror .mention-node[data-mention-self='true'] {
    background: #fff3e0;
    color: #e65100;
  }

  /* 链接：输入框与气泡一致（WeChat 风格）——纯主题蓝、默认不下划线；悬停时显示下划线 */
  .chat-input-wrapper .ProseMirror a {
    color: rgb(var(--v-theme-primary));
    text-decoration: none;
  }
  .chat-input-wrapper .ProseMirror a:hover {
    text-decoration: underline;
  }

  .chat-input-wrapper .ProseMirror p {
    margin: 0;
  }

  .chat-input-wrapper .ProseMirror p.chat-paragraph {
    margin: 0;
  }

  /* 代码块：等宽字体、浅灰底、保留空白、超长横向滚动 */
  .chat-input-wrapper .ProseMirror pre {
    background: rgba(var(--v-theme-on-surface), 0.06);
    border: 1px solid rgba(var(--v-theme-on-surface), 0.1);
    border-radius: 6px;
    padding: 8px 12px;
    margin: 4px 0;
    font-family: 'Cascadia Code', Consolas, 'Courier New', monospace;
    font-size: 13px;
    line-height: 1.5;
    white-space: pre;
    overflow-x: auto;
  }

  .chat-input-wrapper .ProseMirror pre code {
    font-family: inherit;
    font-size: inherit;
    color: inherit;
    background: none;
    padding: 0;
  }

  /* 黑天模式：@自己/所有人高亮 + 输入框滚动条改用暗色，保证黑底可读 */
  .v-theme--dark .chat-input-wrapper .ProseMirror .mention-node[data-mention-all='true'],
  .v-theme--dark .chat-input-wrapper .ProseMirror .mention-node[data-mention-self='true'] {
    background: rgba(230, 81, 0, 0.22);
    color: #ffb74d;
  }
  .v-theme--dark .chat-input-wrapper .ProseMirror {
    scrollbar-color: rgba(255, 255, 255, 0.25) transparent;
  }
  .v-theme--dark .chat-input-wrapper .ProseMirror::-webkit-scrollbar-thumb {
    background-color: rgba(255, 255, 255, 0.25);
  }
  .v-theme--dark .chat-input-wrapper .ProseMirror::-webkit-scrollbar-thumb:hover {
    background-color: rgba(255, 255, 255, 0.4);
  }

  /* 黑天模式：输入区工具栏图标默认深灰（.text-grey-darken-1 带 !important）在黑底不可见，
     改为自适应浅灰；激活/悬停态仍以主色高亮（specificity 更高以覆盖默认浅灰） */
  .v-theme--dark .chat-input-card .format-btn,
  .v-theme--dark .chat-input-card .toolbar-btn,
  .v-theme--dark .chat-input-card .send-btn {
    color: rgba(var(--v-theme-on-surface), 0.55) !important;
  }

  .v-theme--dark .chat-input-card .format-btn.format-btn-active,
  .v-theme--dark .chat-input-card .toolbar-btn.format-toggle-active,
  .v-theme--dark .chat-input-card .format-btn:hover,
  .v-theme--dark .chat-input-card .toolbar-btn:hover,
  .v-theme--dark .chat-input-card .send-btn:hover {
    color: rgb(var(--v-theme-primary)) !important;
  }

  /* 黑色主题色 + 黑天模式：激活/悬停态用主色（黑）在黑底不可见，
     改用与链接一致的浅蓝高亮（specificity 更高以覆盖上面的主色规则与 .icon-hover-primary） */
  html.theme-black.theme-dark .chat-input-card .format-btn.format-btn-active,
  html.theme-black.theme-dark .chat-input-card .toolbar-btn.format-toggle-active,
  html.theme-black.theme-dark .chat-input-card .format-btn:hover,
  html.theme-black.theme-dark .chat-input-card .toolbar-btn:hover,
  html.theme-black.theme-dark .chat-input-card .send-btn:hover {
    color: #64b5f6 !important;
  }
</style>
