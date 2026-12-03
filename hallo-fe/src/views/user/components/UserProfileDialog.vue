<template>
  <Dialog v-model="visible" title="个人档案" :max-width="420">
    <v-card-text v-if="displayUser" class="pa-0">
      <div class="profile-body" :class="{ 'profile-body--self': isSelf }">
        <EditableAvatar
          v-if="isSelf"
          owner-type="USER"
          :avatar="displayUser?.avatar || ''"
          :text="displayUser?.nickname || ''"
          :size="PROFILE_AVATAR_SIZE"
          @select="handleAvatarSelect"
        />
        <Avatar
          v-else
          :size="PROFILE_AVATAR_SIZE"
          :text="displayUser?.nickname"
          :avatar="displayUser?.avatar"
          class="text-h6"
        />

        <div class="profile-fields">
          <div
            v-if="editingField !== 'nickname'"
            class="profile-name"
            :class="{ 'profile-name--editable': isSelf }"
            :title="isSelf ? '修改昵称' : undefined"
            @click="startEdit('nickname')"
          >
            <span class="profile-name-text">{{ displayUser?.nickname || '未设置' }}</span>
            <span v-if="displayUser?.role === UserRoleEnum.ADMIN" class="profile-admin-badge">
              管理员
            </span>
            <v-icon v-if="isSelf" icon="mdi-pencil" size="13" class="profile-edit-icon" />
          </div>
          <div v-else class="profile-edit">
            <div class="profile-input-wrap">
              <input
                v-model="editingValue"
                class="profile-input"
                aria-label="昵称"
                :maxlength="50"
                :disabled="submitting"
                autofocus
                @keydown.enter.prevent="saveField"
              />
              <v-btn
                icon="mdi-check"
                color="primary"
                variant="text"
                size="x-small"
                class="profile-save-btn"
                title="保存"
                aria-label="保存昵称"
                :loading="submitting"
                @click="saveField"
              />
            </div>
          </div>

          <div class="profile-info">
            <div class="profile-info-row">
              <span class="profile-info-label">邮箱</span>
              <span class="profile-info-value">{{ displayUser?.mail || '未设置' }}</span>
              <CopyToClipboardButton
                v-if="displayUser?.mail"
                :value="displayUser.mail || ''"
                class="profile-copy-btn"
              />
            </div>

            <div
              v-if="editingField !== 'account'"
              class="profile-info-row"
              :class="{ 'profile-info-row--editable': isSelf }"
              :title="isSelf ? '修改账号' : undefined"
              @click="startEdit('account')"
            >
              <span class="profile-info-label">账号</span>
              <span class="profile-info-value">{{ displayUser?.account || '—' }}</span>
              <v-icon v-if="isSelf" icon="mdi-pencil" size="13" class="profile-edit-icon" />
            </div>
            <div v-else class="profile-edit">
              <div class="profile-input-wrap">
                <input
                  v-model="editingValue"
                  class="profile-input"
                  aria-label="账号"
                  :maxlength="50"
                  :disabled="submitting"
                  autofocus
                  @keydown.enter.prevent="saveField"
                />
                <v-btn
                  icon="mdi-check"
                  color="primary"
                  variant="text"
                  size="x-small"
                  class="profile-save-btn"
                  title="保存"
                  aria-label="保存账号"
                  :loading="submitting"
                  @click="saveField"
                />
              </div>
            </div>
          </div>
        </div>
      </div>
    </v-card-text>

    <template #actions v-if="displayUser && source === 'group' && !isSelf">
      <v-card-actions class="px-4 pb-4 pt-0">
        <v-btn
          v-if="isFriend"
          block
          color="primary"
          variant="flat"
          prepend-icon="mdi-message-text-outline"
          @click="handleSendMessage"
        >
          发消息
        </v-btn>
        <v-btn
          v-else
          block
          color="primary"
          variant="flat"
          prepend-icon="mdi-account-plus"
          @click="handleAddContact"
        >
          添加联系人
        </v-btn>
      </v-card-actions>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
  import Avatar from '@/components/Avatar.vue'
  import CopyToClipboardButton from '@/components/CopyToClipboardButton.vue'
  import Dialog from '@/components/Dialog.vue'
  import EditableAvatar from '@/components/EditableAvatar.vue'
  import { useComDialog } from '@/composables/useComDialog'
  import { useToast } from '@/composables/useToast'
  import { UserEnum, UserRoleEnum } from '@/enums/userEnum'
  import userService from '@/services/userService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import type { CardSource } from '@/stores/userCardStore'
  import { useUsersStore } from '@/stores/usersStore'
  import type { User } from '@/types/user'
  import { computed, ref, watch } from 'vue'
  import { useRouter } from 'vue-router'

  interface Props {
    modelValue: boolean
    user: User | null
    source: CardSource
  }

  type EditableField = 'nickname' | 'account'

  const PROFILE_AVATAR_SIZE = 80

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
  }>()

  const loginUserStore = useLoginUserStore()
  const usersStore = useUsersStore()
  const router = useRouter()
  const toast = useToast()
  const dialog = useComDialog()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  const remoteUser = ref<User | null>(null)
  const isSelf = computed(() => !!props.user && props.user.uid === loginUserStore.user?.uid)
  const displayUser = computed(() =>
    isSelf.value ? loginUserStore.user : remoteUser.value || props.user
  )

  const editingField = ref<EditableField | null>(null)
  const editingValue = ref('')
  const submitting = ref(false)

  watch(
    () => [props.modelValue, props.user?.uid, props.user?.type] as const,
    async ([isVisible]) => {
      editingField.value = null
      if (!isVisible || !props.user) return
      if (remoteUser.value?.uid !== props.user.uid) {
        remoteUser.value = props.user
      }
      if (isSelf.value) return
      const uid = props.user.uid
      try {
        const full = await userService.getUser(uid, props.user.type || UserEnum.USER)
        if (props.modelValue && props.user?.uid === uid) {
          remoteUser.value = full
        }
      } catch {
        // 保留传入对象中已有的字段
      }
    },
    { immediate: true }
  )

  const handleAvatarSelect = async (selection: string) => {
    if (!isSelf.value) return
    try {
      const updatedUser = await userService.updateAvatar(selection)
      loginUserStore.setUser(updatedUser)
      toast.success('头像已更新')
    } catch (error: any) {
      toast.error(error?.message || '头像更新失败')
    }
  }

  const startEdit = (field: EditableField) => {
    if (!isSelf.value) return
    editingValue.value = displayUser.value?.[field] || ''
    editingField.value = field
  }

  const saveField = async () => {
    const field = editingField.value
    if (!field) return

    const value = editingValue.value.trim()
    const label = field === 'nickname' ? '昵称' : '账号'
    if (!value) {
      toast.error(`${label}必须输入`)
      return
    }
    if (value.length > 50) {
      toast.error(`${label}最多50个字符`)
      return
    }
    if (value === (displayUser.value?.[field] || '')) {
      editingField.value = null
      return
    }

    submitting.value = true
    try {
      const updatedUser =
        field === 'nickname'
          ? await userService.updateNickname(value)
          : await userService.updateAccount(value)
      loginUserStore.setUser(updatedUser)
      editingField.value = null
      toast.success('已保存')
    } catch (error: any) {
      toast.error(error?.message || '保存失败')
    } finally {
      submitting.value = false
    }
  }

  const isFriend = computed(() => {
    const uid = displayUser.value?.uid
    return !!uid && loginUserStore.friendUids.has(uid)
  })

  const handleSendMessage = () => {
    const user = displayUser.value
    if (!user) return
    visible.value = false
    router.push({ path: `/chat/user/${user.uid}` })
  }

  const handleAddContact = () => {
    const user = displayUser.value
    if (!user) return
    dialog.showYesNo({
      title: '添加联系人',
      text: `确定要添加「${user.nickname || user.uid}」为联系人吗？`,
      onConfirm: async () => {
        try {
          await userService.addFriends([user.uid])
          toast.success('已添加为联系人')
          await usersStore.refreshContacts()
          visible.value = false
        } catch (error: any) {
          toast.error(error?.message || '添加联系人失败')
        }
      },
    })
  }
</script>

<style scoped lang="less">
  @import '@styles/common.less';

  .profile-body {
    display: flex;
    align-items: center;
    gap: 20px;
    padding: 24px;
  }

  .profile-body--self {
    align-items: center;
  }

  .profile-fields {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    gap: 10px;
  }

  .profile-name {
    display: flex;
    align-items: center;
    gap: 6px;
    padding: 2px 8px;
    margin-left: -8px;
    border-radius: 6px;
  }

  .profile-name--editable {
    cursor: pointer;
    transition: background-color 0.15s;

    &:hover {
      background-color: rgba(var(--v-theme-on-surface), 0.06);
    }

    &:hover .profile-edit-icon {
      color: rgba(var(--v-theme-on-surface), 0.75);
    }
  }

  .profile-name-text {
    min-width: 0;
    font-size: 18px;
    font-weight: 700;
    color: rgba(var(--v-theme-on-surface), 0.95);
    line-height: 1.3;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }

  .profile-admin-badge {
    flex-shrink: 0;
    font-size: 11px;
    font-weight: 600;
    color: rgb(var(--v-theme-primary));
    background: rgba(var(--v-theme-primary), 0.12);
    padding: 1px 7px;
    border-radius: 10px;
    line-height: 1.5;
  }

  .profile-edit-icon {
    flex-shrink: 0;
    color: rgba(var(--v-theme-on-surface), 0.35);
    transition: color 0.15s;
  }

  .profile-name .profile-edit-icon {
    margin-left: auto;
  }

  .profile-info {
    display: flex;
    flex-direction: column;
    gap: 2px;
  }

  .profile-info-row {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 6px 8px;
    margin-left: -8px;
    border-radius: 6px;
  }

  .profile-info-row--editable {
    cursor: pointer;
    transition: background-color 0.15s;

    &:hover {
      background-color: rgba(var(--v-theme-on-surface), 0.06);
    }

    &:hover .profile-edit-icon {
      color: rgba(var(--v-theme-on-surface), 0.75);
    }
  }

  .profile-info-label {
    flex-shrink: 0;
    width: 40px;
    font-size: 13px;
    color: rgba(var(--v-theme-on-surface), 0.5);
  }

  .profile-info-value {
    flex: 1;
    min-width: 0;
    font-size: 13px;
    color: rgba(var(--v-theme-on-surface), 0.9);
    overflow-wrap: anywhere;
    white-space: normal;
    text-align: left;
  }

  .profile-copy-btn {
    flex-shrink: 0;
  }

  .profile-edit {
    display: flex;
    flex-direction: column;
    padding: 2px 0;
  }

  .profile-input-wrap {
    position: relative;
  }

  .profile-input {
    width: 100%;
    height: 32px;
    box-sizing: border-box;
    padding: 4px 36px 4px 8px;
    font: inherit;
    font-size: 14px;
    color: rgba(var(--v-theme-on-surface), 0.9);
    background: transparent;
    border: 1px solid rgba(var(--v-theme-on-surface), 0.24);
    border-radius: 4px;
    outline: none;

    &:focus {
      border-color: rgb(var(--v-theme-primary));
      box-shadow: 0 0 0 1px rgb(var(--v-theme-primary));
    }

    &:disabled {
      cursor: not-allowed;
      opacity: 0.6;
    }
  }

  .profile-save-btn {
    position: absolute;
    top: 50%;
    right: 3px;
    min-width: 0;
    width: 24px;
    height: 24px;
    padding: 0;
    border-radius: 4px;
    transform: translateY(-50%);
  }
</style>
