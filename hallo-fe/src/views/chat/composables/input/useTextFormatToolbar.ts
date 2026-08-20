import { ref } from 'vue'

/**
 * 上方的文字样式工具栏：tooltip 文案（含平台化快捷键提示）与显隐开关。
 * 具体的样式命令（toggleBold 等）与激活状态（isCodeBlockActive / selectionHasProtectedNode）
 * 在编辑器核心 useChatInputEditor 中维护，这里只管工具栏的 UI 状态。
 */
export function useTextFormatToolbar() {
  // ========== 顶部格式工具栏显隐 & tooltip 快捷键提示 ==========
  /** 平台修饰键：macOS 显示 ⌘，其他显示 Ctrl */
  const isMac = /mac/i.test(navigator.platform || '')
  /** 快捷键转平台化文案：Ctrl+B / ⌘B / ⇧⌘S / ⌥⌘C */
  const shortcutText = (key: string, shift = false, alt = false) =>
    isMac
      ? `${alt ? '⌥' : ''}${shift ? '⇧' : ''}⌘${key}`
      : `Ctrl+${alt ? 'Alt+' : ''}${shift ? 'Shift+' : ''}${key}`

  /** 格式按钮的 tooltip：名称 + 快捷键（与扩展 keymap 一致：Mod-b/i/u、Mod-Alt-s、Mod-Alt-c；删除线快捷键避开网页截图占用） */
  const formatTooltips = {
    bold: `加粗 (${shortcutText('B')})`,
    italic: `斜体 (${shortcutText('I')})`,
    strike: `删除线 (${shortcutText('S', false, true)})`,
    underline: `下划线 (${shortcutText('U')})`,
    code: `代码块 (${shortcutText('C', false, true)})`,
  }

  /** 是否显示顶部格式工具栏（默认隐藏，点击底部开关显示） */
  const showFormatToolbar = ref(false)

  return {
    formatTooltips,
    showFormatToolbar,
  }
}
