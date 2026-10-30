<template>
  <div class="chat-input-wrapper px-3 pb-3 pt-1">
    <LongTextFileHint
      v-if="showLongTextHint"
      :count="hintCount"
      :max="MAX_TEXT_LENGTH"
      :oversize-paste="Boolean(pendingOversizeText)"
      :reached-limit="hintReachedLimit"
      :has-inline-media="hasInlineMedia"
      :converting="composer.uploading"
      :dismissible="Boolean(pendingOversizeText) || hasInlineMedia || !hintReachedLimit"
      @convert="handleConvertToTextFile"
      @dismiss="dismissLongTextHint"
    />

    <v-sheet class="chat-input-card" rounded="lg" border>
      <!-- 文字样式工具栏：点击切换 加粗/斜体/删除线/下划线；可由底部开关隐藏 -->
      <!-- 用 v-if 而非 v-show：d-flex 带 !important，会盖过 v-show 的内联 display:none 导致默认隐藏失效 -->
      <transition name="format-toolbar">
        <TopFormatToolbar
          v-if="showFormatToolbar"
          :editor="editor"
          :toggle-code-block="toggleCodeBlock"
          :selection-has-protected-node="selectionHasProtectedNode"
        />
      </transition>

      <!-- TipTap 编辑器表面：编辑器 DOM + @ 选择器面板 + 图片编辑器 + 段序列化全部内聚于子组件。
           编辑器实时状态从子暴露面读取（getter 在父 effect 内执行 ⇒ 跨组件保响应），喂给上下两条工具栏 -->
      <TipTapInput
        ref="tipTapInputRef"
        :model-value="modelValue"
        :mention-users="composer.mentionUsers"
        :chat-type="composer.chatType"
        :placeholder="composer.placeholder"
        @update:model-value="$emit('update:modelValue', $event)"
        @send="$emit('send')"
        @oversize-paste="handleOversizePaste"
      />

      <!-- 底部工具栏 -->
      <BottomToolbar
        :editor="editor"
        :chat-type="composer.chatType"
        :peer="peer"
        :is-code-block-active="isCodeBlockActive"
        :mention-panel-active="mentionPanelActive"
        :is-thread="isThread"
        :show-broadcast-toggle="showBroadcastToggle"
        :broadcast="broadcast"
        :show-format-toolbar="showFormatToolbar"
        @file-add="(files: FileList | File[]) => $emit('file-add', files)"
        @send="$emit('send')"
        @create-checkin="$emit('create-checkin')"
        @start-voice-call="$emit('start-voice-call')"
        @start-screen-share="$emit('start-screen-share')"
        @update:broadcast="(value: boolean) => $emit('update:broadcast', value)"
        @toggle-format="showFormatToolbar = !showFormatToolbar"
      />

      <!-- 上传进度条 -->
      <v-progress-linear
        v-if="composer.uploading"
        :model-value="composer.uploadProgress"
        color="primary"
        height="2"
        class="upload-bar"
      />
    </v-sheet>
  </div>
</template>

<script lang="ts" setup>
  import { MessageSegmentType } from '@/enums/messageEnum'
  import { MAX_TEXT_LENGTH, TEXT_FILE_HINT_LENGTH } from '@/editor/chatInputExtensions'
  import type { MessageSegment } from '@/types/message'
  import type { User } from '@/types/user'
  import BottomToolbar from '@/views/chat/components/input/ChatInputArea/BottomToolbar.vue'
  import LongTextFileHint from '@/views/chat/components/input/ChatInputArea/LongTextFileHint.vue'
  import TopFormatToolbar from '@/views/chat/components/input/ChatInputArea/TopFormatToolbar.vue'
  import TipTapInput from '@/views/chat/components/input/TipTapInput.vue'
  import type { SessionComposer } from '@/views/chat/types/session'
  import { Editor } from '@tiptap/vue-3'
  import { computed, ref, watch } from 'vue'

  const props = withDefaults(
    defineProps<{
      /** 输入草稿（v-model，会话 composable 侧 WritableComputedRef） */
      modelValue: string
      /** 输入态组：会话类型 / 可 @ 成员 / 待发附件 / 上传态 / 占位（会话 ctx reactive 打包整体下发） */
      composer: SessionComposer
      /** 是否显示「同时发送到主会话」勾选框（消息列回复输入区专用） */
      showBroadcastToggle?: boolean
      /** 广播勾选状态（v-model:broadcast） */
      broadcast?: boolean
      /** 是否消息列（thread）回复输入区：发起群签到等主会话专属入口在此隐藏 */
      isThread?: boolean
      /** 会话对方（群聊为群、单聊为人）：判断是否机器人、建计划任务时取会话 uid 都用它 */
      peer?: User
    }>(),
    {
      isThread: false,
      showBroadcastToggle: false,
      broadcast: false,
    }
  )

  defineEmits<{
    'update:modelValue': [value: string]
    send: []
    'create-checkin': []
    'file-add': [files: FileList | File[]]
    'start-voice-call': []
    'start-screen-share': []
    'update:broadcast': [value: boolean]
  }>()

  // ========== 编辑器表面桥接 ==========
  // TipTap 编辑器（实例 / @ 选择器 / 段序列化 / 图片编辑）已内聚到 TipTapInput，本组件只留壳：
  // 持有子组件 ref，把其实时状态经 computed 转喂上下两条工具栏，并把对外方法转发出去。
  // 子暴露面均为 getter/函数 —— 父级在 computed 中读取时 getter 在父 effect 内执行、内部 ref 读取
  // 建立依赖 ⇒ 跨组件保响应（工具栏按钮禁用态、@ 面板高亮等照常跟随光标/选区变化）。
  const tipTapInputRef = ref<InstanceType<typeof TipTapInput>>()

  const editor = computed(() => tipTapInputRef.value?.editor ?? undefined)
  const characterCount = computed(() => tipTapInputRef.value?.characterCount ?? 0)
  const isCodeBlockActive = computed(() => tipTapInputRef.value?.isCodeBlockActive ?? false)
  const selectionHasProtectedNode = computed(
    () => tipTapInputRef.value?.selectionHasProtectedNode ?? false
  )
  const mentionPanelActive = computed(() => tipTapInputRef.value?.mentionPanel ?? false)
  const hasInlineMedia = computed(() => {
    void props.modelValue
    return (tipTapInputRef.value?.getSegments() ?? []).some(
      (segment) =>
        segment.type === MessageSegmentType.IMAGE || segment.type === MessageSegmentType.FILE
    )
  })
  const toggleCodeBlock = () => tipTapInputRef.value?.toggleCodeBlock()

  // ========== 上方文字样式工具栏显隐（底部"文本"开关控制，组件内展示） ==========
  const showFormatToolbar = ref(false)

  // ========== 长文本转文件 ==========
  const longTextHintDismissed = ref(false)
  const pendingOversizeText = ref<string | null>(null)
  let pendingOversizeSnapshot = ''

  const hintCount = computed(() => pendingOversizeText.value?.length ?? characterCount.value)
  const hintReachedLimit = computed(() => hintCount.value >= MAX_TEXT_LENGTH)
  const showLongTextHint = computed(
    () =>
      pendingOversizeText.value !== null ||
      hintReachedLimit.value ||
      (characterCount.value >= TEXT_FILE_HINT_LENGTH && !longTextHintDismissed.value)
  )

  const dismissLongTextHint = () => {
    if (pendingOversizeText.value !== null) {
      pendingOversizeText.value = null
      pendingOversizeSnapshot = ''
      return
    }
    longTextHintDismissed.value = true
  }

  const handleOversizePaste = (_pastedText: string, combinedText: string) => {
    pendingOversizeText.value = combinedText
    pendingOversizeSnapshot = props.modelValue
  }

  const handleConvertToTextFile = async () => {
    const converted = await props.composer.sendTextFile(pendingOversizeText.value ?? undefined)
    if (converted) {
      pendingOversizeText.value = null
      pendingOversizeSnapshot = ''
      longTextHintDismissed.value = false
    }
  }

  watch(
    () => props.composer.draftKey,
    () => {
      longTextHintDismissed.value = false
      pendingOversizeText.value = null
      pendingOversizeSnapshot = ''
    }
  )

  watch(
    () => props.modelValue,
    (value) => {
      if (pendingOversizeText.value !== null && value !== pendingOversizeSnapshot) {
        pendingOversizeText.value = null
        pendingOversizeSnapshot = ''
      }
    }
  )

  // ========== 对外契约（ChatInputAreaLike）保持不变，仅转发到编辑器表面 ==========
  defineExpose<{
    getSegments: () => MessageSegment[]
    getText: () => string
    clearContent: () => void
    focusInput: () => void
    openEditor: (url: string, fileName: string) => void
    insertInlineImage: (file: File) => void
    insertInlineFile: (file: File) => void
    editor: Editor | null
  }>({
    getSegments: () => tipTapInputRef.value?.getSegments() ?? [],
    getText: () => tipTapInputRef.value?.getText() ?? '',
    clearContent: () => tipTapInputRef.value?.clearContent(),
    focusInput: () => tipTapInputRef.value?.focus(),
    openEditor: (url, fileName) => tipTapInputRef.value?.openEditor(url, fileName),
    insertInlineImage: (file) => tipTapInputRef.value?.insertInlineImage(file),
    insertInlineFile: (file) => tipTapInputRef.value?.insertInlineFile(file),
    get editor(): Editor | null {
      return tipTapInputRef.value?.editor ?? null
    },
  })
</script>

<style scoped>
  .chat-input-wrapper {
    background: transparent;
    position: relative;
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

  /* 顶部格式工具栏显隐过渡（底部开关控制） */
  .format-toolbar-enter-active,
  .format-toolbar-leave-active {
    transition: opacity 0.15s ease;
  }
  .format-toolbar-enter-from,
  .format-toolbar-leave-to {
    opacity: 0;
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
    font-size: 14px;
    line-height: 1.5;
    white-space: pre-wrap;
    word-break: break-word;
    scrollbar-width: thin;
    scrollbar-color: #ccc transparent;
  }

  .chat-input-wrapper .ProseMirror h1,
  .chat-input-wrapper .ProseMirror h2,
  .chat-input-wrapper .ProseMirror h3,
  .chat-input-wrapper .ProseMirror h4,
  .chat-input-wrapper .ProseMirror h5,
  .chat-input-wrapper .ProseMirror h6 {
    margin: 4px 0;
    font-weight: 600;
    line-height: 1.4;
  }

  .chat-input-wrapper .ProseMirror h1 {
    font-size: 20px;
  }

  .chat-input-wrapper .ProseMirror h2 {
    font-size: 18px;
  }

  .chat-input-wrapper .ProseMirror h3 {
    font-size: 16px;
  }

  .chat-input-wrapper .ProseMirror h4 {
    font-size: 15px;
  }

  .chat-input-wrapper .ProseMirror h5 {
    font-size: 14px;
  }

  .chat-input-wrapper .ProseMirror h6 {
    font-size: 13px;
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

  .chat-input-wrapper .ProseMirror ul,
  .chat-input-wrapper .ProseMirror ol {
    margin: 0.25em 0;
    padding-left: 1.5em;
  }

  .chat-input-wrapper .ProseMirror ul {
    list-style: disc;
  }

  .chat-input-wrapper .ProseMirror ol {
    list-style: decimal;
  }

  .chat-input-wrapper .ProseMirror li {
    margin: 2px 0;
  }

  .chat-input-wrapper .ProseMirror li > p {
    margin: 0;
  }

  .chat-input-wrapper .ProseMirror blockquote {
    margin: 0.35em 0;
    padding: 4px 10px;
    border-left: 3px solid rgba(var(--v-theme-primary), 0.45);
    border-radius: 0 4px 4px 0;
    background: rgba(var(--v-theme-primary), 0.04);
    color: rgba(var(--v-theme-on-surface), 0.72);
  }

  .chat-input-wrapper .ProseMirror blockquote > * + * {
    margin-top: 0.25em;
  }

  .chat-input-wrapper .ProseMirror hr {
    margin: 8px 0;
    border: 0;
    border-top: 1px solid rgba(var(--v-theme-on-surface), 0.18);
  }

  .chat-input-wrapper .ProseMirror table {
    width: 100%;
    margin: 6px 0;
    border-collapse: collapse;
    table-layout: fixed;
  }

  .chat-input-wrapper .ProseMirror th,
  .chat-input-wrapper .ProseMirror td {
    min-width: 48px;
    border: 1px solid rgba(var(--v-theme-on-surface), 0.16);
    padding: 5px 8px;
    text-align: left;
    vertical-align: top;
  }

  .chat-input-wrapper .ProseMirror th {
    background: rgba(var(--v-theme-on-surface), 0.06);
    font-weight: 600;
  }

  .chat-input-wrapper .ProseMirror .selectedCell {
    background: rgba(var(--v-theme-primary), 0.1);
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

  /* 行内图片：嵌在文字流中，与文字底部对齐，hover 显示编辑/删除按钮 */
  .chat-input-wrapper .ProseMirror .inline-image-node {
    position: relative;
    display: inline-block;
    /* 图片底边与文字底边对齐 */
    vertical-align: bottom;
    line-height: 0;
    margin: 0 2px;
    padding-right: 2px;
    padding-left: 2px;
  }
  .chat-input-wrapper .ProseMirror .inline-image-thumb {
    /* block 消除行内图片的基线间隙，节点高度精确等于图片 */
    display: block;
    max-width: 100px;
    max-height: 100px;
    min-width: 100px;
    min-height: 50px;
  }
  .chat-input-wrapper .ProseMirror .inline-image-actions {
    position: absolute;
    top: 4px;
    right: 4px;
    display: flex;
    gap: 4px;
    opacity: 0;
    transition: opacity 0.15s ease;
  }
  .chat-input-wrapper .ProseMirror .inline-image-node:hover .inline-image-actions {
    opacity: 1;
  }
  .chat-input-wrapper .ProseMirror .inline-image-btn {
    width: 22px;
    height: 22px;
    border: none;
    border-radius: 50%;
    background: rgba(0, 0, 0, 0.55);
    color: #fff;
    font-size: 12px;
    line-height: 22px;
    text-align: center;
    cursor: pointer;
    padding: 0;
  }
  .chat-input-wrapper .ProseMirror .inline-image-btn:hover {
    background: rgba(0, 0, 0, 0.8);
  }

  .chat-input-wrapper .ProseMirror .inline-file-node {
    position: relative;
    display: inline-flex;
    align-items: center;
    gap: 2px;
    max-width: 100%;
    vertical-align: bottom;
    margin: 0 2px;
    padding: 0 6px 0 8px;
    border-radius: 4px;
    background: rgba(var(--v-theme-primary), 0.1);
    color: rgb(var(--v-theme-primary));
    font-size: 15px;
    line-height: 1.5;
    cursor: default;
  }
  .chat-input-wrapper .ProseMirror .inline-file-node:hover {
    background: rgba(var(--v-theme-primary), 0.18);
  }
  .chat-input-wrapper .ProseMirror .inline-file-label {
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    word-break: normal;
  }
  .chat-input-wrapper .ProseMirror .inline-file-btn {
    flex-shrink: 0;
    width: 16px;
    height: 16px;
    border: none;
    border-radius: 50%;
    background: transparent;
    color: rgb(var(--v-theme-primary));
    font-size: 12px;
    line-height: 16px;
    text-align: center;
    cursor: pointer;
    padding: 0;
  }
  .chat-input-wrapper .ProseMirror .inline-file-btn:hover {
    background: rgba(var(--v-theme-primary), 0.2);
    color: rgb(var(--v-theme-primary));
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

  .chat-input-wrapper .ProseMirror code:not(pre code) {
    border-radius: 3px;
    background: rgba(var(--v-theme-on-surface), 0.06);
    border: 1px solid rgba(var(--v-theme-on-surface), 0.08);
    padding: 1px 4px;
    font-family: 'Cascadia Code', Consolas, 'Courier New', monospace;
    font-size: 0.92em;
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
</style>
