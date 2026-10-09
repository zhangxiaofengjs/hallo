<template>
  <Dialog v-model="visible" :title="groupName" :max-width="500" persistent>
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
  </Dialog>
</template>

<script lang="ts" setup>
  import Dialog from '@/components/Dialog.vue'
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

  // 对话框内部状态：与 modelValue 双向同步（Dialog 的 v-model 需要可写 ref）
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

  const handleClose = () => {
    visible.value = false
  }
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
