<template>
  <div class="user-panel ma-3">
    <!-- 查询区 -->
    <v-card rounded="0" elevation="0" class="mb-4 query-card">
      <v-card-text class="px-4 py-5">
        <v-row align="center">
          <v-col cols="12" md="3" class="d-flex">
            <v-text-field
              v-model="keywordInput"
              placeholder="输入姓名搜索"
              variant="outlined"
              density="compact"
              hide-details
              clearable
              class="search-input"
              spellcheck="false"
            />
          </v-col>
          <v-col cols="12" md="6" class="d-flex align-center ga-2">
            <v-btn color="primary" prepend-icon="mdi-plus" @click="addUser">新增用户</v-btn>
            <v-spacer />
          </v-col>
        </v-row>
      </v-card-text>
    </v-card>

    <!-- 用户列表 -->
    <v-card rounded="0" elevation="0" class="table-card">
      <v-card-title class="px-4 py-3 d-flex align-center justify-space-between">
        <span class="text-subtitle-1 font-weight-bold">用户列表</span>
      </v-card-title>

      <v-data-table
        v-model:page="page"
        v-model:items-per-page="itemsPerPage"
        :headers="headers"
        :items="users"
        :loading="loading"
        fixed-header
        class="user-table text-body-2 table-hover-blue"
        sort-asc-icon="mdi-sort-ascending"
        sort-desc-icon="mdi-sort-descending"
        sort-icon="mdi-swap-vertical"
        loading-text="加载中..."
        no-data-text="暂无数据"
        items-per-page-text="每页条数"
        page-text="{0} - {1} 共 {2} 条"
        striped="even"
        hover
      >
        <template #item.num="{ index }">
          {{ (page - 1) * itemsPerPage + index + 1 }}
        </template>

        <template #item.status="{ item }">
          <v-chip
            size="small"
            label
            variant="tonal"
            :color="USER_STATUS_MAP[item.status as UserStatusEnum].color ?? 'grey'"
            style="user-select: none"
          >
            {{ USER_STATUS_MAP[item.status as UserStatusEnum].label ?? '未知' }}
          </v-chip>
        </template>

        <template #item.role="{ item }">
          <v-chip
            size="small"
            label
            variant="tonal"
            :color="item.role === UserRoleEnum.ADMIN ? 'warning' : ''"
            style="user-select: none"
          >
            {{ USER_ROLE_MAP[item.role as UserRoleEnum] ?? '未知角色' }}
          </v-chip>
        </template>

        <template #item.actions="{ item }">
          <div style="white-space: nowrap">
            <v-btn color="primary" size="small" variant="tonal" @click="editUser(item)">编辑</v-btn>
            <v-btn
              class="ml-2"
              color="info"
              size="small"
              variant="tonal"
              @click="confirmResetPassword(item)"
            >
              重置密码
            </v-btn>
            <v-btn
              v-if="item.status === UserStatusEnum.CANCELED"
              class="ml-2"
              color="success"
              size="small"
              variant="tonal"
              @click="confirmRestoreUser(item.uid)"
            >
              恢复
            </v-btn>
            <v-btn
              v-else
              class="ml-2"
              color="error"
              size="small"
              variant="tonal"
              @click="confirmDeleteUser(item.uid)"
            >
              删除
            </v-btn>
          </div>
        </template>
      </v-data-table>
    </v-card>
    <user-add-dialog
      v-model="userDialogVisible"
      :user="currentUser"
      @success="handleDialogSuccess"
    />
  </div>
</template>

<script setup lang="ts">
  import { useShowYesNoDialog } from '@/composables/useComDialog'
  import { useToast } from '@/composables/useToast'
  import { USER_ROLE_MAP, USER_STATUS_MAP } from '@/constants/userConstant.ts'
  import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
  import { UserRoleEnum, UserStatusEnum } from '@/enums/userEnum'
  import userService from '@/services/userService'
  import { useWebSocketStore } from '@/stores/websocketStore'
  import type { User } from '@/types/user'
  import type BizError from '@/utils/bizErrorUtil'
  import UserAddDialog from '@/views/system/user/UserManagePanel/UserAddDialog.vue'
  import '@styles/common.less'
  import { onMounted, onUnmounted, ref, watch } from 'vue'
  import type { DataTableHeader } from 'vuetify'

  const users = ref<User[]>([])
  const loading = ref(false)
  const page = ref(1)
  const itemsPerPage = ref(10)
  const keywordInput = ref('')

  const headers: DataTableHeader[] = [
    { title: 'No.', key: 'num', sortable: false },
    { title: '账户', key: 'account' },
    { title: '姓名', key: 'nickname' },
    { title: '邮箱', key: 'mail', maxWidth: 200 },
    { title: '状态', key: 'status' },
    { title: '角色', key: 'role', sortable: false },
    { title: '操作', key: 'actions', sortable: false, width: 220 },
  ]
  // 弹框初始化
  const dialog = useShowYesNoDialog()
  const websocketStore = useWebSocketStore()
  const toast = useToast()
  const userDialogVisible = ref(false)
  const currentUser = ref<User | null>(null)

  // 实时搜索（防抖 400ms）
  let searchTimer: ReturnType<typeof setTimeout> | null = null
  watch(keywordInput, () => {
    if (searchTimer) clearTimeout(searchTimer)
    searchTimer = setTimeout(() => {
      page.value = 1
      loadUsers()
    }, 400)
  })

  // 加载用户信息
  const loadUsers = async () => {
    loading.value = true
    try {
      users.value = await userService.getUserList(keywordInput.value?.trim() || '')
    } finally {
      loading.value = false
    }
  }

  const confirmDeleteUser = (userUId: string) => {
    dialog.useShowYesNoDialog({
      title: '提示',
      message: '确认删除该用户吗？',
      onConfirm: () => {
        void deleteUser(userUId)
      },
    })
  }
  // 新增用户
  const addUser = () => {
    currentUser.value = null
    userDialogVisible.value = true
  }
  //编辑用户
  const editUser = (user: User) => {
    currentUser.value = user
    userDialogVisible.value = true
  }
  // 重置密码（生成随机密码）
  const confirmResetPassword = (user: User) => {
    const name = user.nickname || user.account || user.uid
    dialog.useShowYesNoDialog({
      title: '提示',
      message: `确认重置用户「${name}」的密码吗？`,
      onConfirm: () => {
        void resetPassword(user.uid)
      },
    })
  }
  const resetPassword = async (userUId: string) => {
    if (!userUId) {
      return
    }
    try {
      const newPassword = await userService.resetPassword(userUId)
      dialog.useShowYesNoDialog({
        title: '提示',
        message: '密码已经更新为：',
        copyText: newPassword,
        hideCancel: true,
        confirmText: '确定',
        onConfirm: () => {},
      })
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    }
  }
  // 删除用户（软删除）
  const deleteUser = async (userUId: string) => {
    if (!userUId) {
      return
    }
    try {
      await userService.deleteUser(userUId)
      toast.success('删除成功')
      await loadUsers()
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    }
  }
  // 恢复已注销用户
  const confirmRestoreUser = (userUId: string) => {
    dialog.useShowYesNoDialog({
      title: '提示',
      message: '确认恢复该用户吗？',
      onConfirm: () => {
        void restoreUser(userUId)
      },
    })
  }
  const restoreUser = async (userUId: string) => {
    if (!userUId) {
      return
    }
    try {
      await userService.restoreUser(userUId)
      toast.success('恢复成功')
      await loadUsers()
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    }
  }

  const handleDialogSuccess = async () => {
    await loadUsers()
  }

  // 实时上下线
  let unsubscribeWs: (() => void) | null = null

  const handleStatusEvent = (event: any) => {
    if (
      event.eventType === UserEventTypeEnum.USER_ONLINE ||
      event.eventType === UserEventTypeEnum.USER_OFFLINE
    ) {
      const target = users.value.find((u) => u.uid === event.userUid)
      if (target && target.status !== UserStatusEnum.CANCELED) {
        target.status =
          event.eventType === UserEventTypeEnum.USER_ONLINE
            ? UserStatusEnum.ONLINE
            : UserStatusEnum.OFFLINE
      }
    }
  }

  // 初始加载
  onMounted(() => {
    void loadUsers()
    unsubscribeWs = websocketStore.subscribe((type, data) => {
      if (type === 'event') handleStatusEvent(data)
    })
  })

  onUnmounted(() => {
    if (unsubscribeWs) {
      unsubscribeWs()
      unsubscribeWs = null
    }
  })
</script>

<style scoped>
  .query-card {
    min-height: 80px;
    flex-shrink: 0;
  }

  .search-input :deep(.v-field__outline) {
    --v-field-border-opacity: 1;
    color: #d9d9d9;
  }

  /* 让面板占满可用高度，仅列表内容区域滚动。
     ma-3 上下各 12px 外边距，需从 100% 中扣除，避免整体多出滚动空间 */
  .user-panel {
    display: flex;
    flex-direction: column;
    height: calc(100% - 24px);
    min-height: 0;
  }

  .table-card {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
  }

  /* v-data-table 根元素及其 v-table 均占满剩余高度 */
  .user-table {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
  }
  .user-table :deep(.v-table) {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
  }
  /* 只有表格内容（表体）滚动，表头和底部分页保持可见 */
  .user-table :deep(.v-table__wrapper) {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
  }
</style>
