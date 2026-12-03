<template>
  <div :class="disabled ? 'thread-recall-disabled' : 'chat-input-wrapper px-3 pb-3 pt-1'">
    <template v-if="disabled">根消息已撤回，无法回复</template>
    <template v-else>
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
          :model-value="messageInput"
          :mention-users="mentionUsers"
          :chat-type="composer.chatType"
          placeholder="请输入消息"
          @update:model-value="messageInput = $event"
          @send="composer.send(broadcast)"
          @oversize-paste="handleOversizePaste"
        />

        <!-- 底部工具栏 -->
        <BottomToolbar
          :editor="editor"
          :chat-type="composer.chatType"
          :input-actions="inputActions"
          :is-code-block-active="isCodeBlockActive"
          :mention-panel-active="mentionPanelActive"
          :show-broadcast-toggle="showBroadcastToggle"
          :broadcast="broadcast"
          :show-format-toolbar="showFormatToolbar"
          @file-add="composer.addPendingFiles"
          @send="composer.send(broadcast)"
          @update:broadcast="broadcast = $event"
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
    </template>
  </div>
</template>

<script lang="ts" setup>
  import { MessageSegmentType } from '@/enums/messageEnum'
  import { MAX_TEXT_LENGTH, TEXT_FILE_HINT_LENGTH } from '@/editor/chatInputExtensions'
  import type { MessageSegment } from '@/types/message'
  import type { User } from '@/types/user'
  import { useChatDraftStore } from '@/stores/chatDraftStore'
  import BottomToolbar from '@/views/chat/components/input/ChatInputArea/BottomToolbar.vue'
  import LongTextFileHint from '@/views/chat/components/input/ChatInputArea/LongTextFileHint.vue'
  import TopFormatToolbar from '@/views/chat/components/input/ChatInputArea/TopFormatToolbar.vue'
  import TipTapInput from '@/views/chat/components/input/TipTapInput.vue'
  import { useThreadContext } from '@/views/chat/composables/session/sessionContext'
  import type { ChatInputComposer } from '@/views/chat/types/session'
  import type { InputAction } from '@/views/chat/features/types'
  import { computed, nextTick, ref, watch } from 'vue'

  const props = withDefaults(
    defineProps<{
      /** 输入态组：会话类型 / 上传态 / 发送动作（会话 ctx reactive 打包整体下发） */
      composer: ChatInputComposer
      /** @ 候选成员（群聊为群成员，单聊为空数组） */
      mentionUsers: User[]
      /** 是否显示「同时发送到主会话」勾选框（消息列回复输入区专用） */
      showBroadcastToggle?: boolean
      /** 面板形态：thread 回复输入区隐藏发起群签到等主会话专属入口 */
      inputActions?: InputAction[]
    }>(),
    {
      inputActions: () => [],
      showBroadcastToggle: false,
    }
  )

  // 广播勾选属输入区本地的单条消息发送方式，随 send(broadcast) 传给 composer
  const broadcast = ref(false)

  // 消息列根消息已撤回：由 thread 上下文判定，输入区自行换成提示（主会话没有该上下文）
  const threadCtx = useThreadContext()
  const disabled = computed(() => threadCtx?.rootRecalled.value ?? false)

  // 草稿：按会话 draftKey 读写 chatDraftStore，输入区自持（侧边栏草稿图标读同一份）
  const chatDraftStore = useChatDraftStore()
  const messageInput = computed({
    get: () =>
      props.composer.draftKey ? (chatDraftStore.drafts[props.composer.draftKey] ?? '') : '',
    set: (value: string) => {
      if (props.composer.draftKey) chatDraftStore.setDraft(props.composer.draftKey, value)
    },
  })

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
    void messageInput.value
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
    pendingOversizeSnapshot = messageInput.value
  }

  const handleConvertToTextFile = async () => {
    const converted = await props.composer.sendTextFile(
      pendingOversizeText.value ?? undefined,
      broadcast.value
    )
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
    () => messageInput.value,
    (value) => {
      if (pendingOversizeText.value !== null && value !== pendingOversizeSnapshot) {
        pendingOversizeText.value = null
        pendingOversizeSnapshot = ''
      }
    }
  )

  // ========== 对外契约（ChatInputHandle）：仅转发到编辑器表面 ==========
  defineExpose<{
    getSegments: () => MessageSegment[]
    getText: () => string
    clear: () => void
    focus: (position?: 'end') => void
    insertInlineImage: (file: File) => void
    insertInlineFile: (file: File) => void
    insertSegments: (segments: MessageSegment[], position?: 'top') => void
    setSegments: (segments: MessageSegment[]) => void
  }>({
    getSegments: () => tipTapInputRef.value?.getSegments() ?? [],
    getText: () => tipTapInputRef.value?.getText() ?? '',
    clear: () => tipTapInputRef.value?.clearContent(),
    focus: (position) => nextTick(() => tipTapInputRef.value?.focus(position)),
    insertInlineImage: (file) => tipTapInputRef.value?.insertInlineImage(file),
    insertInlineFile: (file) => tipTapInputRef.value?.insertInlineFile(file),
    insertSegments: (segments, position) =>
      tipTapInputRef.value?.insertSegments(segments, position),
    setSegments: (segments) => tipTapInputRef.value?.setSegments(segments),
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

  /* 消息列根消息已撤回：输入区换成只读提示 */
  .thread-recall-disabled {
    margin: 0 12px 12px;
    padding: 11px 16px;
    border: 1px solid rgba(var(--v-theme-on-surface), 0.12);
    border-radius: 8px;
    background: rgba(var(--v-theme-on-surface), 0.04);
    color: rgba(var(--v-theme-on-surface), 0.58);
    font-size: 13px;
    line-height: 1.4;
    text-align: center;
    user-select: none;
  }
</style>
