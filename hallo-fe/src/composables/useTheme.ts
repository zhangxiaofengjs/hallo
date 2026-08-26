import { computed, ref } from 'vue'
import { useTheme as useVuetifyTheme } from 'vuetify'

/** 主题色本地存储 key */
const KEY = 'hallo-theme-color'
/** 明暗模式本地存储 key */
const MODE_KEY = 'hallo-theme-mode'
/** 默认主题色（与 variables.less 中 @primary-color 保持一致） */
const DEFAULT_COLOR = '#6199dd'
/** 默认明暗模式 */
const DEFAULT_MODE: 'light' | 'dark' = 'light'

/** 预设主题色板（亮色，已混入灰调降低艳丽感） */
export const THEME_COLORS = [
  '#6199dd', // 默认蓝
  '#000000', // 黑
  '#dd6d6d', // 红
  '#dd9a37', // 橙
  '#92b667', // 草绿
  '#41ac93', // 青绿
  '#37b2c1', // 水蓝
  '#9d51aa', // 紫
  '#cf4b78', // 玫红
  '#768992', // 蓝灰
]

/**
 * 全局主题状态。
 * - 主题色：通过 Vuetify 官方 useTheme() 同步修改 light / dark 两套主题的 primary 色，
 *   重新生成 CSS 变量（含派生亮/暗色），让顶栏、侧边栏等所有用到
 *   rgb(var(--v-theme-primary)) 的地方实时联动。
 * - 明暗模式：切换 Vuetify 全局主题名（light / dark），黑天模式下
 *   聊天面板、顶栏、侧边栏变黑，字体/对话框/按钮通过 on-surface/surface 变量自适应。
 * - 文字颜色：仅当主题色为 #000000 时，通过 .theme-black 类让顶栏/侧边栏反白。
 */
export function useTheme() {
  const vuetifyTheme = useVuetifyTheme()
  // 已保存的主题色若已不在色板中（如之前删掉的深色），回退到默认色
  const savedColor = localStorage.getItem(KEY)
  const primaryColor = ref<string>(
    savedColor && THEME_COLORS.includes(savedColor) ? savedColor : DEFAULT_COLOR
  )
  const themeMode = ref<'light' | 'dark'>(
    localStorage.getItem(MODE_KEY) === 'dark' ? 'dark' : DEFAULT_MODE
  )

  const applyColor = (color: string) => {
    primaryColor.value = color
    localStorage.setItem(KEY, color)
    // 选中黑色主题色时，顶栏/侧边栏切换为不透明纯黑（样式见 MainLayoutView / sidebar.less）
    document.documentElement.classList.toggle('theme-black', color === '#000000')
    // 亮/暗两套主题同步更新，切换明暗后主题色保持一致
    if (vuetifyTheme.themes.value.light) {
      vuetifyTheme.themes.value.light.colors.primary = color
      // 固定实心 primary 按钮的文字为白色（否则 Vuetify 会按对比度自动算，
      // 浅色主题如橙/草绿/水蓝会得到黑字，视觉不统一）
      vuetifyTheme.themes.value.light.colors['on-primary'] = '#ffffff'
    }
    if (vuetifyTheme.themes.value.dark) {
      vuetifyTheme.themes.value.dark.colors.primary = color
      vuetifyTheme.themes.value.dark.colors['on-primary'] = '#ffffff'
    }
  }

  const setThemeMode = (mode: 'light' | 'dark') => {
    themeMode.value = mode
    localStorage.setItem(MODE_KEY, mode)
    vuetifyTheme.global.name.value = mode
    // body 在 <v-app> 之外，.v-theme--dark 不会覆盖到它，需在 <html> 上打类让 global.less 里的 body 背景/滚动条联动
    document.documentElement.classList.toggle('theme-dark', mode === 'dark')
  }

  const isDark = computed(() => themeMode.value === 'dark')

  // 应用启动时恢复已保存的主题色与明暗模式（避免刷新后回退到默认）
  const initTheme = () => {
    applyColor(primaryColor.value)
    vuetifyTheme.global.name.value = themeMode.value
    document.documentElement.classList.toggle('theme-dark', themeMode.value === 'dark')
  }

  return {
    primaryColor,
    THEME_COLORS,
    themeMode,
    isDark,
    setPrimaryColor: applyColor,
    setThemeMode,
    initTheme,
  }
}
