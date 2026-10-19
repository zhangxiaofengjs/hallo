<!--
  Dialog — 对话框基座：可拖拽卡片 + 标题栏 + 内容区/操作区插槽。

  统一封装 v-dialog / v-card / 可拖拽标题栏 / 分割线，以及 useDialogController
  的拖拽、边界约束、ESC 关闭、Enter 确认等能力，调用方只需关心内容。

  Props:
    modelValue       可见性（v-model）
    title            标题文案
     maxWidth         对话框最大宽度，默认 500
     maxHeight        对话框最大高度（如 "90vh"），缺省不限
     width            对话框宽度（缺省按内容自适应，受 maxWidth 限制）
    height           对话框高度；给定后卡片定高，内容区在卡片内滚动，不再随内容伸缩
    persistent       点击遮罩/ESC 均不可关，默认 false
    showClose        是否展示右上角关闭按钮，默认 true
    confirmDisabled  Enter 确认是否禁用，默认 false

   Slots:
     default       内容区（原样渲染，v-card-text / v-tabs 等由调用方自行放置）
     title-actions 标题栏右侧操作区（关闭按钮左侧），仅在传入时渲染
     actions       底部操作区，仅在传入时渲染

  Events:
    update:modelValue  可见性变化（ESC / 关闭按钮触发）
    confirm            Enter 确认（焦点不在输入框内时）

  用法:
    <Dialog v-model="visible" title="编辑空间" :max-width="640" persistent>
      <v-card-text>...</v-card-text>
      <template #actions>
        <v-btn @click="visible = false">取消</v-btn>
      </template>
    </Dialog>
-->
<template>
  <v-dialog
    v-model="visible"
    :max-width="maxWidth"
    :max-height="maxHeight || undefined"
    :width="width || undefined"
    :persistent="persistent"
  >
    <v-card
      :ref="setDialogCardRef"
      :height="height || undefined"
      :class="{ 'd-flex flex-column': !!height }"
      class="dialog-card"
    >
      <v-card-title
        :ref="setTitleRef"
        class="d-flex align-center"
        style="cursor: move; user-select: none"
      >
        {{ title }}
        <v-spacer />
        <slot name="title-actions" />
        <v-btn v-if="showClose" icon="mdi-close" variant="text" size="small" @click="close" />
      </v-card-title>
      <v-divider />

      <!-- 无 height：内容原样渲染，尺寸随内容伸缩 -->
      <slot v-if="!height" />

      <!-- 有 height：卡片定高，内容区在卡片内滚动 -->
      <div v-else class="dialog-body flex-grow-1 h-scrollbar">
        <slot />
      </div>

      <slot name="actions" />
    </v-card>
  </v-dialog>
</template>

<script setup lang="ts">
  import { useDialogController } from '@/composables/useDialogController'
  import { computed, ref } from 'vue'

  interface Props {
    modelValue: boolean
    title?: string
    maxWidth?: string | number
    maxHeight?: string | number
    width?: string | number
    height?: string | number
    persistent?: boolean
    showClose?: boolean
    confirmDisabled?: boolean
  }

  const props = withDefaults(defineProps<Props>(), {
    title: '',
    maxWidth: 500,
    maxHeight: undefined,
    width: undefined,
    height: undefined,
    persistent: false,
    showClose: true,
    confirmDisabled: false,
  })

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    confirm: []
  }>()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  // 可拖拽对话框
  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
  function setDialogCardRef(el: any) {
    dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }
  function setTitleRef(el: any) {
    titleRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }

  const close = () => {
    visible.value = false
  }

  useDialogController({
    dialogRef: dialogCardRef,
    dragHandleRef: titleRef,
    closeOnEsc: !props.persistent,
    confirmDisabled: computed(() => props.confirmDisabled),
    onClose: close,
    onConfirm: () => emit('confirm'),
  })
</script>

<style scoped>
  /* 对话框字号统一 14px：标题、正文、按钮同一基准，随内容继承 */
  .dialog-card {
    font-size: 14px;
  }

  /* :deep 提高优先级，压过 Vuetify .v-card-title 自带的 1.25rem */
  .dialog-card :deep(.v-card-title) {
    font-size: 14px;
    font-weight: 500;
    line-height: 20px;
  }

  /* Vuetify 表单控件默认 16px（.v-label 管 radio/checkbox/输入框标签，.v-field 管输入文字），
     对话框里统一压到 14；浮起标签是 0.75em，会跟着缩。
     .v-input 一并压：selection control 的圆点/方框图标是 1em 跟着它走，否则 16px 的圈配 14px 的字显大 */
  .dialog-card :deep(.v-label),
  .dialog-card :deep(.v-field),
  .dialog-card :deep(.v-input) {
    font-size: 14px;
  }

  /* 下拉选项/列表项标题默认 16px（body-1），同样压到 14（副标题本来就是 14） */
  .dialog-card :deep(.v-list-item-title) {
    font-size: 14px;
  }

  .dialog-body {
    min-height: 0;
    overflow-y: auto;
  }
</style>
