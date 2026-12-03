<template>
  <Dialog v-model="visible" title="设置管理员" :max-width="420" persistent>
    <v-card-text class="pt-2 pb-2">
      <div class="d-flex align-center ga-2">
        <SearchField
          v-model="searchKeyword"
          label="查找管理员"
          placeholder="输入姓名或账户"
          class="flex-grow-1 member-search-field"
        />
        <v-btn
          color="primary"
          variant="tonal"
          prepend-icon="mdi-account-plus"
          @click="showSelectDialog = true"
        >
          添加管理员
        </v-btn>
      </div>
      <v-divider class="mt-2" />
      <div class="overflow-y-auto h-scrollbar" style="height: 336px">
        <div v-if="filteredAdmins.length === 0" class="text-center text-medium-emphasis py-4"
          style="font-size: 15px">
          {{ searchKeyword ? '无匹配管理员' : '暂无管理员' }}
        </div>
        <div
          v-for="user in filteredAdmins"
          :key="user.uid"
          class="admin-row d-flex align-center py-1 px-2"
        >
          <v-badge
            dot
            :color="toolService.getStatusColor(user)"
            location="bottom right"
            offset-x="-4"
            offset-y="0"
          >
            <Avatar
              :text="user.nickname"
              :avatar="user.avatar"
              size="32"
              class="text-h6"
            />
          </v-badge>
          <div class="ml-2 flex-grow-1">
            <div class="text-truncate" style="font-size: 15px">{{ user.nickname }}</div>
            <div v-if="user.account" class="text-caption text-medium-emphasis">
              @{{ user.account }}
            </div>
          </div>
          <ConfirmPopover
            title="移除管理员"
            :message="`确定要移除管理员“${user.nickname}”吗？`"
            @confirm="handleRemove(user)"
          >
            <template v-slot:activator>
              <v-btn color="primary" variant="flat" size="small">移除</v-btn>
            </template>
          </ConfirmPopover>
        </div>
      </div>
    </v-card-text>
  </Dialog>

  <!-- 添加管理员：弹窗多选候选成员，确定后回填到上方列表 -->
  <UserSelectDialog
    v-model="showSelectDialog"
    :users="candidateUsers"
    title="添加管理员"
    @confirm="handleAddAdmins"
  />
</template>

<script lang="ts" setup>
  import ConfirmPopover from '@/components/ConfirmPopover.vue'
  import Dialog from '@/components/Dialog.vue'
  import SearchField from '@/components/SearchField.vue'
  import UserSelectDialog from '@/components/UserSelectDialog.vue'
  import { GroupRoleEnum } from '@/enums/userEnum'
  import type { GroupMember, User } from '@/types/user'
  import Avatar from '@/components/Avatar.vue'
  import toolService from '@/utils/toolUtil'
  import { computed, ref, watch } from 'vue'

  const props = defineProps<{
    modelValue: boolean
    users: GroupMember[]
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    add: [userUids: string[]]
    remove: [userUid: string]
  }>()

  const visible = ref(false)
  const searchKeyword = ref('')
  const showSelectDialog = ref(false)

  watch(
    () => props.modelValue,
    (val) => {
      visible.value = val
      if (val) {
        searchKeyword.value = ''
        showSelectDialog.value = false
      }
    }
  )
  watch(visible, (val) => {
    emit('update:modelValue', val)
  })

  const filteredAdmins = computed(() => {
    const keyword = searchKeyword.value.toLowerCase()
    return props.users.filter((u) => {
      if (u.groupRole !== GroupRoleEnum.ADMIN) return false
      if (!keyword) return true
      return (
        u.nickname?.toLowerCase().includes(keyword) || u.account?.toLowerCase().includes(keyword)
      )
    })
  })
  // 可添加为管理员的候选：普通成员
  const candidateUsers = computed(() =>
    props.users.filter((u) => (u.groupRole ?? GroupRoleEnum.MEMBER) === GroupRoleEnum.MEMBER)
  )

  const handleRemove = (user: GroupMember) => {
    emit('remove', user.uid)
  }

  const handleAddAdmins = (users: User[]) => {
    emit('add', users.map((u) => u.uid))
  }
</script>

<style scoped>
  :deep(.member-search-field input) {
    font-size: 15px;
  }

  .member-search-field :deep(.v-label.v-field-label) {
    font-size: 15px;
  }

  .admin-row {
    border-radius: 6px;
    transition: background-color 0.15s ease;
  }

  .admin-row:hover {
    background-color: rgba(var(--v-theme-on-surface), 0.04);
  }
</style>
