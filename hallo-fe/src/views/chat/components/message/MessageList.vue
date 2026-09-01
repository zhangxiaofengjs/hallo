<template>
  <v-card-text
    ref="containerRef"
    class="pa-0 overflow-y-auto flex-1-1-0 h-scrollbar"
    @scroll="handleScroll"
  >
    <!-- 顶部状态提示：始终占位，避免出现/消失时页面抖动 -->
    <div class="d-flex justify-center align-center" style="min-height: 36px">
      <span v-show="isLoadingOlder" class="loading-indicator-text">消息加载中...</span>
      <span
        v-show="!hasMoreOlder && hasTriedLoadOlder && !isLoadingOlder"
        class="loading-indicator-text"
      >
        消息已到顶部
      </span>
    </div>
    <v-list class="pa-0">
      <template v-for="item in items" :key="item.key">
        <!-- 时间分割线 -->
        <div v-if="item.type === 'time-separator'" class="d-flex align-center justify-center py-2">
          <span class="date-separator-text">{{ item.time }}</span>
        </div>
        <!-- 消息项 -->
        <v-list-item v-else class="pl-2 pr-2 pt-1 pb-1">
          <!-- 系统通知 -->
          <div v-if="getNoticeContent(item.message)" class="d-flex justify-center py-2">
            <span class="notice-text">{{ getNoticeContent(item.message) }}</span>
          </div>
          <MessageItem
            v-else
            :message="item.message"
            :is-group="isGroup"
            :member-name-map="memberNameMap"
            :member-role-map="memberRoleMap"
            :recall-capable="canRecall(item.message)"
            :re-edit-capable="canReEdit(item.message)"
            @forward="emit('forward', $event)"
            @recall="emit('recall', $event)"
            @re-edit="emit('re-edit', $event)"
            @reply="emit('reply', $event)"
            @lightbox="(message, fileUid) => emit('lightbox', message, fileUid)"
            @announcement-click="emit('announcement-click', $event)"
            @image-loaded="handleImageLoaded"
          />
        </v-list-item>
      </template>
    </v-list>
    <!-- 加载更新消息的指示器 -->
    <div v-if="isLoadingNewer" class="d-flex justify-center py-4">
      <span class="loading-indicator-text">消息加载中...</span>
    </div>
  </v-card-text>
</template>
<script lang="ts" setup>
  import { MessageSegmentType } from '@/enums/messageEnum'
  import { GroupRoleEnum } from '@/enums/userEnum'
  import type { Message } from '@/types/message'
  import MessageItem from '@/views/chat/components/message/MessageList/MessageItem.vue'
  import type { DisplayItem } from '@/views/chat/composables/message/useMessageDisplay'
  import '@styles/common.less'
  import { nextTick, onMounted, onUnmounted, ref } from 'vue'
  import type { VCardText } from 'vuetify/components'

  defineProps<{
    items: DisplayItem[]
    isGroup: boolean
    memberNameMap: Record<string, string>
    memberRoleMap?: Record<string, GroupRoleEnum>
    isLoadingOlder: boolean
    hasMoreOlder: boolean
    hasTriedLoadOlder: boolean
    isLoadingNewer: boolean
    canRecall: (message: Message) => boolean
    canReEdit: (message: Message) => boolean
  }>()
  const emit = defineEmits<{
    (e: 'load-older'): void
    (e: 'load-newer'): void
    (e: 'forward', message: Message): void
    (e: 'recall', message: Message): void
    (e: 're-edit', message: Message): void
    (e: 'reply', message: Message): void
    (e: 'lightbox', message: Message, fileUid: string): void
    (e: 'announcement-click', announcementId: number): void
  }>()

  // 是否为系统通知消息（是则返回居中展示文案，否则返回空串）
  const getNoticeContent = (message: Message): string => {
    const seg = (message.content ?? []).find((s) => s.type === MessageSegmentType.NOTICE) as
      | { content?: string }
      | undefined
    return seg?.content || ''
  }

  // 滚动区域
  const containerRef = ref<VCardText>()
  const getScrollContainer = (): HTMLDivElement | undefined =>
    containerRef.value?.$el as HTMLDivElement | undefined

  const SCROLL_THRESHOLD = 50 // 距离边缘的阈值（px）
  let scrollTimer: ReturnType<typeof setTimeout> | null = null
  const nearBottom = ref(true)

  const handleScroll = () => {
    // 同步更新底部状态：防抖窗口（350ms）内保持最新值，
    // 避免图片加载触发滚动判断时误以为用户仍在底部
    const container = getScrollContainer()
    if (container) {
      nearBottom.value =
        container.scrollTop + container.clientHeight >= container.scrollHeight - SCROLL_THRESHOLD
    }
    if (scrollTimer) return
    scrollTimer = setTimeout(() => {
      scrollTimer = null
      const container = getScrollContainer()
      if (!container) return
      // 滚动到顶部附近 → 加载更早的消息
      if (container.scrollTop <= SCROLL_THRESHOLD) {
        emit('load-older')
      }
      // 滚动到底部附近 → 加载更新的消息
      if (nearBottom.value) {
        emit('load-newer')
      }
    }, 350) // 350ms 防抖
  }

  // 滚动到底部（同步置贴底标记；父级在发送/加载后调用）
  const scrollToBottom = (animate: boolean = true) => {
    nearBottom.value = true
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

  // 图片布局变化（加载完成/加载失败切换占位）后：仅当用户位于底部附近时才滚动到底部。
  // 否则向上翻看历史消息时，新加载的旧消息里的图片会触发滚动，把用户拽回底部最新消息。
  const handleImageLoaded = () => {
    if (!nearBottom.value) return
    scrollToBottom(false)
  }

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
    // 清理 ResizeObserver
    if (resizeObserver) {
      resizeObserver.disconnect()
      resizeObserver = null
    }
  })

  defineExpose({ scrollToBottom, isNearBottom, preserveScrollOnPrepend })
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
  .loading-indicator-text {
    font-style: italic;
    color: #bbb;
    font-size: 12px;
    user-select: none;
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
