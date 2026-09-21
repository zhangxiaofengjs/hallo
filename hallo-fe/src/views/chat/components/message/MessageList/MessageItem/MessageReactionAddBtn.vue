<template>
  <div
    class="reaction-add-btn"
    :class="{ 'reaction-add-btn--hidden': !show }"
    @click="$emit('click', $event)"
  >
    <v-icon icon="mdi-emoticon-outline" size="small" />
  </div>
</template>

<script lang="ts" setup>
  defineProps<{
    show: boolean
  }>()

  defineEmits<{
    click: [event: MouseEvent]
  }>()
</script>

<style scoped>
  .reaction-add-btn {
    display: flex;
    align-items: center;
    justify-content: center;
    flex-shrink: 0;
    color: rgba(var(--v-theme-on-surface), 0.5);
    cursor: pointer;
    transition: opacity 0.15s ease;
  }
  .reaction-add-btn:hover {
    color: rgba(var(--v-theme-on-surface), 0.8);
  }
  .reaction-add-btn--hidden {
    opacity: 0;
    visibility: hidden;
  }
</style>
