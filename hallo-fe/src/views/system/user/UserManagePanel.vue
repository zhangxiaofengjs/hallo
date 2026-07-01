<template>
  <div class="user-panel ma-3">
    <!-- 查询区 -->
    <v-card rounded="0" elevation="0" class="mb-4 query-card">
      <v-card-text class="px-4 py-5">
        <v-row align="center">
          <v-col cols="12" md="3" class="d-flex">
            <v-text-field
              v-model="keywordInput"
              label="请输入姓名"
              variant="outlined"
              density="compact"
              hide-details
              clearable
              class="search-input"
              @keyup.enter="handleSearch"
            />
          </v-col>

          <v-col cols="12" md="6" class="d-flex align-center ga-2">
            <v-btn color="success" prepend-icon="mdi-magnify" @click="handleSearch">查询</v-btn>
            <v-btn color="primary" prepend-icon="mdi-plus" @click="addUser">新增用户</v-btn>
            <v-spacer />
          </v-col>
        </v-row>
      </v-card-text>
    </v-card>

    <!-- 用户列表 -->
    <v-card rounded="0" elevation="0">
      <v-card-title class="px-4 py-3 d-flex align-center justify-space-between">
        <span class="text-subtitle-1 font-weight-bold">用户列表</span>
      </v-card-title>

      <v-data-table
        v-model:page="page"
        v-model:items-per-page="itemsPerPage"
        :headers="headers"
        :items="users"
        :loading="loading"
        class="user-table text-body-2"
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
          >
            {{ USER_STATUS_MAP[item.status as UserStatusEnum].label ?? '未知' }}
          </v-chip>
        </template>

        <template #item.role="{ item }">
          {{ USER_ROLE_MAP[item.role as UserRoleEnum] ?? '未知角色' }}
        </template>

        <template #item.actions="{ item }">
          <v-btn color="primary" size="small" variant="tonal" @click="editUser(item)">编辑</v-btn>
          <v-btn
            class="ml-2"
            color="error"
            size="small"
            variant="tonal"
            @click="confirmDeleteUser(item.uid)"
          >
            删除
          </v-btn>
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
  import { onMounted, ref } from 'vue'
  import type { DataTableHeader } from 'vuetify'
  import type { User } from '@/types/user'
  import userService from '@/services/userService'
  import { useShowYesNoDialog } from '@/composables/useComDialog'
  import { useToast } from '@/composables/useToast'
  import type BizError from '@/types/error'
  import UserAddDialog from './components/UserAddDialog.vue'
  import { USER_STATUS_MAP, USER_ROLE_MAP } from '@/constants/userConstant.ts'
  import { UserRoleEnum, UserStatusEnum } from '@/enums/userEnum'

  const users = ref<User[]>([])
  const loading = ref(false)
  const page = ref(1)
  const itemsPerPage = ref(10)
  const keywordInput = ref('')

  const headers: DataTableHeader[] = [
    { title: 'No.', key: 'num', sortable: false },
    { title: '账户', key: 'account' },
    { title: '姓名', key: 'nickname' },
    { title: '邮箱', key: 'mail' },
    { title: '状态', key: 'status' },
    { title: '角色', key: 'role', sortable: false },
    { title: '操作', key: 'actions', sortable: false },
  ]
  // 弹框初始化
  const dialog = useShowYesNoDialog()
  const toast = useToast()
  const userDialogVisible = ref(false)
  const currentUser = ref<User | null>(null)

  // 查询
  const handleSearch = async () => {
    page.value = 1
    await loadUsers()
  }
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

  const handleDialogSuccess = async () => {
    await loadUsers()
  }

  // 初始加载
  onMounted(() => {
    void loadUsers()
  })
</script>

<style scoped>
  .query-card {
    min-height: 80px;
  }

  .search-input :deep(.v-field__outline) {
    --v-field-border-opacity: 1;
    color: #d9d9d9;
  }

  :deep(.user-table .v-data-table__tr:hover) {
    background-color: #eefff1 !important;
  }
</style>
