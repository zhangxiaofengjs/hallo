<template>
  <v-dialog v-model="visible" max-width="390" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title :ref="setTitleRef" class="text-subtitle-1 font-weight-bold d-flex align-center justify-space-between" style="cursor: move; user-select: none;">
        选择头像
        <v-btn icon="mdi-close" variant="text" size="small" @click="visible = false" />
      </v-card-title>
      <v-divider />

      <v-card-text>
        <div class="avatar-grid">
          <v-avatar
            v-for="avatar in defaultAvatars"
            :key="avatar"
            size="56"
            :image="resolveAvatarUrl(avatar)"
            :class="[
              'avatar-option',
              'avatar-clickable',
              { 'avatar-option--selected': selectedAvatar === avatar },
            ]"
            @click="handleSelectDefault(avatar)"
          />

          <!-- 自定义上传：方形 + 按钮，放在默认头像末尾 -->
          <div
            class="upload-tile"
            :class="{ 'upload-tile--has-file': !!previewUrl && !selectedAvatar }"
            @click="handleUploadTileClick()"
          >
            <v-icon v-if="!previewUrl" icon="mdi-plus" size="24" color="grey" />
            <template v-else>
              <v-avatar size="50" :image="previewUrl" class="upload-preview" />
              <div class="upload-overlay">
                <v-icon icon="mdi-pencil" size="20" color="white" />
              </div>
            </template>
          </div>
        </div>

        <input
          ref="fileInputRef"
          type="file"
          accept="image/jpeg,image/png,image/gif,image/webp"
          hidden
          @change="onFileChange"
        />
      </v-card-text>

      <v-card-actions>
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="visible = false">
          取消
        </v-btn>
        <v-btn
          color="primary"
          variant="flat"
          size="small"
          :disabled="!canSubmit"
          @click="handleConfirm"
        >
          确定
        </v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script setup lang="ts">
  import { useDialogController } from '@/composables/useDialogController'
  import { defaultAvatarFiles, resolveAvatarUrl } from '@/utils/avatarUtil'
  import { computed, ref, watch } from 'vue'

  interface Props {
    modelValue: boolean
    currentAvatar?: string
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    /** 确认选择：string = 默认头像文件名，File = 自定义上传文件 */
    select: [selection: string | File]
  }>()

  const defaultAvatars = defaultAvatarFiles
  const selectedAvatar = ref<string>()
  const previewUrl = ref<string>()
  const uploadFile = ref<File>()
  const fileInputRef = ref<HTMLInputElement>()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  const canSubmit = computed(() => !!selectedAvatar.value || !!uploadFile.value)

  // 可拖拽对话框
  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
  function setDialogCardRef(el: any) { dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null }
  function setTitleRef(el: any) { titleRef.value = el instanceof HTMLElement ? el : el?.$el || null }
  const resetState = () => {
    if (previewUrl.value) {
      URL.revokeObjectURL(previewUrl.value)
    }
    selectedAvatar.value = undefined
    uploadFile.value = undefined
    previewUrl.value = undefined
    if (fileInputRef.value) {
      fileInputRef.value.value = ''
    }
  }

  const loadDefaultAvatars = () => {
    // 当前头像如果是纯文件名（如 avatar02.png），匹配默认头像
    if (props.currentAvatar && !props.currentAvatar.includes('/')) {
      const matchedDefault = defaultAvatars.find((f) => f === props.currentAvatar)
      if (matchedDefault) {
        selectedAvatar.value = matchedDefault
        return
      }

      // 纯文件名的非 png 默认头像（如 hallobot.jpg）不在可选列表里，
      // 解析成真实 URL 放到自定义上传方块中占位显示
      const resolved = resolveAvatarUrl(props.currentAvatar)
      if (resolved) {
        previewUrl.value = resolved
        return
      }
    }

    if (props.currentAvatar) {
      // 自定义上传的头像（URL），显示预览
      previewUrl.value = props.currentAvatar
      return
    }

    if (defaultAvatars.length > 0) {
      selectedAvatar.value = defaultAvatars[0]
    }
  }

  watch(visible, (currentVisible) => {
    if (currentVisible) {
      resetState()
      loadDefaultAvatars()
    }
  })

  const handleSelectDefault = (avatar: string) => {
    // 切换默认头像时，保留上传方块中的预览图不变
    selectedAvatar.value = avatar
    uploadFile.value = undefined
    if (fileInputRef.value) {
      fileInputRef.value.value = ''
    }
  }

  const handleUploadTileClick = () => {
    // 点击上传方块：取消默认头像选择，打开文件选择器
    selectedAvatar.value = undefined
    triggerFileInput()
  }

  const triggerFileInput = () => {
    fileInputRef.value?.click()
  }

  const onFileChange = (event: Event) => {
    const input = event.target as HTMLInputElement
    const file = input.files?.[0]
    if (!file) {
      return
    }

    if (previewUrl.value) {
      URL.revokeObjectURL(previewUrl.value)
    }
    selectedAvatar.value = undefined
    uploadFile.value = file
    previewUrl.value = URL.createObjectURL(file)
  }

  const handleConfirm = () => {
    if (uploadFile.value) {
      emit('select', uploadFile.value)
    } else if (selectedAvatar.value) {
      emit('select', selectedAvatar.value)
    }
    visible.value = false
  }

  useDialogController({
    dialogRef: dialogCardRef,
    dragHandleRef: titleRef,
    onClose: () => { visible.value = false },
    onConfirm: handleConfirm,
    confirmDisabled: computed(() => !canSubmit.value),
  })
</script>

<style scoped lang="less">
  @import '@styles/common.less';

  .avatar-grid {
    display: grid;
    grid-template-columns: repeat(5, 56px);
    gap: 12px;
    justify-content: center;
  }

  .avatar-option {
    cursor: pointer;
    border: 2px solid #e0e0e0;
    transition: border-color 0.2s ease;
  }

  .avatar-option--selected {
    border-color: rgb(var(--v-theme-primary));
  }

  .upload-tile {
    position: relative;
    width: 56px;
    height: 56px;
    border: 2px dashed #ccc;
    border-radius: 6px;
    display: flex;
    align-items: center;
    justify-content: center;
    cursor: pointer;
    transition: border-color 0.2s ease;

    &:hover {
      border-color: rgb(var(--v-theme-primary));
    }

    &--has-file {
      border-style: solid;
      border-color: rgb(var(--v-theme-primary));
    }
  }

  .upload-preview {
    border-radius: 4px;
  }

  .upload-overlay {
    position: absolute;
    inset: 0;
    background: rgba(0, 0, 0, 0.45);
    border-radius: 6px;
    display: flex;
    align-items: center;
    justify-content: center;
    opacity: 0;
    transition: opacity 0.2s ease;
  }

  .upload-tile:hover .upload-overlay {
    opacity: 1;
  }
</style>
