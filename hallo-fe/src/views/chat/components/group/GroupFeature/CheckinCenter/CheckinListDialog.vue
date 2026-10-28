<template>
  <v-dialog v-model="visible" max-width="560" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title
        :ref="setTitleRef"
        class="font-weight-bold"
        style="cursor: move; user-select: none"
      >
        进行中的群签到（{{ items.length }}）
      </v-card-title>
      <v-divider />
      <v-card-text class="pt-2 pb-2 checkin-list h-scrollbar">
        <div v-if="items.length === 0" class="text-center text-medium-emphasis py-4">
          暂无进行中的签到
        </div>
        <div
          v-for="item in items"
          :key="item.id"
          class="checkin-item"
          @click="$emit('view', item.id)"
        >
          <v-icon icon="mdi-clipboard-text-outline" size="18" class="checkin-item-icon mr-2" />
          <div class="flex-grow-1" style="min-width: 0">
            <div class="text-truncate checkin-item-title">{{ item.title }}</div>
            <div class="checkin-item-meta">
              <span>{{ item.completedCount }}/{{ item.totalCount }} 已签到</span>
              <span v-if="item.deadline">· {{ formatDeadlineText(item.deadline) }} 截止</span>
              <span v-else>· 无截止时间</span>
            </div>
          </div>
          <span v-if="item.editable" class="checkin-item-owner">我发起的</span>
          <v-btn
            v-else
            size="x-small"
            color="primary"
            variant="flat"
            rounded
            @click.stop="$emit('join', item.id)"
          >
            去签到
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
  import type { Checkin } from '@/types/checkin'
  import { formatDeadlineText } from '@/utils/checkinUtil'
  import { ref, watch } from 'vue'

  const props = defineProps<{
    modelValue: boolean
    items: Checkin[]
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    view: [checkinId: number]
    join: [checkinId: number]
  }>()

  const visible = ref(false)
  watch(
    () => props.modelValue,
    (val) => {
      visible.value = val
    }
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
    onClose: () => {
      visible.value = false
    },
  })
</script>

<style scoped>
  .checkin-list {
    max-height: 460px;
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
    margin-top: 2px;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.55);
  }

  .checkin-item-owner {
    flex-shrink: 0;
    margin-left: 8px;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.45);
  }
</style>
