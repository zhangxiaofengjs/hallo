<template>
  <Dialog v-model="visible" title="已读状态" :max-width="520" persistent :show-close="false">
    <template #title-actions>
      <span class="text-medium-emphasis" style="font-size: 15px">
        {{ status?.readCount ?? 0 }}/{{ status?.totalUsers ?? 0 }}人已读
      </span>
    </template>
    <v-card-text class="pt-3 pb-2">
      <div v-if="loading" class="text-center py-4">
        <v-progress-circular indeterminate color="primary" size="24" />
      </div>
      <div v-else-if="status" class="read-status-body">
        <!-- 已读 -->
        <div class="status-section">
          <div class="status-section-title">
            <v-icon icon="mdi-check-circle" size="17" color="success" />
            <span>已读 ({{ status.readCount }})</span>
          </div>
          <div
            v-if="status.readUsers.length === 0"
            class="text-body-2 text-medium-emphasis py-1 pl-1"
          >
            暂无
          </div>
          <div v-for="user in status.readUsers" :key="user.uid" class="status-user-item">
            <Avatar :text="user.nickname" :avatar="user.avatar" size="32" class="text-caption" />
            <span class="ml-2" style="font-size: 15px">{{ user.nickname }}</span>
            <v-spacer />
            <span class="text-medium-emphasis ml-2" style="font-size: 15px">
              {{ user.readTime ? formatDate(user.readTime, 'MM-dd HH:mm') : '' }}
            </span>
          </div>
        </div>
        <v-divider vertical class="mx-2" />
        <!-- 未读 -->
        <div class="status-section">
          <div class="status-section-title">
            <v-icon icon="mdi-clock-outline" size="17" color="grey" />
            <span>未读 ({{ status.unreadCount }})</span>
          </div>
          <div
            v-if="status.unreadUsers.length === 0"
            class="text-body-2 text-medium-emphasis py-3 pl-3"
          >
            暂无
          </div>
          <div v-for="user in status.unreadUsers" :key="user.uid" class="status-user-item">
            <Avatar :text="user.nickname" :avatar="user.avatar" size="32" class="text-caption" />
            <span class="ml-2" style="font-size: 15px">{{ user.nickname }}</span>
          </div>
        </div>
      </div>
    </v-card-text>
    <template #actions>
      <v-divider />
      <v-card-actions class="pa-3">
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="handleClose">关闭</v-btn>
      </v-card-actions>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
  import Avatar from '@/components/Avatar.vue'
  import Dialog from '@/components/Dialog.vue'
  import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import type { AnnouncementReadStatus } from '@/types/announcement'
  import { formatDate } from '@/utils/dateUtil'
  import { useAnnouncementStore } from '@/views/chat/features/announcement/announcementStore'
  import { onMounted, onUnmounted, ref, watch } from 'vue'

  const props = defineProps<{
    modelValue: boolean
    announcementId: number
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
  }>()

  const store = useAnnouncementStore()

  const visible = ref(false)
  watch(
    () => props.modelValue,
    (val) => {
      visible.value = val
    },
    { immediate: true }
  )
  watch(visible, (val) => {
    emit('update:modelValue', val)
  })

  const loading = ref(false)
  const status = ref<AnnouncementReadStatus | null>(null)

  const loadStatus = async () => {
    const groupUid = store.groupUid
    if (!groupUid) return
    loading.value = true
    try {
      const { default: announcementService } = await import('@/services/announcementService')
      status.value = await announcementService.getAnnouncementReadStatus(
        groupUid,
        props.announcementId
      )
    } catch {
      status.value = null
    } finally {
      loading.value = false
    }
  }

  watch(
    () => props.announcementId,
    (val) => {
      if (val > 0) {
        loadStatus()
      }
    },
    { immediate: true }
  )

  // 群成员已读该公告时实时刷新
  let unsubscribeEvent: (() => void) | null = null
  const handleEvent = (event: any) => {
    if (
      visible.value &&
      event.eventType === UserEventTypeEnum.ANNOUNCEMENT_READ &&
      event.groupUid === store.groupUid &&
      event.announcementId === props.announcementId
    ) {
      loadStatus()
    }
  }

  onMounted(() => {
    unsubscribeEvent = useWebSocketStore().subscribe(handleEvent)
  })
  onUnmounted(() => {
    if (unsubscribeEvent) {
      unsubscribeEvent()
      unsubscribeEvent = null
    }
  })

  const handleClose = () => {
    visible.value = false
  }
</script>

<style scoped>
  .read-status-body {
    display: flex;
    max-height: 360px;
  }

  .status-section {
    flex: 1;
    min-width: 0;
    overflow-y: auto;
  }

  .status-section-title {
    display: flex;
    align-items: center;
    gap: 4px;
    font-size: 15px;
    font-weight: 500;
    margin-bottom: 8px;
    padding-bottom: 6px;
    border-bottom: 1px solid #f0f0f0;
  }

  .status-user-item {
    display: flex;
    align-items: center;
    padding: 6px 0;
  }

  .status-user-item + .status-user-item {
    border-top: 1px solid #fafafa;
  }

  /* 黑天模式：近白分隔线改浅暗色 */
  .v-theme--dark .status-section-title {
    border-bottom: 1px solid rgba(255, 255, 255, 0.12);
  }
  .v-theme--dark .status-user-item + .status-user-item {
    border-top: 1px solid rgba(255, 255, 255, 0.08);
  }
</style>
