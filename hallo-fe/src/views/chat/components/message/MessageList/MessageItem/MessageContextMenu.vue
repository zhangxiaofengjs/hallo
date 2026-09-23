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
      <div class="recall-context-menu">
        <div
          v-if="canCopyMessage(current?.message ?? null)"
          class="recall-menu-item"
          @click="handleContextCopy"
        >
          <v-icon icon="mdi-content-copy" size="15" class="recall-menu-icon" />
          <span class="recall-menu-label">复制</span>
        </div>
        <div
          v-if="canReplyMessage(current?.message ?? null)"
          class="recall-menu-item"
          @click="handleContextReply"
        >
          <v-icon icon="mdi-message-reply-text-outline" size="15" class="recall-menu-icon" />
          <span class="recall-menu-label">回复</span>
        </div>
        <div
          v-if="canForwardMessage(current?.message ?? null)"
          class="recall-menu-item"
          @click="handleContextForward"
        >
          <v-icon icon="mdi-share" size="15" class="recall-menu-icon" />
          <span class="recall-menu-label">转发</span>
        </div>
        <div
          v-if="current?.recallCapable"
          class="recall-menu-item"
          @click="handleContextRecall"
        >
          <v-icon icon="mdi-arrow-u-left-top-bold" size="15" class="recall-menu-icon" />
          <span class="recall-menu-label">撤回</span>
          <span class="recall-menu-shortcut">Ctrl+Z</span>
        </div>
      </div>
    </v-menu>
  </div>
</template>

<script lang="ts" setup>
  import { useToast } from '@/composables/useToast'
  import { MessageStatus, SendStatus } from '@/enums/messageEnum'
  import type { Message } from '@/types/message'
  import { canCopyMessage, copyMessageToClipboard } from '@/utils/copyUtil'
  import { nextTick, onUnmounted, ref, watch } from 'vue'

  const emit = defineEmits<{
    reply: [message: Message]
    forward: [message: Message]
    recall: [message: Message]
  }>()

  const toast = useToast()

  // ========== 右键菜单 ==========
  const contextMenu = ref<{ show: boolean; x: number; y: number }>({ show: false, x: 0, y: 0 })

  /** 当前菜单绑定的消息 + 撤回可用性（open() 时写入；菜单为列表级别单实例） */
  const current = ref<{ message: Message; recallCapable: boolean } | null>(null)

  /** 未落库或已撤回不可转发 */
  const canForwardMessage = (message: Message | null) => {
    if (!message) return false
    if (!message.id || message.id <= 0) return false
    if (message.status === MessageStatus.RECALLED) return false
    return true
  }

  /** 是否可回复：已落库（id > 0）即可，根消息已撤回仍可回复（消息列保留） */
  const canReplyMessage = (message: Message | null) => {
    if (!message) return false
    if (!message.id || message.id <= 0 || message.threadId) return false
    return true
  }

  /** 父级气泡 @contextmenu 触发：发送中/失败时不弹空菜单，其余情况定位并打开 */
  const open = (message: Message, event: MouseEvent, recallCapable: boolean) => {
    // 发送中/失败未落库等：三项操作都不可用时不弹出空菜单（否则只剩一条白框）
    const hasAnyAction =
      canCopyMessage(message) || canReplyMessage(message) || canForwardMessage(message) || recallCapable
    if (!hasAnyAction) {
      if (message.sendStatus === SendStatus.SENDING) {
        toast.info('消息发送中，请稍后再试')
      } else if (message.sendStatus === SendStatus.SEND_FAIL) {
        toast.info('消息发送失败，无法操作')
      }
      return
    }
    current.value = { message, recallCapable }
    contextMenu.value = { show: false, x: event.clientX, y: event.clientY }
    // 先关掉再打开，确保菜单锚点坐标更新后重新定位
    nextTick(() => {
      contextMenu.value.show = true
    })
  }

  defineExpose({ open })

  const handleContextCopy = async () => {
    contextMenu.value.show = false
    const message = current.value?.message
    if (!message || !canCopyMessage(message)) {
      toast.info('暂无可复制内容')
      return
    }
    const result = await copyMessageToClipboard(message)
    if (result.copied) {
      toast.success(result.hasUnsupportedFile ? '已复制，文件暂不支持复制' : '已复制')
    } else if (result.hasUnsupportedFile) {
      toast.info('文件暂不支持复制')
    } else {
      toast.error('复制失败，请手动复制')
    }
  }

  const handleContextReply = () => {
    contextMenu.value.show = false
    if (!canReplyMessage(current.value?.message ?? null)) return
    if (current.value) emit('reply', current.value.message)
  }

  const handleContextForward = () => {
    contextMenu.value.show = false
    if (!canForwardMessage(current.value?.message ?? null)) {
      toast.info('该消息暂不可转发')
      return
    }
    if (current.value) emit('forward', current.value.message)
  }

  const handleContextRecall = () => {
    contextMenu.value.show = false
    if (current.value?.recallCapable) {
      emit('recall', current.value.message)
    }
  }

  // 鼠标滚轮滚动时关闭右键菜单
  const handleGlobalWheel = () => {
    contextMenu.value.show = false
  }

  const handleMenuKeydown = (e: KeyboardEvent) => {
    if (!contextMenu.value.show) return
    if (e.key === 'Escape') {
      contextMenu.value.show = false
      return
    }
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'z') {
      if (!current.value?.recallCapable) return
      e.preventDefault()
      handleContextRecall()
    }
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

  .recall-context-menu {
    background: rgb(var(--v-theme-surface));
    border: 1px solid rgba(var(--v-theme-on-surface), 0.12);
    border-radius: 6px;
    padding: 4px 0;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.12);
    min-width: 160px;
  }

  .recall-menu-item {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 4px 12px;
    cursor: pointer;
    user-select: none;
  }

  .recall-menu-item:hover {
    background: rgba(var(--v-theme-on-surface), 0.06);
  }

  .recall-menu-icon {
    color: rgba(var(--v-theme-on-surface), 0.6);
    flex-shrink: 0;
  }

  .recall-menu-label {
    font-size: 13px;
    color: rgba(var(--v-theme-on-surface), 0.85);
    flex: 1;
  }

  .recall-menu-shortcut {
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.5);
    margin-left: 24px;
    flex-shrink: 0;
  }
</style>
