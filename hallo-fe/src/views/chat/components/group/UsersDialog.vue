<template>
  <v-dialog v-model="showUsersDialog" max-width="500" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title :ref="setTitleRef" class="d-flex align-center font-weight-bold" style="cursor: move; user-select: none;">
        管理群成员
        <v-spacer />
        <v-btn icon="mdi-close" variant="text" size="small" @click="handleClose" />
      </v-card-title>
      <v-divider />
      <v-card-text class="pb-2">
        <div class="d-flex align-center ga-2">
          <v-text-field
            v-model="searchKeyword"
            label="查找成员"
            placeholder="输入姓名、账户或邮件"
            prepend-inner-icon="mdi-magnify"
            variant="outlined"
            density="compact"
            hide-details
            clearable
            single-line
            class="flex-grow-1"
          />
          <v-btn
            color="primary"
            variant="tonal"
            prepend-icon="mdi-account-plus"
            class="add-member-btn"
            @click="showAddUserToGroupDialog"
          >
            添加成员
          </v-btn>
        </div>
      </v-card-text>
      <v-divider />
      <v-card-text class="overflow-y-auto pt-2 pb-2" style="max-height: 50vh">
        <v-list v-if="filteredUsers.length > 0" density="compact">
          <v-list-item v-for="user in filteredUsers" :key="user.uid" class="member-item">
            <template v-slot:prepend>
              <v-badge
                dot
                :color="toolService.getStatusColor(user)"
                location="bottom right"
                offset-x="6"
                offset-y="0"
              >
                <v-avatar
                  :color="toolService.getAvatarColor(user.uid)"
                  :text="user.nickname?.substring(0, 1) || ''"
                  :image="resolveAvatarUrl(user.avatar)"
                  class="mr-2 text-h6"
                />
              </v-badge>
            </template>
            <v-list-item-title class="text-truncate">
              <span>{{ (user.nickname || '').length > 14 ? (user.nickname || '').slice(0, 14) + '…' : user.nickname }}</span>
              <span v-if="user.mail" class="text-caption text-medium-emphasis ml-1">{{ user.mail }}</span>
            </v-list-item-title>
            <v-list-item-subtitle
              class="text-caption text-medium-emphasis"
            >
              @{{ user.account }}
            </v-list-item-subtitle>
            <template v-slot:append>
              <ConfirmPopover
                title="移除成员"
                :message="`确定要移除成员“${user.nickname}”吗？`"
                @confirm="handleRemoveGroupUser(user)"
              >
                <template v-slot:activator>
                  <v-btn color="primary" variant="flat" size="small">
                    移除
                  </v-btn>
                </template>
              </ConfirmPopover>
            </template>
          </v-list-item>
        </v-list>
        <div v-else class="text-center text-medium-emphasis py-4">
          {{ searchKeyword ? '未找到匹配的成员' : '暂无成员' }}
        </div>
      </v-card-text>
    </v-card>
  </v-dialog>
  <!-- 联系人一览对话框（添加成员）：exclude-uids 排除当前群已有成员 -->
  <contact-overview-dialog
    v-model="showUserListDialog"
    mode="addToGroup"
    :exclude-uids="existingGroupMemberUids"
    @confirm="handleAddUsersToGroup"
  ></contact-overview-dialog>
</template>

<script lang="ts" setup>
import ConfirmPopover from '@/components/ConfirmPopover.vue'
import ContactOverviewDialog from '@/components/ContactOverviewDialog.vue'
import { useDialogController } from '@/composables/useDialogController'
import { resolveAvatarUrl } from '@/utils/avatarUtil'
import toolService from '@/utils/toolUtil'
import { GROUP_USERS_KEY } from '@/views/chat/composables/group/useUsers'
import { computed, inject, ref } from 'vue'

// 自取 ChatPanelView provide 的共享 useUsers 实例，避免父级逐一转发 props/events
const {
  showUsersDialog,
  groupUsers,
  showUserListDialog,
  showAddUserToGroupDialog,
  handleAddUsersToGroup,
  handleRemoveGroupUser,
} = inject(GROUP_USERS_KEY)!

// 当前群组已有成员的 UID 列表（添加成员弹窗排除）
const existingGroupMemberUids = computed(() => groupUsers.value.map((m) => m.uid))

// 可拖拽对话框
const dialogCardRef = ref<HTMLElement | null>(null)
const titleRef = ref<HTMLElement | null>(null)
function setDialogCardRef(el: any) { dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null }
function setTitleRef(el: any) { titleRef.value = el instanceof HTMLElement ? el : el?.$el || null }
const searchKeyword = ref('')

const filteredUsers = computed(() => {
  if (!searchKeyword.value) return groupUsers.value
  const keyword = searchKeyword.value.toLowerCase()
  return groupUsers.value.filter(
    (u) =>
      u.nickname?.toLowerCase().includes(keyword) ||
      u.account?.toLowerCase().includes(keyword) ||
      u.mail?.toLowerCase().includes(keyword)
  )
})

const handleClose = () => {
  showUsersDialog.value = false
}

useDialogController({
  dialogRef: dialogCardRef,
  dragHandleRef: titleRef,
  onClose: handleClose,
})
</script>

<style scoped>
.member-item :deep(.v-list-item__prepend) {
  align-self: center;
}

/* 头像、"移除"按钮与搜索框左右对齐：抵消 v-list-item 的两侧内边距 */
:deep(.v-list-item) {
  padding-inline-start: 0 !important;
  padding-inline-end: 0 !important;
}

/* 黑色主题色 + 黑天模式：tonal「添加成员」按钮文字/图标用主色（黑）在黑底不可见，反白；
   tonal 底色由 currentColor 决定，反白后底色也随之变浅、清晰可见 */
html.theme-black.theme-dark .add-member-btn {
  color: rgba(255, 255, 255, 0.85) !important;
}

</style>
