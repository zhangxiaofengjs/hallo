<template>
  <v-dialog v-model="visible" max-width="420" persistent>
    <v-card>
      <v-card-title class="text-subtitle-1">更换头像</v-card-title>
      <v-divider />

      <v-card-text>
        <div class="text-body-2 text-medium-emphasis mb-2">系统默认头像</div>
        <div class="d-flex flex-wrap ga-3 mb-4">
          <v-avatar
            v-for="avatar in defaultAvatars"
            :key="avatar"
            size="56"
            :image="avatar"
            :class="['avatar-option', { 'avatar-option--selected': selectedAvatar === avatar }]"
            @click="handleSelectDefault(avatar)"
          />
        </div>

        <div class="text-body-2 text-medium-emphasis mb-2">自定义上传</div>
        <div class="d-flex align-center">
          <v-btn
            icon="mdi-camera"
            variant="flat"
            color="primary"
            size="small"
            @click="triggerFileInput"
          />
          <input
            ref="fileInputRef"
            type="file"
            accept="image/jpeg,image/png,image/gif,image/webp"
            hidden
            @change="onFileChange"
          />

          <div
            v-if="previewUrl"
            class="preview-avatar-container ml-3"
            @mouseenter="previewHovered = true"
            @mouseleave="previewHovered = false"
          >
            <v-avatar size="48" :image="previewUrl" class="avatar-preview" />
            <v-btn
              v-show="previewHovered"
              icon="mdi-close-circle"
              size="x-small"
              density="compact"
              variant="flat"
              class="preview-delete-btn"
              @click="clearUpload"
            />
          </div>
        </div>
      </v-card-text>

      <v-card-actions>
        <v-spacer />
        <v-btn
          color="grey"
          variant="flat"
          size="small"
          :disabled="submitting"
          @click="visible = false"
        >
          取消
        </v-btn>
        <v-btn
          color="primary"
          variant="flat"
          size="small"
          :loading="submitting"
          :disabled="submitting || !canSubmit"
          @click="handleSubmit"
        >
          确定
        </v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script setup lang="ts">
  import { computed, ref, watch } from 'vue'
  import userService from '@/services/userService'
  import { AVATAR_MAX_SIZE } from '@/constants/avatarConstant'
  import { useToast } from '@/composables/useToast'
  import type BizError from '@/types/error'
  import type { User } from '@/types/user'

  interface Props {
    modelValue: boolean
    currentAvatar?: string
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    success: [user: User]
  }>()

  const toast = useToast()
  const submitting = ref(false)
  const defaultAvatars = ref<string[]>([])
  const selectedAvatar = ref<string>()
  const previewUrl = ref<string>()
  const uploadFile = ref<File>()
  const fileInputRef = ref<HTMLInputElement>()
  const previewHovered = ref(false)

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  const canSubmit = computed(() => !!selectedAvatar.value || !!uploadFile.value)

  const resetState = () => {
    selectedAvatar.value = undefined
    uploadFile.value = undefined
    previewUrl.value = undefined
    previewHovered.value = false
    if (fileInputRef.value) {
      fileInputRef.value.value = ''
    }
  }

  const loadDefaultAvatars = async () => {
    defaultAvatars.value = await userService.getDefaultAvatars()
    const matchedDefault = defaultAvatars.value.find((avatar) => avatar === props.currentAvatar)
    if (matchedDefault) {
      selectedAvatar.value = matchedDefault
      return
    }

    if (props.currentAvatar) {
      previewUrl.value = props.currentAvatar
      return
    }

    if (defaultAvatars.value.length > 0) {
      selectedAvatar.value = defaultAvatars.value[0]
    }
  }

  watch(visible, async (currentVisible) => {
    if (currentVisible) {
      resetState()
      await loadDefaultAvatars()
    }
  })

  const handleSelectDefault = (avatar: string) => {
    selectedAvatar.value = avatar
    uploadFile.value = undefined
    previewUrl.value = undefined
    previewHovered.value = false
    if (fileInputRef.value) {
      fileInputRef.value.value = ''
    }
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

    if (file.size > AVATAR_MAX_SIZE) {
      toast.error('头像文件大小不能超过2MB')
      input.value = ''
      return
    }

    selectedAvatar.value = undefined
    uploadFile.value = file
    previewUrl.value = URL.createObjectURL(file)
  }

  const clearUpload = () => {
    if (previewUrl.value) {
      URL.revokeObjectURL(previewUrl.value)
    }
    uploadFile.value = undefined
    previewUrl.value = undefined
    previewHovered.value = false
    if (fileInputRef.value) {
      fileInputRef.value.value = ''
    }
  }

  const handleSubmit = async () => {
    submitting.value = true
    try {
      let user: User
      if (uploadFile.value) {
        user = await userService.uploadAvatar(uploadFile.value)
      } else if (selectedAvatar.value) {
        user = await userService.updateAvatar(selectedAvatar.value)
      } else {
        return
      }

      //toast.success('头像更新成功')
      visible.value = false
      emit('success', user)
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    } finally {
      submitting.value = false
    }
  }
</script>

<style scoped lang="less">
  .avatar-option {
    cursor: pointer;
    border: 2px solid #e0e0e0;
    transition: border-color 0.2s ease;
  }

  .avatar-option--selected {
    border-color: rgb(var(--v-theme-primary));
  }

  .avatar-preview {
    border: 2px solid #e0e0e0;
  }

  .preview-avatar-container {
    position: relative;
    display: inline-block;
  }

  .preview-delete-btn {
    position: absolute;
    top: -8px;
    right: -8px;
  }
</style>
