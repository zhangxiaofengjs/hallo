<!--
  ComDialog — 确认/取消类弹窗（基于 Dialog 基座的命令式封装）。

  通过 useComDialog().showYesNo({...}) / showOK({...}) 命令式调用，内部渲染 Dialog 基座，
  复用其卡片/标题/分割线/拖拽/ESC 能力；确认/取消按钮在此固定。

  Props:
    title        标题文案
    text         正文（含 Copy 按钮时作为复制内容）
    onConfirm    确认回调
    onCancel     取消回调
    buttons      要显示的按钮：Yes=确定，No=取消，Copy=复制 text；默认 ["Yes","No"]

  行为：persistent（不可 ESC/遮罩关）、无关闭按钮、无 Enter 确认。
-->
<template>
  <Dialog
    v-model="visible"
    :title="title"
    :max-width="400"
    persistent
    :show-close="false"
    confirm-disabled
  >
    <v-card-text class="text-body-2">
      {{ text }}
      <CopyToClipboardButton v-if="buttons.includes('Copy')" :value="text || ''" />
    </v-card-text>

    <template #actions>
      <v-card-actions>
        <v-spacer />
        <v-btn v-if="buttons.includes('No')" color="grey" variant="flat" size="small" @click="handleCancel">
          取消
        </v-btn>
        <v-btn v-if="buttons.includes('Yes')" color="primary" variant="flat" size="small" @click="handleConfirm">确定</v-btn>
      </v-card-actions>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
  import CopyToClipboardButton from '@/components/CopyToClipboardButton.vue'
  import Dialog from '@/components/Dialog.vue'
  import { ref } from 'vue'

  interface Props {
    title: string
    text?: string
    onCancel: () => void
    onConfirm: () => void
    /** 要显示的按钮：Yes=确定，No=取消，Copy=复制 text */
    buttons?: ("Yes" | "No" | "Copy")[]
  }

  const props = withDefaults(defineProps<Props>(), { buttons: () => ['Yes', 'No'] })
  const visible = ref(true)

  const handleCancel = () => {
    props.onCancel()
    visible.value = false
  }

  const handleConfirm = () => {
    props.onConfirm()
    visible.value = false
  }
</script>
