<template>
  <v-dialog v-model="visible" max-width="560" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title
        :ref="setTitleRef"
        class="font-weight-bold"
        style="cursor: move; user-select: none;"
      >
        群签到记录
      </v-card-title>
      <v-divider />
      <v-card-text class="pt-2 pb-2 checkin-history h-scrollbar">
        <div v-if="items.length === 0" class="text-center text-medium-emphasis py-4">
          暂无签到记录
        </div>
        <div v-for="item in items" :key="item.id" class="checkin-item" @click="props.onView?.(item.id)">
          <div class="flex-grow-1" style="min-width: 0">
            <div class="d-flex align-center">
              <v-icon icon="mdi-clipboard-text-outline" size="18" class="checkin-item-icon mr-1" />
              <span class="checkin-item-title text-truncate">{{ item.title }}</span>
            </div>
            <div class="checkin-item-meta">
              <span>{{ item.completedCount }}/{{ item.totalCount }} 已签到</span>
              <span v-if="item.deadline"> · {{ formatDeadlineText(item.deadline) }} 截止</span>
              <span v-else> · 无截止时间</span>
              <span> · {{ item.createdUserNickname }}发起</span>
            </div>
          </div>
          <v-chip
            v-if="item.status === 0"
            size="x-small"
            color="primary"
            variant="tonal"
            class="ml-2"
          >
            进行中
          </v-chip>
          <v-chip v-else size="x-small" color="grey" variant="tonal" class="ml-2">
            已结束
          </v-chip>
        </div>
        <div v-if="hasMore" class="text-center py-3">
          <v-btn
            color="primary"
            variant="text"
            size="small"
            :loading="loading"
            :disabled="loading"
            @click="store.loadHistory(true)"
          >
            加载更多
          </v-btn>
        </div>
      </v-card-text>
      <v-divider />
      <v-card-actions>
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="visible = false">关闭</v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script lang="ts" setup>
  import { useDialogController } from '@/composables/useDialogController'
  import { formatDeadlineText } from '@/utils/checkinUtil'
  import { useCheckinStore } from '@/views/chat/features/checkin/checkinStore'
  import { computed, ref, watch } from 'vue'

  const props = defineProps<{
    modelValue: boolean
    /** 点击条目：打开详情（由 checkinDialogs 传入） */
    onView?: (checkinId: number) => void
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
  }>()

  const store = useCheckinStore()
  const items = computed(() => store.historyItems)
  const hasMore = computed(() => store.historyHasMore)
  const loading = computed(() => store.historyLoading)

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

  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
  function setDialogCardRef(el: any) {
    dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }
  function setTitleRef(el: any) {
    titleRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }

  useDialogController({
    dialogRef: dialogCardRef,
    dragHandleRef: titleRef,
    onClose: () => { visible.value = false },
  })
</script>

<style scoped>
  .checkin-history {
    max-height: 480px;
    overflow-y: auto;
  }

  .checkin-item {
    display: flex;
    align-items: center;
    padding: 10px 6px;
    border-bottom: 1px solid rgba(var(--v-theme-on-surface), 0.08);
    cursor: pointer;
  }

  .checkin-item:last-child {
    border-bottom: none;
  }

  .checkin-item:hover {
    background: rgba(var(--v-theme-primary), 0.05);
    border-radius: 8px;
  }

  .checkin-item-icon {
    color: rgb(var(--v-theme-primary));
    flex-shrink: 0;
  }

  .checkin-item-title {
    font-size: 14px;
    font-weight: 500;
  }

  .checkin-item-meta {
    margin-top: 3px;
    padding-left: 25px;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.55);
  }
</style>
