<template>
  <!-- 消息右键菜单（定位锚点 + v-menu）：父级气泡 @contextmenu 调用 open() 打开；
       文档监听懒注册，打开时才挂 -->
  <div
    class="message-context-menu-anchor"
    :style="{ left: `${contextMenu.x}px`, top: `${contextMenu.y}px` }"
  >
    <v-menu
      v-model="contextMenu.show"
      activator="parent"
      location="bottom start"
      :close-on-content-click="true"
      min-width="120"
    >
      <div class="message-menu">
        <template v-for="item in current?.items ?? []" :key="item.id">
          <v-divider v-if="isDivider(item)" class="my-1" />
          <div v-else class="message-menu-item" @click="runItem(item)">
            <v-icon :icon="actionOf(item).icon" size="15" class="message-menu-icon" />
            <span class="message-menu-label">{{ actionOf(item).title }}</span>
          </div>
        </template>
      </div>
    </v-menu>
  </div>
</template>

<script lang="ts" setup>
  import { MessageStatus } from '@/enums/messageEnum'
  import type { Message } from '@/types/message'
  import type { MessageActionMenuItem, MessageMenuItem } from '@/views/chat/types/messageActionMenu'
  import { isDivider } from '@/views/chat/types/messageActionMenu'
  import { nextTick, onUnmounted, ref, watch } from 'vue'

  // ========== 右键菜单 ==========
  const contextMenu = ref<{ show: boolean; x: number; y: number }>({ show: false, x: 0, y: 0 })

  /** 当前菜单绑定的消息与菜单项（open() 时写入；菜单为列表级别单实例） */
  const current = ref<{ message: Message; items: MessageMenuItem[] } | null>(null)

  /** 模板按条目渲染时无需判空：分隔线取默认值，v-else 分支只会拿到动作项 */
  const EMPTY_ACTION: MessageActionMenuItem = {
    id: '',
    icon: '',
    title: '',
    when: () => false,
    run: () => {},
  }
  const actionOf = (item: MessageMenuItem): MessageActionMenuItem =>
    isDivider(item) ? EMPTY_ACTION : item

  /**
   * 父级气泡 @contextmenu 触发：菜单项由调用方按该消息解析好，此处只负责定位与开合。
   * 空列表由调用方拦下（他会给出原因提示），这里只做兜底，避免渲染出空浮层。
   */
  const open = (message: Message, event: MouseEvent, items: MessageMenuItem[]) => {
    if (items.length === 0) return
    current.value = { message, items }
    contextMenu.value = { show: false, x: event.clientX, y: event.clientY }
    // 先关掉再打开，确保菜单锚点坐标更新后重新定位
    nextTick(() => {
      contextMenu.value.show = true
    })
  }

  defineExpose({ open })

  function runItem(item: MessageMenuItem) {
    if (isDivider(item)) return
    const message = current.value?.message
    if (!message) return
    contextMenu.value.show = false
    // 动作可能是异步的：统一兜住 rejection，避免未处理的 Promise
    Promise.resolve()
      .then(() => item.run(message))
      .catch((error) => {
        console.error('消息菜单动作失败', error)
      })
  }

  // 鼠标滚轮滚动时关闭右键菜单
  const handleGlobalWheel = () => {
    contextMenu.value.show = false
  }

  const handleMenuKeydown = (e: KeyboardEvent) => {
    if (!contextMenu.value.show) return
    if (e.key !== 'Escape') return
    contextMenu.value.show = false
  }

  // 文档监听懒注册：仅菜单打开期间挂载（N 行消息 = 至多一个活动监听），卸载时兜底清理
  watch(
    () => contextMenu.value.show,
    (show) => {
      if (show) {
        document.addEventListener('keydown', handleMenuKeydown)
        document.addEventListener('wheel', handleGlobalWheel, { passive: true })
      } else {
        document.removeEventListener('keydown', handleMenuKeydown)
        document.removeEventListener('wheel', handleGlobalWheel)
      }
    }
  )

  // 消息被撤回（对方撤回 / 自己撤回落地）：关掉可能正打开的右键菜单，防止遗留白色浮层
  watch(
    () => current.value?.message.status,
    (status) => {
      if (status === MessageStatus.RECALLED) {
        contextMenu.value.show = false
      }
    }
  )

  onUnmounted(() => {
    document.removeEventListener('keydown', handleMenuKeydown)
    document.removeEventListener('wheel', handleGlobalWheel)
  })
</script>

<style scoped>
  .message-context-menu-anchor {
    position: fixed;
    width: 0;
    height: 0;
    z-index: 3000;
    pointer-events: none;
  }
  .message-context-menu-anchor :deep(.v-overlay__content) {
    pointer-events: auto;
  }

  .message-menu {
    background: rgb(var(--v-theme-surface));
    border: 1px solid rgba(var(--v-theme-on-surface), 0.12);
    border-radius: 6px;
    padding: 4px 0;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.12);
    min-width: 160px;
  }

  .message-menu-item {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 4px 12px;
    cursor: pointer;
    user-select: none;
  }

  .message-menu-item:hover {
    background: rgba(var(--v-theme-on-surface), 0.06);
  }

  .message-menu-icon {
    color: rgba(var(--v-theme-on-surface), 0.6);
    flex-shrink: 0;
  }

  .message-menu-label {
    font-size: 13px;
    color: rgba(var(--v-theme-on-surface), 0.85);
    flex: 1;
  }
</style>
