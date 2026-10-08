<template>
  <div class="pt-4">
    <div class="d-flex align-center ga-2 mb-3">
      <v-text-field
        v-model="candidateKeyword"
        placeholder="按姓名/邮箱搜索用户后追加"
        variant="outlined"
        density="compact"
        hide-details
        clearable
        class="flex-1"
      />
      <v-btn
        color="primary"
        variant="tonal"
        size="small"
        :loading="candidateLoading"
        @click="searchCandidates"
      >
        搜索
      </v-btn>
    </div>
    <v-list v-if="candidates.length > 0" density="compact" class="mb-3 candidate-list">
      <v-list-item
        v-for="c in candidates"
        :key="c.userUid"
        :title="c.nickname || c.account"
        :subtitle="c.account"
      >
        <template #prepend>
          <v-avatar size="32" :image="resolveAvatarUrl(c.avatar)" color="primary">
            <span v-if="!resolveAvatarUrl(c.avatar)">
              {{ (c.nickname || c.account || '?').slice(0, 1) }}
            </span>
          </v-avatar>
        </template>
        <template #append>
          <v-btn
            color="primary"
            size="small"
            variant="tonal"
            :loading="addingUid === c.userUid"
            @click="addMember(c)"
          >
            追加
          </v-btn>
        </template>
      </v-list-item>
    </v-list>

    <v-divider class="mb-2" />
    <div class="text-caption text-medium-emphasis mb-2">共 {{ members.length }} 人</div>
    <div v-if="memberLoading" class="text-center py-6 text-medium-emphasis">加载中...</div>
    <v-list v-else density="compact" class="member-list">
      <v-list-item
        v-for="m in members"
        :key="m.userUid"
        :title="m.nickname || m.account"
        :subtitle="m.account"
      >
        <template #prepend>
          <v-avatar size="32" :image="resolveAvatarUrl(m.avatar)" color="primary">
            <span v-if="!resolveAvatarUrl(m.avatar)">
              {{ (m.nickname || m.account || '?').slice(0, 1) }}
            </span>
          </v-avatar>
        </template>
        <template #append>
          <div class="d-flex align-center ga-2">
            <v-select
              :model-value="m.role"
              :items="SPACE_ROLE_LIST"
              item-title="label"
              item-value="value"
              variant="outlined"
              density="compact"
              hide-details
              style="width: 110px"
              @update:model-value="(role) => changeMemberRole(m, role)"
            />
            <ConfirmPopover
              title="踢出成员"
              :message="`确认将「${m.nickname || m.account || m.userUid}」踢出该空间吗？`"
              confirm-text="踢出"
              @confirm="removeMember(m)"
            >
              <template #activator>
                <v-btn color="error" size="small" variant="tonal">踢出</v-btn>
              </template>
            </ConfirmPopover>
          </div>
        </template>
      </v-list-item>
    </v-list>
    <div
      v-if="!memberLoading && members.length === 0"
      class="text-center py-6 text-medium-emphasis"
    >
      暂无成员
    </div>
  </div>
</template>

<script setup lang="ts">
  import { ref, watch } from 'vue'
  import { SPACE_ROLE_LIST } from '@/constants/spaceConstant'
  import type { SpaceRoleEnum } from '@/enums/spaceEnum'
  import systemSpaceService from '@/services/systemSpaceService'
  import type { AdminSpaceMember } from '@/types/space'
  import type BizError from '@/utils/bizErrorUtil'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import { useToast } from '@/composables/useToast'
  import ConfirmPopover from '@/components/ConfirmPopover.vue'

  interface Props {
    spaceUid: string
  }

  const props = defineProps<Props>()
  const toast = useToast()

  const members = ref<AdminSpaceMember[]>([])
  const memberLoading = ref(false)
  const candidates = ref<AdminSpaceMember[]>([])
  const candidateKeyword = ref('')
  const candidateLoading = ref(false)
  const addingUid = ref<string | null>(null)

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
    candidates.value = []
    candidateKeyword.value = ''
    if (props.spaceUid) {
      void loadMembers()
    }
  }

  watch(() => props.spaceUid, reset, { immediate: true })

  const searchCandidates = async () => {
    if (!props.spaceUid) return
    candidateLoading.value = true
    try {
      candidates.value = await systemSpaceService.searchCandidates(
        props.spaceUid,
        candidateKeyword.value?.trim() || '',
      )
      if (candidates.value.length === 0) {
        toast.success('无可追加的用户')
      }
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    } finally {
      candidateLoading.value = false
    }
  }

  const addMember = async (candidate: AdminSpaceMember) => {
    if (!props.spaceUid) return
    addingUid.value = candidate.userUid
    try {
      await systemSpaceService.addMember(props.spaceUid, candidate.userUid)
      toast.success('追加成功（默认成员身份）')
      candidates.value = candidates.value.filter((c) => c.userUid !== candidate.userUid)
      await loadMembers()
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    } finally {
      addingUid.value = null
    }
  }

  const changeMemberRole = async (member: AdminSpaceMember, role: SpaceRoleEnum) => {
    if (!props.spaceUid || member.role === role) return
    try {
      await systemSpaceService.updateMemberRole(props.spaceUid, member.userUid, role)
      toast.success('角色已更新')
      await loadMembers()
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
      await loadMembers()
    }
  }

  const removeMember = async (member: AdminSpaceMember) => {
    if (!props.spaceUid) return
    try {
      await systemSpaceService.removeMember(props.spaceUid, member.userUid)
      toast.success('已踢出')
      await loadMembers()
    } catch (err) {
      const error = err as BizError
      toast.error(error.message)
    }
  }
</script>

<style scoped>
  .member-list,
  .candidate-list {
    max-height: 300px;
    overflow-y: auto;
    border: 1px solid rgba(0, 0, 0, 0.08);
    border-radius: 4px;
  }
</style>
