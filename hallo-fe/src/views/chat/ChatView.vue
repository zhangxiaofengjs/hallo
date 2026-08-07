<template>
  <h-chat-panel :user="user" />
</template>

<script lang="ts" setup>
  import { ref, watch } from 'vue'
  import { useRouter } from 'vue-router'
  import HChatPanel from '@/views/chat/ChatPanelView.vue'
  import type { User } from '@/types/user'
  import userService from '@/services/userService'
  import errorService from '@/utils/logUtil'
  import { useLoginUserStore } from '@/stores/loginUserStore'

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
          loginUserStore.setCurrentChatUser(null)  // 清除缓存，避免下次误用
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
</script>
