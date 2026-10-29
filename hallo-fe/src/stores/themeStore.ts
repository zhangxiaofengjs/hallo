import { computed, ref } from 'vue'
import { useTheme as useVuetifyTheme } from 'vuetify'
import { defineStore } from 'pinia'
import { deriveDarkAccent, getContrastText } from '@/utils/colorUtil'

/** 主题色本地存储 key */
const KEY = 'hallo-theme-color'
/** 明暗模式本地存储 key */
const MODE_KEY = 'hallo-theme-mode'
/** 混色开关本地存储 key */
const MIX_KEY = 'hallo-theme-mix'
/** 默认主题色：预设色板中的「窃蓝」 */
const DEFAULT_COLOR = '#58A1B5'
/** 默认明暗模式 */
const DEFAULT_MODE: 'light' | 'dark' = 'light'
/** 默认混色：开启（面板底色掺灰，偏淡雅） */
const DEFAULT_MIX = true

// ---- 预设色板 ----

/** 预设主题色板（亮色，已混入灰调降低艳丽感），value 为主题色，name 为颜色名称 */
export const THEME_COLORS = [
  // --- 蓝色系（由浅到深） ---
  { value: '#7CC7D9', name: '天青' },
  { value: '#58A1B5', name: '窃蓝' },

  // --- 绿色系（由浅到深） ---
  { value: '#00B4AA', name: '碧色' },
  { value: '#9DC49A', name: '豆绿' },
  { value: '#5B7E5F', name: '竹青' },

  // --- 黄色系 ---
  { value: '#DCA537', name: '姜黄' },
  { value: '#F0C24B', name: '杏黄' },

  // --- 红色系（由暖到深） ---
  { value: '#ED5736', name: '妃色' },
  { value: '#DB5A6B', name: '海棠红' },
  { value: '#9D2932', name: '胭脂' },

  // --- 紫色系（由浅到深） ---
  { value: '#C9A0DC', name: '丁香' },
  { value: '#9D65C4', name: '紫苑' },

  // --- 中性色 ---
  { value: '#75878A', name: '鸦青' },
  { value: '#231E1F', name: '玄色' },
]

/** 合法 6 位 hex 才接受；空/非法值回退默认色 */
function normalizeStoredColor(raw: string | null): string {
  return raw && /^#[0-9a-fA-F]{6}$/.test(raw) ? raw : DEFAULT_COLOR
}

/**
 * 全局主题状态（Pinia 单源）。
 * - 主题色：通过 Vuetify 官方 useTheme() 同步修改 light / dark 两套主题的 primary 色，
 *   重新生成 CSS 变量（含派生亮/暗色），让顶栏、侧边栏等所有用到
 *   rgb(var(--v-theme-primary)) 的地方实时联动。
 * - 明暗模式：切换 Vuetify 全局主题名（light / dark），黑天模式下
 *   聊天面板、顶栏、侧边栏变黑，字体/对话框/按钮通过 on-surface/surface 变量自适应。
 * - 文字颜色：鲜艳面板的纯色底文字通过 --theme-vivid-on-surface 整树翻转；
 *   黑天下 dark 主题的 primary 会自动提亮（deriveDarkAccent），
 *   链接/@提及/工具栏图标等强调元素在黑底上自然可读。
 * - 持久化：三态写入 localStorage；监听 window storage 事件，其它标签页改动时同步（跨标签一致）。
 */
export const useThemeStore = defineStore('theme', () => {
  const vuetifyTheme = useVuetifyTheme()

  // 状态（Pinia 单源：刷新由 localStorage 重建，改动经 action 落盘 + 应用）
  const primaryColor = ref<string>(normalizeStoredColor(localStorage.getItem(KEY)))
  const themeMode = ref<'light' | 'dark'>(
    localStorage.getItem(MODE_KEY) === 'dark' ? 'dark' : DEFAULT_MODE
  )
  const themeMix = ref<boolean>(
    localStorage.getItem(MIX_KEY) !== null
      ? localStorage.getItem(MIX_KEY) === 'true'
      : DEFAULT_MIX
  )
  const isDark = computed(() => themeMode.value === 'dark')

  // UI 状态：主题弹窗开关。触发点在顶栏菜单，需要跨组件共享；弹窗实例由 MainLayoutView 渲染。
  const dialogVisible = ref(false)
  const openDialog = () => {
    dialogVisible.value = true
  }

  // 鲜艳模式（不混色）下纯色底面板的「反色字」：
  // 黑天模式下面板底色固定为近黑（v-theme-background），文字恒为白色；
  // 白天模式下按当前主题色亮度取黑字/白字（见 getContrastText）。
  // 只注入逗号 RGB 三元组 --theme-vivid-on-surface，供 vivid 面板整树翻转
  // rgba(var(--v-theme-on-surface), x)；单一色块（高亮条/图标）用 rgb(var(--theme-vivid-on-surface))。
  const updateVividFg = () => {
    const fg = themeMode.value === 'dark' ? '#ffffff' : getContrastText(primaryColor.value)
    document.documentElement.style.setProperty(
      '--theme-vivid-on-surface',
      fg === '#ffffff' ? '255, 255, 255' : '33, 33, 33'
    )
  }

  // 鲜艳类只在该亮白天 + 关闭混色时挂载（黑天下面板为近黑底，无需纯色底）
  const syncThemeVivid = () => {
    document.documentElement.classList.toggle(
      'theme-vivid',
      !themeMix.value && themeMode.value === 'light'
    )
  }

  const applyColor = (color: string) => {
    primaryColor.value = color
    localStorage.setItem(KEY, color)
    updateVividFg()
    // 亮/暗两套主题同步更新，切换明暗后主题色保持一致
    if (vuetifyTheme.themes.value.light) {
      vuetifyTheme.themes.value.light.colors.primary = color
      // 固定实心 primary 按钮的文字为白色（否则 Vuetify 会按对比度自动算，
      // 浅色主题如橙/草绿/水蓝会得到黑字，视觉不统一）
      vuetifyTheme.themes.value.light.colors['on-primary'] = '#ffffff'
    }
    if (vuetifyTheme.themes.value.dark) {
      // 黑天面板近黑，太深的主题色不可见：dark 用提亮到 DARK_ACCENT_LUMINANCE 的变体（深色主题自动可读）
      vuetifyTheme.themes.value.dark.colors.primary = deriveDarkAccent(color)
      vuetifyTheme.themes.value.dark.colors['on-primary'] = '#ffffff'
    }
  }

  const setThemeMode = (mode: 'light' | 'dark') => {
    themeMode.value = mode
    localStorage.setItem(MODE_KEY, mode)
    vuetifyTheme.change(mode)
    // body 在 <v-app> 之外，.v-theme--dark 不会覆盖到它，需在 <html> 上打类让 global.less 里的 body 背景/滚动条联动
    document.documentElement.classList.toggle('theme-dark', mode === 'dark')
    // 明暗切换后鲜艳面板文字色随之改变（黑天恒为白字）
    updateVividFg()
    // 黑天默认近黑面板，与「鲜艳纯色底」互斥，黑天下不挂 .theme-vivid
    syncThemeVivid()
  }

  const setThemeMix = (mix: boolean) => {
    themeMix.value = mix
    localStorage.setItem(MIX_KEY, String(mix))
    // 关闭混色时，面板/顶栏背景切换为高饱和纯主题色底（样式见 MainLayoutView / GlobalTopBar / sidebar.less / SystemView）
    syncThemeVivid()
  }

  /** 以 localStorage 为准整体重读并应用（应用启动 / 其它标签页改动时调用）。 */
  const restoreFromStorage = () => {
    primaryColor.value = normalizeStoredColor(localStorage.getItem(KEY))
    themeMode.value = localStorage.getItem(MODE_KEY) === 'dark' ? 'dark' : DEFAULT_MODE
    themeMix.value =
      localStorage.getItem(MIX_KEY) !== null
        ? localStorage.getItem(MIX_KEY) === 'true'
        : DEFAULT_MIX
    applyColor(primaryColor.value)
    vuetifyTheme.change(themeMode.value)
    document.documentElement.classList.toggle('theme-dark', themeMode.value === 'dark')
    syncThemeVivid()
  }

  // 跨标签页同步：其它标签页改主题时，storage 事件在本标签触发，按新 localStorage 重读应用
  window.addEventListener('storage', (e: StorageEvent) => {
    if (e.key === null || e.key === KEY || e.key === MODE_KEY || e.key === MIX_KEY) {
      restoreFromStorage()
    }
  })

  return {
    primaryColor,
    themeMode,
    themeMix,
    isDark,
    dialogVisible,
    setPrimaryColor: applyColor,
    setThemeMode,
    setThemeMix,
    initTheme: restoreFromStorage,
    openDialog,
  }
})
