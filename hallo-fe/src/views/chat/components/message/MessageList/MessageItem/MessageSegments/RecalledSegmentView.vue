<template>
  <span class="message-recalled">
    <template v-if="isSelf">
      你撤回了一条消息
      <span v-if="canReEdit()" class="recalled-reedit-link" @click="onReEdit">重新编辑</span>
    </template>
    <!-- 群聊需要区分是谁撤回；单聊直接用「对方」，避免重复昵称 -->
    <template v-else-if="message.to.type === UserEnum.GROUP">
      {{ message.from.nickname }} 撤回了一条消息
    </template>
    <template v-else>对方撤回了一条消息</template>
  </span>
</template>

<script lang="ts" setup>
  import { RECALL_WINDOW_MS } from '@/constants/messageConstant'
  import { UserEnum } from '@/enums/userEnum'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import type { RecalledSegment } from '@/types/message'
  import { useSessionContext } from '@/views/chat/composables/session/sessionContext'
  import type { SegmentViewProps } from '@/views/chat/types/messageSegmentView'
  import { storeToRefs } from 'pinia'
  import { computed, nextTick } from 'vue'

  const props = defineProps<SegmentViewProps<RecalledSegment>>()

  const { user: loginUser } = storeToRefs(useLoginUserStore())
  const ctx = useSessionContext()

  const isSelf = computed(() => props.message.from.uid === loginUser.value?.uid)

  /** 撤回窗口内才提供「重新编辑」（本视图只在已撤回消息上渲染） */
  const canReEdit = () =>
    Date.now() - new Date(props.message.timestamp).getTime() < RECALL_WINDOW_MS

  /** 把原内容回填到输入区并聚焦 */
  const onReEdit = async () => {
    const input = ctx.chatInputRef.value
    input?.setSegments(props.message.content ?? [])
    await nextTick()
    input?.focus()
  }
</script>

<style scoped>
  .message-recalled {
    font-size: 13px;
    font-style: italic;
    color: rgba(var(--v-theme-on-surface), 0.55);
  }

  .recalled-reedit-link {
    font-style: normal;
    color: rgb(var(--v-theme-primary));
    cursor: pointer;
    margin-left: 8px;
  }

  .recalled-reedit-link:hover {
    filter: brightness(0.85);
    text-decoration: underline;
  }
</style>
