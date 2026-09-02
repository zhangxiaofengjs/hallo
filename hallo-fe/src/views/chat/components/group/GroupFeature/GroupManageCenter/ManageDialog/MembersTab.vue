<template>
  <!-- ===== 成员 tab：搜索 + 分组列表 ===== -->
  <v-card-text class="manage-tab__scroll h-scrollbar pb-2">
    <div class="member-search-sticky">
      <div class="d-flex align-center ga-2">
        <v-text-field
          v-model="searchKeyword"
          label="查找成员"
          placeholder="输入姓名或账户"
          prepend-inner-icon="mdi-magnify"
          variant="outlined"
          density="compact"
          hide-details
          clearable
          single-line
          class="flex-grow-1 member-search-field"
        />
        <v-btn
          v-if="canManageMembers"
          color="primary"
          variant="tonal"
          prepend-icon="mdi-account-plus"
          @click="$emit('add-member')"
        >
          添加成员
        </v-btn>
      </div>
      <v-divider class="mt-2" />
    </div>
    <template v-for="section in memberSections" :key="section.key">
      <div class="member-section-header d-flex align-center ga-2">
        <span class="member-section-title">{{ section.title }}</span>
        <template v-if="section.key === 'ownerAdmin' && isOwner">
          <v-spacer />
          <v-menu location="bottom end">
            <template v-slot:activator="{ props: menuProps }">
              <v-btn
                icon="mdi-dots-horizontal"
                variant="text"
                size="36"
                class="member-dots-btn"
                v-bind="menuProps"
              />
            </template>
            <div class="member-menu">
              <button
                type="button"
                class="member-menu-item"
                @click="showTransferDialog = true"
              >
                <v-icon icon="mdi-account-convert" size="15" class="member-menu-icon" />
                <span>转让群主</span>
              </button>
              <button
                type="button"
                class="member-menu-item"
                @click="showSetAdminDialog = true"
              >
                <v-icon icon="mdi-account-cog" size="15" class="member-menu-icon" />
                <span>设置管理员</span>
              </button>
            </div>
          </v-menu>
        </template>
      </div>
      <v-list v-if="section.users.length > 0" density="compact">
        <v-list-item v-for="user in section.users" :key="user.uid" class="member-item">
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
          <v-list-item-title class="text-truncate d-flex align-center ga-1 ml-2">
            <span style="font-size: 15px">
              {{
                (user.nickname || '').length > 12
                  ? (user.nickname || '').slice(0, 12) + '…'
                  : user.nickname
              }}
            </span>
            <v-chip
              v-if="user.groupRole === GroupRoleEnum.OWNER"
              size="x-small"
              color="primary"
              label
            >
              群主
            </v-chip>
            <v-chip
              v-else-if="user.groupRole === GroupRoleEnum.ADMIN"
              size="x-small"
              color="secondary"
              label
            >
              管理员
            </v-chip>
          </v-list-item-title>
          <v-list-item-subtitle class="text-caption text-medium-emphasis ml-2">
            @{{ user.account }}
          </v-list-item-subtitle>
          <template v-slot:append>
            <div class="d-flex align-center ga-1">
              <ConfirmPopover
                v-if="canRemove(user)"
                title="移除成员"
                :message="`确定要移除成员“${user.nickname}”吗？`"
                @confirm="handleRemoveMember(user)"
              >
                <template v-slot:activator>
                  <v-btn color="primary" variant="flat" size="small">移除</v-btn>
                </template>
              </ConfirmPopover>
            </div>
          </template>
        </v-list-item>
      </v-list>
      <div
        v-else-if="searchKeyword"
        class="text-center text-body-2 text-medium-emphasis py-2"
      >
        无匹配成员
      </div>
    </template>
  </v-card-text>

  <!-- 底部：退出群聊 -->
  <div class="manage-tab__fixed">
    <v-divider />
    <div class="d-flex" style="padding: 8px 13px 8px 18px">
      <ConfirmPopover
        title="退出群聊"
        :message="`确定要退出群聊“${groupName}”吗？`"
        @confirm="handleLeaveGroup"
      >
        <template v-slot:activator>
          <v-btn color="primary" variant="flat" size="small">退出群聊</v-btn>
        </template>
      </ConfirmPopover>
    </div>
  </div>

  <!-- 转让群主 -->
  <TransferOwnerDialog
    v-model="showTransferDialog"
    :users="transferCandidates"
    :current-owner-uid="ownerUser?.uid || ''"
    @confirm="handleTransferOwner"
  />
  <!-- 设置管理员 -->
  <SetAdminDialog
    v-model="showSetAdminDialog"
    :users="props.users"
    @add="handleAddAdmins"
    @remove="handleRemoveAdmin"
  />
</template>

<script lang="ts" setup>
  import ConfirmPopover from '@/components/ConfirmPopover.vue'
  import { useToast } from '@/composables/useToast'
  import { GroupRoleEnum } from '@/enums/userEnum'
  import groupService from '@/services/groupService'
  import type { User } from '@/types/user'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import toolService from '@/utils/toolUtil'
  import SetAdminDialog from './MembersTab/SetAdminDialog.vue'
  import TransferOwnerDialog from './MembersTab/TransferOwnerDialog.vue'
  import { computed, ref, watch } from 'vue'

  const props = defineProps<{
    /** 对话框可见性：打开时清空搜索词 */
    visible: boolean
    groupUid: string
    groupName: string
    users: User[]
    loginUserUid: string
    /** 当前登录用户在群内的角色 */
    myRole?: GroupRoleEnum
  }>()

  const emit = defineEmits<{
    /** 打开「添加成员」对话框 */
    'add-member': []
    /** 成员数据变化 → 父级重新加载成员列表 */
    changed: []
    /** 当前用户退出群组 → 关闭对话框 */
    'self-removed': []
    /** 请求关闭整个对话框（退出群聊后） */
    close: []
  }>()

  const toast = useToast()

  const isOwner = computed(() => props.myRole === GroupRoleEnum.OWNER)
  const canManageMembers = computed(
    () => props.myRole === GroupRoleEnum.OWNER || props.myRole === GroupRoleEnum.ADMIN
  )

  const searchKeyword = ref('')
  // 每次打开对话框：清空搜索词
  watch(
    () => props.visible,
    (val) => {
      if (val) {
        searchKeyword.value = ''
      }
    }
  )

  const showTransferDialog = ref(false)
  const showSetAdminDialog = ref(false)

  const ownerUser = computed(() => props.users.find((u) => u.groupRole === GroupRoleEnum.OWNER))
  const adminUsers = computed(() => props.users.filter((u) => u.groupRole === GroupRoleEnum.ADMIN))
  // 转让候选：除自己外的全部成员
  const transferCandidates = computed(() =>
    props.users.filter((u) => u.uid !== props.loginUserUid)
  )

  const matchKeyword = (u: User) => {
    if (!searchKeyword.value) return true
    const keyword = searchKeyword.value.toLowerCase()
    return u.nickname?.toLowerCase().includes(keyword) || u.account?.toLowerCase().includes(keyword)
  }

  // 分块展示：群主/管理员 与 普通成员
  const ownerAdminUsers = computed(() =>
    props.users.filter(
      (u) => u.groupRole === GroupRoleEnum.OWNER || u.groupRole === GroupRoleEnum.ADMIN
    )
  )
  // groupRole 为空视为普通成员
  const memberUsers = computed(() =>
    props.users.filter((u) => (u.groupRole ?? GroupRoleEnum.MEMBER) === GroupRoleEnum.MEMBER)
  )
  // 按角色降序（群主在前）
  const filteredOwnerAdmins = computed(() =>
    [...ownerAdminUsers.value.filter(matchKeyword)].sort(
      (a, b) => (b.groupRole ?? -1) - (a.groupRole ?? -1)
    )
  )
  const filteredMembers = computed(() => memberUsers.value.filter(matchKeyword))

  const memberSections = computed(() => {
    const sections = [
      {
        key: 'ownerAdmin',
        title: `群主/管理员（${filteredOwnerAdmins.value.length}人）`,
        users: filteredOwnerAdmins.value,
      },
    ]
    if (memberUsers.value.length > 0) {
      sections.push({
        key: 'member',
        title: `普通成员（${filteredMembers.value.length}人）`,
        users: filteredMembers.value,
      })
    }
    return sections
  })

  // 移除权限：群主可移除任意他人；管理员仅可移除普通成员
  const canRemove = (user: User) => {
    if (user.uid === props.loginUserUid) return false
    if (isOwner.value) return true
    if (props.myRole === GroupRoleEnum.ADMIN) return user.groupRole === GroupRoleEnum.MEMBER
    return false
  }

  // ---------- 成员操作 ----------
  const handleRemoveMember = async (user: User) => {
    try {
      await groupService.removeGroupUser(props.groupUid, user.uid)
      emit('changed')
    } catch (error: any) {
      toast.error(error?.message || '移除成员失败')
    }
  }

  const handleLeaveGroup = async () => {
    try {
      await groupService.removeGroupUser(props.groupUid, props.loginUserUid)
      // 关闭对话框并通知父级（刷新联系人/回首页）
      emit('close')
      emit('self-removed')
    } catch (error: any) {
      toast.error(error?.message || '退出群聊失败')
    }
  }

  // ---------- 权限操作 ----------
  const handleAddAdmins = async (userUids: string[]) => {
    try {
      // 全量覆盖接口：保留现有管理员 + 新提升成员
      const allAdminUids = new Set([...adminUsers.value.map((u) => u.uid), ...userUids])
      await groupService.setGroupAdmins(props.groupUid, Array.from(allAdminUids))
      emit('changed')
    } catch (error: any) {
      toast.error(error?.message || '设置管理员失败')
    }
  }

  const handleTransferOwner = async (userUid: string) => {
    try {
      await groupService.transferGroupOwner(props.groupUid, userUid)
      emit('changed')
    } catch (error: any) {
      toast.error(error?.message || '转让群主失败')
    }
  }

  const handleRemoveAdmin = async (userUid: string) => {
    try {
      const remaining = adminUsers.value.filter((u) => u.uid !== userUid).map((u) => u.uid)
      await groupService.setGroupAdmins(props.groupUid, remaining)
      emit('changed')
    } catch (error: any) {
      toast.error(error?.message || '删除管理员失败')
    }
  }
</script>

<style scoped>
  .manage-tab__scroll {
    flex: 1 1 0% !important;
    min-height: 0 !important;
    overflow-y: auto !important;
    padding: 0 13px 8px 18px;
    scrollbar-gutter: stable;
    will-change: transform;
  }

  .member-search-sticky {
    position: sticky;
    top: 0;
    z-index: 2;
    margin: 0 -13px 0 -18px;
    padding: 16px 13px 8px 18px;
    background: rgb(var(--v-theme-surface));
  }

  .manage-tab__fixed {
    flex: none !important;
  }

  .member-section-header {
    height: 36px;
  }

  .member-section-title {
    font-size: 13px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.7);
  }

  .member-dots-btn {
    font-size: 12px;
  }

  .member-menu {
    min-width: 120px;
    padding: 4px 0;
    background: rgb(var(--v-theme-surface));
    border: 1px solid rgba(var(--v-theme-on-surface), 0.1);
    border-radius: 8px;
    box-shadow: 0 2px 10px rgba(0, 0, 0, 0.12);
    overflow: hidden;
  }

  .member-menu-item {
    display: flex;
    align-items: center;
    gap: 8px;
    width: 100%;
    padding: 7px 12px;
    border: none;
    background: transparent;
    font-size: 13px;
    line-height: 1.2;
    color: rgb(var(--v-theme-primary));
    font-family: inherit;
    text-align: left;
    cursor: pointer;
    user-select: none;
    transition: background-color 0.15s;
  }

  .member-menu-item:hover {
    background: rgba(var(--v-theme-on-surface), 0.08);
  }

  .member-menu-icon {
    flex-shrink: 0;
    color: rgb(var(--v-theme-primary));
  }

  .member-item :deep(.v-list-item__prepend) {
    align-self: center;
  }

  :deep(.v-list-item) {
    padding-inline-start: 0 !important;
    padding-inline-end: 0 !important;
  }

  :deep(.member-item .v-list-item__spacer) {
    width: 0 !important;
  }

  :deep(.member-search-field input) {
    font-size: 15px;
  }

  .member-search-field :deep(.v-label.v-field-label) {
    font-size: 15px;
  }
</style>
