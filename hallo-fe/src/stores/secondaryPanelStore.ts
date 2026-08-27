import { globalToast } from '@/composables/useToast'
import { MessageStatus } from '@/enums/messageEnum'
import userOpeningThreadService from '@/services/userOpeningThreadService'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useWebSocketStore } from '@/stores/websocketStore'
import type { Message } from '@/types/message'
import { buildThreadTitleSuffix, truncateThreadTitleName } from '@/utils/threadUtil'
import { defineStore } from 'pinia'
import { computed, ref, watch } from 'vue'

// ── 类型 ──────────────────────────────────────────────────
/** Tab 类型框架：消息列本轮实现；搜索/第二会话为预留（枚举 + 标题映射占位） */
export type PanelTabKind = 'thread' | 'search' | 'second-conversation'

export interface PanelTab {
  /** 稳定唯一标识（替代旧 tabKey(chatType, threadId) 查找）：thread → `thread:{chatType}:{threadId}` */
  key: string
  kind: PanelTabKind
  id: number // t_user_opening_thread.c_id；乐观新建时为 0，落库后回填（仅 thread 使用）
  chatType: 'user' | 'group' // 消息列须用 类型+根消息id 唯一标识（两消息表 id 独立自增会碰撞）
  threadId: number // 消息列根消息 id
  title: string // 会话名（根消息 to.nickname；Tab 上可收缩，后缀永不被截）
  /** 内容前缀（如「- 你好」），空串表示无后缀；渲染时后缀不参与收缩 */
  titleSuffix: string
  unreadDot: boolean // 未激活状态下收到新回复时置 true，激活后清除
}

const MIN_PANEL_WIDTH = 280
const MAX_PANEL_WIDTH = 560
const DEFAULT_PANEL_WIDTH = 400

/** 面板开合状态持久化 key。
 *  存 sessionStorage（仅本标签页会话）：同一标签页刷新后恢复开合状态；
 *  新开标签页 / 新会话 / 任何登录都不继承上次会话的开合状态 */
const KEY_PANEL_OPEN = 'secondary-panel-open'

/** 激活 Tab 持久化 key（同一标签页刷新后恢复上次激活的消息列，而非最早打开的）；存 tab.key */
const KEY_ACTIVE_TAB = 'secondary-panel-active-tab'

/** 面板宽度持久化 key（同 sessionStorage：同一标签页刷新后恢复上次拖拽宽度） */
const KEY_PANEL_WIDTH = 'secondary-panel-width'

export const useSecondaryPanelStore = defineStore('secondary-panel', () => {
  // ── 状态 ────────────────────────────────────────────────
  const tabs = ref<PanelTab[]>([])
  const activeKey = ref<string | null>(null)
  const isOpen = ref(false)
  // 从 sessionStorage 恢复上次拖拽宽度（只保下限；上限不 clamp 到默认 560——
  // 拖拽允许超过 560（如窗口较大拖到视口 3/4 附近），读回被 560 截断则「向左拖宽」刷新后无法保持；
  // 防御上限取视口宽，避免异常值）；无记录用默认值
  const width = ref(
    (() => {
      const saved = Number(sessionStorage.getItem(KEY_PANEL_WIDTH))
      if (!(Number.isFinite(saved) && saved > 0)) return DEFAULT_PANEL_WIDTH
      return Math.max(MIN_PANEL_WIDTH, Math.min(saved, window.innerWidth))
    })()
  )
  /** 副面板是否持有焦点（click 语义：面板内点击=有焦点；面板外点击/窗口失焦/面板隐藏=无焦点）。
   *  「正在看某消息列」= 面板有焦点 ∧ 该 Tab 为当前激活，供红点/通知/已读推进三处共用 */
  const panelFocused = ref(false)

  // ── 工具 ────────────────────────────────────────────────
  const threadKey = (chatType: string, threadId: number) => `thread:${chatType}:${threadId}`
  const isTabActive = (key: string) => activeKey.value === key

  const findTab = (key: string) => tabs.value.find((t) => t.key === key)

  // ── 派生 ────────────────────────────────────────────────
  const activeTab = computed(() => tabs.value.find((t) => t.key === activeKey.value) ?? null)

  /** 头部标题：随激活 Tab 类型变化；无激活 Tab 时回退「消息列」 */
  const activeTabTitle = computed(() => {
    const tab = activeTab.value
    if (!tab) return '消息列'
    switch (tab.kind) {
      case 'thread':
        return '消息列'
      case 'search':
        return '搜索'
      case 'second-conversation':
        return tab.title
      default:
        return '消息列'
    }
  })

  /** 头部标题前的图标：随激活 Tab 类型变化；未预留类型时无图标 */
  const activeTabIcon = computed(() => {
    const tab = activeTab.value
    if (!tab) return ''
    switch (tab.kind) {
      case 'thread':
        return 'mdi-message-reply-text-outline'
      case 'search':
        return 'mdi-text-search-variant'
      case 'second-conversation':
        return ''
      default:
        return ''
    }
  })

  /** 所有未读 Tab（供头部「新回复」入口展示与跳转） */
  const unreadTabs = computed(() => tabs.value.filter((t) => t.unreadDot))

  // ── 动作 ────────────────────────────────────────────────
  /** 持久化当前激活 Tab（同一标签页刷新后恢复上次激活的消息列；同步直写，不依赖 watch 时序） */
  const persistActiveTab = (key: string) => {
    sessionStorage.setItem(KEY_ACTIVE_TAB, key)
  }

  const activate = (key: string) => {
    activeKey.value = key
    isOpen.value = true
    clearUnread(key)
    persistActiveTab(key)
  }

  /** 点亮 Tab 红点：仅「正在看」（激活且有焦点）时不点亮；未激活、或激活但面板无焦点都要点亮 */
  const markUnread = (key: string) => {
    if (isTabActive(key) && panelFocused.value) return
    const tab = findTab(key)
    if (tab) tab.unreadDot = true
  }

  const clearUnread = (key: string) => {
    const tab = findTab(key)
    if (tab) tab.unreadDot = false
  }

  // ── 焦点跟踪（click 语义） ─────────────────────────────
  const setPanelFocused = (focused: boolean) => {
    panelFocused.value = focused
  }

  /** 面板内点击：视为有焦点，并清除当前激活 Tab 的红点（人已看到它；已读推进由 ThreadPanelView 监听焦点变化触发） */
  const onPanelClick = () => {
    panelFocused.value = true
    const tab = activeTab.value
    if (tab?.unreadDot) {
      clearUnread(tab.key)
    }
  }

  /** 是否正在看某消息列：焦点在副面板 ∧ 该 Tab 为当前激活（桌面通知抑制用） */
  const isWatchingThread = (chatType: string, threadId: number) =>
    panelFocused.value && activeKey.value === threadKey(chatType, threadId)

  const setTabTitle = (key: string, title: string, titleSuffix = '') => {
    const tab = findTab(key)
    if (tab && title) {
      tab.title = title
      tab.titleSuffix = titleSuffix
    }
  }

  /** 跳到最左侧（列表最前）的未读消息列 */
  const jumpToNextUnread = () => {
    if (unreadTabs.value.length > 0) {
      activate(unreadTabs.value[0].key)
    }
  }

  // ========== 未读红点常驻订阅（store 级，独立于面板开合与组件挂载） ==========
  let unsubscribeUnread: (() => void) | null = null

  /**
   * 消息列回复（非广播）→ 点亮对应 Tab 红点（仅未在看时）。
   * 与 ThreadPanelView 组件内订阅并存：组件订阅负责追加消息与已读推进，本订阅覆盖
   * 面板收起 / 组件未挂载期间的红点维护。跳过：本人发送（回显）、撤回、广播回复。
   */
  const handleThreadReplyUnread = (type: string, message: Message) => {
    if (type != 'message') return

    if (message.threadId == null || message.broadcast) return
    if (message.status === MessageStatus.RECALLED) return
    const loginUserStore = useLoginUserStore()
    if (message.from.uid === loginUserStore.user?.uid) return
    const chatType = (message.to.type as 'user' | 'group') ?? 'user'
    const key = threadKey(chatType, message.threadId)
    if (!findTab(key)) return
    markUnread(key)
  }

  /** 登录/刷新时注册未读订阅（幂等；登出时在 clear 中解除） */
  const initUnreadSubscription = () => {
    if (unsubscribeUnread) return
    const websocketStore = useWebSocketStore()
    unsubscribeUnread = websocketStore.subscribe(handleThreadReplyUnread)
  }

  const syncFromServer = async () => {
    const list = await userOpeningThreadService.list()
    tabs.value = list.map((item) => ({
      key: threadKey(item.chatType.toLowerCase(), item.threadId),
      kind: 'thread' as PanelTabKind,
      id: item.id,
      chatType: item.chatType.toLowerCase() as 'user' | 'group',
      threadId: item.threadId,
      title: `消息列 ${item.threadId}`,
      titleSuffix: '',
      // 刷新/重登后的红点恢复：仅关注者（后端按已读游标计算 unread），未关注者只恢复 Tab 不恢复红点
      unreadDot: item.unread ?? false,
    }))
  }

  /** 登录后从 DB 恢复 Tab。
   *  restoreOpen=true（自动登录）：仅当本标签页会话内有持久化的开合状态（sessionStorage，
   *  即刷新前面板处于显示状态）时才恢复面板，并优先恢复上次激活的 Tab（不存在则回退首个）；
   *  restoreOpen=false/缺省（手动登录）：仅加载 Tab 数据，绝不展开面板 */
  /** 恢复激活 Tab（刷新场景）：不视为「正在看」——红点保留到用户首次点击面板才清除 */
  const restoreActive = (key: string) => {
    activeKey.value = key
    persistActiveTab(key)
  }

  const loadTabs = async (opts?: { restoreOpen?: boolean }) => {
    // 未读红点常驻订阅：登录/刷新即注册，独立于面板开合与组件挂载
    initUnreadSubscription()
    try {
      await syncFromServer()
      if (
        opts?.restoreOpen &&
        tabs.value.length > 0 &&
        sessionStorage.getItem(KEY_PANEL_OPEN) === '1'
      ) {
        isOpen.value = true
        if (activeKey.value == null) {
          // 优先恢复上次激活的 Tab（DB 恢复按打开先后排序）；键缺失或 Tab 已不存在时
          // 回退到最后打开的 Tab（而非最早），避免刷新后跳回旧消息列
          const saved = sessionStorage.getItem(KEY_ACTIVE_TAB)
          const target = saved ? findTab(saved) : undefined
          if (target) {
            restoreActive(target.key)
          } else {
            const last = tabs.value[tabs.value.length - 1]
            if (last) restoreActive(last.key)
          }
        }
      }
    } catch (error) {
      globalToast.error((error as Error)?.message || '加载消息列列表失败')
    }
  }

  /** 打开消息列 Tab（去重：同 chatType+threadId 仅激活）。
   *  opts.focus=true：主面板「回复」触发，激活后由对应 ThreadPanelView 聚焦输入框 */
  const openThread = async (message: Message, opts?: { focus?: boolean }) => {
    const chatType = (message.to.type as 'user' | 'group') ?? 'user'
    // 广播回复自身也是消息列回复：threadId 指向根消息列
    const threadId = message.threadId ?? message.id
    const key = threadKey(chatType, threadId)
    const existing = findTab(key)
    if (existing) {
      activate(key)
      if (opts?.focus) {
        requestFocusInput(key)
        // 主面板「回复」流程：用户已明确在看该消息列，视同面板有焦点
        panelFocused.value = true
      }
      return
    }
    // 标题 = 会话名（超 5 字截断加省略号）+ 内容前缀（复用点击消息上已有的 content，零额外请求；
    // 图片/文件/mention 等特殊消息由 buildThreadTitleSuffix 给出固定标签）
    const base = truncateThreadTitleName(message.to.nickname) || `消息列 ${threadId}`
    const suffix = buildThreadTitleSuffix(message.content ?? [])
    const optimistic: PanelTab = {
      key,
      kind: 'thread',
      id: 0,
      chatType,
      threadId,
      title: base,
      titleSuffix: suffix,
      unreadDot: false,
    }
    tabs.value.push(optimistic)
    activate(key)
    if (opts?.focus) {
      requestFocusInput(key)
      // 主面板「回复」流程：用户已明确在看该消息列，视同面板有焦点
      panelFocused.value = true
    }
    try {
      const saved = await userOpeningThreadService.open(threadId, chatType)
      const tab = findTab(key)
      if (tab) tab.id = saved.id
    } catch (error) {
      globalToast.error((error as Error)?.message || '打开消息列失败')
      await loadTabs() // 写穿失败 → 重拉校正本地状态
    }
  }

  /** 关闭单个 Tab；Tabs 清空后自动隐藏面板。
   *  仅 thread 类型写穿 DB（search/second-conversation 本轮只本地移除，未来迭代再分派） */
  const closeTab = async (key: string) => {
    const tab = findTab(key)
    if (!tab) return
    const idx = tabs.value.indexOf(tab)
    const wasActive = activeKey.value === key
    const removedChatType = tab.chatType
    const removedThreadId = tab.threadId
    const isThread = tab.kind === 'thread'
    tabs.value.splice(idx, 1)
    try {
      if (isThread) {
        await userOpeningThreadService.close(removedChatType, removedThreadId)
      }
    } catch (error) {
      globalToast.error((error as Error)?.message || '关闭消息列失败')
      await syncFromServer()
      return
    }
    if (wasActive) {
      const next = tabs.value[Math.min(idx, tabs.value.length - 1)]
      if (next) {
        activeKey.value = next.key
        persistActiveTab(next.key)
        // 关闭按钮 @click.stop 不触发 document 级 onPanelClick：面板有焦点时关闭
        // 意味着用户在看新激活的 Tab，其红点一并清除（已读推进由 watching watch 触发）
        if (panelFocused.value) {
          clearUnread(next.key)
        }
      } else {
        activeKey.value = null
      }
    }
    if (tabs.value.length === 0) {
      isOpen.value = false
    }
  }

  const closeAllTabs = async () => {
    const snapshot = tabs.value
    tabs.value = []
    activeKey.value = null
    isOpen.value = false
    try {
      await userOpeningThreadService.closeAll()
    } catch (error) {
      globalToast.error((error as Error)?.message || '关闭全部消息列失败')
      tabs.value = snapshot
    }
  }

  const hidePanel = () => {
    isOpen.value = false
  }

  /**
   * 设置副面板宽度。min 恒为 MIN_PANEL_WIDTH；
   * max 为本次允许的上限（默认 MAX_PANEL_WIDTH）：窗口较小时由调用方（MainLayoutView）
   * 按「视口宽 3/4」与「可用剩余空间」动态传入，避免固定 560 在大窗口挡窄面板、小窗口溢出视口
   */
  const setPanelWidth = (w: number, max = MAX_PANEL_WIDTH) => {
    width.value = Math.max(MIN_PANEL_WIDTH, Math.min(max, w))
    // 持久化：同一标签页刷新后恢复本次拖拽宽度（mouseup 写回 store 时同步）
    sessionStorage.setItem(KEY_PANEL_WIDTH, String(width.value))
  }

  // ========== 输入框聚焦请求（主面板「回复」打开消息列后聚焦输入区） ==========
  // 目标 Tab 标识：由激活/新挂载的 ThreadPanelView 消费（置回 null），避免误聚焦其他 Tab
  const pendingFocusInput = ref<string | null>(null)

  const requestFocusInput = (key: string) => {
    pendingFocusInput.value = key
  }

  const consumeFocusInput = () => {
    pendingFocusInput.value = null
  }

  /** 面板开合状态持久化（同一标签页刷新后按此恢复；新会话/任何登录不恢复）；面板隐藏即失焦 */
  watch(isOpen, (open) => {
    sessionStorage.setItem(KEY_PANEL_OPEN, open ? '1' : '0')
    if (!open) {
      panelFocused.value = false
    }
  })

  /** 登出清空（含本标签页会话及历史 localStorage 残留的面板持久化状态） */
  const clear = () => {
    tabs.value = []
    activeKey.value = null
    isOpen.value = false
    // 解除未读红点常驻订阅（websocketStore 断开时也会清空订阅者；防重复订阅用标志兜底）
    if (unsubscribeUnread) {
      unsubscribeUnread()
      unsubscribeUnread = null
    }
    // KEY_PANEL_OPEN 由上方 isOpen watch 异步写回 '0'（与删除等价，无需显式处理）；
    // 激活 Tab 无 watch 回写，直接删除；同时清理旧版本写入 localStorage 的残留 key
    sessionStorage.removeItem(KEY_ACTIVE_TAB)
    localStorage.removeItem(KEY_PANEL_OPEN)
    localStorage.removeItem(KEY_ACTIVE_TAB)
  }

  return {
    tabs,
    activeKey,
    activeTab,
    activeTabTitle,
    activeTabIcon,
    isOpen,
    width,
    panelFocused,
    isTabActive,
    activate,
    markUnread,
    clearUnread,
    setTabTitle,
    unreadTabs,
    jumpToNextUnread,
    setPanelFocused,
    onPanelClick,
    isWatchingThread,
    loadTabs,
    openThread,
    closeTab,
    closeAllTabs,
    hidePanel,
    setPanelWidth,
    pendingFocusInput,
    requestFocusInput,
    consumeFocusInput,
    clear,
  }
})
