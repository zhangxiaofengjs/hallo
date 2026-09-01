<template>
  <div v-if="items.length > 0" class="announcement-banner">
    <div v-for="item in items" :key="item.id" class="announcement-banner-inner" @click="$emit('view', item.id)">
      <div class="announcement-icon-box">
        <v-icon icon="mdi-bullhorn" size="16" />
      </div>
      <span class="announcement-text text-truncate">{{ item.content }}</span>
      <v-btn
        class="announcement-close-btn"
        icon="mdi-close"
        size="x-small"
        variant="plain"
        density="compact"
        @click.stop="$emit('read', item.id)"
      />
    </div>
  </div>
</template>

<script lang="ts" setup>
  import type { Announcement } from '@/types/announcement'

  defineProps<{
    items: Announcement[]
  }>()

  defineEmits<{
    view: [id: number]
    read: [id: number]
  }>()
</script>

<style scoped>
  .announcement-banner {
    padding: 0 12px;
    background: #fff8e1;
    border-left: 2px solid #f9a825;
    border-bottom: 1px solid rgba(249, 168, 37, 0.12);
    box-shadow: 0 1px 4px rgba(249, 168, 37, 0.06);
  }

  .announcement-banner-inner {
    display: flex;
    align-items: center;
    gap: 8px;
    margin: 0 -12px;
    padding: 6px 12px;
    min-height: 36px;
    cursor: pointer;
  }

  .announcement-banner-inner:hover {
    background: rgba(249, 168, 37, 0.08);
  }

  .announcement-banner-inner + .announcement-banner-inner {
    border-top: 1px solid rgba(249, 168, 37, 0.12);
  }

  .announcement-icon-box {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 26px;
    height: 26px;
    border-radius: 8px;
    background: rgba(249, 168, 37, 0.12);
    color: #f9a825;
    flex-shrink: 0;
  }

  .announcement-text {
    flex: 1;
    font-size: 13px;
    color: #6d4c00;
    line-height: 1.4;
    min-width: 0;
    user-select: none;
  }

  .announcement-close-btn {
    flex-shrink: 0;
    opacity: 0.45;
    transition: opacity 0.15s;
  }

  .announcement-close-btn:hover {
    opacity: 0.8;
  }

  /* 黑天模式：琥珀浅底横幅改暗色 */
  .v-theme--dark .announcement-banner {
    background: rgba(249, 168, 37, 0.08);
    border-left: 2px solid #f9a825;
    border-bottom: 1px solid rgba(249, 168, 37, 0.2);
  }
  .v-theme--dark .announcement-text {
    color: #ffd54f;
  }
</style>
