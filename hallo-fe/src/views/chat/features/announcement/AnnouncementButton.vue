<template>
  <v-btn icon="mdi-bullhorn" color="primary" variant="text" title="群公告" @click="handleClick" />
</template>

<script lang="ts" setup>
  import { openAnnouncementListDialog } from '@/views/chat/features/announcement/announcementDialogs'

  /** 群公告入口：点击打开公告列表 */
  const handleClick = () => openAnnouncementListDialog()
</script>
