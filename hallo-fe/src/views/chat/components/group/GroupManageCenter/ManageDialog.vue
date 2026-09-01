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
        <!-- ===== 信息 tab ===== -->
        <v-window-item value="info" class="manage-tab">
          <v-card-text class="manage-tab__fixed pt-4 pb-2">
            <div class="d-flex flex-column ga-4">
              <!-- 群头像 + 群名称：头像点击直接选择，名称编辑图标在输入框内 -->
              <div class="info-card d-flex align-center ga-3">
                <div
                  class="group-avatar-wrap"
                  :class="{ 'group-avatar-wrap--clickable': canEditInfo }"
                  @click="canEditInfo && (showAvatarPicker = true)"
                >
                  <v-avatar
                    size="65"
                    :color="toolService.getAvatarColor(groupUid)"
                    :text="(groupName || '').substring(0, 1)"
                    :image="resolveAvatarUrl(groupAvatar)"
                  />
                  <v-icon
                    v-if="canEditInfo"
                    icon="mdi-camera"
                    size="20"
                    color="white"
                    class="avatar-camera"
                  />
                </div>
                <v-text-field
                  v-if="canEditInfo"
                  v-model="nameDraft"
                  variant="outlined"
                  density="compact"
                  hide-details
                  class="flex-grow-1 group-name-field"
                  :readonly="!editingName"
                  @keyup.enter="editingName && saveName()"
                  @keyup.esc="cancelEditName"
                >
                  <template v-slot:append-inner>
                    <v-btn
                      :icon="editingName ? 'mdi-check' : 'mdi-pencil'"
                      color="primary"
                      variant="text"
                      size="x-small"
                      class="edit-icon-btn"
                      :title="editingName ? '保存' : '编辑'"
                      :loading="saving"
                      @click="editingName ? saveName() : startEditName()"
                    />
                  </template>
                </v-text-field>
                <span v-else class="group-name-text">{{ groupName }}</span>
              </div>
              <div v-if="myRole === GroupRoleEnum.OWNER" class="info-card d-flex flex-column ga-2">
                <div class="info-label">Webhook 调用地址：</div>
                <WebhookTokenField :group-uid="groupUid" :visible="visible" />
              </div>
            </div>
          </v-card-text>
        </v-window-item>

        <!-- ===== 成员 tab ===== -->
        <v-window-item value="members" class="manage-tab">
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
                <template v-if="section.key === 'ownerAdmin' && myRole === GroupRoleEnum.OWNER">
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
        </v-window-item>
      </v-window>
    </v-card>
  </v-dialog>

  <!-- 群头像选择 -->
  <AvatarPickerDialog
    v-model="showAvatarPicker"
    :current-avatar="groupAvatar"
    @select="handleAvatarSelect"
  />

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
  import AvatarPickerDialog from '@/components/AvatarPickerDialog.vue'
  import ConfirmPopover from '@/components/ConfirmPopover.vue'
  import { useDialogController } from '@/composables/useDialogController'
  import { useToast } from '@/composables/useToast'
  import { GroupRoleEnum } from '@/enums/userEnum'
  import fileService from '@/services/fileService'
  import groupService from '@/services/groupService'
  import type { User } from '@/types/user'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import toolService from '@/utils/toolUtil'
  import SetAdminDialog from '@/views/chat/components/group/GroupManageCenter/ManageDialog/SetAdminDialog.vue'
  import TransferOwnerDialog from '@/views/chat/components/group/GroupManageCenter/ManageDialog/TransferOwnerDialog.vue'
  import WebhookTokenField from '@/views/chat/components/group/GroupManageCenter/ManageDialog/WebhookTokenField.vue'
  import { computed, ref, watch } from 'vue'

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

  const toast = useToast()

  const visible = ref(false)
  const tab = ref('members')
  const searchKeyword = ref('')
  const nameDraft = ref('')
  const saving = ref(false)
  const editingName = ref(false)

  watch(
    () => props.modelValue,
    (val) => {
      visible.value = val
      if (val) {
        tab.value = 'members'
        searchKeyword.value = ''
        nameDraft.value = props.groupName
        editingName.value = false
      }
    }
  )
  watch(visible, (val) => {
    emit('update:modelValue', val)
  })
  // 远端群信息变更（其他管理员修改群名称）时，未处于编辑态则同步草稿，保证信息 tab 实时刷新
  watch(
    () => props.groupName,
    (name) => {
      if (!editingName.value) {
        nameDraft.value = name
      }
    }
  )

  // 当前登录用户在群内的角色
  const myRole = computed(() => props.users.find((u) => u.uid === props.loginUserUid)?.groupRole)
  const canManageMembers = computed(
    () => myRole.value === GroupRoleEnum.OWNER || myRole.value === GroupRoleEnum.ADMIN
  )
  const canEditInfo = computed(() => canManageMembers.value)

  const ownerUser = computed(() => props.users.find((u) => u.groupRole === GroupRoleEnum.OWNER))
  const adminUsers = computed(() => props.users.filter((u) => u.groupRole === GroupRoleEnum.ADMIN))
  // 转让候选：除自己外的全部成员
  const transferCandidates = computed(() => props.users.filter((u) => u.uid !== props.loginUserUid))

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
  const memberUsers = computed(() =>
    props.users.filter((u) => (u.groupRole ?? GroupRoleEnum.MEMBER) === GroupRoleEnum.MEMBER)
  )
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
    if (myRole.value === GroupRoleEnum.OWNER) return true
    if (myRole.value === GroupRoleEnum.ADMIN) return user.groupRole === GroupRoleEnum.MEMBER
    return false
  }

  const canSaveName = computed(
    () => !!nameDraft.value.trim() && nameDraft.value.trim() !== props.groupName
  )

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
      visible.value = false
      emit('self-removed')
    } catch (error: any) {
      toast.error(error?.message || '退出群聊失败')
    }
  }

  // ---------- 群名称编辑 ----------
  const startEditName = () => {
    nameDraft.value = props.groupName
    editingName.value = true
  }

  const cancelEditName = () => {
    nameDraft.value = props.groupName
    editingName.value = false
  }

  // 保存群名称
  const saveName = async () => {
    if (!canSaveName.value) {
      editingName.value = false
      return
    }
    saving.value = true
    try {
      const name = nameDraft.value.trim()
      await groupService.updateGroup(props.groupUid, { name })
      toast.success('群名称保存成功')
      emit('group-updated', { name, avatar: props.groupAvatar })
      editingName.value = false
    } catch (error: any) {
      toast.error(error?.message || '群名称保存失败')
    } finally {
      saving.value = false
    }
  }

  // ---------- 头像选择（确认后即时保存）----------
  const showAvatarPicker = ref(false)

  const handleAvatarSelect = async (selection: string | File) => {
    try {
      let avatar: string
      if (selection instanceof File) {
        const result = await fileService.upload(selection)
        avatar = result.url
      } else {
        avatar = selection
      }
      if (avatar === props.groupAvatar) return
      await groupService.updateGroup(props.groupUid, { avatar })
      toast.success('群头像保存成功')
      emit('group-updated', { name: props.groupName, avatar })
    } catch (error: any) {
      toast.error(error?.message || '群头像保存失败')
    }
  }

  // ---------- 权限操作 ----------
  const showTransferDialog = ref(false)
  const showSetAdminDialog = ref(false)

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

  // ---------- 可拖拽对话框 ----------
  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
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

  .info-card {
    border: 1px solid rgba(0, 0, 0, 0.12);
    border-radius: 12px;
    padding: 10px 16px;
  }

  .edit-icon-btn {
    min-width: 0;
    width: 24px;
    height: 24px;
    padding: 0;
    margin: -1px;
    border-radius: 4px;
  }

  :deep(.group-name-field input) {
    font-size: 14px;
  }

  .group-name-text {
    height: 40px;
    display: inline-flex;
    align-items: center;
    font-size: 14px;
  }

  :deep(.member-search-field input) {
    font-size: 15px;
  }

  .member-search-field :deep(.v-label.v-field-label) {
    font-size: 15px;
  }

  .group-avatar-wrap {
    position: relative;
    display: inline-flex;
  }

  .group-avatar-wrap--clickable {
    cursor: pointer;
  }

  .avatar-camera {
    position: absolute;
    bottom: 2px;
    right: 2px;
    background: rgba(0, 0, 0, 0.45);
    border-radius: 50%;
    padding: 3px;
  }

  .manage-window {
    height: 50vh;
  }

  .manage-tab {
    display: flex;
    flex-direction: column;
    height: 100%;
    overflow: hidden;
  }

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
</style>
