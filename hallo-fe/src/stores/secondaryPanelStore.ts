import { globalToast } from '@/composables/useToast'
import { MessageStatus } from '@/enums/messageEnum'
import { UserEnum } from '@/enums/userEnum'
import messageService from '@/services/messageService'
import threadService from '@/services/threadService'
import userOpeningThreadService from '@/services/userOpeningThreadService'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useWebSocketStore, type WsPayload } from '@/stores/websocketStore'
import type { Message } from '@/types/message'
import { buildThreadTitleSuffix, truncateThreadTitleName } from '@/utils/threadUtil'
import { defineStore } from 'pinia'
import { computed, nextTick, ref, watch } from 'vue'

// ── 类型 ──────────────────────────────────────────────────
/** Tab 类型框架：消息列 / 搜索 / 文件库；第二会话为预留（枚举 + 标题映射占位） */
export type PanelTabKind = 'thread' | 'search' | 'second-conversation' | 'files'

export interface PanelTab {
  /** 稳定唯一标识（替代旧 tabKey(chatType, threadId) 查找）：thread → `thread:{chatType}:{threadId}` */
  key: string
  kind: PanelTabKind
  id: number // t_user_opening_thread.c_id；乐观新建时为 0，落库后回填（仅 thread 使用）
  chatType: UserEnum // 消息列须用 类型+根消息id 唯一标识（两消息表 id 独立自增会碰撞）
  threadId: number // 消息列根消息 id
  title: string // 会话名（根消息 to.nickname；Tab 上可收缩，后缀永不被截）
  /** 内容前缀（如「- 你好」），空串表示无后缀；渲染时后缀不参与收缩 */
  titleSuffix: string
  unreadDot: boolean // 未激活状态下收到新回复时置 true，激活后清除
  /** search 类型专用：搜索关键词（面板按此拉取全部结果；thread/second-conversation 不用） */
  searchKeyword?: string
  /** search 类型专用：每次回车复用同关键词时自增，强制 SearchPanelView 重新拉取（避免同词再搜不刷新） */
  searchRefreshToken?: number
  /** search 类型专用：锁定后再次搜索另开结果 Tab 而非覆盖本 Tab（默认不锁） */
  locked?: boolean
  /** thread 类型专用：搜索结果要定位的回复 id（定位完成后可清空） */
  targetMessageId?: number | null
}

/** 「新回复」悬停列表条目（已打开的 Tab 未读 + 未打开但关注且有未读的消息列） */
export interface UnreadMenuItem {
  /** Tab 存在时为 tab.key；未打开时为 threadKey(chatType, threadId) */
  key: string
  title: string
  titleSuffix: string
  /** false = 未打开的关注未读消息列（点击需新建 Tab，而非仅激活） */
  opened: boolean
}

/** 未打开但关注且有未读的消息列（key = threadKey(chatType, threadId)） */
interface FollowedUnreadEntry {
  chatType: UserEnum
  threadId: number
  /** 会话名（群聊=群名；单聊=会话对方昵称） */
  title: string
  /** 内容摘要（最新未读回复的前缀，如「你好」「[图片]」；无则空串） */
  titleSuffix: string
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

/** 搜索 Tab key 前缀：锁定后新搜索另开 Tab，用自增序号保证唯一（搜索 Tab 仅本地、不持久化） */
const SEARCH_TAB_PREFIX = 'search:results'

/** 文件库 Tab 固定 key：单例，重复打开只激活不新建（仅本地、不持久化） */
const FILES_TAB_KEY = 'files:library'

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
  /** 主动打开/激活 Tab 时递增；副面板据此把激活 Tab 滚回可视区（同一 Tab 重复激活也需要触发） */
  const activeTabScrollRequest = ref(0)
  /** 未打开但关注且有未读的消息列（「新回复」悬停列表补充条目；刷新时从后端恢复，实时由 WS 增量维护） */
  const followedUnread = ref<Record<string, FollowedUnreadEntry>>({})

  // ── 工具 ────────────────────────────────────────────────
  /** 后端 chatType 写法不统一（USER/user/GROUP…）：统一归一为枚举 */
  const toChatType = (chatType: string): UserEnum =>
    chatType.toLowerCase() === 'group' ? UserEnum.GROUP : UserEnum.USER
  const threadKey = (chatType: string, threadId: number) => `thread:${chatType}:${threadId}`
  const isTabActive = (key: string) => activeKey.value === key

  const findTab = (key: string) => tabs.value.find((t) => t.key === key)

  // ── 派生 ────────────────────────────────────────────────
  const activeTab = computed(() => tabs.value.find((t) => t.key === activeKey.value) ?? null)

  /** 头部标题：随激活 Tab 类型变化；无激活 Tab 时回退「消息列」 */
  const activeTabTitle = computed(() => {
    const tab = activeTab.value
    // 无激活 Tab（空状态）：显示面板名「侧面板」（副面板定位不限于消息列）
    if (!tab) return '侧面板'
    switch (tab.kind) {
      case 'thread':
        return '消息列'
      case 'search':
        return '搜索'
      case 'files':
        return '文件库'
      case 'second-conversation':
        return tab.title
      default:
        return '侧面板'
    }
  })

  /** 头部标题前的图标：随激活 Tab 类型变化；未预留类型时无图标 */
  const activeTabIcon = computed(() => {
    const tab = activeTab.value
    // 无激活 Tab（空状态标题「侧面板」）：显示侧栏布局图标
    if (!tab) return 'mdi-dock-right'
    switch (tab.kind) {
      case 'thread':
        return 'mdi-message-reply-text-outline'
      case 'search':
        return 'mdi-text-search-variant'
      case 'files':
        return 'mdi-folder-multiple-outline'
      case 'second-conversation':
        return ''
      default:
        return ''
    }
  })

  /** 所有未读 Tab（供头部「新回复」入口展示与跳转） */
  const unreadTabs = computed(() => tabs.value.filter((t) => t.unreadDot))

  /** 「新回复」悬停列表：已打开 Tab 未读 + 未打开但关注且有未读的消息列 */
  const unreadMenuItems = computed<UnreadMenuItem[]>(() => [
    ...unreadTabs.value.map((t) => ({
      key: t.key,
      title: t.title,
      titleSuffix: t.titleSuffix,
      opened: true,
    })),
    ...Object.values(followedUnread.value).map((item) => ({
      key: threadKey(item.chatType, item.threadId),
      title: item.title,
      titleSuffix: item.titleSuffix,
      opened: false,
    })),
  ])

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

  /** UI 层滚动信号：不改变 activeKey，也能让已激活 Tab 重新滚到可视区 */
  const requestActiveTabScroll = () => {
    activeTabScrollRequest.value += 1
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

  // ========== 未打开的关注未读消息列（「新回复」悬停列表补充条目） ==========
  /** 移除单个条目（打开消息列 / 取关时调用；不可变更新保证响应式） */
  const removeFollowedUnread = (key: string) => {
    if (!followedUnread.value[key]) return
    const next = { ...followedUnread.value }
    delete next[key]
    followedUnread.value = next
  }

  /** 取关后移除对应条目（ThreadPanelView 取关动作调用） */
  const clearFollowedUnread = (chatType: string, threadId: number) => {
    removeFollowedUnread(threadKey(chatType, threadId))
  }

  /** 刷新/登录时从后端恢复：关注且有未读的消息列；已打开 Tab 的未读由 unreadDot 实时维护，跳过不重复展示 */
  const syncFollowedUnread = async () => {
    try {
      const rows = await threadService.getFollowUnread()
      const next: Record<string, FollowedUnreadEntry> = {}
      for (const row of rows) {
        // chatType 兜底转小写（与 Tab key 同域；后端已按小写返回）
        const chatType = toChatType(row.chatType)
        const key = threadKey(chatType, row.threadId)
        if (!findTab(key)) {
          next[key] = {
            chatType,
            threadId: row.threadId,
            title: row.title,
            titleSuffix: buildThreadTitleSuffix(row.content ?? [], row.status),
          }
        }
      }
      followedUnread.value = next
    } catch (error) {
      globalToast.error((error as Error)?.message || '未读消息列加载失败')
    }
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
      const key = unreadTabs.value[0].key
      activate(key)
      requestFocusInput(key)
    }
  }

  // ========== 未读红点常驻订阅（store 级，独立于面板开合与组件挂载） ==========
  let unsubscribeUnread: (() => void) | null = null

  /**
   * 消息列回复（非广播）→ 点亮对应 Tab 红点（仅未在看时）。
   * 与 ThreadPanelView 组件内订阅并存：组件订阅负责追加消息与已读推进，本订阅覆盖
   * 面板收起 / 组件未挂载期间的红点维护。跳过：本人发送（回显）、撤回、广播回复。
   */
  /** 异步补根消息摘要：悬停摘要约定为根消息内容（与已打开 Tab 的 titleSuffix 同源）。
   *  仅在消息列首次出现未读记录时拉一次；失败/超时留空不影响条目（下次接口恢复会补上） */
  const fillFollowedUnreadRootSuffix = async (key: string, chatType: string, threadId: number) => {
    try {
      const root = await messageService.getMessageById(threadId, chatType)
      if (!root || !followedUnread.value[key]) return
      const entry = followedUnread.value[key]
      const suffix = buildThreadTitleSuffix(root.content ?? [], root.status)
      if (suffix && suffix !== entry.titleSuffix) {
        followedUnread.value = {
          ...followedUnread.value,
          [key]: { ...entry, titleSuffix: suffix },
        }
      }
    } catch {
      // 摘要拉取失败 → 留空，条目与标题仍可用
    }
  }

  const handleThreadReplyUnread = (type: string, data?: WsPayload) => {
    if (type !== 'message' || !data) return
    const message = data as Message

    if (message.threadId == null || message.broadcast) return
    if (message.status === MessageStatus.RECALLED) return
    const loginUserStore = useLoginUserStore()
    if (message.from.uid === loginUserStore.user?.uid) return
    const chatType = message.to.type
    const key = threadKey(chatType, message.threadId)
    if (findTab(key)) {
      markUnread(key)
      return
    }
    // 未打开但已关注（follow 由后端按人标记）且收到新回复 → 记录到「新回复」悬停列表
    //（标题：群聊=群名（enrichFromTo 已补齐）；单聊=回复者昵称即会话对方）
    if (message.follow) {
      const title =
        message.to.type === 'group'
          ? message.to.nickname || `消息列 ${message.threadId}`
          : message.from.nickname || `消息列 ${message.threadId}`
      // 摘要统一取根消息内容而非本条回复内容；WS 无根 content → 首现时异步补拉
      const isFirstSeen = !followedUnread.value[key]
      followedUnread.value = {
        ...followedUnread.value,
        [key]: {
          chatType,
          threadId: message.threadId,
          title,
          titleSuffix: '',
        },
      }
      if (isFirstSeen) {
        fillFollowedUnreadRootSuffix(key, chatType, message.threadId)
      }
    }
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
      key: threadKey(toChatType(item.chatType), item.threadId),
      kind: 'thread' as PanelTabKind,
      id: item.id,
      chatType: toChatType(item.chatType),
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
    // 恢复「新回复」悬停列表的未打开关注未读条目（独立请求，失败不影响 Tab 恢复）
    syncFollowedUnread()
    try {
      await syncFromServer()
      // 面板打开状态持久化：只要上次是打开的（含无 Tab 的空状态），刷新后保持打开
      //（空状态引导页也属于打开态，不能因 tabs 为空而收起）
      if (opts?.restoreOpen && sessionStorage.getItem(KEY_PANEL_OPEN) === '1') {
        isOpen.value = true
        if (activeKey.value == null && tabs.value.length > 0) {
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

  /**
   * 打开消息列 Tab（去重：同 chatType+threadId 仅激活；标题为乐观值，根消息加载后由 ThreadPanelView 校正）。
   * focus=true：激活后由对应 ThreadPanelView 聚焦输入框（主面板「回复」/「n条回复」行点击可传入）。
   * 所有入口都是用户主动要看该消息列 → 无条件视同面板有焦点：
   * Tab 红点、主会话根消息「有新回复」标记、已读推进（watching watch）均据此清除。
   * 打开即从「新回复」悬停列表的未打开条目中移除。
   */
  const openTab = async (
    chatType: UserEnum,
    threadId: number,
    base: string,
    suffix: string,
    focus: boolean,
    targetMessageId?: number | null
  ) => {
    const key = threadKey(chatType, threadId)
    removeFollowedUnread(key)
    const existing = findTab(key)
    if (existing) {
      existing.targetMessageId = targetMessageId ?? null
      activate(key)
      if (focus) {
        requestFocusInput(key)
      }
      requestActiveTabScroll()
      // 点击事件冒泡到 document 级焦点跟踪（面板外点击=失焦）在本函数之后执行，
      // 会覆盖这里的置位 → 延迟到下一轮再置位，保证「用户主动打开消息列=在看」不被同一点击重置
      nextTick(() => {
        panelFocused.value = true
      })
      return
    }
    const optimistic: PanelTab = {
      key,
      kind: 'thread',
      id: 0,
      chatType,
      threadId,
      title: base,
      titleSuffix: suffix,
      targetMessageId: targetMessageId ?? null,
      unreadDot: false,
    }
    tabs.value.push(optimistic)
    activate(key)
    if (focus) {
      requestFocusInput(key)
    }
    requestActiveTabScroll()
    // 同上：延迟置位，避免被同一点击的 document 冒泡处理（面板外=失焦）覆盖
    nextTick(() => {
      panelFocused.value = true
    })
    try {
      const saved = await userOpeningThreadService.open(threadId, chatType)
      const tab = findTab(key)
      if (tab) tab.id = saved.id
    } catch (error) {
      globalToast.error((error as Error)?.message || '打开消息列失败')
      await loadTabs() // 写穿失败 → 重拉校正本地状态
    }
  }

  const openThread = async (
    message: Message,
    opts?: { focus?: boolean; targetMessageId?: number | null }
  ) => {
    const chatType = message.to.type
    // 广播回复自身也是消息列回复：threadId 指向根消息列
    const threadId = message.threadId ?? message.id
    // 标题 = 会话名（超 5 字截断加省略号）+ 内容前缀（复用点击消息上已有的 content，零额外请求；
    // 图片/文件/mention 等特殊消息由 buildThreadTitleSuffix 给出固定标签）
    const base = truncateThreadTitleName(message.to.nickname) || `消息列 ${threadId}`
    const suffix = buildThreadTitleSuffix(message.content ?? [], message.status)
    await openTab(
      chatType,
      threadId,
      base,
      suffix,
      opts?.focus ?? false,
      opts?.targetMessageId ?? null
    )
  }

  /** 搜索 Tab 自增序号（仅内存；搜索 Tab 刷新即消失，无需持久化） */
  let searchTabSeq = 0

  /** 新搜索落点 Tab：优先当前激活的搜索 Tab；不在搜索 Tab 时退回最近一个搜索 Tab（列表末尾）。
   *  命中且未锁定 → 复用（覆盖关键词）；命中但已锁定 / 无搜索 Tab → 新建 */
  const findTargetSearchTab = () => {
    const active = activeTab.value
    if (active?.kind === 'search') return active
    for (let i = tabs.value.length - 1; i >= 0; i--) {
      if (tabs.value[i].kind === 'search') return tabs.value[i]
    }
    return null
  }

  /** 打开/复用搜索 Tab：回车触发，右侧面板展示全部结果。
   *  目标搜索 Tab（激活的搜索 Tab，或最近一个）未锁定时更新关键词并激活（覆盖）；
   *  已锁定时另开新 Tab，保留被锁定 Tab 的结果（SearchPanelView 监听 searchKeyword/searchRefreshToken 重新拉取）。
   *  搜索 Tab 仅本地存在（不写 DB，刷新后消失，syncFromServer 重建 tabs 时自然丢弃） */
  const openSearch = (keyword: string) => {
    const trimmed = keyword.trim()
    if (!trimmed) return
    const title = `搜索结果-${trimmed}`
    const target = findTargetSearchTab()
    if (target && !target.locked) {
      target.searchKeyword = trimmed
      // 同关键词再次回车时 searchKeyword 值不变，watch 不会触发；靠 refreshToken 自增强制重拉
      target.searchRefreshToken = (target.searchRefreshToken ?? 0) + 1
      target.title = title
      activate(target.key)
      return
    }
    const tab: PanelTab = {
      key: `${SEARCH_TAB_PREFIX}:${++searchTabSeq}`,
      kind: 'search',
      id: 0,
      chatType: UserEnum.USER,
      threadId: 0,
      title,
      titleSuffix: '',
      unreadDot: false,
      searchKeyword: trimmed,
      searchRefreshToken: 0,
      locked: false,
    }
    tabs.value.push(tab)
    activate(tab.key)
  }

  /** 切换搜索 Tab 锁定态：锁定后该 Tab 结果保留，后续新搜索另开结果 Tab */
  const setSearchLocked = (key: string, locked: boolean) => {
    const tab = findTab(key)
    if (tab && tab.kind === 'search') tab.locked = locked
  }

  /**
   * 打开文件库 Tab（单例：已打开则激活，不重复新建）。
   * 仅本地存在、不写 DB；文件库是空间维度数据，切空间时 clear() 会连同清空，
   * 需要用户再从顶部菜单打开属于新空间的 Tab。
   */
  const openFiles = () => {
    if (findTab(FILES_TAB_KEY)) {
      activate(FILES_TAB_KEY)
      requestActiveTabScroll()
      return
    }
    const tab: PanelTab = {
      key: FILES_TAB_KEY,
      kind: 'files',
      id: 0,
      chatType: UserEnum.USER,
      threadId: 0,
      title: '文件库',
      titleSuffix: '',
      unreadDot: false,
    }
    tabs.value.push(tab)
    activate(tab.key)
    requestActiveTabScroll()
  }

  /** 打开「新回复」悬停列表中的未打开条目（乐观标题 = 接口返回的会话名，根消息加载后校正） */
  const openFollowedUnread = (key: string) => {
    const item = followedUnread.value[key]
    if (!item) return
    openTab(item.chatType, item.threadId, item.title, '', true)
  }

  /** 关闭单个 Tab；Tabs 清空后自动隐藏面板。
   *  仅 thread 类型写穿 DB（search/second-conversation 本轮只本地移除，未来迭代再分派） */
  /** 未读 Tab 关闭后保留未读：迁移到「未打开的关注未读」（不推进游标——关闭未读 tab 不应视为已读），
   *  继续在「新回复」提示（带「未打开」标签），与刷新后服务端按游标重算的结果一致。
   *  仅成功关闭后调用（失败回滚会恢复 tab，此时迁移会造成重复） */
  const retainUnreadTab = (tab: PanelTab) => {
    if (!tab.unreadDot || tab.kind !== 'thread') return
    followedUnread.value = {
      ...followedUnread.value,
      [tab.key]: {
        chatType: tab.chatType,
        threadId: tab.threadId,
        title: tab.title,
        titleSuffix: tab.titleSuffix,
      },
    }
  }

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
    // 关闭成功：未读迁移保留
    retainUnreadTab(tab)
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
    // 不自动收起：关闭最后一个 Tab 后面板保留，显示空缺省页（空状态引导从主会话打开）
  }

  const closeAllTabs = async () => {
    const snapshot = tabs.value
    const previousActiveKey = activeKey.value
    // 先收集带未读的 Tab：清空成功后再迁移到「新回复」（失败回滚则不清 followedUnread，避免重复）
    const retain = snapshot.filter((t) => t.unreadDot && t.kind === 'thread')
    tabs.value = []
    activeKey.value = null
    try {
      await userOpeningThreadService.closeAll()
      for (const tab of retain) {
        retainUnreadTab(tab)
      }
    } catch (error) {
      globalToast.error((error as Error)?.message || '关闭全部消息列失败')
      tabs.value = snapshot
      activeKey.value = previousActiveKey
    }
  }

  const hidePanel = () => {
    isOpen.value = false
  }

  /** 展开副面板（顶部栏「打开侧面板」入口）。
   *  无激活 Tab 但有历史 Tab 时激活第一个（restoreActive 语义：不视为「正在看」、不清红点）——
   *  手动登录后 loadTabs 不设 activeKey，直接展开会导致内容区空白（所有 Tab v-show 均不成立） */
  const openPanel = () => {
    isOpen.value = true
    if (activeKey.value == null && tabs.value.length > 0) {
      const first = tabs.value[0]
      restoreActive(first.key)
    }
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
    followedUnread.value = {}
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

  // 消息列 Tab 是空间维度数据（t_user_opening_thread.c_space_id）：切空间（含失效回落）时
  // 必须整份清空并按新空间重拉，否则上个空间的 Tab/选中项/未读会串到新空间。
  // 仅处理「已有空间 → 另一空间」：首次登录（previous 为空）由 App.vue/LoginView 的 loadTabs 负责，
  // 这里不重复加载。
  watch(
    () => useLoginUserStore().activeSpaceUid,
    (spaceUid, previous) => {
      if (!previous || spaceUid === previous) return
      clear()
      void loadTabs()
    }
  )

  //TODO  导出了这么多，看起来就不合理啊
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
    unreadMenuItems,
    followedUnread,
    clearFollowedUnread,
    openFollowedUnread,
    jumpToNextUnread,
    setPanelFocused,
    onPanelClick,
    isWatchingThread,
    loadTabs,
    openThread,
    openSearch,
    openFiles,
    setSearchLocked,
    closeTab,
    closeAllTabs,
    hidePanel,
    openPanel,
    setPanelWidth,
    pendingFocusInput,
    requestFocusInput,
    requestActiveTabScroll,
    activeTabScrollRequest,
    consumeFocusInput,
    clear,
  }
})
