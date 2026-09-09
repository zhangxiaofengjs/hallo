<template>
  <h-conversation-panel mode="chat" :user="user" />
</template>

<script lang="ts" setup>
  import userService from '@/services/userService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import type { User } from '@/types/user'
  import errorService from '@/utils/logUtil'
  import HConversationPanel from '@/views/chat/ConversationPanel.vue'
  import { onMounted, onUnmounted, ref, watch } from 'vue'
  import { useRouter } from 'vue-router'

  const props = defineProps<{
    type: string
    uid: string
  }>()

  const router = useRouter()
  const loginUserStore = useLoginUserStore()

  const user = ref<User>()

  /**
   * 当路由参数变化时，重新选择联系人
   * 优先从 store 读取（联系人列表点击时已缓存）
   */
  watch(
    () => [props.uid, props.type],
    async () => {
      try {
        // 检查路由参数是否完整
        if (!props.uid || !props.type) {
          // 没有参数就跳转到主页
          router.push('/')
          return
        }

        // 优先使用联系人列表点击时缓存的 User 对象，避免多余的 HTTP 请求
        const cached = loginUserStore.currentChatUser
        if (cached && cached.uid === props.uid && cached.type === props.type) {
          user.value = cached
          loginUserStore.setCurrentChatUser(null) // 清除缓存，避免下次误用
          return
        }

        // 缓存未命中（深链/刷新页面），回退到 API 调用
        const res = await userService.getUser(props.uid, props.type)
        user.value = res
      } catch (err) {
        errorService.error(err, true, '获取用户信息失败')
      }
    },
    { immediate: true }
  )

  // 群信息变更 → 同步更新当前会话对象，聊天头部与群管理对话框实时刷新
  const handleGroupInfoUpdated = (e: Event) => {
    const detail = (e as CustomEvent).detail as
      | { uid: string; name: string; avatar?: string | null }
      | undefined
    if (detail && user.value && user.value.uid === detail.uid) {
      user.value = { ...user.value, nickname: detail.name, avatar: detail.avatar ?? undefined }
    }
  }
  onMounted(() => {
    window.addEventListener('group-info-updated', handleGroupInfoUpdated)
  })
  onUnmounted(() => {
    window.removeEventListener('group-info-updated', handleGroupInfoUpdated)
  })
</script>
