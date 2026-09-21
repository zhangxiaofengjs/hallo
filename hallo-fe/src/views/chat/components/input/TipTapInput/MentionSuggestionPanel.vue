<template>
  <div ref="panelEl" class="mention-panel h-scrollbar" @mousedown.prevent>
    <div
      v-for="(item, i) in items"
      :key="item.id"
      class="mention-item"
      :class="{ 'mention-item-active': i === activeIndex }"
      @mousedown.prevent="$emit('select', item)"
      @mouseenter="$emit('hover', i)"
    >
      <template v-if="item.mentionAll">
        <v-icon icon="mdi-account-group-outline" size="22" class="mention-item-icon" />
        <span class="mention-item-name">{{ item.nickname }}</span>
      </template>
      <template v-else>
        <v-avatar
          size="22"
          class="mention-item-avatar"
          :color="toolService.getAvatarColor(item.uid ?? '')"
        >
          <v-img v-if="item.avatar" :src="item.avatar" />
          <span v-else class="mention-avatar-text">
            {{ (item.nickname || '?').slice(0, 1) }}
          </span>
        </v-avatar>
        <span class="mention-item-name">{{ item.nickname }}</span>
        <span class="mention-item-account">@{{ item.account }}</span>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
  import toolService from '@/utils/toolUtil'
  import { ref } from 'vue'

  interface MentionSuggestionItem {
    id: string
    nickname: string
    account?: string
    avatar?: string
    uid?: string
    mentionAll?: boolean
  }

  defineProps<{
    items: MentionSuggestionItem[]
    activeIndex: number
  }>()

  defineEmits<{
    select: [item: MentionSuggestionItem]
    hover: [index: number]
  }>()

  const panelEl = ref<HTMLDivElement | null>(null)

  defineExpose({
    get element() {
      return panelEl.value ?? undefined
    },
  })
</script>

<style scoped>
  .mention-panel {
    width: fit-content;
    min-width: 160px;
    max-width: 240px;
    max-height: 150px;
    overflow-y: auto;
    background: rgb(var(--v-theme-surface));
    border: 1px solid rgba(var(--v-theme-on-surface), 0.12);
    border-radius: 8px;
    box-shadow: 0 4px 16px rgba(0, 0, 0, 0.12);
    padding: 4px;
  }

  .mention-item {
    display: flex;
    align-items: center;
    padding: 4px 8px;
    border-radius: 6px;
    cursor: pointer;
    font-size: 13px;
    white-space: nowrap;
  }

  .mention-item-active {
    background: rgba(var(--v-theme-primary), 0.08);
  }

  .mention-item-icon {
    margin-right: 6px;
    color: rgb(var(--v-theme-primary));
    flex-shrink: 0;
  }

  .mention-item-avatar {
    margin-right: 6px;
    flex-shrink: 0;
  }

  .mention-item-name {
    font-weight: 500;
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .mention-item-account {
    margin-left: 4px;
    font-size: 11px;
    color: rgba(var(--v-theme-on-surface), 0.45);
    flex-shrink: 0;
  }

  .mention-avatar-text {
    width: 100%;
    height: 100%;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 12px;
    background: rgba(var(--v-theme-on-surface), 0.08);
  }
</style>
