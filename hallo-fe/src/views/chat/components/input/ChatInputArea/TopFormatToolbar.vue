<template>
  <div class="format-toolbar d-flex align-center px-2">
    <v-menu location="bottom start">
      <template #activator="{ props: menuProps }">
        <v-btn
          v-bind="menuProps"
          :icon="headingIcon"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="format-btn icon-hover-primary"
          :class="{ 'format-btn-active': currentHeadingLevel > 0 }"
          :disabled="isCodeBlockActive || isTableActive || selectionHasProtectedNode"
          title="标题"
        />
      </template>
      <v-list density="compact" class="heading-menu">
        <v-list-item
          v-for="level in headingLevels"
          :key="level"
          :active="currentHeadingLevel === level"
          @click="toggleHeading(level)"
        >
          <template #prepend>
            <span class="heading-mark">{{ '#'.repeat(level) }}</span>
          </template>
          <v-list-item-title>标题 {{ level }}</v-list-item-title>
        </v-list-item>
      </v-list>
    </v-menu>
    <v-divider vertical class="mx-1 my-2" />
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
      :text="formatTooltips.inlineCode"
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
          :class="{ 'format-btn-active': isActive('code') }"
          :disabled="isCodeBlockActive || selectionHasProtectedNode"
          @click="toggleInlineCode"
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
          icon="mdi-code-block-tags"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="format-btn icon-hover-primary"
          :class="{ 'format-btn-active': isActive('codeBlock') }"
          :disabled="currentHeadingLevel > 0 || isTableActive || selectionHasProtectedNode"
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
          :disabled="
            isCodeBlockActive ||
            currentHeadingLevel > 0 ||
            isTableActive ||
            selectionHasProtectedNode
          "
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
          :disabled="
            isCodeBlockActive ||
            currentHeadingLevel > 0 ||
            isTableActive ||
            selectionHasProtectedNode
          "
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
          :disabled="
            isCodeBlockActive ||
            currentHeadingLevel > 0 ||
            isTableActive ||
            selectionHasProtectedNode
          "
          @click="insertHorizontalRule"
        />
      </template>
    </v-tooltip>
    <v-menu v-model="tableMenuOpen" :close-on-content-click="false" location="bottom end">
      <template #activator="{ props: menuProps }">
        <v-btn
          v-bind="menuProps"
          icon="mdi-table-plus"
          density="comfortable"
          variant="text"
          color="grey-darken-1"
          class="format-btn icon-hover-primary"
          :class="{ 'format-btn-active': isTableActive }"
          :disabled="isCodeBlockActive || currentHeadingLevel > 0"
          title="表格"
        />
      </template>
      <v-list density="compact" class="table-menu">
        <div v-if="!isTableActive" class="table-size-form">
          <div class="table-size-fields">
            <v-text-field
              v-model.number="tableSize.row"
              type="number"
              min="1"
              :max="TABLE_MAX_ROWS"
              label="行"
              color="primary"
              density="compact"
              variant="outlined"
              hide-details
              @blur="normalizeTableSize"
            />
            <v-text-field
              v-model.number="tableSize.col"
              type="number"
              min="1"
              :max="TABLE_MAX_COLS"
              label="列"
              color="primary"
              density="compact"
              variant="outlined"
              hide-details
              @blur="normalizeTableSize"
            />
          </div>
          <v-btn block color="primary" variant="tonal" size="small" @click="insertTable()">
            插入表格
          </v-btn>
        </div>
        <template v-else>
          <v-list-item prepend-icon="mdi-table-arrow-up" @click="addRowBefore">
            <v-list-item-title>上方插入行</v-list-item-title>
          </v-list-item>
          <v-list-item prepend-icon="mdi-table-arrow-down" @click="addRowAfter">
            <v-list-item-title>下方插入行</v-list-item-title>
          </v-list-item>
          <v-list-item prepend-icon="mdi-table-column-plus-before" @click="addColumnBefore">
            <v-list-item-title>左侧插入列</v-list-item-title>
          </v-list-item>
          <v-list-item prepend-icon="mdi-table-column-plus-after" @click="addColumnAfter">
            <v-list-item-title>右侧插入列</v-list-item-title>
          </v-list-item>
          <v-list-item prepend-icon="mdi-table-row-remove" @click="deleteRow">
            <v-list-item-title>删除当前行</v-list-item-title>
          </v-list-item>
          <v-list-item prepend-icon="mdi-table-column-remove" @click="deleteColumn">
            <v-list-item-title>删除当前列</v-list-item-title>
          </v-list-item>
          <v-divider />
          <v-list-item prepend-icon="mdi-format-align-left" @click="setTableAlign('left')">
            <v-list-item-title>左对齐</v-list-item-title>
          </v-list-item>
          <v-list-item prepend-icon="mdi-format-align-center" @click="setTableAlign('center')">
            <v-list-item-title>居中对齐</v-list-item-title>
          </v-list-item>
          <v-list-item prepend-icon="mdi-format-align-right" @click="setTableAlign('right')">
            <v-list-item-title>右对齐</v-list-item-title>
          </v-list-item>
          <v-divider />
          <v-list-item prepend-icon="mdi-table-remove" @click="deleteTable">
            <v-list-item-title>删除表格</v-list-item-title>
          </v-list-item>
        </template>
      </v-list>
    </v-menu>
  </div>
</template>

<script lang="ts" setup>
  import type { Editor } from '@tiptap/vue-3'
  import { computed, ref } from 'vue'

  const props = defineProps<{
    editor: Editor | undefined
    /** 行级代码块切换：与编辑器 keydown 的 Ctrl+Alt+C 共享，逻辑留在 useChatInputEditor */
    toggleCodeBlock: () => void
    /** 选区是否覆盖 @ 成员/链接（覆盖时禁用样式按钮）：与编辑器 keydown 共享，逻辑留在 useChatInputEditor */
    selectionHasProtectedNode: boolean
  }>()

  type HeadingLevel = 1 | 2 | 3 | 4 | 5 | 6

  const headingLevels: HeadingLevel[] = [1, 2, 3, 4, 5, 6]
  const TABLE_MAX_ROWS = 50
  const TABLE_MAX_COLS = 20
  const tableMenuOpen = ref(false)
  const tableSize = ref({ row: 3, col: 3 })

  const normalizeTableSize = () => {
    tableSize.value = {
      row: Math.min(TABLE_MAX_ROWS, Math.max(1, Math.floor(tableSize.value.row || 1))),
      col: Math.min(TABLE_MAX_COLS, Math.max(1, Math.floor(tableSize.value.col || 1))),
    }
  }

  const currentHeadingLevel = computed(
    () =>
      headingLevels.find((level) => props.editor?.isActive('heading', { level })) ?? 0
  )
  const headingIcon = computed(
    () => `mdi-format-header-${currentHeadingLevel.value || 1}`
  )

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
    inlineCode: formatTooltip('行内代码', '`文本`'),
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
  const isTableActive = computed(() => props.editor?.isActive('table') ?? false)

  /** 格式 mark 激活态（加粗/斜体/删除线/下划线/代码块） */
  const isActive = (
    mark:
      | 'bold'
      | 'italic'
      | 'strike'
      | 'underline'
      | 'code'
      | 'codeBlock'
      | 'bulletList'
      | 'blockquote'
  ) => props.editor?.isActive(mark) ?? false

  // ===== 文字样式命令（原 useChatInputEditor 的 toggle*，仅本组件调用，已搬入）=====
  const toggleBold = () => props.editor?.chain().focus().toggleBold().run()
  const toggleItalic = () => props.editor?.chain().focus().toggleItalic().run()
  const toggleStrike = () => props.editor?.chain().focus().toggleStrike().run()
  const toggleUnderline = () => props.editor?.chain().focus().toggleUnderline().run()
  const toggleInlineCode = () => props.editor?.chain().focus().toggleCode().run()
  const toggleBulletList = () => props.editor?.chain().focus().toggleBulletList().run()
  const toggleBlockquote = () => props.editor?.chain().focus().toggleBlockquote().run()
  const insertHorizontalRule = () => props.editor?.chain().focus().setHorizontalRule().run()
  const toggleHeading = (level: HeadingLevel) =>
    props.editor?.chain().focus().toggleHeading({ level }).run()
  const closeTableMenu = () => {
    tableMenuOpen.value = false
  }

  const insertTable = () => {
    normalizeTableSize()
    const { row, col } = tableSize.value
    const inserted = props.editor?.chain().focus().insertTable({
      rows: row,
      cols: col,
      withHeaderRow: true,
    }).run()
    if (inserted) closeTableMenu()
    return inserted
  }
  const runTableCommand = (command: () => boolean | undefined) => {
    if (command()) closeTableMenu()
  }
  const addRowBefore = () => runTableCommand(() => props.editor?.chain().focus().addRowBefore().run())
  const addRowAfter = () => runTableCommand(() => props.editor?.chain().focus().addRowAfter().run())
  const addColumnBefore = () =>
    runTableCommand(() => props.editor?.chain().focus().addColumnBefore().run())
  const addColumnAfter = () =>
    runTableCommand(() => props.editor?.chain().focus().addColumnAfter().run())
  const deleteRow = () => runTableCommand(() => props.editor?.chain().focus().deleteRow().run())
  const deleteColumn = () =>
    runTableCommand(() => props.editor?.chain().focus().deleteColumn().run())
  const deleteTable = () => runTableCommand(() => props.editor?.chain().focus().deleteTable().run())
  const setTableAlign = (align: 'left' | 'center' | 'right') =>
    runTableCommand(() => props.editor?.chain().focus().setCellAttribute('align', align).run())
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

  .heading-mark {
    width: 42px;
    color: rgb(var(--v-theme-primary));
    font-family: 'Cascadia Code', Consolas, 'Courier New', monospace;
    font-size: 12px;
  }

  .table-menu {
    min-width: 190px;
  }

  .table-size-form {
    width: 220px;
    padding: 8px;
  }

  .table-size-fields {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 8px;
    margin-bottom: 8px;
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
