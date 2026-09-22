<template>
  <v-dialog v-model="visible" max-width="380">
    <v-card class="profile-dialog-card" :ref="setDialogCardRef">
      <v-card-title
        :ref="setTitleRef"
        class="d-flex align-center pa-3 font-weight-bold"
        style="cursor: move; user-select: none"
      >
        个人档案
        <v-spacer />
        <v-btn icon="mdi-close" variant="text" size="small" @click="visible = false" />
      </v-card-title>
      <v-divider />

      <v-card-text class="pa-0">
        <!-- 主体：左侧头像 + 右侧昵称 / 邮箱 / 账号 -->
        <div class="profile-body">
          <!-- 头像：hover 相机遮罩 + 右下角在线状态点 -->
          <div class="profile-avatar-wrap" title="更换头像" @click="avatarDialogVisible = true">
            <v-avatar
              size="80"
              :color="colorService.getAvatarColor(loginUser?.uid ?? '')"
              :text="loginUser?.nickname?.substring(0, 1) || ''"
              :image="loginUser?.avatar ? resolveAvatarUrl(loginUser.avatar) : undefined"
              class="profile-avatar"
            />
            <span
              v-if="statusColor"
              class="profile-avatar-status"
              :style="{ background: statusColor }"
            />
            <div class="profile-avatar-overlay">
              <v-icon icon="mdi-camera" size="20" color="white" />
            </div>
          </div>

          <!-- 右侧字段 -->
          <div class="profile-fields">
            <!-- 昵称：展示态 / 就地编辑态 -->
            <div
              v-if="editingField !== 'nickname'"
              class="profile-name"
              title="修改昵称"
              @click="startEditNickname"
            >
              <span class="profile-name-text">{{ loginUser?.nickname || '未设置' }}</span>
              <span v-if="loginUser?.role === UserRoleEnum.ADMIN" class="profile-admin-badge">
                管理员
              </span>
              <v-icon icon="mdi-pencil" size="13" class="profile-edit-icon" />
            </div>
            <div v-else class="profile-edit">
              <v-text-field
                v-model="editingNickname"
                variant="outlined"
                density="comfortable"
                label="昵称"
                :maxlength="50"
                counter
                :rules="nicknameRules"
                :disabled="submitting"
                validate-on="submit"
                hide-details="auto"
                autofocus
                @keydown.enter.prevent="saveNickname"
              />
              <div class="profile-edit-actions">
                <v-btn
                  variant="flat"
                  color="grey"
                  size="small"
                  :disabled="submitting"
                  @click="editingField = null"
                >
                  取消
                </v-btn>
                <v-btn
                  variant="flat"
                  color="primary"
                  size="small"
                  :loading="submitting"
                  @click="saveNickname"
                >
                  保存
                </v-btn>
              </div>
            </div>

            <!-- 邮箱（只读）+ 账号（展示 / 就地编辑） -->
            <div class="profile-info">
              <div class="profile-info-row">
                <span class="profile-info-label">邮箱</span>
                <span class="profile-info-value">{{ loginUser?.mail || '未设置' }}</span>
              </div>

              <div
                v-if="editingField !== 'account'"
                class="profile-info-row profile-info-row--editable"
                title="修改账号"
                @click="startEditAccount"
              >
                <span class="profile-info-label">账号</span>
                <span class="profile-info-value">{{ loginUser?.account || '—' }}</span>
                <v-icon icon="mdi-pencil" size="13" class="profile-edit-icon" />
              </div>
              <div v-else class="profile-edit">
                <v-text-field
                  v-model="editingAccount"
                  variant="outlined"
                  density="comfortable"
                  label="账号"
                  :maxlength="50"
                  counter
                  :rules="accountRules"
                  :disabled="submitting"
                  validate-on="submit"
                  hide-details="auto"
                  autofocus
                  @keydown.enter.prevent="saveAccount"
                />
                <div class="profile-edit-actions">
                  <v-btn
                    variant="flat"
                    color="grey"
                    size="small"
                    :disabled="submitting"
                    @click="editingField = null"
                  >
                    取消
                  </v-btn>
                  <v-btn
                    variant="flat"
                    color="primary"
                    size="small"
                    :loading="submitting"
                    @click="saveAccount"
                  >
                    保存
                  </v-btn>
                </div>
              </div>
            </div>
          </div>
        </div>
      </v-card-text>
    </v-card>
  </v-dialog>

  <!-- 头像选择（子对话框） -->
  <AvatarPickerDialog
    v-model="avatarDialogVisible"
    :current-avatar="loginUser?.avatar"
    @select="handleAvatarSelect"
  />
</template>

<script setup lang="ts">
  import AvatarPickerDialog from '@/components/AvatarPickerDialog.vue'
  import { useDialogController } from '@/composables/useDialogController'
  import { useToast } from '@/composables/useToast'
  import { UserRoleEnum } from '@/enums/userEnum'
  import userService from '@/services/userService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import colorService from '@/utils/toolUtil'
  import { storeToRefs } from 'pinia'
  import { computed, ref, watch } from 'vue'

  interface Props {
    modelValue: boolean
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
  }>()

  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const toast = useToast()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  // 在线状态点颜色：与顶部栏 / 通讯录一致
  const statusColor = computed(() => {
    if (!loginUser.value) return ''
    return colorService.getStatusColor(loginUser.value)
  })

  // ---- 头像选择子对话框 ----
  const avatarDialogVisible = ref(false)

  const handleAvatarSelect = async (selection: string | File) => {
    try {
      const updatedUser =
        selection instanceof File
          ? await userService.uploadAvatar(selection, loginUser.value?.avatar)
          : await userService.updateAvatar(selection)
      loginUserStore.setUser(updatedUser)
      toast.success('头像已更新')
    } catch (error: any) {
      toast.error(error?.message || '头像更新失败')
    }
  }

  // ---- 就地编辑：昵称 / 账号 ----
  const editingField = ref<'nickname' | 'account' | null>(null)
  const editingNickname = ref('')
  const editingAccount = ref('')
  const submitting = ref(false)

  const nicknameRules = [
    (v: string) => !!v || '昵称必须输入',
    (v: string) => (v && v.length <= 50) || '昵称最多50个字符',
  ]
  const accountRules = [
    (v: string) => !!v || '账号必须输入',
    (v: string) => (v && v.length <= 50) || '账号最多50个字符',
  ]

  const startEditNickname = () => {
    editingNickname.value = loginUser.value?.nickname || ''
    editingField.value = 'nickname'
  }

  const startEditAccount = () => {
    editingAccount.value = loginUser.value?.account || ''
    editingField.value = 'account'
  }

  const saveNickname = async () => {
    const newNickname = editingNickname.value.trim()
    if (!newNickname) {
      toast.error('昵称必须输入')
      return
    }
    if (newNickname.length > 50) {
      toast.error('昵称最多50个字符')
      return
    }
    if (newNickname === (loginUser.value?.nickname || '')) {
      editingField.value = null
      return
    }

    submitting.value = true
    try {
      const updatedUser = await userService.updateNickname(newNickname)
      loginUserStore.setUser(updatedUser)
      editingField.value = null
      toast.success('已保存')
    } catch (error: any) {
      toast.error(error?.message || '保存失败')
    } finally {
      submitting.value = false
    }
  }

  const saveAccount = async () => {
    const newAccount = editingAccount.value.trim()
    if (!newAccount) {
      toast.error('账号必须输入')
      return
    }
    if (newAccount.length > 50) {
      toast.error('账号最多50个字符')
      return
    }
    if (newAccount === (loginUser.value?.account || '')) {
      editingField.value = null
      return
    }

    submitting.value = true
    try {
      const updatedUser = await userService.updateAccount(newAccount)
      loginUserStore.setUser(updatedUser)
      editingField.value = null
      toast.success('已保存')
    } catch (error: any) {
      toast.error(error?.message || '保存失败')
    } finally {
      submitting.value = false
    }
  }

  // 关闭时退出编辑态，避免下次打开残留编辑草稿
  watch(visible, (val) => {
    if (!val) {
      editingField.value = null
    }
  })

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
    onClose: () => {
      visible.value = false
    },
  })
</script>

<style scoped lang="less">
  @import '@styles/common.less';

  .profile-dialog-card {
    border-radius: 12px;
  }

  // ---- 主体：左侧头像 + 右侧字段 ----
  .profile-body {
    display: flex;
    align-items: center;
    gap: 20px;
    padding: 24px;
  }

  .profile-avatar-wrap {
    position: relative;
    flex-shrink: 0;
    cursor: pointer;
    border-radius: 12px;
    line-height: 0;

    &:hover .profile-avatar-overlay {
      opacity: 1;
    }
  }

  .profile-avatar {
    border-radius: 12px;
    box-shadow: 0 2px 10px rgba(0, 0, 0, 0.18);
  }

  // 在线状态点：右下角，带一圈卡面底色描边，与头像分离
  .profile-avatar-status {
    position: absolute;
    right: 1px;
    bottom: 1px;
    width: 14px;
    height: 14px;
    border-radius: 50%;
    border: 3px solid rgb(var(--v-theme-surface));
    z-index: 2;
    pointer-events: none;
  }

  // 头像 hover 遮罩 + 相机图标
  .profile-avatar-overlay {
    position: absolute;
    inset: 0;
    border-radius: 12px;
    background: rgba(0, 0, 0, 0.4);
    display: flex;
    align-items: center;
    justify-content: center;
    opacity: 0;
    transition: opacity 0.18s;
    pointer-events: none;
    z-index: 1;
  }

  // 右侧字段容器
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
    cursor: pointer;
    border-radius: 6px;
    padding: 2px 8px;
    margin-left: -8px;
    transition: background-color 0.15s;

    &:hover {
      background-color: rgba(var(--v-theme-on-surface), 0.06);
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

  // 可编辑项的铅笔：平时淡、hover 变清晰，与头像相机遮罩形成统一「可编辑」提示
  .profile-edit-icon {
    flex-shrink: 0;
    color: rgba(var(--v-theme-on-surface), 0.35);
    transition: color 0.15s;
  }

  .profile-name:hover .profile-edit-icon {
    color: rgba(var(--v-theme-on-surface), 0.75);
  }

  // 昵称行的铅笔推至最右侧，与账号行的铅笔水平对齐
  .profile-name .profile-edit-icon {
    margin-left: auto;
  }

  // ---- 只读 / 可编辑信息（Slack 式：左对齐字段）----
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

  // 可编辑行（账号）：hover 高亮 + 铅笔变清晰，与昵称一致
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
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
    text-align: left;
  }

  // ---- 就地编辑（昵称 / 账号）：输入框 + 取消/保存 ----
  .profile-edit {
    display: flex;
    flex-direction: column;
    gap: 8px;
    padding: 2px 0;
  }

  .profile-edit-actions {
    display: flex;
    justify-content: flex-end;
    gap: 8px;
  }
</style>
