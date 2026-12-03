<template>
  <!-- @所有人 也对自己高亮 -->
  <span v-if="isMentionAll" class="mention-tag mention-self">@所有人</span>
  <span v-else class="mention-tag" :class="{ 'mention-self': isMentionSelf }">
    {{ mentionText }}
  </span>
</template>

<script lang="ts" setup>
  import { MessageSegmentType } from '@/enums/messageEnum'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import type { MentionAllSegment, MentionSegment } from '@/types/message'
  import type { SegmentViewProps } from '@/views/chat/types/messageSegmentView'
  import { storeToRefs } from 'pinia'
  import { computed } from 'vue'

  const props = defineProps<SegmentViewProps<MentionSegment | MentionAllSegment>>()

  const isMentionAll = computed(() => props.seg.type === MessageSegmentType.MENTION_ALL)

  /** @ 段昵称：发送时写入的昵称，缺失时兜底 uid */
  const mentionText = computed(() => {
    const seg = props.seg
    if (seg.type !== MessageSegmentType.MENTION) return ''
    return `@${seg.nickname || seg.userUid}`
  })

  /** 当前登录用户：渲染 @ 时判断是否指向自己（与 @所有人 同样高亮） */
  const { user: loginUser } = storeToRefs(useLoginUserStore())
  const isMentionSelf = computed(
    () =>
      props.seg.type === MessageSegmentType.MENTION && props.seg.userUid === loginUser.value?.uid
  )
</script>

<style scoped>
  /* @提醒：与输入框中的 @ 节点同款高亮 */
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
