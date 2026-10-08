<template>
  <v-form ref="formRef" v-model="formValid" class="pt-4">
    <div v-if="isEdit" class="text-caption text-medium-emphasis mb-3">
      UUID：{{ props.space?.spaceUid }}
    </div>
    <div class="d-flex align-center ga-3 mb-3">
      <v-avatar
        size="48"
        :image="resolveAvatarUrl(formData.avatar)"
        color="primary"
        class="space-avatar-pick"
        title="点击选择图标"
        @click="avatarPickerVisible = true"
      >
        <span v-if="!resolveAvatarUrl(formData.avatar)">
          {{ (formData.name || '?').slice(0, 1) }}
        </span>
      </v-avatar>
      <v-text-field
        v-model="formData.name"
        placeholder="请输入空间名称"
        variant="outlined"
        density="compact"
        :rules="[rules.required]"
        hide-details
        class="flex-1"
      />
    </div>
    <label>描述</label>
    <v-textarea
      v-model="formData.description"
      placeholder="请输入空间描述"
      variant="outlined"
      density="compact"
      rows="2"
      auto-grow
      class="mb-3"
    />
    <label>分配空间（MB，留空=用全局默认 {{ formatFileSize(defaultQuotaBytes) }}）</label>
    <v-text-field
      v-model="quotaMBInput"
      placeholder="留空使用全局默认"
      variant="outlined"
      density="compact"
      type="number"
      min="0"
      :rules="[rules.quota]"
      class="mb-3"
    />
  </v-form>
  <avatar-picker-dialog
    v-model="avatarPickerVisible"
    :current-avatar="formData.avatar"
    @select="handleAvatarSelect"
  />
</template>

<script setup lang="ts">
  import { computed, ref, watch } from 'vue'
  import systemSpaceService from '@/services/systemSpaceService'
  import type { AdminSpace } from '@/types/space'
  import type BizError from '@/utils/bizErrorUtil'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import { formatFileSize } from '@/utils/fileUtil'
  import { useToast } from '@/composables/useToast'
  import AvatarPickerDialog from '@/components/AvatarPickerDialog.vue'

  interface Props {
    space?: AdminSpace | null
    defaultQuotaBytes: number
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    success: []
  }>()

  const isEdit = computed(() => !!props.space?.spaceUid)
  const toast = useToast()

  const formRef = ref()
  const formValid = ref(false)
  const submitting = ref(false)
  const avatarPickerVisible = ref(false)

  const MB = 1024 * 1024
  const formData = ref({
    name: '',
    avatar: '',
    description: '',
  })
  // 配额输入（MB 字符串，空=全局默认）
  const quotaMBInput = ref<string>('')

  const rules = {
    required: (v: string) => !!v?.trim() || '此项为必填',
    quota: (v: string) => !v || Number(v) >= 0 || '分配空间不能为负数',
  }

  const syncFormData = (space?: AdminSpace | null) => {
    if (space) {
      formData.value = {
        name: space.name || '',
        avatar: space.avatar || '',
        description: space.description || '',
      }
      quotaMBInput.value =
        space.quotaBytes == null ? '' : String(Math.round((space.quotaBytes / MB) * 10) / 10)
    } else {
      formData.value = { name: '', avatar: '', description: '' }
      quotaMBInput.value = ''
    }
  }

  watch(
    () => props.space,
    (space) => syncFormData(space),
    { immediate: true },
  )

  const quotaBytesOrNull = (): number | null => {
    const raw = quotaMBInput.value?.trim()
    if (!raw) return null
    return Math.round(Number(raw) * MB)
  }

  const submit = async () => {
    const { valid } = await formRef.value.validate()
    if (!valid) {
      return
    }
    submitting.value = true
    try {
      const quotaBytes = quotaBytesOrNull()
      if (isEdit.value && props.space) {
        await systemSpaceService.updateSpace({
          spaceUid: props.space.spaceUid,
          name: formData.value.name.trim(),
          avatar: formData.value.avatar?.trim() || undefined,
          description: formData.value.description?.trim() || undefined,
          quotaBytes,
        })
        toast.success('编辑成功')
      } else {
        await systemSpaceService.addSpace({
          name: formData.value.name.trim(),
          avatar: formData.value.avatar?.trim() || undefined,
          description: formData.value.description?.trim() || undefined,
          quotaBytes,
        })
        toast.success('新增成功')
      }
      emit('success')
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    } finally {
      submitting.value = false
    }
  }

  const handleAvatarSelect = (selection: string | File) => {
    if (selection instanceof File) {
      toast.error('空间图标暂不支持自定义上传，请选择默认头像')
      return
    }
    formData.value.avatar = selection
    avatarPickerVisible.value = false
  }

  defineExpose({ submit, submitting })
</script>

<style scoped>
  .space-avatar-pick {
    cursor: pointer;
    flex-shrink: 0;
  }
  .space-avatar-pick:hover {
    opacity: 0.85;
  }
</style>
