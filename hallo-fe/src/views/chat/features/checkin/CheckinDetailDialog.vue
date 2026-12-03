<template>
  <Dialog
    v-model="visible"
    :title="detail?.title || '群签到'"
    :max-width="620"
    persistent
    :show-close="false"
  >
    <template #title-actions>
      <v-chip v-if="detail && detail.status === 0" size="small" color="primary" variant="tonal">
        进行中
      </v-chip>
      <v-chip v-else size="small" color="grey" variant="tonal">已结束</v-chip>
    </template>
    <v-card-text class="pt-3 pb-0">
      <template v-if="detail">
        <div v-if="detail.description" class="checkin-detail-desc h-scrollbar">
          {{ detail.description }}
        </div>
        <div class="checkin-detail-meta">
          <span v-if="deadlineText" class="checkin-deadline-inline">
            <v-icon icon="mdi-clock-outline" size="15" class="mr-1" />
            {{ deadlineText }} 截止
          </span>
          <span class="text-no-wrap">发起人：{{ detail.createdUserNickname }}</span>
        </div>
      </template>
      <div v-else class="text-center text-medium-emphasis py-6">加载中...</div>
    </v-card-text>

    <v-card-text v-if="detail" class="pt-2 pb-2">
      <div class="checkin-lists">
        <div class="checkin-col">
          <div class="checkin-col-title">
            已签到 ({{ detail.signedUsers.length }}/{{ detail.totalCount }})
          </div>
          <div class="checkin-col-body h-scrollbar">
            <div v-for="u in detail.signedUsers" :key="u.uid" class="checkin-user-row">
              <Avatar
                :text="u.nickname"
                :avatar="u.avatar"
                size="30"
                class="checkin-user-avatar text-subtitle-2"
              />
              <span class="text-truncate">{{ u.nickname }}</span>
            </div>
            <div v-if="detail.signedUsers.length === 0" class="checkin-col-empty">暂无</div>
          </div>
        </div>
        <div class="checkin-col">
          <div class="checkin-col-title">未签到 ({{ detail.unsignedUsers.length }})</div>
          <div class="checkin-col-body h-scrollbar">
            <div
              v-for="u in detail.unsignedUsers"
              :key="u.uid"
              class="checkin-user-row checkin-user-unsigned"
            >
              <Avatar
                :text="u.nickname"
                :avatar="u.avatar"
                size="30"
                class="checkin-user-avatar text-subtitle-2"
              />
              <span class="text-truncate">{{ u.nickname }}</span>
            </div>
            <div v-if="detail.unsignedUsers.length === 0" class="checkin-col-empty">全部完成</div>
          </div>
        </div>
      </div>
    </v-card-text>

    <template #actions>
      <v-divider />
      <v-card-actions class="px-4 pb-3">
        <template v-if="detail && detail.status === 0">
          <ConfirmPopover
            v-if="!detail.joined"
            title="签到"
            message="确定要签到吗？"
            @confirm="store.join()"
          >
            <template v-slot:activator>
              <v-btn color="primary" variant="flat" size="small">签到</v-btn>
            </template>
          </ConfirmPopover>
          <v-btn v-else color="success" variant="flat" size="small" disabled>已签到</v-btn>
          <template v-if="detail.editable">
            <ConfirmPopover
              title="催办"
              message="确定要催办未签到的成员吗？"
              class="ml-1"
              @confirm="store.remind()"
            >
              <template v-slot:activator>
                <v-btn size="small" color="warning" variant="flat">催办</v-btn>
              </template>
            </ConfirmPopover>
            <ConfirmPopover
              title="结束签到"
              message="确定要结束本次签到吗？结束后成员将无法再签到。"
              class="ml-1"
              @confirm="store.close()"
            >
              <template v-slot:activator>
                <v-btn size="small" color="error" variant="flat">结束签到</v-btn>
              </template>
            </ConfirmPopover>
          </template>
          <v-spacer />
        </template>
        <v-spacer v-else />
        <v-btn color="grey" variant="flat" size="small" class="ml-2" @click="visible = false">
          关闭
        </v-btn>
      </v-card-actions>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
  import Avatar from '@/components/Avatar.vue'
  import ConfirmPopover from '@/components/ConfirmPopover.vue'
  import Dialog from '@/components/Dialog.vue'
  import { formatDeadlineText } from '@/utils/checkinUtil'
  import { useCheckinStore } from '@/views/chat/features/checkin/checkinStore'
  import { computed, ref, watch } from 'vue'

  const props = defineProps<{
    modelValue: boolean
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
  }>()

  const store = useCheckinStore()
  const detail = computed(() => store.detail)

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

  const deadlineText = computed(() => formatDeadlineText(detail.value?.deadline))
</script>

<style scoped>
  .checkin-detail-desc {
    font-size: 14px;
    color: rgba(var(--v-theme-on-surface), 0.8);
    white-space: pre-wrap;
    word-break: break-word;
    line-height: 1.6;
    max-height: calc(14px * 1.6 * 6);
    overflow-y: auto;
  }

  .checkin-detail-meta {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
    margin-top: 8px;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.55);
    flex-wrap: wrap;
  }

  .checkin-deadline-inline {
    display: inline-flex;
    align-items: center;
  }

  .checkin-lists {
    display: flex;
    gap: 16px;
    border: 1px solid rgba(var(--v-theme-on-surface), 0.1);
    border-radius: 8px;
    padding: 10px 12px;
    background: rgba(var(--v-theme-on-surface), 0.02);
  }

  .checkin-col {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
  }

  .checkin-col-title {
    flex-shrink: 0;
    font-size: 12px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.6);
    margin-bottom: 6px;
  }

  .checkin-col-body {
    max-height: 300px;
    overflow-y: auto;
  }

  .checkin-user-row {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 3px 0;
    font-size: 13px;
    min-width: 0;
  }

  .checkin-user-avatar {
    flex-shrink: 0;
  }

  .checkin-user-unsigned {
    opacity: 0.65;
  }

  .checkin-col-empty {
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.4);
    padding: 8px 0;
    text-align: center;
  }

  @media (max-width: 599px) {
    .checkin-lists {
      flex-direction: column;
    }
  }
</style>
