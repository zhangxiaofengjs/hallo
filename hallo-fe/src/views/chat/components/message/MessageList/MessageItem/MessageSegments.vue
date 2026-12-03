<template>
  <div class="segment-list">
    <template v-for="(item, si) in plan" :key="si">
      <!-- 图片组边界：block=true 的组首前、组末后各断一行；行内内容随文字流排布 -->
      <br v-if="item.breakBefore" />
      <component
        v-if="SEGMENT_VIEWS[item.seg.type]"
        :is="SEGMENT_VIEWS[item.seg.type]"
        v-bind="segmentProps(item)"
      />
      <br v-if="item.breakAfter" />
    </template>
    <!-- 流式气泡：内容生成中的三点动画（容器状态，不参与段排版） -->
    <span v-if="isStreamingMessage(message)" class="thinking-dots">
      <span class="thinking-dot"></span>
      <span class="thinking-dot"></span>
      <span class="thinking-dot"></span>
    </span>
  </div>
</template>

<script lang="ts" setup>
  import { MessageSegmentType, MessageStatus } from '@/enums/messageEnum'
  import type {
    ImageSegment,
    MarkdownSegment,
    Message,
    MessageSegment,
    RecalledSegment,
  } from '@/types/message'
  import { renderMarkdownInfo } from '@/utils/markdownRenderer'
  import { messageSegmentViews } from '@/views/chat/features/index'
  import type { SegmentViewProps } from '@/views/chat/types/messageSegmentView'
  import { isStreamingMessage } from '@/views/chat/domain/streamingMessage'
  import { computed, type Component } from 'vue'
  import FileSegmentView from './MessageSegments/FileSegmentView.vue'
  import ImageSegmentView from './MessageSegments/ImageSegmentView.vue'
  import MarkdownSegmentView from './MessageSegments/MarkdownSegmentView.vue'
  import MentionSegmentView from './MessageSegments/MentionSegmentView.vue'
  import QuoteSegmentView from './MessageSegments/QuoteSegmentView.vue'
  import RecalledSegmentView from './MessageSegments/RecalledSegmentView.vue'

  /** 渲染单位：真实内容段 + 按消息状态合成的占位段 */
  type SegmentUnit = MessageSegment | RecalledSegment

  /** 段的排版方式：inline 与文字流同排，block 独占一行 */
  type SegmentLayout = 'inline' | 'block'

  /** 单段的渲染计划：段数据 + 排版决策 */
  interface SegmentRenderItem {
    seg: SegmentUnit
    layout: SegmentLayout
    /** 图片组另起一行（该段前插入换行） */
    breakBefore: boolean
    /** 图片组到此结束（该段后插入换行） */
    breakAfter: boolean
  }

  const isImage = (seg: SegmentUnit | undefined): seg is ImageSegment =>
    seg?.type === MessageSegmentType.IMAGE

  /** 连续图片组的组首下标：优先回退到最近一个 block=true 的图片，否则为组内第一张 */
  const imageGroupStart = (segments: readonly SegmentUnit[], index: number): number => {
    if ((segments[index] as ImageSegment).block) return index
    let start = index
    while (start > 0 && isImage(segments[start - 1])) {
      start -= 1
      if ((segments[start] as ImageSegment).block) break
    }
    return start
  }

  /** 该图片所属组是否为独占一行的组（组首 block=true） */
  const isBlockImageGroup = (segments: readonly SegmentUnit[], index: number): boolean =>
    Boolean((segments[imageGroupStart(segments, index)] as ImageSegment).block)

  /** 段自身的排版方式 */
  const layoutOf = (segments: readonly SegmentUnit[], index: number): SegmentLayout => {
    const seg = segments[index]
    switch (seg.type) {
      case MessageSegmentType.FILE:
      case MessageSegmentType.QUOTE:
      case MessageSegmentType.RECALLED:
        return 'block'
      case MessageSegmentType.IMAGE:
        // 图片随所属组：独占一行的组视为块级，否则与文字同排
        return isBlockImageGroup(segments, index) ? 'block' : 'inline'
      case MessageSegmentType.MENTION:
      case MessageSegmentType.MENTION_ALL:
        return 'inline'
      case MessageSegmentType.MARKDOWN:
        // 单段纯文本按行内渲染，多段/标题/列表等富文本独占一行
        return renderMarkdownInfo((seg as MarkdownSegment).content).inline ? 'inline' : 'block'
      default:
        // 未渲染的段类型按块级处理，避免与相邻内容粘连
        return 'block'
    }
  }

  /**
   * 把段数组换算成渲染计划：
   * - 图片组换行（block=true 的图片前断行、组末后断行）
   * - 行内/块级排版
   */
  function buildSegmentPlan(segments: readonly SegmentUnit[]): SegmentRenderItem[] {
    return segments.map((seg, index) => ({
      seg,
      layout: layoutOf(segments, index),
      breakBefore: isImage(seg) && Boolean(seg.block) && index > 0,
      // 组末且不是最后一段才断行（末尾多一个 <br> 会凭空多出一行高度）
      breakAfter:
        isImage(seg) &&
        !isImage(segments[index + 1]) &&
        index < segments.length - 1 &&
        isBlockImageGroup(segments, index),
    }))
  }

  /** 核心段视图：所有消息都可能出现，不属于任何特性 */
  const CORE_SEGMENT_VIEWS: Partial<Record<MessageSegmentType, Component>> = {
    [MessageSegmentType.FILE]: FileSegmentView,
    [MessageSegmentType.IMAGE]: ImageSegmentView,
    [MessageSegmentType.QUOTE]: QuoteSegmentView,
    [MessageSegmentType.MENTION]: MentionSegmentView,
    [MessageSegmentType.MENTION_ALL]: MentionSegmentView,
    [MessageSegmentType.MARKDOWN]: MarkdownSegmentView,
    [MessageSegmentType.RECALLED]: RecalledSegmentView,
  }

  /** 段类型 → 视图组件：核心段 + 特性注册的特殊消息段 */
  const SEGMENT_VIEWS: Partial<Record<MessageSegmentType, Component>> = {
    ...CORE_SEGMENT_VIEWS,
    ...Object.fromEntries(messageSegmentViews.map((view) => [view.type, view.component])),
  }

  const props = defineProps<{
    /** 消息本体：容器按消息内容渲染，流式状态另加尾部指示 */
    message: Message
  }>()

  /** 已撤回消息：内容不再展示，整条消息只剩一个撤回占位段 */
  const RECALLED_SEGMENT: RecalledSegment = { type: MessageSegmentType.RECALLED }

  /** 渲染计划：撤回占位 / 图片分组断行 + 行内·块级排版 */
  const plan = computed<SegmentRenderItem[]>(() =>
    props.message.status === MessageStatus.RECALLED
      ? [{ seg: RECALLED_SEGMENT, layout: 'block', breakBefore: false, breakAfter: false }]
      : buildSegmentPlan(props.message.content ?? [])
  )

  /** 段视图统一数据入参：交互（灯箱、跳转等）由各视图自行处理，容器只负责排版 */
  const segmentProps = (item: SegmentRenderItem): SegmentViewProps<SegmentUnit> => ({
    seg: item.seg,
    message: props.message,
    inline: item.layout === 'inline',
  })
</script>

<style scoped>
  .segment-list {
    /* 块级流式布局：文本/@ 提醒/图片（行内元素）自然排布在同一行，超宽自动换行；文件等对象段由 .segment-block 独占一行 */
    display: block;
  }
  /* 文件/引用/块级 markdown 等对象段：独占一行，垂直间距由 margin 提供（相邻块 margin 折叠） */
  .segment-block {
    display: block;
    margin: 4px 0;
  }
  .segment-block:first-child {
    margin-top: 0;
  }
  .segment-block:last-child {
    margin-bottom: 0;
  }

  /* 流式思考态：内容末尾的三点动画 */
  .thinking-dots {
    display: inline-flex;
    gap: 3px;
    margin-left: 4px;
    vertical-align: middle;
  }
  .thinking-dot {
    width: 5px;
    height: 5px;
    border-radius: 50%;
    background: rgba(var(--v-theme-on-surface), 0.55);
    animation: thinkingDot 1.2s infinite ease-in-out;
  }
  .thinking-dot:nth-child(2) {
    animation-delay: 0.2s;
  }
  .thinking-dot:nth-child(3) {
    animation-delay: 0.4s;
  }
  @keyframes thinkingDot {
    0%,
    80%,
    100% {
      opacity: 0.25;
      transform: translateY(0);
    }
    40% {
      opacity: 1;
      transform: translateY(-3px);
    }
  }
</style>

<style>
  /* markdown 破图占位（运行时创建的元素不带 scoped data 属性，放全局样式） */
  .message-md-broken-image {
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
    /* 与原图一致：文字与占位同排时底边对齐，避免换成占位后垂直位置跳变 */
    vertical-align: bottom;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .v-theme--dark .message-md-broken-image {
    background: rgba(255, 255, 255, 0.06);
    color: rgba(255, 255, 255, 0.4);
  }
</style>
