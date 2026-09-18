<template>
  <div ref="rootRef" class="topbar-search">
    <v-icon icon="mdi-magnify" size="18" class="topbar-search-icon" />
    <input
      ref="inputRef"
      v-model="keyword"
      type="text"
      class="topbar-search-input"
      placeholder="搜索"
      autocomplete="off"
      @focus="onFocus"
      @keydown="onKeydown"
    />
    <v-icon
      v-if="keyword"
      icon="mdi-close-circle"
      size="16"
      class="topbar-search-clear"
      @click="clearKeyword"
    />

    <!-- 下拉联想：absolute 定位在搜索框下方 -->
    <div
      v-if="showDropdown"
      ref="dropdownRef"
      class="topbar-search-dropdown"
    >
      <!-- 空关键词：显示搜索历史 -->
      <template v-if="isKeywordEmpty">
        <div class="dropdown-section-title">搜索历史</div>
        <div
          v-for="h in searchHistory"
          :key="h"
          class="dropdown-row"
          :class="{ active: isActiveHistory(h) }"
          @click="useHistory(h)"
        >
          <v-icon icon="mdi-history" size="18" class="dropdown-history-icon" />
          <span class="dropdown-history-text">{{ h }}</span>
        </div>
        <div
          v-if="searchHistory.length > 0"
          class="dropdown-history-clear"
          @click="clearHistory"
        >
          清除历史
        </div>
      </template>

      <!-- 非空关键词：联系人 + 消息 -->
      <template v-else>
        <!-- 联系人（本地即时过滤） -->
        <template v-if="contacts.length > 0">
          <div class="dropdown-section-title">联系人</div>
          <div
            v-for="c in contacts"
            :key="c.uid"
            class="dropdown-row"
            :class="{ active: isActiveContact(c) }"
            @click="openContact(c)"
          >
            <v-avatar
              size="34"
              :color="toolService.getAvatarColor(c.uid)"
              :text="(c.nickname || '?').substring(0, 1)"
              :image="resolveAvatarUrl(c.avatar)"
            />
            <div class="dropdown-main">
              <div class="dropdown-title-line">
                <span class="dropdown-conv">{{ c.type === UserEnum.GROUP ? '#' : '@' }}</span>
                <span
                  class="dropdown-title"
                  v-html="highlightKeyword(c.nickname || '', keyword)"
                />
              </div>
            </div>
            <span class="dropdown-contact-type">{{ c.type === UserEnum.GROUP ? '群组' : '好友' }}</span>
          </div>
        </template>

        <!-- 消息（后端搜索，防抖）：按“当前会话 / 其他会话”分组 -->
        <template v-if="loading">
          <div class="dropdown-section-title">消息</div>
          <div class="dropdown-hint">搜索消息中...</div>
        </template>
        <template v-else-if="messages.length > 0">
          <template
            v-for="group in messageGroups"
            :key="group.title"
          >
            <div class="dropdown-section-title">{{ group.title }}</div>
            <div
              v-for="m in group.items"
              :key="`${m.to?.type ?? '?'}-${m.id}`"
              class="dropdown-row"
              :class="{ active: isActiveMessage(m) }"
              @click="openMessage(m)"
            >
              <v-avatar
                size="34"
                :color="toolService.getAvatarColor(m.from?.uid ?? '')"
                :text="(m.from?.nickname || '?').substring(0, 1)"
                :image="resolveAvatarUrl(m.from?.avatar)"
              />
              <div class="dropdown-main">
                <div class="dropdown-title-line">
                  <span class="dropdown-title">{{ m.from?.nickname }}</span>
                  <span class="dropdown-conv">
                    {{ m.to?.type === UserEnum.GROUP ? '#' : '@' }}{{ m.to?.nickname || '' }}
                  </span>
                </div>
                <div
                  class="dropdown-snippet"
                  v-html="highlightKeyword(segmentToPlainText(m.content, m.searchText), keyword)"
                />
              </div>
              <div class="dropdown-time">{{ formatMessageTime(m.timestamp) }}</div>
            </div>
          </template>
        </template>
        <template v-else-if="contacts.length > 0">
          <!-- 有联系人命中但无消息命中 -->
          <div class="dropdown-section-title">消息</div>
          <div class="dropdown-hint">无匹配消息</div>
        </template>

        <!-- 完全无结果 -->
        <div v-else class="dropdown-hint">无匹配结果</div>
      </template>
    </div>
  </div>
</template>

<script lang="ts" setup>
  import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
  import { useRoute, useRouter } from 'vue-router'
  import { UserEnum } from '@/enums/userEnum'
  import messageService from '@/services/messageService'
  import userService from '@/services/userService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
  import type { Message } from '@/types/message'
  import type { User } from '@/types/user'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import { formatMessageTime } from '@/utils/chatTimeUtil'
  import { highlightKeyword, segmentToPlainText } from '@/utils/messageTextUtil'
  import toolService from '@/utils/toolUtil'

  // 输入时联想：少量预览；回车：打开右侧搜索面板展示全部结果
  const LIVE_LIMIT = 20

  const router = useRouter()
  const route = useRoute()
  const panelStore = useSecondaryPanelStore()
  const loginUserStore = useLoginUserStore()

  const rootRef = ref<HTMLElement>()
  const dropdownRef = ref<HTMLElement>()
  const inputRef = ref<HTMLInputElement>()

  const keyword = ref('')
  const messages = ref<Message[]>([])
  const loading = ref(false)
  const open = ref(false)

  // 联系人：登录后拉取一次，本地按昵称即时过滤（不防抖）
  const allContacts = ref<User[]>([])

  let searchTimer: ReturnType<typeof setTimeout> | null = null
  // 递增序号：丢弃过期请求结果，避免快速输入时旧关键词结果覆盖新结果
  let searchSeq = 0

  // ========== 搜索历史（最近搜索词，localStorage 持久化） ==========
  const SEARCH_HISTORY_KEY = 'hallo-search-history'
  const searchHistory = ref<string[]>([])
  const isKeywordEmpty = computed(() => keyword.value.trim() === '')

  const loadSearchHistory = () => {
    try {
      const raw = localStorage.getItem(SEARCH_HISTORY_KEY)
      searchHistory.value = raw ? (JSON.parse(raw) as string[]) : []
    } catch {
      searchHistory.value = []
    }
  }

  const addSearchHistory = (kw: string) => {
    const trimmed = kw.trim()
    if (!trimmed) return
    searchHistory.value = [trimmed, ...searchHistory.value.filter((h) => h !== trimmed)].slice(0, 10)
    localStorage.setItem(SEARCH_HISTORY_KEY, JSON.stringify(searchHistory.value))
  }

  const clearHistory = () => {
    searchHistory.value = []
    localStorage.removeItem(SEARCH_HISTORY_KEY)
  }

  const useHistory = (h: string) => {
    keyword.value = h
    focusSearchInput()
  }

  const focusSearchInput = () => {
    open.value = true
    nextTick(() => inputRef.value?.focus())
  }

  // 空关键词时若有历史记录也展示下拉（否则只有输入关键词才展开）
  const showDropdown = computed(
    () => open.value && (keyword.value.trim() !== '' || searchHistory.value.length > 0)
  )

  // 联系人结果：大小写不敏感的子串匹配
  const contacts = computed(() => {
    const kw = keyword.value.trim().toLowerCase()
    if (!kw) return []
    return allContacts.value.filter((c) => (c.nickname || '').toLowerCase().includes(kw))
  })

  // 消息结果分组：当前会话（路由 /chat/:type/:uid 正在打开的会话）优先，其余归“其他会话”
  const messageGroups = computed(() => {
    const type = route.params.type as string | undefined
    const uid = route.params.uid as string | undefined
    const current: Message[] = []
    const others: Message[] = []
    for (const m of messages.value) {
      if (type && uid && m.to?.type === type && m.to?.uid === uid) {
        current.push(m)
      } else {
        others.push(m)
      }
    }
    const groups: { title: string; items: Message[] }[] = []
    if (current.length) groups.push({ title: '当前会话', items: current })
    if (others.length) groups.push({ title: '其他会话', items: others })
    return groups
  })

  const loadContacts = async () => {
    try {
      const groups = await userService.getLoginUserGroups()
      allContacts.value = groups.flatMap((g) => g.users)
    } catch {
      allContacts.value = []
    }
  }

  const onFocus = () => {
    open.value = true
  }

  const close = () => {
    open.value = false
    activeIndex.value = -1
  }

  const clearKeyword = () => {
    keyword.value = ''
    messages.value = []
    open.value = false
  }

  const doSearch = async (limit: number) => {
    const kw = keyword.value.trim()
    if (!kw) {
      messages.value = []
      return
    }
    const seq = ++searchSeq
    loading.value = true
    try {
      const result = await messageService.searchMessages(kw, undefined, limit)
      if (seq === searchSeq) messages.value = result
    } catch {
      if (seq === searchSeq) messages.value = []
    } finally {
      if (seq === searchSeq) loading.value = false
    }
  }

  // 输入即联想（防抖 300ms，返回少量预览）
  watch(keyword, () => {
    const kw = keyword.value.trim()
    if (!kw) {
      messages.value = []
      loading.value = false
      return
    }
    open.value = true
    // 清掉旧关键词残留，并立即进入搜索中状态，避免防抖期间闪现旧结果
    messages.value = []
    loading.value = true
    if (searchTimer) clearTimeout(searchTimer)
    searchTimer = setTimeout(() => doSearch(LIVE_LIMIT), 300)
  })

  // 回车：关闭下拉联想，打开右侧搜索面板展示全部结果（并记入搜索历史）
  const onEnter = () => {
    const kw = keyword.value.trim()
    if (!kw) return
    addSearchHistory(kw)
    close()
    if (searchTimer) clearTimeout(searchTimer)
    panelStore.openSearch(kw)
  }

  /** 主会话搜索结果会通过 ?messageId= 定位；进入消息列后清理旧参数，避免刷新时再次闪烁 */
  const clearMessageTargetQuery = async () => {
    if (route.query.messageId === undefined && route.query.messageFocus === undefined) return
    const query = { ...route.query }
    delete query.messageId
    delete query.messageFocus
    await router.replace({ path: route.path, query })
  }

  const openMessage = async (m: Message) => {
    if (!m.to?.uid || !m.to?.type) return
    addSearchHistory(keyword.value.trim())
    clearKeyword()
    if (m.threadId) {
      await clearMessageTargetQuery()
      await panelStore.openThread(m, { focus: true, targetMessageId: m.id })
      return
    }
    router.push({
      path: `/chat/${m.to.type}/${m.to.uid}`,
      query: { messageId: m.id, messageFocus: String(Date.now()) },
    })
  }

  const openContact = (c: User) => {
    if (!c.uid || !c.type) return
    addSearchHistory(keyword.value.trim())
    clearKeyword()
    // 与联系人列表点击一致：缓存 User 对象，ChatView 免去多余 getUser 调用
    loginUserStore.setCurrentChatUser(c)
    router.push({ path: `/chat/${c.type}/${c.uid}` })
  }

  // ========== 键盘导航（↑/↓ 选中、Enter 打开、Esc 关闭） ==========
  type DropdownItem =
    | { kind: 'history'; keyword: string }
    | { kind: 'contact'; user: User }
    | { kind: 'message'; message: Message }

  // 可选中项顺序：空关键词 → 历史；非空 → 联系人（先）+ 消息分组（后）
  const selectableItems = computed<DropdownItem[]>(() => {
    const items: DropdownItem[] = []
    if (isKeywordEmpty.value) {
      for (const h of searchHistory.value) items.push({ kind: 'history', keyword: h })
      return items
    }
    for (const c of contacts.value) items.push({ kind: 'contact', user: c })
    for (const g of messageGroups.value) {
      for (const m of g.items) items.push({ kind: 'message', message: m })
    }
    return items
  })

  const activeIndex = ref(-1)
  const activeItem = computed(() => selectableItems.value[activeIndex.value] ?? null)

  const isActiveHistory = (kw: string) => {
    const item = activeItem.value
    return item?.kind === 'history' && item.keyword === kw
  }
  const isActiveContact = (c: User) => {
    const item = activeItem.value
    return item?.kind === 'contact' && item.user === c
  }
  const isActiveMessage = (m: Message) => {
    const item = activeItem.value
    return item?.kind === 'message' && item.message === m
  }

  // 结果集变化时清空选中，避免下标越界/错位
  watch(selectableItems, () => {
    activeIndex.value = -1
  })

  const scrollActiveIntoView = async () => {
    await nextTick()
    dropdownRef.value
      ?.querySelector<HTMLElement>('.dropdown-row.active')
      ?.scrollIntoView({ block: 'nearest' })
  }

  const moveSelection = (delta: number) => {
    const n = selectableItems.value.length
    if (n === 0) {
      activeIndex.value = -1
      return
    }
    if (activeIndex.value < 0) {
      activeIndex.value = delta > 0 ? 0 : n - 1
    } else {
      activeIndex.value = (activeIndex.value + delta + n) % n
    }
    scrollActiveIntoView()
  }

  const activateItem = (item: DropdownItem) => {
    if (item.kind === 'history') useHistory(item.keyword)
    else if (item.kind === 'contact') openContact(item.user)
    else openMessage(item.message)
  }

  const onKeydown = (e: KeyboardEvent) => {
    if (e.key === 'Escape') {
      close()
      return
    }
    if (e.key === 'ArrowDown') {
      e.preventDefault()
      moveSelection(1)
      return
    }
    if (e.key === 'ArrowUp') {
      e.preventDefault()
      moveSelection(-1)
      return
    }
    if (e.key === 'Enter') {
      const item = selectableItems.value[activeIndex.value]
      if (item) {
        e.preventDefault()
        activateItem(item)
      } else {
        onEnter()
      }
    }
  }

  const onDocMouseDown = (e: MouseEvent) => {
    const target = e.target as Node | null
    if (!target) return
    if (rootRef.value?.contains(target) || dropdownRef.value?.contains(target)) return
    close()
  }

  const onGlobalKeydown = (e: KeyboardEvent) => {
    if (!(e.ctrlKey || e.metaKey) || e.altKey || e.shiftKey || e.key.toLowerCase() !== 'f') {
      return
    }
    e.preventDefault()
    focusSearchInput()
  }

  onMounted(() => {
    loadContacts()
    loadSearchHistory()
    document.addEventListener('mousedown', onDocMouseDown)
    window.addEventListener('refresh-contacts', loadContacts)
    window.addEventListener('keydown', onGlobalKeydown, true)
  })

  onUnmounted(() => {
    document.removeEventListener('mousedown', onDocMouseDown)
    window.removeEventListener('refresh-contacts', loadContacts)
    window.removeEventListener('keydown', onGlobalKeydown, true)
    if (searchTimer) clearTimeout(searchTimer)
  })
</script>

<style lang="less" scoped>
  // ---- 中间：全局搜索框（仅布局；flex 伸缩，窗口变窄时优先压缩自身，不与两侧重叠） ----
  .topbar-search {
    position: relative;
    flex: 0 1 auto;
    display: flex;
    align-items: center;
    gap: 6px;
    width: 38%;
    max-width: 420px;
    min-width: 120px;
    height: 32px;
    padding: 0 12px;
    background: rgba(var(--v-theme-surface), 0.85);
    border: 1px solid rgba(var(--v-theme-primary), 0.12);
    border-radius: 16px;
    box-sizing: border-box;
    transition:
      background-color 0.15s,
      border-color 0.15s,
      box-shadow 0.15s;

    &:focus-within {
      background: rgb(var(--v-theme-surface));
      border-color: rgb(var(--v-theme-primary));
      box-shadow: 0 0 0 3px rgba(var(--v-theme-primary), 0.15);
    }
  }

  .topbar-search-icon {
    flex-shrink: 0;
    color: rgba(var(--v-theme-on-surface), 0.45);
  }

  .topbar-search-input {
    flex: 1;
    min-width: 0;
    border: none;
    outline: none;
    background: transparent;
    color: rgba(var(--v-theme-on-surface), 0.85);
    font-size: 14px;
    line-height: 32px;
    font-family: inherit;
    padding: 0;
    margin: 0;

    &::placeholder {
      color: rgba(var(--v-theme-on-surface), 0.4);
      opacity: 1;
    }
  }

  .topbar-search-clear {
    flex-shrink: 0;
    cursor: pointer;
    color: rgba(var(--v-theme-on-surface), 0.45);
    transition: color 0.15s;

    &:hover {
      color: rgba(var(--v-theme-on-surface), 0.75);
    }
  }

  // 黑色主题色（浅色模式）下，顶栏把 --v-theme-on-surface 反白成白字，
  // 但胶囊/下拉背景都是浅色（白色）surface，需把搜索框内部文字变量恢复为深色，避免白字落在白底上看不见
  // （胶囊保持默认白色，与其他输入框一致；黑天模式下胶囊/下拉为深色，白字正常，故用 :not(.theme-dark) 排除）
  html.theme-black:not(.theme-dark) .topbar-search {
    --v-theme-on-surface: 33, 33, 33;
  }

  // ---- 下拉联想结果 ----
  .topbar-search-dropdown {
    position: absolute;
    top: calc(100% + 6px);
    left: 0;
    right: 0;
    z-index: 1000;
    max-height: 420px;
    overflow-y: auto;
    background: rgb(var(--v-theme-surface));
    border: 1px solid rgba(var(--v-theme-on-surface), 0.12);
    border-radius: 12px;
    box-shadow: 0 8px 24px rgba(0, 0, 0, 0.18);
    padding: 6px;
    box-sizing: border-box;
  }

  .dropdown-hint {
    padding: 12px 8px;
    font-size: 14px;
    color: rgba(var(--v-theme-on-surface), 0.5);
    text-align: center;
  }

  .dropdown-section-title {
    padding: 8px 10px 4px;
    font-size: 11px;
    font-weight: 600;
    letter-spacing: 0.5px;
    color: rgba(var(--v-theme-on-surface), 0.45);
    user-select: none;
  }

  .dropdown-contact-type {
    flex-shrink: 0;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.45);
  }

  .dropdown-row {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 8px 10px;
    border-radius: 8px;
    cursor: pointer;

    &:hover {
      background: rgba(var(--v-theme-on-surface), 0.06);
    }

    // 键盘导航选中态（比 hover 更重一点）
    &.active {
      background: rgba(var(--v-theme-on-surface), 0.1);
    }
  }

  .dropdown-history-icon {
    flex-shrink: 0;
    color: rgba(var(--v-theme-on-surface), 0.45);
  }

  .dropdown-history-text {
    flex: 1;
    min-width: 0;
    font-size: 14px;
    color: rgba(var(--v-theme-on-surface), 0.85);
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .dropdown-history-clear {
    padding: 8px 10px;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.45);
    text-align: center;
    cursor: pointer;
    user-select: none;

    &:hover {
      color: rgba(var(--v-theme-on-surface), 0.75);
    }
  }

  .dropdown-main {
    flex: 1 1 auto;
    min-width: 0;
  }

  .dropdown-title-line {
    display: flex;
    align-items: baseline;
    gap: 8px;
  }

  .dropdown-title {
    font-size: 14px;
    font-weight: 500;
    color: rgba(var(--v-theme-on-surface), 0.9);
  }

  .dropdown-conv {
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.5);
  }

  .dropdown-snippet {
    font-size: 13px;
    color: rgba(var(--v-theme-on-surface), 0.75);
    line-height: 1.5;
    word-break: break-word;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .dropdown-snippet :deep(mark),
  .dropdown-title :deep(mark) {
    background: rgba(var(--v-theme-primary), 0.22);
    color: rgb(var(--v-theme-primary));
    border-radius: 2px;
    padding: 0 1px;
  }

  // 黑色主题色下 primary=黑，高亮文字也变黑（黑天模式黑字黑底不可见），改用固定强调蓝与正文区分
  html.theme-black .dropdown-snippet :deep(mark),
  html.theme-black .dropdown-title :deep(mark) {
    background: rgba(64, 150, 255, 0.18);
    color: #4096ff;
  }
  html.theme-black.theme-dark .dropdown-snippet :deep(mark),
  html.theme-black.theme-dark .dropdown-title :deep(mark) {
    background: rgba(100, 181, 246, 0.3);
    color: #64b5f6;
  }

  .dropdown-time {
    flex-shrink: 0;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.45);
  }
</style>
