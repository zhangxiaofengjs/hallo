<template>
  <!-- 群管理对话框（信息/成员） -->
  <ManageDialog
    v-model="showManageDialog"
    :group-uid="groupUid"
    :group-name="groupName"
    :group-avatar="groupAvatar"
    :users="users"
    :login-user-uid="loginUserUid"
    @add-member="showAddMemberDialog = true"
    @self-removed="emit('self-removed')"
    @changed="emit('refresh')"
    @group-updated="emit('group-updated', $event)"
  />
  <!-- 联系人一览对话框（添加成员）：候选为当前空间全部用户，exclude-uids 排除当前群已有成员 -->
  <ContactOverviewDialog
    v-model="showAddMemberDialog"
    mode="addToGroup"
    :exclude-uids="users.map((u) => u.uid)"
    @confirm="handleAddUsersToGroup"
  />
</template>

<script lang="ts" setup>
  import ContactOverviewDialog from '@/components/ContactOverviewDialog.vue'
  import { useToast } from '@/composables/useToast'
  import groupService from '@/services/groupService'
  import type { User } from '@/types/user'
  import ManageDialog from '@/views/chat/components/group/GroupFeature/GroupManageCenter/ManageDialog.vue'
  import { ref } from 'vue'

  const props = defineProps<{
    groupUid: string
    groupName: string
    groupAvatar?: string
    users: User[]
    loginUserUid: string
  }>()

  const emit = defineEmits<{
    /** 成员数据变化 → 父级重新加载成员列表 */
    refresh: []
    /** 当前用户退出群组/被移出群组 */
    'self-removed': []
    /** 群信息（名称/头像）变更 */
    'group-updated': [info: { name: string; avatar?: string }]
  }>()

  const toast = useToast()
  const showError = toast.errorFn('群成员操作失败')

  const showManageDialog = ref(false)
  const showAddMemberDialog = ref(false)

  /** 打开群管理对话框（先刷新成员数据） */
  function open() {
    emit('refresh')
    showManageDialog.value = true
  }

  /** 添加选中的联系人到群组 */
  async function handleAddUsersToGroup(users: User[]) {
    const uid = props.groupUid
    if (!uid) return
    try {
      await groupService.addUsersToGroup(
        uid,
        users.map((u) => u.uid)
      )
      showAddMemberDialog.value = false
      emit('refresh')
    } catch (error: any) {
      showError(error)
    }
  }

  // 暴露给父级（GroupFeature）驱动
  defineExpose({ open })
</script>
