<template>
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

    <!-- 图片编辑器：行内图片铅笔 / 灯箱「编辑」都拉回这里处理（全部是对 editor 节点的操作，随编辑器内聚） -->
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
  import type {
    CodeSegment,
    FileSegment,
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
  import { useChatInputEditor } from '@/views/chat/composables/input/useChatInputEditor'
  import { EditorContent } from '@tiptap/vue-3'
  import { computed, ref, toRef, watch } from 'vue'

  const STRUCTURAL_MARKDOWN_NODES = new Set(['bulletList', 'blockquote', 'horizontalRule'])

  /**
   * ChatInputArea 的 TipTap 编辑器表面：编辑器 DOM（editor-content + @ 成员选择器面板）
   */
  const props = defineProps<{
    /** 输入草稿（v-model：存 TipTap JSON 字符串，编辑器与父级双向同步） */
    modelValue: string
    /** 可 @ 成员列表（仅群聊传入；单聊空数组） */
    mentionUsers: User[]
    /** 会话类型（决定是否显示 @所有人） */
    chatType: UserEnum
    /** 输入区占位文案（chat「请输入消息」/ thread「输入回复」） */
    placeholder?: string
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: string]
    /** Enter（含代码块内）发送消息 */
    send: []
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
    insertInlineFile,
    setImageEditHandler,
  } = useChatInputEditor({
    modelValue: toRef(props, 'modelValue'),
    mentionUsers: computed(() => props.mentionUsers),
    chatType: computed(() => props.chatType),
    placeholder: props.placeholder,
    onSend: () => emit('send'),
    onUpdateModelValue: (json) => emit('update:modelValue', json),
    mentionPanelRef,
  })

  // ========== 段序列化 / 对外工具（原 useChatInputEditor 导出，唯一调用方即本组件，已内联） ==========
  const getSegments = (): MessageSegment[] => {
    if (!editor.value) return []
    const ed = editor.value
    const json = ed.getJSON()
    const segments: MessageSegment[] = []

    const processContent = (content: any[]) => {
      // 段落内累积的文本样式片段（跨段落共享，供 flushText 输出）
      let textParts: string[] = []
      let currentMarks: string[] | undefined
      let previousTopLevelType: string | undefined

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
        if (
          node.type === 'paragraph' &&
          previousTopLevelType &&
          (previousTopLevelType === 'paragraph' ||
            STRUCTURAL_MARKDOWN_NODES.has(previousTopLevelType))
        ) {
          flushText()
          segments.push({ type: MessageSegmentType.TEXT, content: '\n' })
        }
        previousTopLevelType = node.type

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

        if (STRUCTURAL_MARKDOWN_NODES.has(node.type)) {
          flushText()
          const markdown = ed.markdown?.serialize({ type: 'doc', content: [node] }).trim()
          if (markdown) {
            segments.push({
              type: MessageSegmentType.MARKDOWN,
              content: `\n${markdown}\n`,
            })
          }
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
            } else if (item.type === 'inlineImage' || item.type === 'inlineFile') {
              // 折成 md 行内链接落库（图片折 `![..](..)` 气泡行内渲染、文件折 `[..](/file/…)`）。
              flushText()
              const attrs = item.attrs ?? {}
              const image = item.type === 'inlineImage'
              segments.push({
                type: image ? MessageSegmentType.IMAGE : MessageSegmentType.FILE,
                fileUid: attrs.tempId || '',
                url: attrs.src || undefined,
                fileName: attrs.fileName || undefined,
                fileSize: attrs.fileSize,
                mimeType: attrs.mimeType || undefined,
              } as ImageSegment | FileSegment)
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
    // 清空（发送/丢弃草稿）前回收行内 图片/文件 的本地 blob 预览 URL，避免内存泄漏
    ed.state.doc.descendants((node) => {
      const src = node.attrs?.src
      if (
        (node.type.name === 'inlineImage' || node.type.name === 'inlineFile') &&
        typeof src === 'string' &&
        src.startsWith('blob:')
      ) {
        URL.revokeObjectURL(src)
      }
    })
    ed.commands.clearContent()
  }
  const focus = () => editor.value?.commands.focus()

  // ========== 图片编辑器（行内图片铅笔 / 灯箱编辑 → 打开对话框，保存后替换/插入节点） ==========
  const showEditor = ref(false)
  const editorImageUrl = ref('')
  const editorFileName = ref('edited-image.png')
  /** 正在编辑的行内图片节点 tempId（非空 = 编辑行内图片，保存后替换回原节点） */
  const editingInlineTempId = ref<string | null>(null)

  function openEditor(url: string, fileName: string) {
    editingInlineTempId.value = null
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
    // 灯箱编辑的图片 → 重新行内插入（编辑后发送的是新图）
    insertInlineImage(result.file)
  }

  /**
   * 暴露给父级（ChatInputArea）：
   * - 编辑器实时状态（editor / mentionPanel / isCodeBlockActive / selectionHasProtectedNode /
   *   toggleCodeBlock）：以 getter 暴露，父级在 computed/模板中读取时 getter 在父级 effect 内执行、
   *   内部 ref 读取建立追踪 ⇒ 跨组件保响应，喂给两条工具栏。
   * - 会话对外方法与编辑器操作（getSegments 等）：由父级 defineExpose 再转发，对外契约不变。
   * 用 getter/函数而非直接暴露 computed ref，保证 InstanceType 暴露类型为解包后的值（同父级现有风格）。
   */
  defineExpose({
    get editor() {
      return editor.value ?? null
    },
    get mentionPanel() {
      return mentionPanel.value
    },
    get isCodeBlockActive() {
      return isCodeBlockActive.value
    },
    get selectionHasProtectedNode() {
      return selectionHasProtectedNode.value
    },
    get toggleCodeBlock() {
      return () => toggleCodeBlock()
    },
    getSegments,
    getText,
    clearContent,
    focus,
    openEditor,
    insertInlineImage,
    insertInlineFile,
  })
</script>

<style scoped>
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
</style>
