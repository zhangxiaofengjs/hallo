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
  font-weight: 500;
}
.mention-self {
  background: #fff3e0;
  color: #e65100;
}
.v-theme--dark .mention-self {
  background: rgba(255, 152, 0, 0.18);
  color: #ffb74d;
}
</style>
