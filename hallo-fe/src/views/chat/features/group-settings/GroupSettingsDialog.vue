<template>
  <Dialog v-model="visible" :title="group?.nickname" :max-width="500" persistent>
    <v-tabs v-model="tab" color="primary" density="compact" height="44" class="px-2">
      <v-tab value="info" :ripple="false">信息</v-tab>
      <v-tab value="members" :ripple="false">成员</v-tab>
    </v-tabs>
    <v-window v-model="tab" class="manage-window">
      <v-window-item value="info" class="manage-tab">
        <InfoTab
          :visible="visible"
          :group-uid="groupUid"
          :group-name="group?.nickname ?? ''"
          :group-avatar="group?.avatar"
          :my-role="myRole"
          @group-updated="handleGroupUpdated"
        />
      </v-window-item>
      <v-window-item value="members" class="manage-tab">
        <MembersTab
          :visible="visible"
          :group-uid="groupUid"
          :group-name="group?.nickname ?? ''"
          :users="members"
          :login-user-uid="loginUserUid"
          :my-role="myRole"
          @add-member="handleAddMember"
          @changed="loadMembers"
          @self-removed="handleSelfRemoved"
          @close="visible = false"
        />
      </v-window-item>
    </v-window>
  </Dialog>
</template>

<script lang="ts" setup>
  import Dialog from '@/components/Dialog.vue'
  import { useContactSelectDialog } from '@/composables/useContactSelectDialog'
  import { useToast } from '@/composables/useToast'
  import groupService from '@/services/groupService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useUsersStore } from '@/stores/usersStore'
  import InfoTab from '@/views/chat/features/group-settings/GroupSettingsDialog/InfoTab.vue'
  import MembersTab from '@/views/chat/features/group-settings/GroupSettingsDialog/MembersTab.vue'
  import { computed, ref, watch } from 'vue'
  import { useRouter } from 'vue-router'

  /**
   * 群设置弹窗（信息/成员，命令式挂载，全局唯一）。
   * 群资料、成员与角色直接读写名录，不再经会话面板转发。
   */
  const props = defineProps<{
    modelValue: boolean
    groupUid: string
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
  }>()

  const usersStore = useUsersStore()
  const loginUserStore = useLoginUserStore()
  const router = useRouter()
  const toast = useToast()
  const showError = toast.errorFn('群成员操作失败')
  const selectContacts = useContactSelectDialog()

  const visible = computed({
    get: () => props.modelValue,
    set: (value: boolean) => emit('update:modelValue', value),
  })

  const group = computed(() => usersStore.getUser(props.groupUid))
  const members = computed(() => usersStore.membersOf(props.groupUid))
  const loginUserUid = computed(() => loginUserStore.user?.uid ?? '')
  const myRole = computed(
    () => members.value.find((user) => user.uid === loginUserUid.value)?.groupRole
  )

  const tab = ref('info')
  const loadMembers = () => usersStore.loadGroupMembers(props.groupUid)

  watch(
    visible,
    (value) => {
      if (!value) return
      // 每次打开重置到信息 tab，并刷新一次成员/角色
      tab.value = 'info'
      void loadMembers()
    },
    { immediate: true }
  )

  /** 群名称/头像保存后就地更新名录，头部与会话列表随之刷新 */
  const handleGroupUpdated = (info: { name: string; avatar?: string }) => {
    usersStore.patchUser(props.groupUid, { nickname: info.name, avatar: info.avatar })
  }

  const handleSelfRemoved = () => {
    visible.value = false
    void usersStore.refreshContacts()
    router.push('/')
  }

  /** 添加成员：先选联系人（排除已在群内的），再把选中用户加入群组 */
  async function handleAddMember() {
    const selected = await selectContacts({
      mode: 'addToGroup',
      excludeUids: members.value.map((user) => user.uid),
    })
    if (!selected?.length) return
    try {
      await groupService.addUsersToGroup(
        props.groupUid,
        selected.map((user) => user.uid)
      )
      await loadMembers()
    } catch (error) {
      showError(error)
    }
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
