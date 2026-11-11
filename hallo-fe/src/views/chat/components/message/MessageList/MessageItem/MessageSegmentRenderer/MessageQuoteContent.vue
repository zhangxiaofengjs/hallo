<template>
  <div class="quote-content">
    <template v-for="(part, index) in parts" :key="index">
      <span v-if="part.type === MessageSegmentType.TEXT" class="quote-text">
        {{ asText(part).content }}
      </span>
      <template v-else-if="part.type === MessageSegmentType.IMAGE && asImage(part).url">
        <br v-if="isBlockImageStart(part) && index > 0" />
        <img
          class="quote-image"
          :src="asImage(part).url"
          :alt="asImage(part).fileName || '图片'"
          loading="lazy"
          @load="emit('imageLoaded')"
          @error="onImageError"
        />
        <br v-if="isBlockImageGroupEnd(index) && index < parts.length - 1" />
      </template>
      <div v-else-if="part.type === MessageSegmentType.FILE" class="quote-file">
        {{ asFile(part).fileName ? `[文件] ${asFile(part).fileName}` : '[文件]' }}
      </div>
      <div v-else-if="part.type === MessageSegmentType.QUOTE" class="quote-nested">
        <div class="quote-nested-header">
          <span class="quote-nested-name">
            {{ asQuote(part).fromNickname || asQuote(part).fromUid }}
          </span>
          <span v-if="quoteTime(asQuote(part))" class="quote-nested-time">
            {{ quoteTime(asQuote(part)) }}
          </span>
        </div>
        <MessageQuoteContent
          :segments="asQuote(part).content"
          @image-loaded="emit('imageLoaded')"
        />
      </div>
      <!-- 引用文字保留 markdown（粗体/链接/代码）；单段时按行内渲染，便于与图片同排 -->
      <span
        v-else-if="
          part.type === MessageSegmentType.MARKDOWN && markdownInfo(asMarkdown(part).content).inline
        "
        class="quote-markdown-inline"
        v-html="markdownInfo(asMarkdown(part).content).html"
      />
      <div
        v-else-if="part.type === MessageSegmentType.MARKDOWN"
        class="quote-markdown"
        v-html="markdownInfo(asMarkdown(part).content).html"
      />
    </template>
  </div>
</template>

<script setup lang="ts">
  import { MessageSegmentType } from '@/enums/messageEnum'
  import type {
    FileSegment,
    ImageSegment,
    MarkdownSegment,
    MessageSegment,
    QuoteSegment,
    TextSegment,
  } from '@/types/message'
  import { formatMessageTime } from '@/utils/chatTimeUtil'
  import { renderMarkdownInfo } from '@/utils/markdownRenderer'
  import { normalizeQuoteContent } from '@/utils/messageTextUtil'
  import { computed } from 'vue'

  defineOptions({ name: 'MessageQuoteContent' })

  const props = defineProps<{
    /** 引用快照段数组（MARKDOWN/IMAGE/FILE/QUOTE） */
    segments: MessageSegment[]
  }>()

  const emit = defineEmits<{
    /** 图片加载完成：父级据此重新钉住消息列表底部 */
    imageLoaded: []
  }>()

  const parts = computed(() => normalizeQuoteContent(props.segments))

  const asText = (s: MessageSegment) => s as TextSegment
  const asImage = (s: MessageSegment) => s as ImageSegment
  const asFile = (s: MessageSegment) => s as FileSegment
  const asMarkdown = (s: MessageSegment) => s as MarkdownSegment
  const asQuote = (s: MessageSegment) => s as QuoteSegment
  const quoteTime = (quote: QuoteSegment) => formatMessageTime(quote.timestamp)
  const markdownInfo = (content: string) => renderMarkdownInfo(content)

  /** 图片组：组首 block=true 另起一行；组内后续图片 block=false 保持同行 */
  const imageGroupStart = (index: number) => {
    if ((parts.value[index] as ImageSegment).block) return index
    let start = index
    while (start > 0 && parts.value[start - 1].type === MessageSegmentType.IMAGE) {
      start -= 1
      if ((parts.value[start] as ImageSegment).block) break
    }
    return start
  }
  const isBlockImageStart = (part: MessageSegment) =>
    part.type === MessageSegmentType.IMAGE && Boolean((part as ImageSegment).block)
  const isBlockImageGroup = (index: number) =>
    Boolean((parts.value[imageGroupStart(index)] as ImageSegment).block)
  const isBlockImageGroupEnd = (index: number) => {
    const part = parts.value[index]
    if (part.type !== MessageSegmentType.IMAGE) return false
    const next = parts.value[index + 1]
    if (next?.type === MessageSegmentType.IMAGE) return false
    return isBlockImageGroup(index)
  }

  /** 快照图片加载失败：换成固定尺寸文字占位，避免原生破图错位 */
  const onImageError = (event: Event) => {
    const img = event.target as HTMLImageElement | null
    if (!img) return
    const holder = document.createElement('span')
    holder.className = 'quote-image-broken'
    holder.textContent = img.alt || '图片已失效'
    img.replaceWith(holder)
    emit('imageLoaded')
  }
</script>

<style scoped>
  .quote-content {
    font-size: 13px;
    line-height: 1.5;
    color: rgba(var(--v-theme-on-surface), 0.72);
    word-break: break-word;
  }
  .quote-text {
    white-space: pre-wrap;
  }
  .quote-image {
    max-width: 100%;
    max-height: 100px;
    margin: 1px 2px;
    border-radius: 4px;
    vertical-align: bottom;
    display: inline-block;
  }
  .quote-file {
    display: block;
    color: rgba(var(--v-theme-on-surface), 0.62);
  }
  .quote-nested {
    margin: 4px 0;
    padding: 3px 8px;
    border-left: 2px solid rgba(var(--v-theme-primary), 0.35);
    background: rgba(var(--v-theme-primary), 0.05);
    border-radius: 3px;
    color: rgba(var(--v-theme-on-surface), 0.62);
  }
  .quote-nested-header {
    display: flex;
    align-items: baseline;
    gap: 6px;
    margin-bottom: 2px;
  }
  .quote-nested-name {
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    font-size: 12px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.76);
  }
  .quote-nested-time {
    flex-shrink: 0;
    font-size: 11px;
    color: rgba(var(--v-theme-on-surface), 0.45);
  }
  /* 引用文字 markdown：块级（多段/列表/代码/引用） */
  .quote-markdown :deep(p) {
    margin: 2px 0;
    font-size: 13px;
    line-height: 1.5;
  }
  .quote-markdown-inline {
    white-space: normal;
  }
  .quote-markdown :deep(a),
  .quote-markdown-inline :deep(a) {
    color: rgb(var(--v-theme-primary));
    text-decoration: none;
    word-break: break-all;
  }
  .quote-markdown :deep(a:hover),
  .quote-markdown-inline :deep(a:hover) {
    text-decoration: underline;
  }
  .quote-markdown :deep(img),
  .quote-markdown-inline :deep(img) {
    max-width: 100%;
    max-height: 100px;
    border-radius: 4px;
    vertical-align: bottom;
  }
  .quote-markdown :deep(blockquote) {
    margin: 2px 0;
    padding: 2px 8px;
    border-left: 2px solid rgba(var(--v-theme-primary), 0.35);
    background: rgba(var(--v-theme-primary), 0.05);
    color: rgba(var(--v-theme-on-surface), 0.62);
  }
  .quote-markdown :deep(code),
  .quote-markdown-inline :deep(code) {
    border-radius: 3px;
    background: rgba(var(--v-theme-on-surface), 0.06);
    padding: 1px 4px;
    font-family: 'Cascadia Code', Consolas, 'Courier New', monospace;
    font-size: 0.92em;
  }
  .quote-markdown :deep(> :first-child) {
    margin-top: 0;
  }
  .quote-markdown :deep(> :last-child) {
    margin-bottom: 0;
  }
</style>

<style>
  /* 运行时创建、不带 scoped 属性，放全局样式 */
  .quote-image-broken {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    box-sizing: border-box;
    min-width: 120px;
    min-height: 90px;
    max-width: 100%;
    padding: 6px 10px;
    border-radius: 6px;
    background: rgba(0, 0, 0, 0.05);
    color: rgba(0, 0, 0, 0.38);
    font-size: 12px;
    text-align: center;
    vertical-align: bottom;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .v-theme--dark .quote-image-broken {
    background: rgba(255, 255, 255, 0.06);
    color: rgba(255, 255, 255, 0.4);
  }
</style>
