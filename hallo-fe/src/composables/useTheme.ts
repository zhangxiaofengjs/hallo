import { useTheme as useVuetifyTheme } from 'vuetify'
import { computed, ref } from 'vue'

/** 主题色本地存储 key */
const KEY = 'hallo-theme-color'
/** 明暗主题本地存储 key */
const MODE_KEY = 'hallo-theme-mode'
/** 默认主题色（与 variables.less 中 @primary-color 保持一致） */
const DEFAULT_COLOR = '#4096ff'
/** 默认明暗模式 */
const DEFAULT_MODE: 'light' | 'dark' = 'light'

/** 预设主题色板（亮色） */
export const THEME_COLORS = [
  '#4096ff', // 默认蓝
  '#000000', // 黑
  '#ff5252', // 红
  '#ff9800', // 橙
  '#8bc34a', // 草绿
  '#0fb48d', // 青绿
  '#00bcd4', // 水蓝
  '#9c27b0', // 紫
  '#e91e63', // 玫红
  '#607d8b', // 蓝灰
]

/**
 * 全局主题状态。
 * - 主题色：通过 Vuetify 官方 useTheme() 同步修改 light / dark 两套主题的 primary 色，
 *   重新生成 CSS 变量（含派生亮/暗色），让顶栏、侧边栏等所有用到
 *   rgb(var(--v-theme-primary)) 的地方实时联动。
 * - 明暗模式：切换 Vuetify 全局主题名（light / dark），
 *   自定义样式通过 --v-theme-on-surface / --v-theme-surface 变量自适应。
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
    }
    if (vuetifyTheme.themes.value.dark) {
      vuetifyTheme.themes.value.dark.colors.primary = color
    }
  }

  const setThemeMode = (mode: 'light' | 'dark') => {
    themeMode.value = mode
    localStorage.setItem(MODE_KEY, mode)
    vuetifyTheme.global.name.value = mode
  }

  const isDark = computed(() => themeMode.value === 'dark')

  // 应用启动时恢复已保存的主题色与明暗模式（避免刷新后回退到默认）
  const initTheme = () => {
    applyColor(primaryColor.value)
    vuetifyTheme.global.name.value = themeMode.value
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
