<template>
  <span class="mention-tag" :class="{ 'mention-self': isSelf }">@{{ displayName }}</span>
</template>

<script setup lang="ts">
import { useLoginUserStore } from '@/stores/loginUserStore';
import { storeToRefs } from 'pinia';
import { computed } from 'vue';

const props = defineProps<{
  userUid?: string
  nickname?: string
  /** @所有人 标记 */
  mentionAll?: boolean
}>()
const { user: loginUser } = storeToRefs(useLoginUserStore())
const displayName = computed(() => (props.mentionAll ? '所有人' : props.nickname || props.userUid || ''))
const isSelf = computed(() => props.mentionAll || props.userUid === loginUser.value?.uid)
</script>

<style scoped>
.mention-tag {
  color: rgb(var(--v-theme-primary));
  background: rgba(var(--v-theme-primary), 0.1);
  padding: 0 2px;
  border-radius: 2px;
}
.mention-self {
  background: #fff3e0;
  color: #e65100;
}
/* 黑天模式：@自己/所有人的橙底高亮改用暗色透明底 + 亮橙字 */
.v-theme--dark .mention-self {
  background: rgba(230, 81, 0, 0.22);
  color: #ffb74d;
}
</style>
