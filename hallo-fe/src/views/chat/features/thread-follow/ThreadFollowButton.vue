<template>
  <v-btn
    v-if="!followed"
    variant="tonal"
    size="small"
    prepend-icon="mdi-bell-plus-outline"
    class="flex-shrink-0"
    :loading="followLoading"
    @click="toggleFollow"
  >
    关注
  </v-btn>
  <!-- 已关注 → 点击弹出取关确认 -->
  <ConfirmPopover
    v-else
    placement="left"
    title="取消关注"
    message="确定不再关注此消息列吗？将不再收到桌面通知。"
    class="flex-shrink-0"
    @confirm="unfollow"
  >
    <template #activator>
      <v-btn
        variant="tonal"
        size="small"
        color="primary"
        prepend-icon="mdi-bell-check"
        class="flex-shrink-0"
        :loading="followLoading"
      >
        已关注
      </v-btn>
    </template>
  </ConfirmPopover>
</template>

<script lang="ts" setup>
  import ConfirmPopover from '@/components/ConfirmPopover.vue'
  import { useToast } from '@/composables/useToast'
  import { UserEnum } from '@/enums/userEnum'
  import threadService from '@/services/threadService'
  import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
  import { useThreadContext } from '@/views/chat/composables/session/sessionContext'
  import { computed, ref, watch } from 'vue'

  /** 消息列「关注/已关注」：数据来自 thread 上下文，请求与加载态由本组件自持 */
  const threadCtx = useThreadContext()
  const toast = useToast()
  const secondaryPanelStore = useSecondaryPanelStore()
  const followed = computed(() => threadCtx?.followed.value ?? false)
  const followLoading = ref(false)

  // 根消息未就绪时拿不到会话对方，也就没有 chatType
  const chatType = computed<UserEnum | undefined>(() => threadCtx?.rootMessage.value?.to.type)

  const loadFollowStatus = async () => {
    const type = chatType.value
    if (!threadCtx || !type) return
    try {
      threadCtx.setFollowed(await threadService.getFollowStatus(type, threadCtx.threadId))
    } catch (error) {
      toast.error((error as Error)?.message || '关注状态加载失败')
    }
  }

  const toggleFollow = async () => {
    const type = chatType.value
    if (!threadCtx || !type) return
    followLoading.value = true
    try {
      await threadService.follow(type, threadCtx.threadId)
      threadCtx.setFollowed(true)
    } catch (error) {
      toast.error((error as Error)?.message || '关注失败')
    } finally {
      followLoading.value = false
    }
  }

  const unfollow = async () => {
    const type = chatType.value
    if (!threadCtx || !type) return
    followLoading.value = true
    try {
      await threadService.unfollow(type, threadCtx.threadId)
      threadCtx.setFollowed(false)
      // 取关后从「新回复」悬停列表移除（若存在未打开条目）
      secondaryPanelStore.clearFollowedUnread(type, threadCtx.threadId)
    } catch (error) {
      toast.error((error as Error)?.message || '取消关注失败')
    } finally {
      followLoading.value = false
    }
  }

  // 根消息到达后才知到会话类型，此时再拉关注状态
  watch(
    chatType,
    (type) => {
      if (type) void loadFollowStatus()
    },
    { immediate: true }
  )
</script>
