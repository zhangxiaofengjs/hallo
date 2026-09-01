<!--
  ConfirmPopover — 气泡式确认弹窗

  在触发器正上方弹出带箭头的气泡卡片，仿 Ant Design Popconfirm 样式。

  Props:
    title       标题文字，默认 "提示"
    message     正文内容（也可用默认插槽），默认 ""
    confirmText 确认按钮文字，默认 "确定"
    cancelText  取消按钮文字，默认 "取消"
    placement   弹出方向，"top"（触发器上方，默认）/ "left"（触发器左侧）

  Slots:
    default     正文区域，替代 message prop
    activator   触发器，直接放入按钮等元素

  Events:
    @confirm    点击确定
    @cancel     点击取消 / ESC / 点击外部

  用法:
    <ConfirmPopover title="删除消息" message="确定删除？" @confirm="handleDel">
      <template #activator>
        <v-btn>删除</v-btn>
      </template>
    </ConfirmPopover>
-->
<template>
  <div ref="rootRef" class="confirm-popover-root">
    <!-- 触发器 -->
    <div @click.stop="toggle">
      <slot name="activator" />
    </div>

    <Teleport to="body">
      <div v-if="visible" class="confirm-popover-backdrop" :style="backdropStyle" @click="cancel" />
      <Transition name="popover-zoom">
        <div
          v-if="visible"
          class="confirm-popover-bubble"
          :class="
            props.placement === 'left'
              ? 'confirm-popover-bubble--left'
              : 'confirm-popover-bubble--top'
          "
          :style="bubbleStyle"
        >
          <v-card class="confirm-popover-card" elevation="8" max-width="300" rounded="lg">
            <div class="pa-4">
              <div class="d-flex mb-3">
                <v-icon
                  icon="mdi-alert-circle-outline"
                  color="#faad14"
                  size="20"
                  class="mr-2 flex-shrink-0"
                />
                <div>
                  <div class="font-weight-bold mb-1 popover-title">{{ title }}</div>
                  <div class="popover-body">
                    <slot>{{ message }}</slot>
                  </div>
                </div>
              </div>

              <div class="d-flex justify-end ga-2">
                <v-btn size="small" variant="outlined" class="cancel-btn" @click="cancel">
                  {{ cancelText }}
                </v-btn>
                <v-btn size="small" variant="flat" color="primary" @click="confirm">
                  {{ confirmText }}
                </v-btn>
              </div>
            </div>
          </v-card>

          <div class="confirm-popover-arrow">
            <span class="confirm-popover-arrow-content" />
          </div>
        </div>
      </Transition>
    </Teleport>
  </div>
</template>

<script lang="ts">
  /* 模块级全局锁：同时只允许一个气泡打开 */
  let closeActive: (() => void) | null = null
</script>

<script lang="ts" setup>
  import { nextTick, onBeforeUnmount, reactive, ref, watch } from 'vue'

  const props = withDefaults(
    defineProps<{
      title?: string
      message?: string
      confirmText?: string
      cancelText?: string
      /** 气泡弹出方向：top = 触发器正上方（默认）；left = 触发器左侧垂直居中 */
      placement?: 'top' | 'left'
    }>(),
    {
      title: '提示',
      message: '',
      confirmText: '确定',
      cancelText: '取消',
      placement: 'top',
    }
  )

  const emit = defineEmits<{
    confirm: []
    cancel: []
  }>()

  const rootRef = ref<HTMLElement>()
  const visible = ref(false)

  const bubbleStyle = reactive<Record<string, string>>({})
  const backdropStyle = reactive<Record<string, string>>({})

  const calcPosition = () => {
    const root = rootRef.value
    if (!root) return
    const trigger = root.firstElementChild
    if (!trigger) return
    const rect = trigger.getBoundingClientRect()
    // 气泡必须盖在最顶层可见 overlay（对话框）之上，否则嵌套对话框场景下会被压在后面点不到
    let maxZ = 2400
    document.querySelectorAll<HTMLElement>('.v-overlay').forEach((overlay) => {
      if (window.getComputedStyle(overlay).display === 'none') return
      const z = parseInt(window.getComputedStyle(overlay).zIndex) || 0
      if (z > maxZ) maxZ = z
    })
    backdropStyle.zIndex = `${maxZ + 1}`
    bubbleStyle.zIndex = `${maxZ + 2}`
    if (props.placement === 'left') {
      // 左侧弹出：气泡右缘贴触发器左缘，垂直居中
      bubbleStyle.left = `${rect.left}px`
      bubbleStyle.top = `${rect.top + rect.height / 2}px`
    } else {
      // 上方弹出：气泡水平居中于触发器正上方
      bubbleStyle.left = `${rect.left + rect.width / 2}px`
      bubbleStyle.top = `${rect.top}px`
    }
  }

  watch(visible, (val) => {
    if (val) nextTick(calcPosition)
  })

  /* 父组件卸载时（如对话框关闭），确保气泡一起消失 */
  onBeforeUnmount(() => {
    close()
  })

  const close = () => {
    visible.value = false
    if (closeActive === close) closeActive = null
  }

  const toggle = () => {
    if (visible.value) {
      close()
      return
    }
    // 关闭上一个已打开的气泡
    closeActive?.()
    visible.value = true
    closeActive = close
  }

  const cancel = () => {
    close()
    emit('cancel')
  }

  const confirm = () => {
    close()
    emit('confirm')
  }
</script>

<style scoped>
  .confirm-popover-root {
    display: inline-block;
    /* 消除触发器行框的基线下降高度：v-btn 是 inline-flex，在块级 activator div 内
     会因 line-height 比直接作为 flex item 时高出 1-2px，导致包裹按钮后
     所在容器（如 v-card-title 头部）边界向下移动 */
    line-height: 0;
  }

  /* 全屏透明遮罩，点击外部即关闭 */
  .confirm-popover-backdrop {
    position: fixed;
    inset: 0;
    z-index: 2400;
  }

  /* 气泡容器 */
  .confirm-popover-bubble {
    position: fixed;
    z-index: 2401;
  }

  /* 上方弹出：水平居中、向上平移一个箭头距 */
  .confirm-popover-bubble--top {
    transform: translate(-50%, calc(-100% - 12px));
  }

  /* 左侧弹出：右缘贴触发器、垂直居中、向左平移一个箭头距 */
  .confirm-popover-bubble--left {
    transform: translate(calc(-100% - 12px), -50%);
  }

  .confirm-popover-card {
    font-family: 'Microsoft YaHei', '微软雅黑', sans-serif;
    /* 固定宽度：fixed 定位气泡 shrink-to-fit 时卡片会塌缩到 min-content，
     长文本被挤成一行一个词；定宽保证文字换行可读（< 模板 max-width 300） */
    width: 260px;
  }

  /* 取消按钮：细边框 */
  .cancel-btn {
    border-width: 1px;
    border-color: rgba(var(--v-theme-on-surface), 0.2);
  }

  /* 气泡三角箭头容器（按 placement 区分方向） */
  .confirm-popover-arrow {
    position: absolute;
    overflow: hidden;
    pointer-events: none;
  }

  .confirm-popover-arrow-content {
    position: absolute;
    width: 11.3px;
    height: 11.3px;
    background: rgb(var(--v-theme-surface));
    box-shadow: 3px 3px 8px rgba(0, 0, 0, 0.15);
    border-radius: 2px;
  }

  /* 上方弹出：箭头盒在底部居中，菱形朝下 */
  .confirm-popover-bubble--top .confirm-popover-arrow {
    bottom: -5px;
    left: 50%;
    transform: translateX(-50%);
    width: 16px;
    height: 8px;
  }

  .confirm-popover-bubble--top .confirm-popover-arrow-content {
    left: 50%;
    top: 0;
    transform: translate(-50%, -50%) rotate(45deg);
  }

  /* 左侧弹出：箭头盒在右侧垂直居中，菱形朝右 */
  .confirm-popover-bubble--left .confirm-popover-arrow {
    right: -5px;
    top: 50%;
    transform: translateY(-50%);
    width: 8px;
    height: 16px;
  }

  .confirm-popover-bubble--left .confirm-popover-arrow-content {
    left: 50%;
    top: 50%;
    transform: translate(-50%, -50%) rotate(45deg);
  }

  .popover-title {
    font-size: 0.875rem;
    color: rgba(var(--v-theme-on-surface), 1);
    line-height: 1.25;
  }

  .popover-body {
    font-size: 0.875rem;
    color: rgba(var(--v-theme-on-surface), 0.7);
    line-height: 1.5;
  }

  /* ===== 弹出/关闭动画 ===== */
  .popover-zoom-enter-active {
    transition:
      opacity 0.2s ease,
      transform 0.2s ease;
  }
  .popover-zoom-leave-active {
    transition:
      opacity 0.15s ease,
      transform 0.15s ease;
  }
  .popover-zoom-enter-from {
    opacity: 0;
  }
  .popover-zoom-leave-to {
    opacity: 0;
  }
  .confirm-popover-bubble--top.popover-zoom-enter-from,
  .confirm-popover-bubble--top.popover-zoom-leave-to {
    transform: translate(-50%, calc(-100% - 8px)) scale(0.85);
  }
  .confirm-popover-bubble--left.popover-zoom-enter-from,
  .confirm-popover-bubble--left.popover-zoom-leave-to {
    transform: translate(calc(-100% - 8px), -50%) scale(0.85);
  }
</style>
