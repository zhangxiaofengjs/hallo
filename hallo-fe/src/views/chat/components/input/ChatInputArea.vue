<template>
  <div class="chat-input-wrapper px-3 pb-3 pt-1">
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
      <!-- 用 v-if 而非 v-show：d-flex 带 !important，会盖过 v-show 的内联 display:none 导致默认隐藏失效 -->
      <transition name="format-toolbar">
        <TopFormatToolbar
          v-if="showFormatToolbar"
          :editor="editor"
          :toggle-code-block="toggleCodeBlock"
          :selection-has-protected-node="selectionHasProtectedNode"
        />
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
      <BottomToolbar
        :editor="editor"
        :chat-type="chatType"
        :is-code-block-active="isCodeBlockActive"
        :mention-panel-active="mentionPanel"
        :show-broadcast-toggle="showBroadcastToggle"
        :broadcast="broadcast"
        :show-format-toolbar="showFormatToolbar"
        @file-add="(files: FileList | File[]) => $emit('file-add', files)"
        @send="$emit('send')"
        @start-voice-call="$emit('start-voice-call')"
        @start-screen-share="$emit('start-screen-share')"
        @update:broadcast="(value: boolean) => $emit('update:broadcast', value)"
        @toggle-format="showFormatToolbar = !showFormatToolbar"
      />

      <!-- 上传进度条 -->
      <v-progress-linear
        v-if="uploading"
        :model-value="uploadProgress"
        color="primary"
        height="2"
        class="upload-bar"
      />
    </v-sheet>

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
  import ImageEditorDialog from '@/components/ImageEditorDialog.vue'
  import { type EditResult } from '@/composables/useImageEditor'
  import { MessageSegmentType } from '@/enums/messageEnum'
  import { UserEnum } from '@/enums/userEnum'
  import type { PendingFile } from '@/types/file'
  import type {
    CodeSegment,
    ImageSegment,
    LinkSegment,
    MentionAllSegment,
    MentionSegment,
    MessageSegment,
    TextSegment,
  } from '@/types/message'
  import type { User } from '@/types/user'
  import { MENTION_ALL_ID, TEXT_MARKS } from '@/utils/mentionUtil'
  import toolService from '@/utils/toolUtil'
  import BottomToolbar from '@/views/chat/components/input/ChatInputArea/BottomToolbar.vue'
  import PendingFilePreview from '@/views/chat/components/input/ChatInputArea/PendingFilePreview.vue'
  import TopFormatToolbar from '@/views/chat/components/input/ChatInputArea/TopFormatToolbar.vue'
  import { useChatInputEditor } from '@/views/chat/composables/input/useChatInputEditor'
  import { Editor, EditorContent } from '@tiptap/vue-3'
  import { nextTick, ref, toRef, watch } from 'vue'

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
      /** 输入区占位文案（默认「请输入消息」，消息列可传「输入回复」） */
      placeholder?: string
    }>(),
    {
      mentionUsers: () => [],
      chatType: UserEnum.USER,
      showBroadcastToggle: false,
      broadcast: false,
      placeholder: '请输入消息',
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

  // ========== TipTap 编辑器核心（编辑器实例/@ 选择器/样式命令/段序列化/草稿同步） ==========
  const mentionPanelRef = ref<HTMLDivElement>()

  const {
    editor,
    mentionPanel,
    mentionIndex,
    mentionPanelStyle,
    listItems,
    selectItem,
    toggleCodeBlock,
    isCodeBlockActive,
    selectionHasProtectedNode,
    insertInlineImage,
    setImageEditHandler,
  } = useChatInputEditor({
    modelValue: toRef(props, 'modelValue'),
    mentionUsers: toRef(props, 'mentionUsers'),
    chatType: toRef(props, 'chatType'),
    placeholder: props.placeholder,
    onSend: () => emit('send'),
    onUpdateModelValue: (json) => emit('update:modelValue', json),
    onFileAdd: (files) => emit('file-add', files),
    mentionPanelRef,
  })

  // ========== 段序列化 / 对外工具（原 useChatInputEditor 导出，唯一调用方即本组件，已内联） ==========
  const getSegments = (): MessageSegment[] => {
    if (!editor.value) return []
    const json = editor.value.getJSON()
    const segments: MessageSegment[] = []

    const processContent = (content: any[]) => {
      // 段落内累积的文本样式片段（跨段落共享，供 flushText 输出）
      let textParts: string[] = []
      let currentMarks: string[] | undefined

      /** 把累积的文本片段输出为一个 TEXT 段（携带当前样式），并重置累积器 */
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
        // 代码块：块级节点，独立成段（保留多行文本与可选语言）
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

        if (node.type === 'paragraph' && node.content) {
          for (const item of node.content) {
            if (item.type === 'text') {
              // 链接段：linkOnPaste 打上的 link mark 优先于文字样式，独立成 LINK segment
              const linkMark = (item.marks ?? []).find((m: { type?: string }) => m.type === 'link')
              const linkHref = linkMark?.attrs?.href as string | undefined
              if (linkHref && item.text) {
                flushText()
                segments.push({
                  type: MessageSegmentType.LINK,
                  content: item.text,
                  href: linkHref,
                } as LinkSegment)
                continue
              }
              const marks = (item.marks ?? [])
                .map((m: { type?: string }) => m.type ?? '')
                .filter((t: string) => TEXT_MARKS.has(t))
              // 相邻文本样式不一致时拆成独立 TEXT 段，避免不同样式被合并丢失
              if (currentMarks === undefined) {
                currentMarks = marks
              } else if (marks.join(',') !== currentMarks.join(',')) {
                flushText()
                currentMarks = marks
              }
              textParts.push(item.text || '')
            } else if (item.type === 'hardBreak') {
              textParts.push('\n')
            } else if (item.type === 'inlineImage') {
              // 行内图片：位置即文档位置。fileUid 先用 tempId 占位，发送时上传后替换为真实 fileUid/url。
              // 图片在气泡里行内渲染。
              flushText()
              const attrs = item.attrs ?? {}
              segments.push({
                type: MessageSegmentType.IMAGE,
                fileUid: attrs.tempId || '',
                url: attrs.src || undefined,
                fileName: attrs.fileName || undefined,
                fileSize: attrs.fileSize,
                mimeType: attrs.mimeType || undefined,
              } as ImageSegment)
            } else if (item.type === 'mention') {
              flushText()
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
          flushText()
        }
      }
    }

    if (json.content) {
      processContent(json.content)
    }
    return segments
  }
  const getText = () => editor.value?.getText() ?? ''
  const clearContent = () => {
    const ed = editor.value
    if (!ed) return
    // 清空（发送/丢弃草稿）前回收行内图片的本地 blob 预览 URL，避免内存泄漏
    ed.state.doc.descendants((node) => {
      const src = node.attrs?.src
      if (node.type.name === 'inlineImage' && typeof src === 'string' && src.startsWith('blob:')) {
        URL.revokeObjectURL(src)
      }
    })
    ed.commands.clearContent()
  }
  const focus = () => editor.value?.commands.focus()

  // ========== 上方文字样式工具栏显隐（底部"文本"开关控制，组件内展示） ==========
  const showFormatToolbar = ref(false)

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
  /** 正在编辑的行内图片节点 tempId（非空 = 编辑行内图片，保存后替换回原节点） */
  const editingInlineTempId = ref<string | null>(null)

  function openEditorFromPending(index: number) {
    const pf = props.pendingFiles[index]
    if (!pf) return
    editingInlineTempId.value = null
    editorPendingIndex.value = index
    editorImageUrl.value = pf.previewUrl
    editorFileName.value = pf.file.name
    showEditor.value = true
  }

  function openEditor(url: string, fileName: string) {
    editingInlineTempId.value = null
    editorPendingIndex.value = -1
    editorImageUrl.value = url
    editorFileName.value = fileName
    showEditor.value = true
  }

  /** 行内图片 NodeView 铅笔按钮 → 打开图片编辑器，保存后替换回原节点 */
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

  // 编辑器就绪后挂接行内图片编辑回调
  watch(
    editor,
    (ed) => {
      if (ed) setImageEditHandler(handleInlineImageEdit)
    },
    { immediate: true }
  )

  function handleEditorSave(result: EditResult) {
    // 行内图片：把编辑后的文件替换回原节点（更新 blob 预览与文件元数据）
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
      // 灯箱编辑的图片 → 重新行内插入（编辑后发送的是新图）
      insertInlineImage(result.file)
    }
  }

  defineExpose<{
    getSegments: () => MessageSegment[]
    getText: () => string
    clearContent: () => void
    focusInput: () => void
    openEditor: (url: string, fileName: string) => void
    insertInlineImage: (file: File) => void
    editor: Editor | null
  }>({
    getSegments,
    getText,
    clearContent,
    focusInput: () => focus(),
    openEditor,
    insertInlineImage,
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
</style>
