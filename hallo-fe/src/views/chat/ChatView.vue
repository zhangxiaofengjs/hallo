<template>
  <SessionPanel mode="main" :user="user" :target-message-id="targetMessageId" />
</template>

<script lang="ts" setup>
  import { useUsersStore } from '@/stores/usersStore'
  import SessionPanel from '@/views/chat/SessionPanel.vue'
  import { computed } from 'vue'
  import { useRoute } from 'vue-router'

  const props = defineProps<{
    type: string
    uid: string
  }>()

  const route = useRoute()
  const usersStore = useUsersStore()

  // 会话对象统一从名录读取：联系人由 store 统一加载，昵称/头像变更也由 store 处理
  const user = computed(() => usersStore.getUser(props.uid))

  // 搜索结果/深链的目标消息：面板消费后会清掉 query，重复点击同一条即重新导航
  const targetMessageId = computed<number | null>(() => {
    const raw = route.query.messageId
    const id = typeof raw === 'string' ? Number(raw) : NaN
    return Number.isFinite(id) && id > 0 ? id : null
  })
</script>
