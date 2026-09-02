<template>
  <v-dialog v-model="visible" max-width="500" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title
        :ref="setTitleRef"
        class="d-flex align-center font-weight-bold"
        style="cursor: move; user-select: none"
      >
        <span class="text-truncate">{{ groupName }}</span>
        <v-spacer />
        <v-btn icon="mdi-close" variant="text" size="small" @click="handleClose" />
      </v-card-title>
      <v-divider />
      <v-tabs v-model="tab" color="primary" density="compact" height="44" class="px-2">
        <v-tab value="info" :ripple="false">信息</v-tab>
        <v-tab value="members" :ripple="false">成员</v-tab>
      </v-tabs>
      <v-window v-model="tab" class="manage-window">
        <v-window-item value="info" class="manage-tab">
          <InfoTab
            :visible="visible"
            :group-uid="groupUid"
            :group-name="groupName"
            :group-avatar="groupAvatar"
            :my-role="myRole"
            @group-updated="emit('group-updated', $event)"
          />
        </v-window-item>
        <v-window-item value="members" class="manage-tab">
          <MembersTab
            :visible="visible"
            :group-uid="groupUid"
            :group-name="groupName"
            :users="users"
            :login-user-uid="loginUserUid"
            :my-role="myRole"
            @add-member="emit('add-member')"
            @changed="emit('changed')"
            @self-removed="emit('self-removed')"
            @close="handleClose"
          />
        </v-window-item>
      </v-window>
    </v-card>
  </v-dialog>
</template>

<script lang="ts" setup>
  import { useDialogController } from '@/composables/useDialogController'
  import type { User } from '@/types/user'
  import { computed, ref, watch } from 'vue'
  import InfoTab from './ManageDialog/InfoTab.vue'
  import MembersTab from './ManageDialog/MembersTab.vue'

  const props = defineProps<{
    modelValue: boolean
    groupUid: string
    groupName: string
    groupAvatar?: string
    users: User[]
    loginUserUid: string
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    'add-member': []
    'self-removed': []
    changed: []
    'group-updated': [info: { name: string; avatar?: string }]
  }>()

  // 对话框内部状态：与 modelValue 双向同步（useDialogController 需要可写 ref）
  const visible = ref(false)
  const tab = ref('info')

  watch(
    () => props.modelValue,
    (val) => {
      visible.value = val
      if (val) {
        // 每次打开重置到信息 tab
        tab.value = 'info'
      }
    }
  )
  watch(visible, (val) => {
    emit('update:modelValue', val)
  })

  // 当前登录用户在群内的角色（下发 Info/Members 两个 tab 做权限判断）
  const myRole = computed(() => props.users.find((u) => u.uid === props.loginUserUid)?.groupRole)

  // ---------- 可拖拽对话框 ----------
  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
  // 兼容组件 ref（取 $el）
  function setDialogCardRef(el: any) {
    dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }
  function setTitleRef(el: any) {
    titleRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }

  const handleClose = () => {
    visible.value = false
  }

  useDialogController({
    dialogRef: dialogCardRef,
    dragHandleRef: titleRef,
    onClose: handleClose,
  })
</script>

<style scoped>
  .manage-window {
    height: 50vh;
  }

  .manage-tab {
    display: flex;
    flex-direction: column;
    height: 100%;
    overflow: hidden;
  }
</style>
