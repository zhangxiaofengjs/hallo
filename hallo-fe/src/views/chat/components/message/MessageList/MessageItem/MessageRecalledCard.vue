<template>
  <!-- 已撤回消息卡片：居中展示；本用户撤回可「重新编辑」 -->
  <v-card flat class="recalled-card" style="max-width: fit-content" @contextmenu.prevent>
    <v-card-text class="py-1 px-3 text-caption text-grey text-center">
      <template v-if="message.from.uid === loginUser?.uid">
        你撤回了一条消息
        <span
          v-if="canReEdit(message)"
          class="recalled-reedit-link"
          @click="emit('re-edit', message)"
        >
          重新编辑
        </span>
      </template>
      <template v-else="message.to.type === UserEnum.GROUP">
        {{ message.from.nickname }} 撤回了一条消息
      </template>
    </v-card-text>
  </v-card>
</template>

<script lang="ts" setup>
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import type { Message } from '@/types/message'
  import { useMessageRecall } from '@/views/chat/composables/message/useMessageRecall'
  import { storeToRefs } from 'pinia'

  defineProps<{
    message: Message
  }>()

  const emit = defineEmits<{
    're-edit': [message: Message]
  }>()

  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)

  /** 复用撤回窗口的「重新编辑」判定（卡片仅在已撤回分支渲染，status 由父级保证） */
  const { canReedit: canReEdit } = useMessageRecall()
</script>

<style scoped>
  .recalled-card {
    opacity: 0.65;
    border-radius: 8px;
    border: 1px dashed #ccc !important;
    background-color: #f5f5f5 !important;
  }

  .recalled-reedit-link {
    color: rgb(var(--v-theme-primary));
    cursor: pointer;
    margin-left: 8px;
  }

  .recalled-reedit-link:hover {
    filter: brightness(0.85);
    text-decoration: underline;
  }

  /* ===== 黑天模式：硬编码浅色覆盖为暗色，保证黑底上可读 ===== */
  .v-theme--dark .recalled-card {
    border: 1px dashed rgba(255, 255, 255, 0.3) !important;
    background-color: rgba(255, 255, 255, 0.06) !important;
  }
</style>
