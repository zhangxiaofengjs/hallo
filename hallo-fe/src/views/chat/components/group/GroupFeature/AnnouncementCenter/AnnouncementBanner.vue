<template>
  <div v-if="items.length > 0" class="announcement-banner">
    <div
      v-for="item in items"
      :key="item.id"
      class="announcement-banner-inner"
      @click="$emit('view', item.id)"
    >
      <div class="announcement-icon-box">
        <v-icon icon="mdi-bullhorn" size="16" />
      </div>
      <span class="announcement-text text-truncate">{{ item.content }}</span>
    </div>
    <div v-if="totalCount > 3" class="announcement-banner-more" @click="$emit('list')">
      <span class="text-truncate">还有 {{ totalCount - 3 }} 条未读 ></span>
    </div>
  </div>
</template>

<script lang="ts" setup>
  import type { Announcement } from '@/types/announcement'
  import { defineEmits, defineProps } from 'vue'

  defineProps<{
    items: Announcement[]
    totalCount: number
  }>()

  defineEmits<{
    view: [id: number]
    list: []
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

  .announcement-banner-more {
    display: flex;
    align-items: center;
    gap: 4px;
    margin: 0 -12px;
    padding: 5px 12px;
    border-top: 1px solid rgba(249, 168, 37, 0.12);
    font-size: 12px;
    color: #f9a825;
    cursor: pointer;
  }

  .announcement-banner-more:hover {
    background: rgba(249, 168, 37, 0.08);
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
  .v-theme--dark .announcement-banner-more {
    color: #ffd54f;
  }
</style>
