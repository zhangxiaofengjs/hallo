<template>
  <v-card-text
    ref="containerRef"
    class="pa-0 overflow-y-auto flex-1-1-0 h-scrollbar"
    @scroll="handleScroll"
  >
    <!-- 加载提示：零高度 sticky 浮层，不占布局、不挡点击 -->
    <div class="page-tip">
      <v-progress-linear
        v-show="isLoading"
        class="page-tip-bar"
        indeterminate
        height="2"
        color="primary"
      />
      <Transition name="page-tip-fade">
        <div v-show="isLoading" class="page-tip-pill">消息加载中...</div>
      </Transition>
    </div>
    <div ref="contentRef">
      <!-- 到顶提示：时间线最顶端的一行，固定占位避免出现/消失时抖动 -->
      <div class="d-flex justify-center align-center" style="min-height: 36px">
        <span v-show="reachedTop" class="top-tip-text">消息已到顶部</span>
      </div>
      <v-list class="pa-0">
        <template v-for="item in items" :key="item.key">
          <!-- 时间分割线 -->
          <div
            v-if="item.type === 'time-separator'"
            class="d-flex align-center justify-center py-2"
          >
            <span class="date-separator-text">{{ item.time }}</span>
          </div>
          <!-- 系统通知：时间线层已判定类型，居中展示 -->
          <v-list-item
            v-else-if="item.type === 'notice'"
            :data-message-id="item.message.id"
            class="notice-list-item py-0"
          >
            <div class="d-flex justify-center py-1">
              <span class="notice-text">{{ noticeContentOf(item.message) }}</span>
            </div>
          </v-list-item>
          <!-- 消息项 -->
          <v-list-item v-else :data-message-id="item.message.id" class="pl-2 pr-2 pt-1 pb-1">
            <MessageItem
              :message="item.message"
              :chat-type="chatType"
              :mode="mode"
              @open-context-menu="openContextMenu"
              @open-reaction="openReactionPicker"
            />
          </v-list-item>
        </template>
      </v-list>
    </div>
    <!-- 共享表情选择器：整条列表只挂一个实例，由各消息的表情添加按钮触发打开 -->
    <MessageReactionPicker
      ref="reactionPickerRef"
      :reactions="reactions"
      @on-pick="toggleReaction"
    />
    <!-- 共享右键菜单：整条列表只挂一个实例，由各消息气泡 @contextmenu 触发打开 -->
    <MessageContextMenu ref="contextMenuRef" />
    <!-- 回到底部浮层：向上翻看历史时来了新消息，点一下回到最新 -->
    <div
      v-show="newMessageCount > 0"
      class="jump-to-bottom"
      role="button"
      @click="scrollToBottom()"
    >
      <v-icon icon="mdi-arrow-down" size="14" />
      <span>{{ newMessageCount }} 条新消息</span>
    </div>
  </v-card-text>
</template>
<script lang="ts" setup>
  import { useToast } from '@/composables/useToast'
  import { SendStatus } from '@/enums/messageEnum'
  import type { Message } from '@/types/message'
  import MessageItem from '@/views/chat/components/message/MessageList/MessageItem.vue'
  import MessageContextMenu from '@/views/chat/components/message/MessageList/MessageItem/MessageContextMenu.vue'
  import MessageReactionPicker from '@/views/chat/components/message/MessageList/MessageItem/MessageReactionPicker.vue'
  import { useMessageListScroll } from '@/views/chat/composables/message/useMessageListScroll'
  import {
    noticeContentOf,
    useMessageTimeline,
  } from '@/views/chat/composables/message/useMessageTimeline'
  import { useMessageMenuItems } from '@/views/chat/composables/session/messageMenu/useMessageMenuItems'
  import { useSessionContext } from '@/views/chat/composables/session/sessionContext'
  import type { MessageLoader } from '@/views/chat/composables/session/useMessageLoader'
  import '@styles/common.less'
  import { ref } from 'vue'
  import type { VCardText } from 'vuetify/components'

  const props = defineProps<{
    /** 消息加载器：滚到边界时直接触发翻页 */
    loader: MessageLoader
  }>()

  const ctx = useSessionContext()
  /** 表情集与切换动作解构成顶层绑定：模板里 ref 自动解包 */
  const {
    mode,
    chatType,
    reactionRef: { reactions, toggle: toggleReaction },
  } = ctx
  // 时间线由加载器消息 + AI 流式临时消息派生
  const items = useMessageTimeline(props.loader.messages, props.loader.aiStream.message)
  const { isLoading, reachedTop } = props.loader

  // 共享表情选择器（单实例）
  const reactionPickerRef = ref<InstanceType<typeof MessageReactionPicker> | null>(null)
  const openReactionPicker = (message: Message, anchorEl: HTMLElement) => {
    reactionPickerRef.value?.open(message, anchorEl)
  }

  // 共享右键菜单（单实例）：各气泡 @contextmenu 在此统一打开；菜单项按消息在本组件内解析
  const toast = useToast()
  const { getContextMenuItems } = useMessageMenuItems({ ctx })
  const contextMenuRef = ref<InstanceType<typeof MessageContextMenu> | null>(null)
  const openContextMenu = (message: Message, event: MouseEvent) => {
    const items = getContextMenuItems(message)
    // 无可用项即消息未落库：不弹空菜单，改为告知原因
    if (items.length === 0) {
      if (message.sendStatus === SendStatus.SENDING) {
        toast.info('消息发送中，请稍后再试')
      } else if (message.sendStatus === SendStatus.SEND_FAIL) {
        toast.info('消息发送失败，无法操作')
      }
      return
    }
    contextMenuRef.value?.open(message, event, items)
  }

  // 滚动区域
  const containerRef = ref<VCardText>()
  const contentRef = ref<HTMLElement>()
  /** 滚动容器是 v-card-text 的根元素（模板 ref 拿到的是组件实例） */
  const getContainer = (): HTMLElement | undefined =>
    containerRef.value?.$el as HTMLElement | undefined

  const {
    newMessageCount,
    handleScroll,
    scrollToBottom,
    scrollToMessage,
    scrollMessageIntoView,
    restoreScroll,
  } = useMessageListScroll({
    getContainer,
    getContent: () => contentRef.value,
    onLoad: (forward) => props.loader.loadMore(forward),
    items,
  })

  defineExpose({
    messages: props.loader.messages, // 当前列表消息
    scrollToBottom, // 滚动到底部
    restoreScroll, // 恢复滚动位置
    scrollToMessage, // 滚动到消息
    scrollMessageIntoView, // 仅仅把指定的显示不全的消息滚动到可视区（比如表情添加后的微调)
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
  .top-tip-text {
    font-style: italic;
    color: #bbb;
    font-size: 12px;
    user-select: none;
  }
  .notice-list-item {
    min-height: 28px;
  }
  /* 加载提示：零高度 sticky 浮层，进度条贴列表顶边，文案悬浮其下；不占布局也不挡点击 */
  .page-tip {
    position: sticky;
    top: 0;
    z-index: 9;
    height: 0;
    pointer-events: none;
  }
  .page-tip-bar {
    position: absolute;
    inset: 0 0 auto;
  }
  .page-tip-pill {
    width: fit-content;
    margin: 10px auto 0;
    padding: 4px 12px;
    border-radius: 14px;
    background: rgba(var(--v-theme-surface), 0.92);
    color: rgba(var(--v-theme-on-surface), 0.7);
    font-size: 12px;
    line-height: 1;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.12);
  }
  .page-tip-fade-enter-active,
  .page-tip-fade-leave-active {
    transition: opacity 0.2s ease;
  }
  .page-tip-fade-enter-from,
  .page-tip-fade-leave-to {
    opacity: 0;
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
  .v-theme--dark .top-tip-text {
    color: rgba(255, 255, 255, 0.45);
  }
</style>
