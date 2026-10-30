<template>
  <!-- 全局共享的表情选择器（定位锚点 + v-menu）：整条消息列表只挂一个实例，
       各消息气泡的表情添加按钮通过 emit(open-reaction-picker) 触发 open() 定位打开 -->
  <div
    class="reaction-picker-anchor"
    :style="{ left: `${picker.x}px`, top: `${picker.y}px` }"
  >
    <v-menu
      v-model="picker.show"
      activator="parent"
      location="bottom"
      :close-on-content-click="true"
    >
      <v-card class="reaction-picker pa-0">
        <div class="d-flex px-2 py-1">
          <span
            v-for="emoji in reactions"
            :key="emoji"
            class="reaction-picker-item"
            :class="{ 'reaction-picker-item--active': isMyReaction(emoji) }"
            @click="onPickReaction(emoji)"
          >
            {{ emoji }}
          </span>
          <v-divider
            vertical
            class="mx-1 my-1"
          />
          <button
            type="button"
            class="reaction-picker-custom"
            title="自定义表情"
            @click.stop="openCustomEmojiPicker"
          >
            <v-icon icon="mdi-emoticon-plus-outline" size="18" />
          </button>
        </div>
      </v-card>
    </v-menu>
  </div>
  <EmojiPickerDialog
    v-model="customEmojiOpen"
    floating
    :allow-multiple="false"
    :anchor="messageAnchor"
    @select="onCustomEmojiSelect"
  />
</template>

<script lang="ts" setup>
  import EmojiPickerDialog from '@/components/EmojiPickerDialog.vue'
  import type { Message } from '@/types/message'
  import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'

  withDefaults(
    defineProps<{
      /** 可配置的表情反应集合（系统配置；渲染反应选择器用） */
      reactions?: string[]
    }>(),
    {
      reactions: () => [],
    }
  )

  const emit = defineEmits<{
    /** 切换表情反应（已点→取消，未点→添加） */
    'toggle-reaction': [message: Message, reaction: string]
  }>()

  const picker = ref<{ show: boolean; x: number; y: number; message: Message | null }>({
    show: false,
    x: 0,
    y: 0,
    message: null,
  })
  const customEmojiOpen = ref(false)
  const messageAnchor = ref<HTMLElement | null>(null)

  /** 消息气泡的表情添加按钮 @click 触发：以按钮位置为锚点打开选择器 */
  const open = (message: Message, anchorEl: HTMLElement) => {
    const rect = anchorEl.getBoundingClientRect()
    messageAnchor.value = anchorEl
    picker.value = { show: false, x: rect.left + rect.width / 2, y: rect.bottom, message }
    // 先关掉再打开，确保菜单锚点坐标更新后重新定位（与 MessageContextMenu.open 同模式）
    nextTick(() => {
      picker.value.show = true
    })
  }

  defineExpose({ open })

  const isMyReaction = (reaction: string) =>
    (picker.value.message?.reactions ?? []).some((r) => r.reaction === reaction && r.mine)

  const onPickReaction = (emoji: string) => {
    const message = picker.value.message
    picker.value.show = false
    if (message) emit('toggle-reaction', message, emoji)
  }

  const openCustomEmojiPicker = () => {
    picker.value.show = false
    nextTick(() => {
      customEmojiOpen.value = true
    })
  }

  const onCustomEmojiSelect = (emoji: string) => {
    customEmojiOpen.value = false
    onPickReaction(emoji)
  }

  const closeOnMessageScroll = (event: Event) => {
    if (!picker.value.show && !customEmojiOpen.value) return
    if (event.target instanceof Element && event.target.closest('.emoji-float-panel')) return
    picker.value.show = false
    customEmojiOpen.value = false
  }

  onMounted(() => {
    window.addEventListener('scroll', closeOnMessageScroll, true)
    window.addEventListener('wheel', closeOnMessageScroll, true)
  })

  onBeforeUnmount(() => {
    window.removeEventListener('scroll', closeOnMessageScroll, true)
    window.removeEventListener('wheel', closeOnMessageScroll, true)
  })
</script>

<style scoped>
  .reaction-picker-anchor {
    position: fixed;
    width: 0;
    height: 0;
    z-index: 3000;
    pointer-events: none;
  }
  .reaction-picker-anchor :deep(.v-overlay__content) {
    pointer-events: auto;
  }
  .reaction-picker-item {
    font-size: 18px;
    line-height: 1;
    padding: 4px 6px;
    cursor: pointer;
    border-radius: 6px;
  }
  .reaction-picker-item:hover {
    background: rgba(var(--v-theme-on-surface), 0.08);
  }
  .reaction-picker-item--active {
    background: rgba(var(--v-theme-primary), 0.12);
  }
  .reaction-picker-custom {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    padding: 2px 6px;
    border: 0;
    border-radius: 6px;
    background: transparent;
    color: rgba(var(--v-theme-on-surface), 0.65);
    font-family: inherit;
    font-size: 12px;
    line-height: 1;
    white-space: nowrap;
    cursor: pointer;
  }
  .reaction-picker-custom:hover {
    background: rgba(var(--v-theme-on-surface), 0.08);
    color: rgb(var(--v-theme-primary));
  }
</style>
