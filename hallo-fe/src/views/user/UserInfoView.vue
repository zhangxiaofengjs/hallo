<template>
  <v-card flat class="pa-2 d-flex align-center user-info-card" color="blue-lighten-5">
    <!-- 卡片内容 -->
    <div class="card-content">
      <v-avatar
        size="48"
        :color="colorService.getAvatarColor(user?.uid ?? '')"
        :text="user?.nickname?.substring(0, 1)"
        :image="user?.avatar"
        class="mr-3 text-h6 avatar-clickable"
        @click="avatarDialogVisible = true"
      ></v-avatar>

      <div class="flex-grow-1">
        <div class="text-h6 text-left">{{ user?.nickname }}</div>
        <!-- 个性签名 -->
        <div v-if="user?.status !== undefined" class="signature-row" @click="openSignatureDialog">
          <span class="text-caption text-medium-emphasis signature-text">
            {{ user?.personalSignature || '这家伙什么都没有留下...' }}
          </span>
          <v-icon icon="mdi-pencil" size="14" class="signature-edit-icon" />
        </div>
      </div>

      <v-menu location="bottom">
        <template v-slot:activator="{ props: menuProps }">
          <v-btn icon="mdi-menu-down" size="small" variant="text" v-bind="menuProps"></v-btn>
        </template>

        <v-list density="compact" min-width="150" class="menu-list">
          <v-list-item
            v-if="user?.role === UserRoleEnum.ADMIN"
            prepend-icon="mdi-shield-account"
            title="后台管理"
            @click="handleGoSystemClick"
          />
          <v-list-item prepend-icon="mdi-logout" title="退出登录" @click="handleLogoutClick" />
        </v-list>
      </v-menu>
    </div>

    <!-- 头像选择 -->
    <AvatarPickerDialog
      v-model="avatarDialogVisible"
      :current-avatar="user?.avatar"
      @success="handleAvatarUpdated"
    />

    <!-- 编辑个性签名对话框 -->
    <v-dialog v-model="signatureDialogVisible" max-width="420">
      <v-card>
        <v-card-title class="d-flex align-center pa-3">
          <span class="text-subtitle-1">编辑个性签名</span>
          <v-spacer />
          <v-btn
            icon="mdi-close"
            variant="text"
            size="small"
            @click="signatureDialogVisible = false"
          />
        </v-card-title>
        <v-divider />
        <v-card-text class="pa-4">
          <v-textarea
            v-model="editingSignature"
            variant="outlined"
            placeholder="更新你的状态吧"
            :maxlength="100"
            rows="3"
            no-resize
            hide-details
          >
            <template #prepend-inner>
              <v-icon
                icon="mdi-emoticon-outline"
                class="emoji-trigger-icon"
                @click.stop="emojiPickerVisible = !emojiPickerVisible"
              />
            </template>
          </v-textarea>
          <div class="d-flex align-center justify-space-between mt-1">
            <span class="text-caption text-medium-emphasis" />
            <span class="text-caption text-medium-emphasis">{{ editingSignature.length }}/100</span>
          </div>
        </v-card-text>
        <v-divider />
        <v-card-actions class="pa-3">
          <v-spacer />
          <v-btn variant="flat" color="grey" size="small" @click="signatureDialogVisible = false">
            取消
          </v-btn>
          <v-btn variant="flat" color="primary" size="small" @click="saveSignature">保存</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- 表情选择器 -->
    <EmojiPickerComponent v-model="emojiPickerVisible" @select="onEmojiSelect" />
  </v-card>
</template>

<script lang="ts" name="UserInfoComponent" setup>
  import { ref } from 'vue'
  import { UserRoleEnum } from '@/enums/userEnum'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { type User } from '@/types/user'
  import { useRouter } from 'vue-router'

  import colorService from '@/utils/toolService'
  import AvatarPickerDialog from '@/views/user/components/AvatarPickerDialog.vue'
  import EmojiPickerComponent from '@/components/EmojiPickerComponent.vue'
  import userService from '@/services/userService'
  import { storeToRefs } from 'pinia'

  // 用户
  const loginUserStore = useLoginUserStore()
  const { user } = storeToRefs(loginUserStore)
  const router = useRouter()
  const avatarDialogVisible = ref(false)

  // 个性签名编辑
  const signatureDialogVisible = ref(false)
  const emojiPickerVisible = ref(false)
  const editingSignature = ref('')

  const openSignatureDialog = () => {
    editingSignature.value = user.value?.personalSignature || ''
    signatureDialogVisible.value = true
  }

  const onEmojiSelect = (emoji: string) => {
    editingSignature.value += emoji
  }

  const saveSignature = async () => {
    const newSignature = editingSignature.value.trim()
    if (newSignature === (user.value?.personalSignature || '')) {
      signatureDialogVisible.value = false
      return
    }
    try {
      const updatedUser = await userService.updateSignature(newSignature)
      if (loginUserStore.user) {
        loginUserStore.setUser({
          ...loginUserStore.user,
          personalSignature: updatedUser.personalSignature,
        })
      }
      signatureDialogVisible.value = false
    } catch {
      // 更新失败时静默处理
    }
  }

  // 进入后台管理界面
  const handleGoSystemClick = () => {
    router.push('/system')
  }

  // 退出登录
  const handleLogoutClick = () => {
    loginUserStore.clearUser()
    localStorage.removeItem('login-user')
    localStorage.removeItem('login-token')
    router.push('/login')
  }

  const handleAvatarUpdated = (updatedUser: User) => {
    if (loginUserStore.user) {
      loginUserStore.setUser({ ...loginUserStore.user, avatar: updatedUser.avatar })
    }
  }
</script>

<style lang="less" scoped>
  @import '@styles/common.less';

  .user-info-card {
    position: relative;
    background-image: url('@/assets/backgroundgif.gif');
    background-size: 50px 50px;
    background-position: bottom;
  }

  .card-content {
    position: relative;
    z-index: 1;
    display: flex;
    align-items: center;
    width: 100%;
  }

  .menu-list ::v-deep .v-list-item__spacer {
    width: 20px !important;
  }

  .signature-row {
    display: flex;
    align-items: center;
    gap: 4px;
    cursor: pointer;

    .signature-text {
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
      max-width: 140px;
    }

    .signature-edit-icon {
      opacity: 0;
      transition: opacity 0.15s;
      flex-shrink: 0;
      color: rgba(0, 0, 0, 0.6);
    }

    &:hover .signature-edit-icon {
      opacity: 1;
    }
  }
</style>
