<template>
  <v-card-text
    ref="containerRef"
    class="pa-0 overflow-y-auto flex-1-1-0 h-scrollbar"
    @scroll="handleScroll"
    @wheel.passive="cancelInitialBottomPin"
    @touchstart.passive="cancelInitialBottomPin"
    @pointerdown="cancelInitialBottomPin"
  >
    <div ref="contentRef">
      <!-- 顶部状态提示：始终占位，避免出现/消失时页面抖动 -->
      <div class="d-flex justify-center align-center" style="min-height: 36px">
        <span v-show="paging.isLoadingOlder" class="loading-indicator-text">消息加载中...</span>
        <span v-show="showDoneText" class="loading-indicator-text">
          {{ paging.topDoneText }}
        </span>
      </div>
      <v-list class="pa-0">
        <!-- 置顶根消息（消息列面板）：hasMoreOlder 翻尽后才展示在回复上方；chat 恒 null 则不渲染 -->
        <v-list-item
          v-if="paging.rootMessage && !paging.hasMoreOlder"
          :data-message-id="paging.rootMessage.id"
          class="pl-2 pr-2 pt-2 pb-1"
        >
          <MessageItem
            :message="paging.rootMessage"
            :is-group="feed.isGroup"
            :member-name-map="feed.memberNameMap"
            :show-thread-info="paging.showThreadInfo"
            @re-edit="messageActions.reEditMessage"
            @lightbox="messageActions.openLightboxBySegment"
            @announcement-click="messageActions.handleAnnouncementClick"
            @checkin-detail="messageActions.handleCheckinDetail"
            @jump-to-message="messageActions.jumpToMessage"
            @toggle-reaction="handleToggleReaction"
            @open-reaction-picker="openReactionPicker"
            @open-context-menu="openContextMenu"
            @image-loaded="handleImageLoaded"
          />
          <v-divider class="my-2"></v-divider>
        </v-list-item>
        <template v-for="item in feed.items" :key="item.key">
          <!-- 时间分割线 -->
          <div
            v-if="item.type === 'time-separator'"
            class="d-flex align-center justify-center py-2"
          >
            <span class="date-separator-text">{{ item.time }}</span>
          </div>
          <!-- 消息项 -->
          <v-list-item
            v-else
            :data-message-id="item.message.id"
            class="pl-2 pr-2"
            :class="getNoticeContent(item.message) ? 'notice-list-item py-0' : 'pt-1 pb-1'"
          >
            <!-- 系统通知 -->
            <div v-if="getNoticeContent(item.message)" class="d-flex justify-center py-1">
              <span class="notice-text">{{ getNoticeContent(item.message) }}</span>
            </div>
            <MessageItem
              v-else
              :message="item.message"
              :is-group="feed.isGroup"
              :member-name-map="feed.memberNameMap"
              :show-thread-info="paging.showThreadInfo"
              @re-edit="messageActions.reEditMessage"
              @lightbox="messageActions.openLightboxBySegment"
              @announcement-click="messageActions.handleAnnouncementClick"
              @checkin-detail="messageActions.handleCheckinDetail"
              @jump-to-message="messageActions.jumpToMessage"
              @toggle-reaction="handleToggleReaction"
              @open-reaction-picker="openReactionPicker"
              @open-context-menu="openContextMenu"
              @image-loaded="handleImageLoaded"
            />
          </v-list-item>
        </template>
      </v-list>
    </div>
    <!-- 加载更新消息的指示器（消息列搜索定位后可能继续向最新方向加载） -->
    <div v-if="paging.enableNewer && paging.isLoadingNewer" class="d-flex justify-center py-4">
      <span class="loading-indicator-text">消息加载中...</span>
    </div>
    <!-- 共享表情选择器：整条列表只挂一个实例，由各消息的表情添加按钮触发打开 -->
    <MessageReactionPicker
      ref="reactionPickerRef"
      :reactions="feed.reactions"
      @toggle-reaction="handleToggleReaction"
    />
    <!-- 共享右键菜单：整条列表只挂一个实例，由各消息气泡 @contextmenu 触发打开 -->
    <MessageContextMenu
      ref="contextMenuRef"
      @reply="messageActions.handleItemReply"
      @quote="messageActions.handleItemQuote"
      @forward="messageActions.handleForward"
      @recall="messageActions.recallMessage"
    />
    <!-- 回到底部浮层：向上翻看历史时来了新消息，点一下回到最新 -->
    <div
      v-show="newMessageCount > 0"
      class="jump-to-bottom"
      role="button"
      @click="handleJumpToBottom"
    >
      <v-icon icon="mdi-arrow-down" size="14" />
      <span>{{ newMessageCount }} 条新消息</span>
    </div>
  </v-card-text>
</template>
<script lang="ts" setup>
  import { MessageSegmentType } from '@/enums/messageEnum'
  import type { Message } from '@/types/message'
  import MessageItem from '@/views/chat/components/message/MessageList/MessageItem.vue'
  import MessageContextMenu from '@/views/chat/components/message/MessageList/MessageItem/MessageContextMenu.vue'
  import MessageReactionPicker from '@/views/chat/components/message/MessageList/MessageItem/MessageReactionPicker.vue'
  import type { MessageActions, MessageFeed, MessagePaging } from '@/views/chat/types/session'
  import type { DisplayItem } from '@/views/chat/composables/message/useMessageDisplay'
  import '@styles/common.less'
  import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
  import type { VCardText } from 'vuetify/components'

  const props = defineProps<{
    /** feed：消息流渲染数据（列表项 + 群聊上下文） */
    feed: MessageFeed
    /** paging：分页/滚动状态 + 置顶根消息 + 向两个方向加载动作 */
    paging: MessagePaging
    /** messageActions：单条消息的可用性判定与操作回调 */
    messageActions: MessageActions
  }>()

  /** 顶部「到底了」文案显示条件：无更早消息 ∧ 不在加载中 ∧（消息列免门控 ∨ 主面板翻页触发过） */
  const showDoneText = computed(
    () =>
      !props.paging.hasMoreOlder &&
      !props.paging.isLoadingOlder &&
      (props.paging.doneImmediate || props.paging.hasTriedLoadOlder)
  )

  // 共享表情选择器（单实例）：各消息气泡的表情添加按钮在此统一打开/切换
  const reactionPickerRef = ref<InstanceType<typeof MessageReactionPicker> | null>(null)
  const openReactionPicker = (message: Message, anchorEl: HTMLElement) => {
    reactionPickerRef.value?.open(message, anchorEl)
  }

  // 切换表情反应：加完表情后徽标行会追加在气泡下方使内容增高，
  // 若该条消息在当前可视区内已完全或部分被遮挡，则把它滚动到可视区内，使徽标露出来
  const handleToggleReaction = async (message: Message, reaction: string) => {
    await props.messageActions.toggleReaction(message, reaction)
    scrollMessageIntoViewIfNeeded(message)
  }

  // 共享右键菜单（单实例）：各气泡 @contextmenu 在此统一打开，撤回可用性就地计算
  const contextMenuRef = ref<InstanceType<typeof MessageContextMenu> | null>(null)
  const openContextMenu = (message: Message, event: MouseEvent) => {
    contextMenuRef.value?.open(message, event, props.messageActions.canRecall(message))
  }

  // 是否为系统通知消息（是则返回居中展示文案，否则返回空串）
  const getNoticeContent = (message: Message): string => {
    const seg = (message.content ?? []).find((s) => s.type === MessageSegmentType.NOTICE) as
      | { content?: string }
      | undefined
    return seg?.content || ''
  }

  // 滚动区域
  const containerRef = ref<VCardText>()
  const contentRef = ref<HTMLElement>()
  const getScrollContainer = (): HTMLDivElement | undefined =>
    containerRef.value?.$el as HTMLDivElement | undefined

  const SCROLL_THRESHOLD = 50 // 距离边缘的阈值（px）
  let scrollTimer: ReturnType<typeof setTimeout> | null = null
  let highlightTimer: ReturnType<typeof setTimeout> | null = null
  let highlightedEl: HTMLElement | null = null
  const nearBottom = ref(true)
  // 「回到底部」浮层：向上翻看历史期间新到达的消息条数（用户回到底部后归零）
  const newMessageCount = ref(0)

  const handleScroll = () => {
    // 同步更新底部状态：防抖窗口（350ms）内保持最新值，
    // 避免图片加载触发滚动判断时误以为用户仍在底部
    const container = getScrollContainer()
    if (container) {
      nearBottom.value =
        container.scrollTop + container.clientHeight >= container.scrollHeight - SCROLL_THRESHOLD
      if (nearBottom.value) newMessageCount.value = 0
      captureScroll()
    }
    if (scrollTimer) return
    scrollTimer = setTimeout(() => {
      scrollTimer = null
      const container = getScrollContainer()
      if (!container) return
      // 滚动到顶部附近 → 加载更早的消息
      if (container.scrollTop <= SCROLL_THRESHOLD) {
        props.paging.loadOlderMessages()
      }
      // 滚动到底部附近 → 加载更新的消息（消息列也会在搜索定位后启用）
      if (props.paging.enableNewer && nearBottom.value) {
        props.paging.loadNewerMessages()
      }
    }, 350) // 350ms 防抖
  }

  // 滚动到底部（同步置贴底标记；父级在发送/加载后调用）
  const scrollToBottom = (animate: boolean = true) => {
    nearBottom.value = true
    newMessageCount.value = 0
    nextTick(() => {
      const scrollContainer = getScrollContainer()
      if (scrollContainer) {
        scrollContainer.scrollTo({
          top: scrollContainer.scrollHeight,
          behavior: animate ? 'smooth' : 'auto',
        })
      }
    })
  }

  /** 是否位于底部附近（父级在追加/更新消息后判断是否补滚） */
  const isNearBottom = () => nearBottom.value

  const clearMessageHighlight = () => {
    if (highlightTimer) {
      clearTimeout(highlightTimer)
      highlightTimer = null
    }
    highlightedEl?.classList.remove('highlight-flash')
    highlightedEl = null
  }

  /** 搜索结果跳转：滚动到指定消息并临时高亮闪烁 */
  const scrollToMessage = (messageId: number) => {
    // 目标定位优先于“首开持续贴底”：否则目标上下文渲染后的高度变化会再次把列表拉到底部
    cancelInitialBottomPin()
    nextTick(() => {
      const container = getScrollContainer()
      if (!container) return
      const el = container.querySelector(`[data-message-id="${messageId}"]`) as HTMLElement | null
      if (!el) return
      // 跳转后不再视为贴底，避免后续图片加载/容器变化把用户拽回底部
      nearBottom.value = false
      el.scrollIntoView({ block: 'center' })
      clearMessageHighlight()
      // 移除类后强制回流，确保连续定位同一消息也能重新播放闪烁动画
      void el.offsetWidth
      el.classList.add('highlight-flash')
      highlightedEl = el
      highlightTimer = setTimeout(() => {
        el.classList.remove('highlight-flash')
        if (highlightedEl === el) highlightedEl = null
        highlightTimer = null
      }, 2000)
    })
  }

  /** 列表中最后一条消息的 key（跳过时间分割线等非消息项） */
  const lastMessageKey = (items: readonly DisplayItem[]): string | null => {
    for (let i = items.length - 1; i >= 0; i--) {
      if (items[i].type === 'message') return items[i].key
    }
    return null
  }

  /** 点击浮层回到最新消息（scrollToBottom 内部已同步置贴底标记并清零计数） */
  const handleJumpToBottom = () => {
    scrollToBottom()
  }

  // 监听消息流尾部变化：仅「尾部追加」且用户不在底部时累加「新消息」计数；
  // 全量替换（切换会话）或尾部移除（AI 流结束移除临时气泡）时归零，避免误提示。
  // 注意 watch 为异步触发，回调读取的是同步流程结束后的 nearBottom，天然排除了
  // 「自己发送/切会话」这类随后立刻 scrollToBottom 的路径。
  watch(
    () => props.feed.items,
    (items, prevItems) => {
      const tail = lastMessageKey(items)
      if (!tail) {
        newMessageCount.value = 0
        return
      }
      const prevTail = prevItems ? lastMessageKey(prevItems) : null
      // 尾部未变：加载更早历史（头部 prepend）或原地更新，不产生「新消息」提示
      if (tail === prevTail) return
      // 尾部变化但旧尾部仍在列表内 → 尾部追加；否则是整表替换 / 移除，归零
      const isTailAppend = prevTail != null && items.some((item) => item.key === prevTail)
      if (!isTailAppend) {
        newMessageCount.value = 0
        return
      }
      // 用户不在底部时新消息不再自动贴底，累加提示；在底部时父级会自动滚动到底
      if (!nearBottom.value) {
        newMessageCount.value += 1
      }
    }
  )

  /** 加载更早消息前保存滚动位置，返回恢复函数（父级在头部插入数据后调用） */
  const preserveScrollOnPrepend = (): (() => void) => {
    const container = getScrollContainer()
    const prevScrollHeight = container?.scrollHeight || 0
    return () => {
      nextTick(() => {
        const el = getScrollContainer()
        if (el) el.scrollTop = el.scrollHeight - prevScrollHeight
      })
    }
  }

  /** 保留非激活 Tab 切换前的滚动位置；切回时恢复 */
  let preservedScrollTop = 0
  let preservedNearBottom = true

  const captureScroll = () => {
    const container = getScrollContainer()
    if (!container) return
    preservedScrollTop = container.scrollTop
    preservedNearBottom = nearBottom.value
  }

  const restoreScroll = () => {
    nextTick(() => {
      const container = getScrollContainer()
      if (!container) return
      if (preservedNearBottom) {
        scrollToBottom(false)
        return
      }
      container.scrollTop = preservedScrollTop
      nearBottom.value =
        container.scrollTop + container.clientHeight >= container.scrollHeight - SCROLL_THRESHOLD
    })
  }

  /** 首次打开时，消息流先渲染，图片/字体/后续布局仍可能改变高度；持续贴底直到用户主动滚动 */
  let initialBottomPinObserver: ResizeObserver | null = null

  const cancelInitialBottomPin = () => {
    if (!initialBottomPinObserver) return
    initialBottomPinObserver.disconnect()
    initialBottomPinObserver = null
  }

  const startInitialBottomPin = () => {
    if (initialBottomPinObserver) return
    nextTick(() => {
      const content = contentRef.value
      if (!content) return
      initialBottomPinObserver = new ResizeObserver(() => {
        if (!initialBottomPinObserver) return
        scrollToBottom(false)
      })
      initialBottomPinObserver.observe(content)
      scrollToBottom(false)
    })
  }

  // 图片布局变化（加载完成/加载失败切换占位）后：仅当用户位于底部附近时才滚动到底部。
  // 否则向上翻看历史消息时，新加载的旧消息里的图片会触发滚动，把用户拽回底部最新消息。
  const handleImageLoaded = () => {
    if (!nearBottom.value) return
    scrollToBottom(false)
  }

  // 为被点赞的消息补足可见性：若消息或其 meta 行（点赞徽标）未完全在可视区内，则最小限度滚动
  const scrollMessageIntoViewIfNeeded = (message: Message) => {
    nextTick(() => {
      const container = getScrollContainer()
      if (!container) return
      const el = container.querySelector(`[data-message-id="${message.id}"]`) as HTMLElement | null
      if (!el) return
      const itemRect = el.getBoundingClientRect()
      const containerRect = container.getBoundingClientRect()
      const isFullyVisible =
        itemRect.top >= containerRect.top && itemRect.bottom <= containerRect.bottom
      if (isFullyVisible) return
      // 若底部超出，优先把底部对齐到容器底部（保留上方上下文）；若顶部超出，直接滚动到顶部对齐
      if (itemRect.bottom > containerRect.bottom) {
        container.scrollTo({
          top: container.scrollTop + (itemRect.bottom - containerRect.bottom),
          behavior: 'auto',
        })
      } else if (itemRect.top < containerRect.top) {
        container.scrollTo({
          top: container.scrollTop - (containerRect.top - itemRect.top),
          behavior: 'auto',
        })
      }
    })
  }

  // 置顶根消息插入（消息列）：hasMoreOlder 翻尽 / 根消息就绪后首次出现时，记录插入前容器高度，
  // 渲染后按视口位置恢复——贴底则维持底部；翻到顶则按高度差补回，内容不跳动
  let rootInsertPrevHeight = 0
  watch(
    () => props.paging.rootMessage != null && !props.paging.hasMoreOlder,
    (visible, wasVisible) => {
      if (!visible || wasVisible) return
      rootInsertPrevHeight = getScrollContainer()?.scrollHeight || 0
      nextTick(() => {
        const el = getScrollContainer()
        if (!el) return
        el.scrollTop = nearBottom.value ? el.scrollHeight : el.scrollHeight - rootInsertPrevHeight
      })
    }
  )

  // 监听消息容器高度变化（输入框增高时容器缩小，保持在底部）
  let resizeObserver: ResizeObserver | null = null
  onMounted(() => {
    nextTick(() => {
      const container = getScrollContainer()
      if (container) {
        resizeObserver = new ResizeObserver(() => {
          if (nearBottom.value) {
            scrollToBottom(false)
          }
        })
        resizeObserver.observe(container)
      }
    })
  })
  onUnmounted(() => {
    // 清理防抖定时器
    if (scrollTimer) {
      clearTimeout(scrollTimer)
      scrollTimer = null
    }
    clearMessageHighlight()
    // 清理 ResizeObserver
    if (resizeObserver) {
      resizeObserver.disconnect()
      resizeObserver = null
    }
    cancelInitialBottomPin()
  })

  defineExpose({
    scrollToBottom,
    isNearBottom,
    preserveScrollOnPrepend,
    scrollToMessage,
    captureScroll,
    restoreScroll,
    startInitialBottomPin,
    cancelInitialBottomPin,
  })
</script>
<style scoped>
  .date-separator-text {
    font-size: 12px;
    color: #999;
    background-color: #f0f0f0;
    padding: 4px 12px;
    border-radius: 4px;
  }
  .notice-text {
    font-size: 12px;
    color: #999;
    padding: 2px 0;
    user-select: none;
  }
  .notice-list-item {
    min-height: 28px;
  }
  .loading-indicator-text {
    font-style: italic;
    color: #bbb;
    font-size: 12px;
    user-select: none;
  }
  /* 搜索结果跳转：目标消息临时高亮闪烁 */
  .highlight-flash {
    animation: highlight-flash-anim 2s ease-out;
  }

  @keyframes highlight-flash-anim {
    0% {
      background-color: rgba(var(--v-theme-primary), 0.35);
    }
    100% {
      background-color: transparent;
    }
  }

  .jump-to-bottom {
    position: sticky;
    bottom: 12px;
    display: flex;
    align-items: center;
    gap: 4px;
    width: fit-content;
    margin: 0 auto 12px;
    padding: 6px 14px;
    border-radius: 16px;
    background: rgb(var(--v-theme-primary));
    color: rgb(var(--v-theme-on-primary));
    font-size: 12px;
    line-height: 1;
    cursor: pointer;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.25);
    user-select: none;
    z-index: 10;
  }
  .jump-to-bottom:hover {
    filter: brightness(1.05);
  }
  :deep(.v-list-item__content) {
    overflow: visible;
  }

  /* ===== 黑天模式：硬编码浅色覆盖为暗色，保证黑底上可读 ===== */
  .v-theme--dark .date-separator-text {
    color: rgba(255, 255, 255, 0.55);
    background-color: rgba(255, 255, 255, 0.08);
  }
  .v-theme--dark .notice-text {
    color: rgba(255, 255, 255, 0.5);
  }
  .v-theme--dark .loading-indicator-text {
    color: rgba(255, 255, 255, 0.45);
  }
</style>
