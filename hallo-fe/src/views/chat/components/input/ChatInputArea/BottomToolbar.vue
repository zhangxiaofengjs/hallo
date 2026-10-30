<template>
  <div ref="toolbarRef" class="toolbar-divider d-flex align-center px-3 pt-1 pb-1">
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
    <input ref="fileInputRef" type="file" multiple style="display: none" @change="onFileSelected" />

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
      @click="$emit('toggle-format')"
    />

    <!-- @ 成员选择按钮（仅群聊）；聚焦在代码块内时禁用：代码块只能含纯文本，不能插入 @ 成员 -->
    <v-btn
      v-if="chatType === UserEnum.GROUP"
      icon="mdi-at"
      density="comfortable"
      variant="text"
      color="grey-darken-1"
      class="toolbar-btn ml-1 icon-hover-primary"
      :class="{ 'format-toggle-active': mentionPanelActive }"
      title="提及某成员"
      :disabled="isCodeBlockActive"
      @click="insertMentionChar"
    />

    <!-- 发起群签到（仅群聊主输入区；消息列回复输入区不提供） -->
    <v-btn
      v-if="chatType === UserEnum.GROUP && !isThread"
      icon="mdi-clipboard-text-outline"
      density="comfortable"
      variant="text"
      color="grey-darken-1"
      class="toolbar-btn ml-1 icon-hover-primary"
      title="发起群签到"
      @click="$emit('create-checkin')"
    />

    <!-- 语音通话按钮（仅单聊） -->
    <v-btn
      v-if="chatType !== UserEnum.GROUP && !peerIsBot"
      icon="mdi-phone"
      density="comfortable"
      variant="text"
      color="grey-darken-1"
      class="toolbar-btn ml-1 icon-hover-primary"
      @click="$emit('start-voice-call')"
    />

    <!-- 屏幕分享按钮（仅单聊） -->
    <v-btn
      v-if="chatType !== UserEnum.GROUP && !peerIsBot"
      icon="mdi-monitor-share"
      density="comfortable"
      variant="text"
      color="grey-darken-1"
      class="toolbar-btn ml-1 icon-hover-primary"
      title="分享屏幕"
      @click="$emit('start-screen-share')"
    />

    <!-- 计划任务列表按钮（机器人单聊 / 群聊）：打开「我的计划任务」一览画面 -->
    <v-btn
      v-if="chatType === UserEnum.GROUP || peerIsBot"
      icon="mdi-calendar-clock"
      density="comfortable"
      variant="text"
      color="grey-darken-1"
      class="toolbar-btn ml-1 icon-hover-primary"
      title="任务提醒"
      @click="openScheduledTaskList"
    />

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

  <!-- 表情选择器（Teleport 到 body，位置由光标视口坐标决定，toolbarRef 仅作 anchor guard） -->
  <EmojiPicker
    v-model="showEmojiPicker"
    floating
    :anchor="toolbarRef"
    :position="emojiPickerPos"
    @select="onEmojiSelect"
  />
</template>

<script lang="ts" setup>
  import EmojiPicker from '@/components/EmojiPickerDialog.vue'
  import { UserEnum } from '@/enums/userEnum'
  import { useScheduledTaskStore } from '@/stores/scheduledTaskStore'
  import type { User } from '@/types/user'
  import type { Editor } from '@tiptap/vue-3'
  import { computed, ref } from 'vue'

  const props = withDefaults(
    defineProps<{
      editor: Editor | undefined
      chatType: UserEnum
      /** 会话对方（群聊为群、单聊为人）：判断是否机器人、建计划任务时取会话 uid 都用它 */
      peer?: User
      /** @ 按钮禁用：光标位于代码块内 */
      isCodeBlockActive: boolean
      /** @ 按钮激活态：@ 选择面板打开 */
      mentionPanelActive: boolean
      /** 是否消息列（thread）回复输入区：发起群签到等主会话专属入口在此隐藏 */
      isThread?: boolean
      /** 是否显示「同时发送到主会话」勾选框（消息列回复输入区专用） */
      showBroadcastToggle?: boolean
      /** 广播勾选状态（v-model:broadcast） */
      broadcast?: boolean
      /** 顶部文字样式工具栏开关状态（父组件维护，按钮仅切换） */
      showFormatToolbar: boolean
    }>(),
    {
      chatType: UserEnum.USER,
      isThread: false,
      showBroadcastToggle: false,
      broadcast: false,
    }
  )

  const emit = defineEmits<{
    'file-add': [files: FileList | File[]]
    send: []
    'create-checkin': []
    'start-voice-call': []
    'start-screen-share': []
    'update:broadcast': [value: boolean]
    'toggle-format': []
  }>()

  // 广播勾选（双向绑定：本地状态变更即通知父组件）
  const broadcastChecked = computed({
    get: () => props.broadcast,
    set: (value: boolean) => emit('update:broadcast', value),
  })

  // 会话对方是不是机器人（机器人单聊隐藏语音/屏幕分享、显示计划任务入口）
  const peerIsBot = computed(() => props.peer?.type === UserEnum.USER && props.peer?.isBot === true)

  // 计划任务一览：弹窗挂在 MainLayoutView 的 ScheduledTaskHost，这里只按开关（见 scheduledTaskStore）
  const scheduledTaskStore = useScheduledTaskStore()

  // 打开一览时带上当前会话：一览只显示提醒到这个会话的任务（群聊按群 c_target_id 过滤）
  const openScheduledTaskList = () => {
    const inGroup = props.chatType === UserEnum.GROUP
    scheduledTaskStore.openList(
      inGroup ? 'GROUP' : 'USER',
      inGroup ? (props.peer?.uid ?? '') : null
    )
  }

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

  // ========== 表情插入 ==========
  const showEmojiPicker = ref(false)
  const toolbarRef = ref<HTMLElement | null>(null)
  /** 记录打开时输入框内光标的位置，表情面板在输入框上方跟随光标弹出 */
  const emojiPickerPos = ref<{ x: number; y: number } | null>(null)

  const openEmojiPicker = () => {
    // 用 TipTap 测量光标在视口中的坐标（coordsAtPos 返回视口坐标）
    if (props.editor) {
      const from = props.editor.state.selection.from
      const coords = props.editor.view.coordsAtPos(from)
      if (coords && coords.left != null && coords.top != null) {
        emojiPickerPos.value = { x: coords.left, y: coords.top }
      }
    }
    showEmojiPicker.value = true
  }

  const onEmojiSelect = (emoji: string) => {
    if (props.editor) {
      props.editor.commands.focus()
      props.editor.commands.insertContent(emoji)
    }
  }

  // ========== @ 成员按钮：聚焦编辑器并插入 @，触发 TipTap Mention 的 suggestion 面板；代码块内禁用 ==========
  const insertMentionChar = () => {
    if (!props.editor) return
    if (props.isCodeBlockActive) return
    props.editor.commands.focus()
    props.editor.commands.insertContent('@')
  }
</script>

<style scoped>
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

  /* 格式工具栏开关：顶部栏显示时高亮为主色，收起时恢复灰色 */
  .format-toggle-active {
    color: rgb(var(--v-theme-primary)) !important;
  }

  .send-btn {
    width: 32px;
    height: 32px;
    border-radius: 50% !important;
  }

  /* 黑天模式：工具栏图标默认深灰（.text-grey-darken-1 带 !important）在黑底不可见，
     改为自适应浅灰；激活/悬停态仍以主色高亮（specificity 更高以覆盖默认浅灰） */
  .v-theme--dark .toolbar-btn,
  .v-theme--dark .send-btn {
    color: rgba(var(--v-theme-on-surface), 0.55) !important;
  }

  .v-theme--dark .toolbar-btn.format-toggle-active,
  .v-theme--dark .toolbar-btn:hover,
  .v-theme--dark .send-btn:hover {
    color: rgb(var(--v-theme-primary)) !important;
  }
</style>
