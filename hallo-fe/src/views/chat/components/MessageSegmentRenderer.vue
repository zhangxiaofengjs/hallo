<template>
  <div class="segment-list">
    <template v-for="(seg, si) in segments" :key="si">
      <!-- 图片（每张单独一行） -->
      <MessageImageBubble
        v-if="seg.type === MessageSegmentType.IMAGE"
        :attachment="asImage(seg)"
        @click="$emit('lightbox', asImage(seg).fileUid)"
        @loaded="$emit('imageLoaded')"
      />
      <!-- 文本 -->
      <span v-else-if="seg.type === MessageSegmentType.TEXT" class="text-body-2 message-text">
        <template v-for="(urlSeg, j) in parseUrls(asText(seg).content)" :key="j">
          <a
            v-if="urlSeg.type === 'url'"
            :href="urlSeg.value"
            target="_blank"
            rel="noopener noreferrer"
            class="message-link"
          >
            {{ urlSeg.value }}
          </a>
          <span v-else>{{ urlSeg.value }}</span>
        </template>
        <!-- 发送状态图标，紧跟在最后一行文本 -->
        <slot v-if="isLastTextSegment(si)" name="trailing" />
      </span>
      <!-- 文件 -->
      <MessageFileCard
        v-else-if="seg.type === MessageSegmentType.FILE"
        :attachment="asFile(seg)"
      />
      <!-- @提醒 -->
      <MentionTag
        v-else-if="seg.type === MessageSegmentType.MENTION"
        :user-uid="asMention(seg).userUid"
        :nickname="asMention(seg).nickname"
      />
    </template>
    <!-- 纯图片/文件无文本时，图标兜底显示 -->
    <span v-if="hasNoText && $slots.trailing" class="segment-trailing">
      <slot name="trailing" />
    </span>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { MessageSegmentType } from '@/enums/messageEnum'
import type { MessageSegment, ImageSegment, FileSegment, TextSegment, MentionSegment } from '@/types/message'
import MessageImageBubble from '@/views/chat/components/file/MessageImageBubble.vue'
import MessageFileCard from '@/views/chat/components/file/MessageFileCard.vue'
import MentionTag from '@/views/chat/components/MentionTag.vue'

interface TextSegmentUrl {
  type: 'text' | 'url'
  value: string
}

const URL_REGEX = /(https?:\/\/[^\s]+)/g

const parseUrls = (text: string): TextSegmentUrl[] => {
  const parts: TextSegmentUrl[] = []
  let lastIndex = 0
  let match: RegExpExecArray | null
  while ((match = URL_REGEX.exec(text)) !== null) {
    if (match.index > lastIndex) {
      parts.push({ type: 'text', value: text.slice(lastIndex, match.index) })
    }
    parts.push({ type: 'url', value: match[1] })
    lastIndex = URL_REGEX.lastIndex
  }
  if (lastIndex < text.length) {
    parts.push({ type: 'text', value: text.slice(lastIndex) })
  }
  return parts
}

const props = defineProps<{
  segments: MessageSegment[]
}>()

defineEmits<{
  lightbox: [fileUid: string]
  imageLoaded: []
}>()

// 类型守卫
const asImage = (s: MessageSegment) => s as ImageSegment
const asFile = (s: MessageSegment) => s as FileSegment
const asText = (s: MessageSegment) => s as TextSegment
const asMention = (s: MessageSegment) => s as MentionSegment

/** 是否是最后一个文本 segment */
const isLastTextSegment = (index: number) => {
  for (let j = props.segments.length - 1; j >= 0; j--) {
    if (props.segments[j].type === MessageSegmentType.TEXT) {
      return j === index
    }
  }
  return false
}

/** 是否没有任何文本 segment */
const hasNoText = computed(() => {
  return !props.segments.some((s) => s.type === MessageSegmentType.TEXT)
})
</script>

<style scoped>
.segment-list {
  display: inline-flex;
  flex-direction: column;
  gap: 8px;
}
.message-text {
  white-space: pre-wrap;
  word-break: break-word;
}
.segment-trailing {
  align-self: flex-end;
}
.message-link {
  color: #1976d2;
  text-decoration: underline;
  cursor: pointer;
}
.message-link:hover {
  color: #1565c0;
}
</style>
