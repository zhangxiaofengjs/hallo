<template>
  <div class="space-member-panel">
    <!-- 顶部：搜索 + 添加成员 -->
    <div class="member-search-header">
      <div class="d-flex align-center ga-2">
        <SearchField
          v-model="searchKeyword"
          label="查找成员"
          placeholder="输入姓名或账户"
          class="flex-grow-1 member-search-field"
        />
        <v-btn
          color="primary"
          variant="tonal"
          prepend-icon="mdi-account-plus"
          @click="showAddDialog = true"
        >
          添加成员
        </v-btn>
      </div>
      <v-divider class="mt-2" />
    </div>

    <!-- 成员列表：按角色分区 -->
    <div class="member-list overflow-y-auto h-scrollbar">
      <div v-if="memberLoading" class="text-center py-6 text-medium-emphasis">加载中...</div>
      <div v-else-if="members.length === 0" class="text-center py-6 text-medium-emphasis">
        暂无成员
      </div>
      <template v-else>
        <template v-for="section in memberSections" :key="section.key">
          <div class="member-section-header d-flex align-center ga-2">
            <span class="member-section-title">{{ section.title }}</span>
          </div>
          <v-list v-if="section.members.length > 0" density="compact">
            <v-list-item v-for="m in section.members" :key="m.userUid" class="member-item">
              <template #prepend>
                <Avatar
                  :text="m.nickname || m.account"
                  :avatar="m.avatar"
                  size="32"
                  class="mr-2 text-h6"
                />
              </template>
              <v-list-item-title class="text-truncate d-flex align-center ga-1 ml-2">
                <span style="font-size: 15px">
                  {{
                    (m.nickname || m.account || '').length > 12
                      ? (m.nickname || m.account || '').slice(0, 12) + '…'
                      : m.nickname || m.account
                  }}
                </span>
                <v-chip v-if="m.role === SpaceRoleEnum.OWNER" size="x-small" color="primary" label>
                  拥有者
                </v-chip>
                <v-chip
                  v-else-if="m.role === SpaceRoleEnum.ADMIN"
                  size="x-small"
                  color="secondary"
                  label
                >
                  管理员
                </v-chip>
              </v-list-item-title>
              <v-list-item-subtitle v-if="m.account" class="text-caption text-medium-emphasis ml-2">
                @{{ m.account }}
              </v-list-item-subtitle>
              <template #append>
                <div class="d-flex align-center ga-1">
                  <v-btn
                    v-if="m.role === SpaceRoleEnum.OWNER"
                    color="warning"
                    variant="tonal"
                    size="small"
                    @click="openTransferDialog(m)"
                  >
                    转让拥有者
                  </v-btn>
                  <v-btn
                    v-else-if="m.role === SpaceRoleEnum.ADMIN"
                    color="primary"
                    variant="tonal"
                    size="small"
                    @click="demoteAdmin(m)"
                  >
                    移出管理者
                  </v-btn>
                  <ConfirmPopover
                    title="移出空间"
                    :message="`确认将「${m.nickname || m.account || m.userUid}」移出该空间吗？`"
                    confirm-text="移出"
                    @confirm="removeMember(m)"
                  >
                    <template #activator>
                      <v-btn color="error" variant="flat" size="small" :disabled="isSoleOwner(m)">
                        移出空间
                      </v-btn>
                    </template>
                  </ConfirmPopover>
                </div>
              </template>
            </v-list-item>
          </v-list>
          <div v-else-if="searchKeyword" class="text-center text-body-2 text-medium-emphasis py-2">
            无匹配成员
          </div>
        </template>
      </template>
    </div>

    <UserSelectDialog
      v-model="showAddDialog"
      :users="candidateUsers"
      :remote="true"
      :loading="candidateLoading"
      title="添加成员"
      @search="searchCandidates"
      @confirm="handleAddMembers"
    />
    <UserSelectDialog
      v-model="showTransferDialog"
      :users="transferCandidates"
      :single="true"
      title="转让拥有者"
      @confirm="handleTransferConfirm"
    />
  </div>
</template>

<script setup lang="ts">
  import Avatar from '@/components/Avatar.vue'
  import ConfirmPopover from '@/components/ConfirmPopover.vue'
  import SearchField from '@/components/SearchField.vue'
  import UserSelectDialog from '@/components/UserSelectDialog.vue'
  import { useToast } from '@/composables/useToast'
  import { SpaceRoleEnum } from '@/enums/spaceEnum'
  import { UserEnum } from '@/enums/userEnum'
  import systemSpaceService from '@/services/systemSpaceService'
  import type { AdminSpaceMember } from '@/types/space'
  import type { User } from '@/types/user'
  import type BizError from '@/utils/bizErrorUtil'
  import { computed, ref, watch } from 'vue'

  interface Props {
    spaceUid: string
  }

  const props = defineProps<Props>()
  const toast = useToast()

  const members = ref<AdminSpaceMember[]>([])
  const memberLoading = ref(false)
  const searchKeyword = ref('')
  const showAddDialog = ref(false)
  const showTransferDialog = ref(false)
  const transferFrom = ref<AdminSpaceMember | null>(null)
  const candidateUsers = ref<User[]>([])
  const candidateLoading = ref(false)

  const loadMembers = async () => {
    if (!props.spaceUid) return
    memberLoading.value = true
    try {
      members.value = await systemSpaceService.listMembers(props.spaceUid)
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    } finally {
      memberLoading.value = false
    }
  }

  const reset = () => {
    members.value = []
    searchKeyword.value = ''
    if (props.spaceUid) {
      void loadMembers()
    }
  }

  watch(() => props.spaceUid, reset, { immediate: true })

  const toUser = (m: AdminSpaceMember): User => ({
    id: m.userId,
    uid: m.userUid,
    token: '',
    account: m.account,
    nickname: m.nickname,
    avatar: m.avatar,
    type: UserEnum.USER,
  })

  const searchCandidates = async (keyword: string) => {
    if (!props.spaceUid) return
    candidateLoading.value = true
    try {
      const list = await systemSpaceService.searchCandidates(props.spaceUid, keyword)
      candidateUsers.value = list.map(toUser)
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    } finally {
      candidateLoading.value = false
    }
  }

  const handleAddMembers = async (users: User[]) => {
    if (!props.spaceUid || users.length === 0) return
    try {
      for (const user of users) {
        await systemSpaceService.addMember(props.spaceUid, user.uid)
      }
      toast.success('追加成功（默认成员身份）')
      await loadMembers()
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
      await loadMembers()
    }
  }

  const matchKeyword = (m: AdminSpaceMember) => {
    if (!searchKeyword.value) return true
    const keyword = searchKeyword.value.toLowerCase()
    return m.nickname?.toLowerCase().includes(keyword) || m.account?.toLowerCase().includes(keyword)
  }

  const ownerAdminMembers = computed(() =>
    members.value.filter((m) => m.role === SpaceRoleEnum.OWNER || m.role === SpaceRoleEnum.ADMIN)
  )
  const normalMembers = computed(() =>
    members.value.filter((m) => (m.role ?? SpaceRoleEnum.MEMBER) === SpaceRoleEnum.MEMBER)
  )

  const filteredOwnerAdmins = computed(() =>
    [...ownerAdminMembers.value.filter(matchKeyword)].sort(
      (a, b) => (b.role ?? -1) - (a.role ?? -1)
    )
  )
  const filteredMembers = computed(() => normalMembers.value.filter(matchKeyword))

  const memberSections = computed(() => {
    const sections = [
      {
        key: 'ownerAdmin',
        title: `拥有者/管理员（${filteredOwnerAdmins.value.length}人）`,
        members: filteredOwnerAdmins.value,
      },
    ]
    if (normalMembers.value.length > 0) {
      sections.push({
        key: 'member',
        title: `普通成员（${filteredMembers.value.length}人）`,
        members: filteredMembers.value,
      })
    }
    return sections
  })

  const ownerCount = computed(
    () => members.value.filter((m) => m.role === SpaceRoleEnum.OWNER).length
  )
  const isSoleOwner = (m: AdminSpaceMember) =>
    m.role === SpaceRoleEnum.OWNER && ownerCount.value <= 1

  // 转让候选：空间现有成员中非拥有者
  const transferCandidates = computed(() =>
    members.value.filter((m) => m.role !== SpaceRoleEnum.OWNER).map(toUser)
  )

  const openTransferDialog = (member: AdminSpaceMember) => {
    transferFrom.value = member
    showTransferDialog.value = true
  }

  const handleTransferConfirm = async (users: User[]) => {
    const from = transferFrom.value
    const to = users[0]
    if (!from || !to || !props.spaceUid) return
    try {
      await systemSpaceService.transferOwner({
        spaceUid: props.spaceUid,
        fromUserUid: from.userUid,
        toUserUid: to.uid,
      })
      toast.success('已转让拥有者')
      showTransferDialog.value = false
      await loadMembers()
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    }
  }

  const demoteAdmin = async (member: AdminSpaceMember) => {
    if (!props.spaceUid) return
    try {
      await systemSpaceService.updateMemberRole(
        props.spaceUid,
        member.userUid,
        SpaceRoleEnum.MEMBER
      )
      toast.success('已转换为普通成员')
      await loadMembers()
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    }
  }

  const removeMember = async (member: AdminSpaceMember) => {
    if (!props.spaceUid) return
    try {
      await systemSpaceService.removeMember(props.spaceUid, member.userUid)
      toast.success('已移出空间')
      await loadMembers()
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    }
  }
</script>

<style scoped>
  .space-member-panel {
    display: flex;
    flex-direction: column;
    flex: 1 1 0%;
    min-height: 0;
    overflow: hidden;
  }

  .member-list {
    flex: 1 1 0%;
    min-height: 0;
    overflow-y: auto;
    scrollbar-gutter: stable;
  }

  .member-section-header {
    height: 36px;
  }

  .member-section-title {
    font-size: 13px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.7);
  }

  .member-item :deep(.v-list-item__prepend) {
    align-self: center;
  }

  :deep(.member-item) {
    min-height: 36px;
    padding-top: 2px;
    padding-bottom: 2px;
  }

  :deep(.member-item .v-list-item__spacer) {
    width: 0 !important;
  }

  .member-list :deep(.v-list-item) {
    padding-inline-start: 0 !important;
    padding-inline-end: 0 !important;
  }

  :deep(.member-search-field input) {
    font-size: 15px;
  }

  .member-search-field :deep(.v-label.v-field-label) {
    font-size: 15px;
  }
</style>
