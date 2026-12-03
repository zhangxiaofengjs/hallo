<template>
  <div
    class="announcement-card"
    :class="{ 'announcement-card--clickable': isClickable }"
    @click="handleClick"
  >
    <!-- 标题栏：喇叭图标 + 群公告 -->
    <div class="d-flex align-center">
      <v-icon icon="mdi-bullhorn" size="20" class="mr-1" color="primary" />
      <span class="text-body-2 announcement-title" style="line-height: 1.2">群公告</span>
    </div>
    <!-- 内容区：公告内容（最多3行截断） -->
    <div class="text-body-2 announcement-content mt-1">
      {{ seg.content || '' }}
    </div>
  </div>
</template>

<script setup lang="ts">
  import type { AnnouncementSegment } from '@/types/message'
  import { openAnnouncementDetailDialog } from '@/views/chat/features/announcement/announcementDialogs'
  import type { SegmentViewProps } from '@/views/chat/types/messageSegmentView'
  import { computed } from 'vue'

  const props = defineProps<SegmentViewProps<AnnouncementSegment>>()

  /** 是否可点击查看公告详情：有公告 id 即可（已删除的公告点击不响应） */
  const isClickable = computed(() => !!props.seg.announcementId)

  /** 点击公告卡片：已删除或无 id 忽略 */
  const handleClick = () => {
    if (props.seg.deleted === 1 || !props.seg.announcementId) return
    openAnnouncementDetailDialog(props.seg.announcementId)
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
</style>
