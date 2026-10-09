<template>
  <Dialog v-model="visible" title="编辑空间" :max-width="640" persistent>
    <v-tabs v-model="activeTab" color="primary" class="px-4">
      <v-tab value="basic">基本信息</v-tab>
      <v-tab value="members">成员一览</v-tab>
    </v-tabs>
    <v-divider />

    <v-window v-model="activeTab" class="space-manage-window">
      <v-window-item value="basic" class="space-manage-tab">
        <div class="space-manage-tab__scroll">
          <space-basic-panel :space="props.space" />
        </div>
      </v-window-item>

      <v-window-item value="members" class="space-manage-tab">
        <space-member-panel :space-uid="props.space?.spaceUid ?? ''" />
      </v-window-item>
    </v-window>
  </Dialog>
</template>

<script setup lang="ts">
  import Dialog from '@/components/Dialog.vue'
  import type { AdminSpace } from '@/types/space'
  import SpaceBasicPanel from '@/views/system/space/SpaceManagePanel/SpaceBasicPanel.vue'
  import SpaceMemberPanel from '@/views/system/space/SpaceManagePanel/SpaceMemberPanel.vue'
  import { computed, ref, watch } from 'vue'

  interface Props {
    space?: AdminSpace | null
    modelValue: boolean
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
  }>()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  const activeTab = ref<'basic' | 'members'>('basic')

  watch(visible, (currentVisible) => {
    if (currentVisible) {
      activeTab.value = 'basic'
    }
  })
</script>

<style scoped>
  .space-manage-window {
    height: 50vh;
  }

  .space-manage-tab {
    display: flex;
    flex-direction: column;
    height: 100%;
    padding: 20px;
    overflow: hidden;
  }

  .space-manage-tab__scroll {
    flex: 1 1 0%;
    min-height: 0;
    overflow-y: auto;
  }
</style>
