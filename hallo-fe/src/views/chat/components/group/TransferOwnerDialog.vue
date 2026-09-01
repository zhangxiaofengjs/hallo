<template>
  <v-dialog v-model="visible" max-width="420" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title
        :ref="setTitleRef"
        class="d-flex align-center font-weight-bold"
        style="cursor: move; user-select: none"
      >
        转让群主
        <v-spacer />
        <v-btn icon="mdi-close" variant="text" size="small" @click="handleClose" />
      </v-card-title>
      <v-divider />
      <v-card-text class="pt-2 pb-2">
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
          class="member-search-field"
        />
        <v-divider class="mt-2" />
        <!-- 固定 7 行高度（每行约 48px），超出滚动 -->
        <div class="overflow-y-auto h-scrollbar" style="height: 336px">
          <div v-if="filteredCandidates.length === 0" class="text-center text-medium-emphasis py-4"
            style="font-size: 15px">
            {{ searchKeyword ? '无匹配成员' : '没有其他成员可转让' }}
          </div>
          <div
            v-for="user in filteredCandidates"
            :key="user.uid"
            :class="[
              'owner-row d-flex align-center py-1 px-2 cursor-pointer',
              { 'owner-row-selected': selectedUid === user.uid },
            ]"
            @click="selectedUid = user.uid"
          >
            <v-radio
              :model-value="selectedUid === user.uid"
              hide-details
              density="compact"
              class="mr-1"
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
      </v-card-text>
      <v-divider />
      <v-card-actions class="py-2 pr-2">
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="handleClose">取消</v-btn>
        <v-btn
          color="primary"
          variant="flat"
          size="small"
          :disabled="!selectedUid"
          @click="handleConfirm"
        >
          确定
        </v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script lang="ts" setup>
  import { useDialogController } from '@/composables/useDialogController'
  import type { User } from '@/types/user'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import toolService from '@/utils/toolUtil'
  import { computed, ref, watch } from 'vue'

  const props = defineProps<{
    modelValue: boolean
    users: User[]
    currentOwnerUid: string
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    confirm: [userUid: string]
  }>()

  const visible = ref(false)
  const searchKeyword = ref('')
  watch(
    () => props.modelValue,
    (val) => {
      visible.value = val
      if (val) {
        selectedUid.value = ''
        searchKeyword.value = ''
      }
    }
  )
  watch(visible, (val) => {
    emit('update:modelValue', val)
  })

  // 除当前群主外的全部成员
  const candidates = computed(() => props.users.filter((u) => u.uid !== props.currentOwnerUid))

  const matchKeyword = (u: User) => {
    if (!searchKeyword.value) return true
    const keyword = searchKeyword.value.toLowerCase()
    return u.nickname?.toLowerCase().includes(keyword) || u.account?.toLowerCase().includes(keyword)
  }

  const filteredCandidates = computed(() => candidates.value.filter(matchKeyword))

  const selectedUid = ref('')

  // 可拖拽对话框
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

  const handleConfirm = () => {
    if (!selectedUid.value) return
    emit('confirm', selectedUid.value)
    visible.value = false
  }

  useDialogController({
    dialogRef: dialogCardRef,
    dragHandleRef: titleRef,
    onClose: handleClose,
    onConfirm: handleConfirm,
    confirmDisabled: computed(() => !selectedUid.value),
  })
</script>

<style scoped>
  :deep(.member-search-field input) {
    font-size: 15px;
  }

  .member-search-field :deep(.v-label.v-field-label) {
    font-size: 15px;
  }

  .owner-row :deep(.v-radio) {
    flex: 0 0 auto;
  }

  .owner-row {
    border-radius: 6px;
    transition: background-color 0.15s ease;
  }

  .owner-row:hover {
    background-color: rgba(var(--v-theme-on-surface), 0.04);
  }

  .owner-row-selected {
    background-color: rgba(var(--v-theme-primary), 0.08);
  }

  .owner-row-selected:hover {
    background-color: rgba(var(--v-theme-primary), 0.12);
  }
</style>
