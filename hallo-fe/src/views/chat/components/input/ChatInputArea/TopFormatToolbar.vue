<template>
  <div class="format-toolbar d-flex align-center px-2">
    <v-tooltip
      :text="formatTooltips.bold"
      color="primary"
      location="top"
      content-class="format-tooltip-content"
    >
      <template #activator="{ props }">
        <v-btn
          v-bind="props"
          icon="mdi-format-bold"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="format-btn icon-hover-primary"
          :class="{ 'format-btn-active': isActive('bold') }"
          :disabled="isCodeBlockActive || selectionHasProtectedNode"
          @click="toggleBold"
        />
      </template>
    </v-tooltip>
    <v-tooltip
      :text="formatTooltips.italic"
      color="primary"
      location="top"
      content-class="format-tooltip-content"
    >
      <template #activator="{ props }">
        <v-btn
          v-bind="props"
          icon="mdi-format-italic"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="format-btn icon-hover-primary"
          :class="{ 'format-btn-active': isActive('italic') }"
          :disabled="isCodeBlockActive || selectionHasProtectedNode"
          @click="toggleItalic"
        />
      </template>
    </v-tooltip>
    <v-tooltip
      :text="formatTooltips.strike"
      color="primary"
      location="top"
      content-class="format-tooltip-content"
    >
      <template #activator="{ props }">
        <v-btn
          v-bind="props"
          icon="mdi-format-strikethrough"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="format-btn icon-hover-primary"
          :class="{ 'format-btn-active': isActive('strike') }"
          :disabled="isCodeBlockActive || selectionHasProtectedNode"
          @click="toggleStrike"
        />
      </template>
    </v-tooltip>
    <v-tooltip
      :text="formatTooltips.underline"
      color="primary"
      location="top"
      content-class="format-tooltip-content"
    >
      <template #activator="{ props }">
        <v-btn
          v-bind="props"
          icon="mdi-format-underline"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="format-btn icon-hover-primary"
          :class="{ 'format-btn-active': isActive('underline') }"
          :disabled="isCodeBlockActive || selectionHasProtectedNode"
          @click="toggleUnderline"
        />
      </template>
    </v-tooltip>
    <v-tooltip
      :text="formatTooltips.code"
      color="primary"
      location="top"
      content-class="format-tooltip-content"
    >
      <template #activator="{ props }">
        <v-btn
          v-bind="props"
          icon="mdi-code-tags"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="format-btn icon-hover-primary"
          :class="{ 'format-btn-active': isActive('codeBlock') }"
          :disabled="selectionHasProtectedNode"
          @click="toggleCodeBlock"
        />
      </template>
    </v-tooltip>
    <v-divider vertical class="mx-1 my-2" />
    <v-tooltip
      :text="formatTooltips.bulletList"
      color="primary"
      location="top"
      content-class="format-tooltip-content"
    >
      <template #activator="{ props }">
        <v-btn
          v-bind="props"
          icon="mdi-format-list-bulleted"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="format-btn icon-hover-primary"
          :class="{ 'format-btn-active': isActive('bulletList') }"
          :disabled="isCodeBlockActive || selectionHasProtectedNode"
          @click="toggleBulletList"
        />
      </template>
    </v-tooltip>
    <v-tooltip
      :text="formatTooltips.blockquote"
      color="primary"
      location="top"
      content-class="format-tooltip-content"
    >
      <template #activator="{ props }">
        <v-btn
          v-bind="props"
          icon="mdi-format-quote-close"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="format-btn icon-hover-primary"
          :class="{ 'format-btn-active': isActive('blockquote') }"
          :disabled="isCodeBlockActive || selectionHasProtectedNode"
          @click="toggleBlockquote"
        />
      </template>
    </v-tooltip>
    <v-tooltip
      :text="formatTooltips.horizontalRule"
      color="primary"
      location="top"
      content-class="format-tooltip-content"
    >
      <template #activator="{ props }">
        <v-btn
          v-bind="props"
          icon="mdi-minus"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="format-btn icon-hover-primary"
          :disabled="isCodeBlockActive || selectionHasProtectedNode"
          @click="insertHorizontalRule"
        />
      </template>
    </v-tooltip>
  </div>
</template>

<script lang="ts" setup>
  import type { Editor } from '@tiptap/vue-3'
  import { computed } from 'vue'

  const props = defineProps<{
    editor: Editor | undefined
    /** 行级代码块切换：与编辑器 keydown 的 Ctrl+Alt+C 共享，逻辑留在 useChatInputEditor */
    toggleCodeBlock: () => void
    /** 选区是否覆盖 @ 成员/链接（覆盖时禁用样式按钮）：与编辑器 keydown 共享，逻辑留在 useChatInputEditor */
    selectionHasProtectedNode: boolean
  }>()

  // ===== 平台化快捷键 tooltip（原 useTextFormatToolbar，唯一消费者即本组件，已并入）=====
  /** 平台修饰键：macOS 显示 ⌘，其他显示 Ctrl */
  const isMac = /mac/i.test(navigator.platform || '')
  /** 快捷键转平台化文案：Ctrl+B / ⌘B / ⇧⌘S / ⌥⌘C */
  const shortcutText = (key: string, shift = false, alt = false) =>
    isMac
      ? `${alt ? '⌥' : ''}${shift ? '⇧' : ''}⌘${key}`
      : `Ctrl+${alt ? 'Alt+' : ''}${shift ? 'Shift+' : ''}${key}`

  /** 格式按钮的 tooltip：名称 + Markdown 语法 + 可选快捷键 */
  const formatTooltip = (name: string, syntax: string, shortcut?: string) =>
    `${shortcut ? `${name}｜${shortcut}` : name}\nMarkdown：${syntax}`

  const formatTooltips = {
    bold: formatTooltip('加粗', '**文字**', shortcutText('B')),
    italic: formatTooltip('斜体', '*文字*', shortcutText('I')),
    strike: formatTooltip('删除线', '~~文字~~', shortcutText('S', false, true)),
    underline: formatTooltip('下划线', '++文字++', shortcutText('U')),
    code: formatTooltip('代码块', '```代码```', shortcutText('C', false, true)),
    bulletList: formatTooltip('无序列表', '- 文本', shortcutText('7', true)),
    blockquote: formatTooltip('引用块', '> 文本', shortcutText('8', true)),
    horizontalRule: formatTooltip('分割线', '---', shortcutText('9', true)),
  }

  /** 光标是否位于代码块内：代码块中不支持加粗/斜体等文字样式 mark，对应按钮禁用（editor.state 响应式，选区变化自动更新） */
  const isCodeBlockActive = computed(() => props.editor?.isActive('codeBlock') ?? false)

  /** 格式 mark 激活态（加粗/斜体/删除线/下划线/代码块） */
  const isActive = (
    mark: 'bold' | 'italic' | 'strike' | 'underline' | 'codeBlock' | 'bulletList' | 'blockquote'
  ) => props.editor?.isActive(mark) ?? false

  // ===== 文字样式命令（原 useChatInputEditor 的 toggle*，仅本组件调用，已搬入）=====
  const toggleBold = () => props.editor?.chain().focus().toggleBold().run()
  const toggleItalic = () => props.editor?.chain().focus().toggleItalic().run()
  const toggleStrike = () => props.editor?.chain().focus().toggleStrike().run()
  const toggleUnderline = () => props.editor?.chain().focus().toggleUnderline().run()
  const toggleBulletList = () => props.editor?.chain().focus().toggleBulletList().run()
  const toggleBlockquote = () => props.editor?.chain().focus().toggleBlockquote().run()
  const insertHorizontalRule = () => props.editor?.chain().focus().setHorizontalRule().run()
</script>

<style scoped>
  /* 仅顶部文字样式工具栏保留浅灰底色 */
  .format-toolbar {
    flex-wrap: wrap;
    background: rgba(var(--v-theme-on-surface), 0.03);
    border-bottom: 1px solid rgba(var(--v-theme-on-surface), 0.06);
    border-radius: 12px 12px 0 0;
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

  /* 黑天模式：格式按钮默认深灰（.text-grey-darken-1 带 !important）在黑底不可见，
     改为自适应浅灰；激活/悬停态仍以主色高亮（specificity 更高以覆盖默认浅灰） */
  .v-theme--dark .format-btn {
    color: rgba(var(--v-theme-on-surface), 0.55) !important;
  }

  .v-theme--dark .format-btn.format-btn-active,
  .v-theme--dark .format-btn:hover {
    color: rgb(var(--v-theme-primary)) !important;
  }
</style>

<style>
  .v-tooltip .format-tooltip-content {
    white-space: pre-line;
  }
</style>
