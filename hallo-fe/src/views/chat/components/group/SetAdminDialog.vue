<template>
  <v-dialog v-model="visible" max-width="420" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title
        :ref="setTitleRef"
        class="d-flex align-center font-weight-bold"
        style="cursor: move; user-select: none"
      >
        设置管理员
        <v-spacer />
        <v-btn icon="mdi-close" variant="text" size="small" @click="handleClose" />
      </v-card-title>
      <v-divider />
      <v-card-text class="pt-2 pb-2">
        <!-- 管理视图：已有管理员，右侧移除 -->
        <template v-if="view === 'manage'">
          <div class="d-flex align-center ga-2">
            <v-text-field
              v-model="searchKeyword"
              label="查找管理员"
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
              color="primary"
              variant="tonal"
              prepend-icon="mdi-account-plus"
              @click="enterAddView"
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
                <v-avatar
                  :color="toolService.getAvatarColor(user.uid)"
                  :text="(user.nickname || '?').substring(0, 1)"
                  :image="resolveAvatarUrl(user.avatar)"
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
        </template>
        <!-- 添加视图：候选成员多选 -->
        <template v-else>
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
            <v-btn icon="mdi-arrow-left-circle" color="primary" variant="text" size="small" @click="backToManage" />
          </div>
          <v-divider class="mt-2" />
          <div class="overflow-y-auto h-scrollbar" style="height: 336px">
            <div
              v-if="filteredCandidates.length === 0"
              class="text-center text-medium-emphasis py-4"
              style="font-size: 15px"
            >
              暂无可添加的成员
            </div>
            <div
              v-for="user in filteredCandidates"
              :key="user.uid"
              :class="[
                'admin-row d-flex align-center py-1 px-2 cursor-pointer',
                { 'admin-row-selected': isSelected(user.uid) },
              ]"
              @click="toggleSelect(user.uid)"
            >
              <v-checkbox
                :model-value="isSelected(user.uid)"
                hide-details
                density="compact"
                class="mr-1"
                @click.stop
                @update:model-value="() => toggleSelect(user.uid)"
              />
              <v-badge
                dot
                :color="toolService.getStatusColor(user)"
                location="bottom right"
                offset-x="-4"
                offset-y="0"
              >
                <v-avatar
                  :color="toolService.getAvatarColor(user.uid)"
                  :text="(user.nickname || '?').substring(0, 1)"
                  :image="resolveAvatarUrl(user.avatar)"
                  size="32"
                  class="text-h6"
                />
              </v-badge>
              <div class="ml-2">
                <div class="text-truncate" style="font-size: 15px">{{ user.nickname }}</div>
                <div v-if="user.account" class="text-caption text-medium-emphasis">
                  @{{ user.account }}
                </div>
              </div>
            </div>
          </div>
        </template>
      </v-card-text>
      <v-divider />
      <v-card-actions class="py-2 pr-2">
        <v-spacer />
        <template v-if="view === 'add'">
          <v-btn color="grey" variant="flat" size="small" @click="backToManage">取消</v-btn>
          <v-btn
            color="primary"
            variant="flat"
            size="small"
            :disabled="selectedUids.length === 0"
            @click="handleConfirmAdd"
          >
            确定
          </v-btn>
        </template>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script lang="ts" setup>
  import ConfirmPopover from '@/components/ConfirmPopover.vue'
  import { useDialogController } from '@/composables/useDialogController'
  import { GroupRoleEnum } from '@/enums/userEnum'
  import type { User } from '@/types/user'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import toolService from '@/utils/toolUtil'
  import { computed, ref, watch } from 'vue'

  const props = defineProps<{
    modelValue: boolean
    users: User[]
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    add: [userUids: string[]]
    remove: [userUid: string]
  }>()

  const visible = ref(false)
  const view = ref<'manage' | 'add'>('manage')
  const searchKeyword = ref('')
  const selectedUids = ref<string[]>([])

  watch(
    () => props.modelValue,
    (val) => {
      visible.value = val
      if (val) {
        view.value = 'manage'
        searchKeyword.value = ''
        selectedUids.value = []
      }
    }
  )
  watch(visible, (val) => {
    emit('update:modelValue', val)
  })

  const matchKeyword = (u: User) => {
    if (!searchKeyword.value) return true
    const keyword = searchKeyword.value.toLowerCase()
    return u.nickname?.toLowerCase().includes(keyword) || u.account?.toLowerCase().includes(keyword)
  }

  const filteredAdmins = computed(() =>
    props.users.filter((u) => u.groupRole === GroupRoleEnum.ADMIN).filter(matchKeyword)
  )
  const filteredCandidates = computed(() =>
    props.users
      .filter((u) => (u.groupRole ?? GroupRoleEnum.MEMBER) === GroupRoleEnum.MEMBER)
      .filter(matchKeyword)
  )

  const enterAddView = () => {
    view.value = 'add'
    searchKeyword.value = ''
    selectedUids.value = []
  }

  const backToManage = () => {
    view.value = 'manage'
    searchKeyword.value = ''
    selectedUids.value = []
  }

  const isSelected = (uid: string) => selectedUids.value.includes(uid)

  const toggleSelect = (uid: string) => {
    const idx = selectedUids.value.indexOf(uid)
    if (idx === -1) selectedUids.value.push(uid)
    else selectedUids.value.splice(idx, 1)
  }

  const handleRemove = (user: User) => {
    emit('remove', user.uid)
  }

  const handleConfirmAdd = () => {
    if (selectedUids.value.length === 0) return
    emit('add', [...selectedUids.value])
    backToManage()
  }

  const handleClose = () => {
    visible.value = false
  }

  // 可拖拽对话框
  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
  function setDialogCardRef(el: any) {
    dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }
  function setTitleRef(el: any) {
    titleRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }

  useDialogController({
    dialogRef: dialogCardRef,
    dragHandleRef: titleRef,
    onClose: handleClose,
    onConfirm: handleConfirmAdd,
    confirmDisabled: computed(() => view.value !== 'add' || selectedUids.value.length === 0),
  })
</script>

<style scoped>
  :deep(.member-search-field input) {
    font-size: 15px;
  }

  .member-search-field :deep(.v-label.v-field-label) {
    font-size: 15px;
  }

  .admin-row :deep(.v-checkbox) {
    flex: 0 0 auto;
  }

  .admin-row {
    border-radius: 6px;
    transition: background-color 0.15s ease;
  }

  .admin-row:hover {
    background-color: rgba(var(--v-theme-on-surface), 0.04);
  }

  .admin-row-selected {
    background-color: rgba(var(--v-theme-primary), 0.08);
  }

  .admin-row-selected:hover {
    background-color: rgba(var(--v-theme-primary), 0.12);
  }
</style>
