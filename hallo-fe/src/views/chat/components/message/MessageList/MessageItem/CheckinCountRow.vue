<template>
  <!-- 签到计数行：签到卡片下方，与消息列回复行同款（点击 → 详情）；非签到消息不渲染 -->
  <div v-if="seg" class="checkin-count-row" @click="openDetail">
    <div v-if="avatars !== null" class="checkin-count-avatars">
      <v-avatar
        v-if="avatars.length === 0"
        icon="mdi-account-outline"
        size="20"
        class="checkin-count-avatar checkin-count-avatar--empty"
      />
      <Avatar
        v-for="(u, i) in avatars"
        :key="u.uid"
        :text="u.nickname"
        :avatar="u.avatar"
        size="20"
        class="checkin-count-avatar"
        :style="{ marginLeft: i > 0 ? '-8px' : '0' }"
      />
    </div>
    <span class="checkin-count-text">
      {{ seg.completedCount ?? 0 }}/{{ seg.totalCount ?? 0 }} 已签到
    </span>
  </div>
</template>

<script setup lang="ts">
  import Avatar from '@/components/Avatar.vue'
  import type { Message } from '@/types/message'
  import { getCheckinSegment } from '@/utils/checkinUtil'
  import { openCheckinDetailDialog } from '@/views/chat/features/checkin/checkinDialogs'
  import { computed } from 'vue'

  const props = defineProps<{
    /** 消息本体：组件自行判断是否为签到消息，非签到消息不渲染 */
    message: Message
  }>()

  /** 消息中的签到段（无 → 整行不渲染） */
  const seg = computed(() => getCheckinSegment(props.message))

  /** 计数行头像：有已签成员 → 真实头像（前 3）；0 人 → 空数组（渲染占位头像，保持行布局稳定）；
   * 计数 > 0 但详情未拉取 → null（暂不显示头像区） */
  const avatars = computed(() => {
    const current = seg.value
    if (!current) return null
    const signed = current.signedUsers ?? []
    if (signed.length > 0) return signed.slice(0, 3)
    if ((current.completedCount ?? 0) === 0) return []
    return null
  })

  const openDetail = () => {
    const id = seg.value?.checkinId
    if (id) openCheckinDetailDialog(id)
  }
</script>

<style scoped>
  .checkin-count-row {
    display: flex;
    align-items: center;
    gap: 6px;
    margin-top: 4px;
    padding: 2px 8px 2px 0;
    border-radius: 10px;
    cursor: pointer;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.6);
    width: fit-content;
  }

  .checkin-count-row:hover {
    background: rgba(var(--v-theme-on-surface), 0.06);
    color: rgb(var(--v-theme-primary));
  }

  .checkin-count-avatars {
    display: flex;
    align-items: center;
    padding-left: 8px;
  }

  .checkin-count-avatar {
    border: 1px solid rgb(var(--v-theme-surface));
  }

  /* 0 人占位头像：中性灰，弱于真实头像 */
  .checkin-count-avatar--empty {
    background: rgba(var(--v-theme-on-surface), 0.08);
    color: rgba(var(--v-theme-on-surface), 0.4);
  }

  .checkin-count-text {
    white-space: nowrap;
  }
</style>
