<template>
  <div class="announcement-card" :class="{ 'announcement-card--clickable': isClickable }" @click="handleClick">
    <!-- 标题栏：喇叭图标 + 群公告 -->
    <div class="d-flex align-center">
      <v-icon icon="mdi-bullhorn" size="20" class="mr-1" :color="isDeleted ? 'grey' : 'primary'" />
      <span class="text-body-2 announcement-title" style="line-height: 1.2">群公告</span>
    </div>
    <!-- 内容区：公告内容（最多3行截断） -->
    <div class="text-body-2 announcement-content mt-1">
      {{ segment?.content || '' }}
    </div>
    <!-- 已删除：分隔线 + 提示 -->
    <template v-if="isDeleted">
      <hr class="announcement-separator" />
      <div class="text-body-2 announcement-deleted-text">公告已删除</div>
    </template>
  </div>
</template>

<script setup lang="ts">
  import { MessageSegmentType } from '@/enums/messageEnum'
  import type { AnnouncementSegment, Message } from '@/types/message'
  import { computed } from 'vue'

  const props = defineProps<{
    message: Message
  }>()

  /** 提取消息中的群公告卡片消息片段（无则 null） */
  const segment = computed<AnnouncementSegment | null>(() => {
    const seg = (props.message.content ?? []).find(
      (s): s is AnnouncementSegment => s.type === MessageSegmentType.ANNOUNCEMENT
    )
    return seg ?? null
  })

  const isDeleted = computed(() => segment.value?.deleted === 1)

  /** 是否可点击查看公告详情：未删除且有公告 id */
  const isClickable = computed(() => !!segment.value?.announcementId && !isDeleted.value)

  const emit = defineEmits<{
    /** 点击未删除的公告 → 请求打开公告详情 */
    'announcement-click': [announcementId: number]
  }>()

  /** 点击公告卡片：已删除或无 id 不发事件 */
  const handleClick = () => {
    const seg = segment.value
    if (!seg || seg.deleted === 1 || !seg.announcementId) return
    emit('announcement-click', seg.announcementId)
  }
</script>

<style scoped>
  .announcement-card--clickable {
    cursor: pointer;
  }

  .announcement-title {
    font-size: 15px !important;
    white-space: pre-wrap;
    word-break: break-word;
  }

  .announcement-content {
    font-size: 15px !important;
    white-space: pre-wrap;
    word-break: break-word;
    display: -webkit-box;
    -webkit-line-clamp: 3;
    -webkit-box-orient: vertical;
    line-clamp: 3;
    overflow: hidden;
  }

  .announcement-separator {
    margin: 4px 0;
    border: none;
    border-top: 1px solid #ddd;
  }

  .announcement-deleted-text {
    font-size: 15px !important;
    white-space: pre-wrap;
    word-break: break-word;
    color: #aaa;
  }

  /* 黑天模式：分隔线改浅暗色 */
  .v-theme--dark .announcement-separator {
    border-top: 1px solid rgba(255, 255, 255, 0.15);
  }
</style>
