<!--
  EditableAvatar — 可点击头像框：展示头像，hover 显示相机遮罩，点击弹出头像选择框。

  自定义上传在组件内完成（走头像专用端点）；落库保存等后续处理由调用方监听 select 事件完成：
    <EditableAvatar :avatar="avatar" text="H" @select="handleAvatarSelect" />

  Props:
    avatar      当前头像值（文件名/URL），空时显示 text 首字母
    text        无头像时的展示文字，默认取 "?"；底色由它算出
    size        尺寸，默认 48
    disabled    置灰：不可点击、无相机遮罩（纯展示）；false 时 hover 显示相机遮罩，默认 false

  Slots:
    badge       头像上的叠加元素（如在线状态点），定位由调用方自理

  Events:
    select      选中头像：默认头像直接给文件名；自定义上传由内部走头像专用端点，传回 URL 字符串
-->
<template>
  <div
    class="avatar-field-wrap"
    :class="{ 'avatar-field-wrap--clickable': !disabled }"
    @click="!disabled && (pickerVisible = true)"
  >
    <Avatar :size="size" :text="text" :avatar="avatar" class="avatar-field-box text-h6">
      <div v-if="!disabled" class="avatar-field-mask">
        <v-icon icon="mdi-camera" size="20" color="white" />
      </div>
    </Avatar>
    <slot name="badge" />
  </div>
  <avatar-picker-dialog v-model="pickerVisible" :current-avatar="avatar" @select="handleSelect" />
</template>

<script setup lang="ts">
  import Avatar from '@/components/Avatar.vue'
  import AvatarPickerDialog from '@/components/AvatarPickerDialog.vue'
  import { useToast } from '@/composables/useToast'
  import fileService from '@/services/fileService'
  import { ref } from 'vue'

  interface Props {
    avatar?: string
    text?: string
    size?: number | string
    disabled?: boolean
    /** 头像归属：上传时后端据此定路径并验权限；USER/BOT 无需 ownerUid */
    ownerType?: 'USER' | 'BOT' | 'SPACE' | 'GROUP'
    ownerUid?: string
  }

  const props = withDefaults(defineProps<Props>(), {
    avatar: '',
    text: '?',
    size: 64,
    disabled: false,
    ownerType: undefined,
    ownerUid: undefined,
  })

  const emit = defineEmits<{
    select: [selection: string]
  }>()

  const pickerVisible = ref(false)
  const toast = useToast()

  const handleSelect = async (selection: string | File) => {
    pickerVisible.value = false
    if (typeof selection === 'string') {
      emit('select', selection)
      return
    }
    if (!props.ownerType) {
      toast.error('头像归属缺失，无法上传')
      return
    }
    try {
      emit('select', await fileService.uploadAvatar(selection, props.ownerType, props.ownerUid))
    } catch (err: any) {
      toast.error(err?.message || '头像上传失败')
    }
  }
</script>

<style scoped>
  .avatar-field-wrap {
    position: relative;
    display: inline-flex;
    flex-shrink: 0;
    line-height: 0;
  }

  .avatar-field-wrap--clickable {
    cursor: pointer;
  }

  /* 头像本体不动：保持原来的圆角，只给遮罩找定位锚点并裁掉自身溢出 */
  .avatar-field-box {
    position: relative;
    overflow: hidden;
  }

  /* hover 相机遮罩：盖满头像框，圆角继承头像本体，永远对齐 */
  .avatar-field-mask {
    position: absolute;
    inset: 0;
    border-radius: inherit;
    background: rgba(0, 0, 0, 0.4);
    display: flex;
    align-items: center;
    justify-content: center;
    opacity: 0;
    transition: opacity 0.18s;
    pointer-events: none;
  }

  .avatar-field-wrap--clickable:hover .avatar-field-mask {
    opacity: 1;
  }
</style>
