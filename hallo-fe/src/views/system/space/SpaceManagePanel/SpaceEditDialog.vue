<template>
  <v-dialog v-model="visible" max-width="640" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title :ref="setTitleRef" class="text-subtitle-1" style="cursor: move; user-select: none;">
        {{ isEdit ? '编辑空间' : '新增空间' }}
      </v-card-title>
      <v-divider />

      <v-tabs v-model="activeTab" color="primary" class="px-4">
        <v-tab value="basic">基本信息</v-tab>
        <v-tab v-if="isEdit" value="members">成员一览</v-tab>
      </v-tabs>
      <v-divider />

      <v-card-text style="min-height: 320px">
        <v-window v-model="activeTab">
          <v-window-item value="basic">
            <space-basic-panel
              ref="basicFormRef"
              :space="props.space"
              :default-quota-bytes="props.defaultQuotaBytes"
              @success="handleBasicSuccess"
            />
          </v-window-item>

          <v-window-item v-if="isEdit" value="members">
            <space-member-panel :space-uid="props.space?.spaceUid ?? ''" />
          </v-window-item>
        </v-window>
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
          v-if="activeTab === 'basic'"
          color="primary"
          variant="flat"
          size="small"
          :loading="submitting"
          :disabled="submitting"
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
  import type { AdminSpace } from '@/types/space'
  import { useDialogController } from '@/composables/useDialogController'
  import SpaceBasicPanel from '@/views/system/space/SpaceManagePanel/SpaceBasicPanel.vue'
  import SpaceMemberPanel from '@/views/system/space/SpaceManagePanel/SpaceMemberPanel.vue'

  interface Props {
    space?: AdminSpace | null
    modelValue: boolean
    defaultQuotaBytes: number
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    success: []
  }>()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  const isEdit = computed(() => !!props.space?.spaceUid)

  // 可拖拽对话框
  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
  function setDialogCardRef(el: any) { dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null }
  function setTitleRef(el: any) { titleRef.value = el instanceof HTMLElement ? el : el?.$el || null }

  const activeTab = ref<'basic' | 'members'>('basic')
  const basicFormRef = ref<{ submit: () => Promise<void>; submitting: boolean } | null>(null)
  const submitting = computed(() => !!basicFormRef.value?.submitting)

  watch(visible, (currentVisible) => {
    if (currentVisible) {
      activeTab.value = 'basic'
    }
  })

  const handleSubmit = () => {
    if (activeTab.value !== 'basic') {
      return
    }
    void basicFormRef.value?.submit()
  }

  const handleBasicSuccess = () => {
    visible.value = false
    emit('success')
  }

  useDialogController({
    dialogRef: dialogCardRef,
    dragHandleRef: titleRef,
    onClose: () => { visible.value = false },
    onConfirm: handleSubmit,
  })
</script>

<style scoped>
  .v-card {
    font-family: 'Microsoft YaHei', '微软雅黑', sans-serif;
  }
</style>
