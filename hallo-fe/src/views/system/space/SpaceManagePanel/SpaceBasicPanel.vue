<template>
  <div>
    <div class="d-flex align-center ga-3 mb-3">
      <EditableAvatar
        :avatar="props.space?.avatar ?? ''"
        :text="props.space?.name ?? ''"
        :size="64"
        owner-type="SPACE"
        :owner-uid="props.space?.spaceUid"
        @select="handleAvatarSelect"
      />
      <div class="flex-1">
        <EditableTextField
          :model-value="props.space?.name ?? ''"
          placeholder="请输入空间名称"
          required
          :on-save="saveName"
        />
        <div v-if="props.space?.spaceUid" class="text-caption text-medium-emphasis mt-1">
          ID：{{ props.space?.spaceUid }}
        </div>
      </div>
    </div>
    <label>描述</label>
    <EditableTextArea
      :model-value="props.space?.description ?? ''"
      placeholder="请输入空间描述"
      class="mb-3"
      :on-save="saveDesc"
    />
    <label>分配空间</label>
    <EditableTextField
      :model-value="quotaText"
      placeholder="如 500M / 30G / 2T"
      :validate="validateQuota"
      required
      class="mb-3"
      :on-save="saveQuota"
    />
  </div>
</template>

<script setup lang="ts">
  import EditableAvatar from '@/components/EditableAvatar.vue'
  import EditableTextArea from '@/components/EditableTextArea.vue'
  import EditableTextField from '@/components/EditableTextField.vue'
  import { useToast } from '@/composables/useToast'
  import systemSpaceService from '@/services/systemSpaceService'
  import type { AdminSpace } from '@/types/space'
  import type BizError from '@/utils/bizErrorUtil'
  import { formatFileSize, parseFileSize } from '@/utils/fileUtil'
  import { computed } from 'vue'

  interface Props {
    space?: AdminSpace | null
  }

  const props = defineProps<Props>()

  const spaceUid = computed(() => props.space?.spaceUid ?? '')
  const quotaText = computed(() =>
    props.space?.quotaBytes == null ? '' : formatFileSize(props.space.quotaBytes)
  )
  const toast = useToast()

  // 保存成功后回写到空间对象，作为各字段的回显来源
  const patchSpace = (patch: Partial<AdminSpace>) => {
    if (props.space) Object.assign(props.space, patch)
  }

  const validateQuota = (value: string): true | string => {
    if (!value.trim()) return true
    return parseFileSize(value) != null ? true : '格式如 30G / 500M / 2T（单位 B/KB/MB/GB/TB）'
  }

  // ---- 编辑态：逐字段直存 ----
  const saveName = async (value: string) => {
    try {
      const name = value.trim()
      await systemSpaceService.updateSpace({ spaceUid: spaceUid.value, name })
      patchSpace({ name })
      toast.success('空间名称已保存')
    } catch (err) {
      toast.error((err as BizError).message)
      throw err
    }
  }

  const saveDesc = async (value: string) => {
    try {
      const description = value?.trim() || undefined
      await systemSpaceService.updateSpace({
        spaceUid: spaceUid.value,
        description,
      })
      patchSpace({ description })
      toast.success('描述已保存')
    } catch (err) {
      toast.error((err as BizError).message)
      throw err
    }
  }

  const saveQuota = async (value: string) => {
    try {
      const quotaBytes = parseFileSize(value)
      await systemSpaceService.updateSpace({
        spaceUid: spaceUid.value,
        quotaBytes,
      })
      patchSpace({ quotaBytes })
      toast.success('分配空间已保存')
    } catch (err) {
      toast.error((err as BizError).message)
      throw err
    }
  }

  const handleAvatarSelect = (selection: string) => {
    patchSpace({ avatar: selection })
    systemSpaceService
      .updateSpace({ spaceUid: spaceUid.value, avatar: selection })
      .then(() => toast.success('图标已保存'))
      .catch((err: BizError) => toast.error(err.message))
  }
</script>
