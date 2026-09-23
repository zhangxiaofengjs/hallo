<template>
  <v-dialog v-model="visible" max-width="380">
    <v-card class="user-card-dialog" :ref="setDialogCardRef">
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
        <!-- 主体：左侧头像 + 右侧昵称 / 邮箱（与个人档案同布局，只读） -->
        <div class="profile-body">
          <!-- 头像 + 右下角在线状态点 -->
          <div class="profile-avatar-wrap">
            <v-avatar
              size="80"
              :color="colorService.getAvatarColor(displayUser?.uid ?? '')"
              :text="displayUser?.nickname?.substring(0, 1) || ''"
              :image="displayUser?.avatar ? resolveAvatarUrl(displayUser.avatar) : undefined"
              class="profile-avatar"
            />
            <span
              v-if="statusColor"
              class="profile-avatar-status"
              :style="{ background: statusColor }"
            />
          </div>

          <!-- 右侧字段 -->
          <div class="profile-fields">
            <!-- 昵称（只读）+ 管理员标识 -->
            <div class="profile-name">
              <span class="profile-name-text">{{ displayUser?.nickname || '未设置' }}</span>
              <span v-if="displayUser?.role === UserRoleEnum.ADMIN" class="profile-admin-badge">
                管理员
              </span>
            </div>

            <!-- 邮箱（只读 + 复制） -->
            <div class="profile-info">
              <div class="profile-info-row">
                <span class="profile-info-label">邮箱</span>
                <span class="profile-info-value">{{ displayUser?.mail || '未设置' }}</span>
                <v-btn
                  v-if="displayUser?.mail"
                  :icon="copied ? 'mdi-check' : 'mdi-content-copy'"
                  variant="text"
                  size="x-small"
                  density="compact"
                  class="profile-copy-btn"
                  :color="copied ? 'success' : 'grey-lighten-1'"
                  @click.stop="copyMail"
                />
              </div>
            </div>
          </div>
        </div>
      </v-card-text>

      <!-- 群聊里的他人：好友 → 发消息；非好友 → 添加联系人 -->
      <v-card-actions v-if="source === 'group'" class="px-4 pb-4 pt-0">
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
    </v-card>
  </v-dialog>
</template>

<script setup lang="ts">
  import { useDialogController } from '@/composables/useDialogController'
  import { useShowYesNoDialog } from '@/composables/useComDialog'
  import { useToast } from '@/composables/useToast'
  import { UserEnum, UserRoleEnum } from '@/enums/userEnum'
  import userService from '@/services/userService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import type { CardSource } from '@/stores/userCardStore'
  import type { User } from '@/types/user'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import colorService from '@/utils/toolUtil'
  import { computed, ref, watch } from 'vue'
  import { useRouter } from 'vue-router'

  interface Props {
    modelValue: boolean
    user: User | null
    source: CardSource
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
  }>()

  const loginUserStore = useLoginUserStore()
  const router = useRouter()
  const toast = useToast()
  const dialog = useShowYesNoDialog()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  // 展示用的完整用户信息：打开时用传入对象先渲染，再拉全量补齐邮箱/角色
  const displayUser = ref<User | null>(null)

  watch(
    () => props.modelValue,
    async (val) => {
      if (val && props.user) {
        displayUser.value = props.user
        try {
          const full = await userService.getUser(props.user.uid, props.user.type || UserEnum.USER)
          displayUser.value = full
        } catch {
          // 拉取失败则继续展示传入对象已有的字段
        }
      }
    },
    { immediate: true }
  )

  const statusColor = computed(() => {
    if (!displayUser.value) return ''
    return colorService.getStatusColor(displayUser.value)
  })

  // 群聊中：对方是否已是好友（好友 → 发消息；非好友 → 添加联系人）
  const isFriend = computed(() => {
    const uid = displayUser.value?.uid
    if (!uid) return false
    return loginUserStore.friendUids.has(uid)
  })

  const copied = ref(false)
  async function copyMail(event?: MouseEvent) {
    const mail = displayUser.value?.mail
    if (!mail) return

    const markCopied = () => {
      copied.value = true
      setTimeout(() => {
        copied.value = false
      }, 2000)
    }

    // 1. 优先 Clipboard API（安全上下文：localhost / https）
    if (navigator.clipboard?.writeText) {
      try {
        await navigator.clipboard.writeText(mail)
        markCopied()
        toast.success('邮箱已复制')
        return
      } catch {
        /* 回退到 execCommand */
      }
    }

    // 2. 非安全上下文：execCommand 兜底，textarea 插入 dialog 内避免 Vuetify focus trap 抢焦点
    const textarea = document.createElement('textarea')
    textarea.value = mail
    textarea.setAttribute('readonly', '')
    textarea.style.position = 'fixed'
    textarea.style.left = '-9999px'
    textarea.style.top = '-9999px'
    const container = (event?.target as HTMLElement)?.closest('.v-card') || document.body
    container.appendChild(textarea)
    textarea.select()
    const ok = document.execCommand('copy')
    textarea.remove()

    if (ok) {
      markCopied()
      toast.success('邮箱已复制')
      return
    }

    // 3. 兜底失败：提示手动复制
    toast.error('复制失败，请手动复制')
  }

  const handleSendMessage = () => {
    const u = displayUser.value
    if (!u) return
    loginUserStore.setCurrentChatUser(u)
    visible.value = false
    router.push({ path: `/chat/user/${u.uid}` })
  }

  const handleAddContact = () => {
    const u = displayUser.value
    if (!u) return
    dialog.useShowYesNoDialog({
      title: '添加联系人',
      message: `确定要添加「${u.nickname || u.uid}」为联系人吗？`,
      onConfirm: async () => {
        try {
          await userService.addFriends([u.uid])
          toast.success('已添加为联系人')
          window.dispatchEvent(new CustomEvent('refresh-contacts'))
          visible.value = false
        } catch (error: any) {
          toast.error(error?.message || '添加联系人失败')
        }
      },
    })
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
    onClose: () => {
      visible.value = false
    },
  })
</script>

<style scoped lang="less">
  @import '@styles/common.less';

  .user-card-dialog {
    border-radius: 12px;
  }

  // ---- 主体：左侧头像 + 右侧字段（与个人档案一致）----
  .profile-body {
    display: flex;
    align-items: center;
    gap: 20px;
    padding: 24px;
  }

  .profile-avatar-wrap {
    position: relative;
    flex-shrink: 0;
    border-radius: 12px;
    line-height: 0;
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
    padding: 2px 8px;
    margin-left: -8px;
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

  // ---- 只读信息（邮箱）：左对齐字段 ----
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

  .profile-copy-btn {
    flex-shrink: 0;
  }
</style>
