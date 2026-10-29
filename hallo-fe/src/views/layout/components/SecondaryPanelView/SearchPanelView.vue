<template>
  <!-- 单根节点包裹：父组件 v-show 作用于多根组件（Fragment）时不生效，单根后 v-show 才能正确隐藏非激活 Tab -->
  <div class="h-100 search-panel-root">
    <v-card
      flat
      class="d-flex flex-column h-100 search-panel">
      <!-- 头部：搜索词 + 结果条数 + 锁定开关 -->
      <v-card-title class="pa-2 flex-grow-0 min-w-0 d-flex align-center">
        <div class="search-summary text-truncate">
          搜索「{{ keyword }}」 · {{ results.length }} 条结果
        </div>
        <SearchTimeRangeDialog
          :initial-start-time="appliedStartTime"
          :initial-end-time="appliedEndTime"
          @apply="applyDateRange"
        />
        <v-icon
          :icon="locked ? 'mdi-lock' : 'mdi-lock-open-outline'"
          size="16"
          class="search-lock"
          :class="{ 'search-lock--on': locked }"
          :title="locked ? '已锁定：再次搜索将新开结果页' : '未锁定：再次搜索覆盖本页（点击锁定）'"
          @click="toggleLock"
        />
      </v-card-title>
      <v-divider></v-divider>
      <!-- 结果列表：点击跳转到对应聊天记录 -->
      <v-card-text class="pa-0 overflow-y-auto flex-1-1-0 h-scrollbar">
        <div
          v-if="loading"
          class="search-hint">搜索中...</div>
        <div
          v-else-if="results.length === 0"
          class="search-hint">无匹配消息</div>
        <template v-else>
          <div
            v-for="group in messageGroups"
            :key="group.key"
            class="search-group"
          >
            <div
              class="search-group-header"
              @click="toggleGroup(group.key)"
            >
              <v-icon
                :icon="collapsed[group.key] ? 'mdi-chevron-right' : 'mdi-chevron-down'"
                size="16" />
              <span>{{ group.title }}</span>
              <span class="search-group-count">{{ group.items.length }}</span>
            </div>
            <template v-if="!collapsed[group.key]">
              <div
                v-for="m in group.items"
                :key="`${m.to?.type ?? '?'}-${m.id}`"
                class="search-row"
                @click="openMessage(m)"
              >
                <Avatar size="34" :text="m.from?.nickname" :avatar="m.from?.avatar" />
                <div class="search-main">
                  <div class="search-title-line">
                    <span class="search-sender">{{ m.from?.nickname }}</span>
                    <span class="search-conv">
                      {{ m.to?.type === UserEnum.GROUP ? '#' : '@' }}{{ m.to?.nickname || '' }}
                    </span>
                  </div>
                  <div
                    class="search-snippet"
                    v-html="highlightKeyword(segmentToPlainText(m.content, m.searchText), keyword)" />
                </div>
                <div class="search-time">{{ formatMessageTime(m.timestamp) }}</div>
              </div>
            </template>
          </div>
        </template>
      </v-card-text>
    </v-card>
  </div>
</template>

<script lang="ts" setup>
  import { computed, ref, watch } from 'vue'
  import { useRoute, useRouter } from 'vue-router'
  import { UserEnum } from '@/enums/userEnum'
  import messageService from '@/services/messageService'
  import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
  import type { PanelTab } from '@/stores/secondaryPanelStore'
  import type { Message } from '@/types/message'
  import Avatar from '@/components/Avatar.vue'
  import SearchTimeRangeDialog from './SearchTimeRangeDialog.vue'
  import { formatMessageTime } from '@/utils/chatTimeUtil'
  import { highlightKeyword, segmentToPlainText } from '@/utils/messageTextUtil'

  // 全部结果上限（与后端 search 的 limit 上限一致）
  const ALL_LIMIT = 100

  const props = defineProps<{ tab: PanelTab }>()
  const router = useRouter()
  const route = useRoute()
  const secondaryPanelStore = useSecondaryPanelStore()

  const keyword = computed(() => props.tab.searchKeyword ?? '')
  const results = ref<Message[]>([])
  const loading = ref(false)
  const appliedStartTime = ref<string>()
  const appliedEndTime = ref<string>()
  let searchSeq = 0

  const applyDateRange = (startTime?: string, endTime?: string) => {
    appliedStartTime.value = startTime
    appliedEndTime.value = endTime
    void doSearch()
  }

  // 锁定态：锁定后该 Tab 结果保留，后续新搜索会另开结果 Tab 而非覆盖本 Tab
  const locked = computed(() => props.tab.locked === true)
  const toggleLock = () => {
    secondaryPanelStore.setSearchLocked(props.tab.key, !locked.value)
  }

  // 分组：当前会话（路由 /chat/:type/:uid 正在打开的会话）优先，其余归“其他会话”
  const messageGroups = computed(() => {
    const type = route.params.type as string | undefined
    const uid = route.params.uid as string | undefined
    const current: Message[] = []
    const others: Message[] = []
    for (const m of results.value) {
      if (type && uid && m.to?.type === type && m.to?.uid === uid) {
        current.push(m)
      } else {
        others.push(m)
      }
    }
    const groups: { key: string; title: string; items: Message[] }[] = []
    if (current.length) groups.push({ key: 'current', title: '当前会话', items: current })
    if (others.length) groups.push({ key: 'other', title: '其他会话', items: others })
    return groups
  })

  // 分组折叠状态（缺省全部展开）
  const collapsed = ref<Record<string, boolean>>({})
  const toggleGroup = (key: string) => {
    collapsed.value[key] = !collapsed.value[key]
  }

  const doSearch = async () => {
    const kw = keyword.value.trim()
    const seq = ++searchSeq
    collapsed.value = {} // 新一次搜索重置折叠状态
    if (!kw) {
      results.value = []
      loading.value = false
      return
    }
    loading.value = true
    try {
      const result = await messageService.searchMessages({
        keyword: kw,
        limit: ALL_LIMIT,
        startTime: appliedStartTime.value,
        endTime: appliedEndTime.value,
      })
      if (seq === searchSeq) results.value = result
    } catch {
      if (seq === searchSeq) results.value = []
    } finally {
      if (seq === searchSeq) loading.value = false
    }
  }

  // 初次挂载（新建搜索 Tab）、关键词变化、以及同关键词再次回车（refreshToken 自增）都重新拉取
  watch(
    () => [keyword.value, props.tab.searchRefreshToken] as const,
    doSearch,
    { immediate: true }
  )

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
    // 回复命中：打开对应消息列并定位该回复；根消息命中：继续用主会话上下文定位。
    if (m.threadId) {
      await clearMessageTargetQuery()
      await secondaryPanelStore.openThread(m, { focus: true, targetMessageId: m.id })
      return
    }
    router.push({
      path: `/chat/${m.to.type}/${m.to.uid}`,
      query: { messageId: m.id, messageFocus: String(Date.now()) },
    })
  }
</script>

<style scoped>
  .search-summary {
    flex: 1 1 auto;
    min-width: 0;
    font-size: 13px;
    color: rgba(var(--v-theme-on-surface), 0.75);
  }

  .search-lock {
    flex-shrink: 0;
    margin-left: 6px;
    cursor: pointer;
    color: rgba(var(--v-theme-on-surface), 0.4);
    transition: color 0.15s;
  }

  .search-lock:hover {
    color: rgba(var(--v-theme-on-surface), 0.75);
  }

  .search-lock--on {
    color: rgb(var(--v-theme-primary));
  }

  .search-lock--on:hover {
    color: rgb(var(--v-theme-primary));
  }

  .search-hint {
    padding: 24px 8px;
    font-size: 14px;
    color: rgba(var(--v-theme-on-surface), 0.5);
    text-align: center;
  }

  .search-group-header {
    display: flex;
    align-items: center;
    gap: 6px;
    padding: 8px 12px 4px;
    font-size: 12px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.6);
    cursor: pointer;
    user-select: none;
    /* 分组头吸顶：滚动时标题停留在该组顶部，背景遮住下方滚过的行 */
    position: sticky;
    top: 0;
    z-index: 1;
    background: rgb(var(--v-theme-surface));
  }

  .search-group-header:hover {
    color: rgba(var(--v-theme-on-surface), 0.85);
  }

  .search-group-count {
    margin-left: auto;
    font-size: 11px;
    font-weight: 400;
    color: rgba(var(--v-theme-on-surface), 0.4);
  }

  .search-row {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 8px 12px;
    cursor: pointer;
    user-select: none;
  }

  .search-row:hover {
    background: rgba(var(--v-theme-on-surface), 0.06);
  }

  .search-main {
    flex: 1 1 auto;
    min-width: 0;
  }

  .search-title-line {
    display: flex;
    align-items: baseline;
    gap: 8px;
  }

  .search-sender {
    font-size: 14px;
    font-weight: 500;
    color: rgba(var(--v-theme-on-surface), 0.9);
  }

  .search-conv {
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.5);
  }

  .search-snippet {
    font-size: 13px;
    color: rgba(var(--v-theme-on-surface), 0.75);
    line-height: 1.5;
    word-break: break-word;
  }

  .search-snippet :deep(mark) {
    background: rgba(var(--v-theme-primary), 0.22);
    color: rgb(var(--v-theme-primary));
    border-radius: 2px;
    padding: 0 1px;
  }

  /* 黑色主题色下 primary=黑，高亮文字也变黑（黑天模式黑字黑底不可见），改用固定强调蓝与正文区分 */
  html.theme-black .search-snippet :deep(mark) {
    background: rgba(64, 150, 255, 0.18);
    color: #4096ff;
  }
  html.theme-black.theme-dark .search-snippet :deep(mark) {
    background: rgba(100, 181, 246, 0.3);
    color: #64b5f6;
  }

  .search-time {
    flex-shrink: 0;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.45);
  }
</style>
