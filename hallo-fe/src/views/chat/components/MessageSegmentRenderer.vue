<template>
  <div class="segment-list">
    <template v-for="(seg, si) in segments" :key="si">
      <!-- 图片（每张单独一行） -->
      <div v-if="seg.type === MessageSegmentType.IMAGE" class="segment-block">
        <MessageImageBubble
          :attachment="asImage(seg)"
          @click="$emit('lightbox', asImage(seg).fileUid)"
          @loaded="$emit('imageLoaded')"
        />
      </div>
      <!-- 文本（与 @ 提醒同为行内内容，流式排布在同一行） -->
      <span v-else-if="seg.type === MessageSegmentType.TEXT" class="text-body-2 message-text">
        <template v-for="(urlSeg, j) in parseUrls(asText(seg).content)" :key="j">
          <!-- tabindex="-1"：禁止链接获得焦点。窗口重新聚焦时 Chrome 的焦点恢复机制会选中消息列表内的可聚焦元素并 scroll-into-view，
               导致聊天容器自动滚到底部（消息历史里含链接时必现）。鼠标点击不受影响，仅失去键盘 Tab 可达性。 -->
          <a
            v-if="urlSeg.type === 'url'"
            :href="urlSeg.value"
            target="_blank"
            rel="noopener noreferrer"
            class="message-link"
            tabindex="-1"
          >
            {{ urlSeg.value }}
          </a>
          <span v-else>{{ urlSeg.value }}</span>
        </template>
      </span>
      <!-- 文件（独占一行） -->
      <div v-else-if="seg.type === MessageSegmentType.FILE" class="segment-block">
        <MessageFileCard
          :attachment="asFile(seg)"
        />
      </div>
      <!-- @提醒（与文本同为行内内容，流式排布） -->
      <MentionTag
        v-else-if="seg.type === MessageSegmentType.MENTION"
        :user-uid="asMention(seg).userUid"
        :nickname="mentionNickname(asMention(seg))"
      />
      <!-- @所有人 -->
      <MentionTag v-else-if="seg.type === MessageSegmentType.MENTION_ALL" mention-all />
    </template>
    <!-- 发送状态图标：始终渲染在整条消息内容的末尾（行内内容后跟随 / 图片文件下方右对齐） -->
    <span
      v-if="$slots.trailing"
      class="segment-trailing"
      :class="{ 'segment-trailing-inline': isLastSegmentInline }"
    >
      <slot name="trailing" />
    </span>
  </div>
</template>

<script setup lang="ts">
import { MessageSegmentType } from '@/enums/messageEnum'
import type { FileSegment, ImageSegment, MentionSegment, MessageSegment, TextSegment } from '@/types/message'
import MessageFileCard from '@/views/chat/components/file/MessageFileCard.vue'
import MessageImageBubble from '@/views/chat/components/file/MessageImageBubble.vue'
import MentionTag from '@/views/chat/components/MentionTag.vue'
import { computed } from 'vue'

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
  /** 群成员 uid → 昵称 映射（渲染 @ 时把历史消息的 uid 解析回昵称） */
  memberNameMap?: Record<string, string>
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

/** @ 段昵称：发送时填的昵称 > 群成员表解析 > 兜底 uid */
const mentionNickname = (seg: MentionSegment) =>
  seg.nickname || props.memberNameMap?.[seg.userUid] || ''

/** 最后一段是否为行内内容（文本/@提醒）：是则图标紧跟行内内容；否则为图片/文件独占一行，图标在下方右对齐 */
const isLastSegmentInline = computed(() => {
  const last = props.segments[props.segments.length - 1]
  return (
    !!last &&
    (last.type === MessageSegmentType.TEXT ||
      last.type === MessageSegmentType.MENTION ||
      last.type === MessageSegmentType.MENTION_ALL)
  )
})
</script>

<style scoped>
.segment-list {
  /* 块级流式布局：文本/@ 提醒（行内元素）自然排布在同一行；图片/文件由 .segment-block 独占一行 */
  display: block;
}
/* 图片/文件段：独占一行，垂直间距由 margin 提供（相邻块 margin 折叠，效果与原来 gap 一致） */
.segment-block {
  display: block;
  margin: 8px 0;
}
.segment-block:first-child {
  margin-top: 0;
}
.segment-block:last-child {
  margin-bottom: 0;
}
.message-text {
  /* 气泡内字体统一 15px：text-body-2 带 !important 的 14px，需用 !important 覆盖 */
  font-size: 15px !important;
  white-space: pre-wrap;
  word-break: break-word;
}
.segment-trailing {
  display: block;
  text-align: right;
}
.segment-trailing-inline {
  display: inline;
}
.message-link {
  color: rgb(var(--v-theme-primary));
  text-decoration: underline;
  cursor: pointer;
}
.message-link:hover {
  filter: brightness(0.85);
}
</style>
