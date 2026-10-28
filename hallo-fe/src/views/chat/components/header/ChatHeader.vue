<template>
  <v-card-title class="chat-header-bar pa-2 d-flex align-center flex-grow-0 flex-shrink-0">
    <v-icon
      :icon="isGroup ? 'mdi-account-group' : 'mdi-account'"
      color="primary"
      size="22"
      class="mr-2"
    />
    <div class="flex-grow-1 d-flex align-baseline gap-2 chat-header-title-wrap">
      <div class="chat-header-name">{{ user?.nickname }}</div>
      <!-- 群在线人数胶囊占位 -->
      <div
        ref="groupCountSlot"
        class="text-caption text-medium-emphasis text-left chat-header-status"
      ></div>
    </div>
    <!-- 群操作按钮占位 -->
    <div ref="groupActionsSlot" class="d-flex chat-header-actions"></div>
  </v-card-title>
  <v-divider></v-divider>
  <!-- 群功能宿主 -->
  <GroupFeature
    ref="groupFeatureRef"
    v-if="isGroup"
    :user="user"
    :actions-target="groupActionsSlot"
    :count-target="groupCountSlot"
    @announcement-updated="$emit('announcement-updated', $event)"
    @announcement-deleted="$emit('announcement-deleted', $event)"
    @checkin-history="$emit('checkin-history')"
  />
</template>

<script lang="ts" setup>
  import { UserEnum } from '@/enums/userEnum'
  import type { User } from '@/types/user'
  import GroupFeature from '@/views/chat/components/group/GroupFeature.vue'
  import { computed, ref } from 'vue'

  /** 聊天头部：展示名字，群功能（含在线人数胶囊）由 GroupFeature 承载 */
  const props = defineProps<{
    user: User | undefined
  }>()

  defineEmits<{
    'announcement-updated': [oldMessageId: number]
    'announcement-deleted': [announcementId: number]
    'checkin-history': []
  }>()

  const isGroup = computed(() => props.user?.type === UserEnum.GROUP)
  // 群功能宿主 ref
  const groupFeatureRef = ref<InstanceType<typeof GroupFeature>>()
  // 在线人数胶囊占位
  const groupCountSlot = ref<HTMLElement | null>(null)
  // 群操作按钮占位
  const groupActionsSlot = ref<HTMLElement | null>(null)

  // 暴露宿主 API 给父级
  defineExpose({ groupFeature: groupFeatureRef })
</script>

<style scoped>
  /* ===== 聊天头部（单行紧凑布局）===== */
  .chat-header-bar {
    height: 50px;
  }

  .chat-header-title-wrap {
    min-width: 0;
  }

  .chat-header-name {
    font-size: 18px;
    font-weight: 600;
    line-height: 1.5;
    min-width: 0;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .chat-header-status {
    flex-shrink: 0;
    line-height: 1.2;
    white-space: nowrap;
    align-self: center;
  }

</style>
