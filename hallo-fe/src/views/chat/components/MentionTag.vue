<template>
  <span class="mention-tag" :class="{ 'mention-self': isSelf }">
    @{{ displayName }}
  </span>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { storeToRefs } from 'pinia'

const props = defineProps<{ userUid: string; nickname?: string }>()
const { user: loginUser } = storeToRefs(useLoginUserStore())
const displayName = computed(() => props.nickname || props.userUid)
const isSelf = computed(() => props.userUid === loginUser.value?.uid)
</script>

<style scoped>
.mention-tag {
  color: #1976d2;
  background: #e3f2fd;
  padding: 0 2px;
  border-radius: 2px;
  font-weight: 500;
}
.mention-self {
  background: #fff3e0;
  color: #e65100;
}
</style>
