<template>
  <v-card flat class="pa-2 d-flex align-center user-info-card" color="blue-lighten-5">
    <!-- 卡片内容 -->
    <div class="card-content">
      <v-avatar
        size="48"
        :color="colorService.getAvatarColor(user?.uid ?? '')"
        :text="user?.nickname?.substring(0, 1)"
        :image="resolveAvatarUrl(user?.avatar)"
        class="mr-3 text-h6 avatar-clickable"
        @click="avatarDialogVisible = true"
      ></v-avatar>

      <div class="flex-grow-1 user-info-center">
        <div class="text-h6 text-left text-truncate">{{ user?.nickname }}</div>
        <!-- 个性签名 -->
        <div class="signature-row" @click="openSignatureDialog">
          <span v-if="user?.personalStatus" class="signature-emoji">{{ user.personalStatus }}</span>
          <span class="text-medium-emphasis signature-text">
            {{ user?.personalSignature || '说点什么吧...' }}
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
    <SignatureDialog
      v-model="signatureDialogVisible"
      :current-signature="user?.personalSignature"
      :current-personal-status="user?.personalStatus"
      @success="handleSignatureUpdated"
    />
  </v-card>
</template>

<script lang="ts" name="UserInfoComponent" setup>
  import { UserRoleEnum } from '@/enums/userEnum'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { type User } from '@/types/user'
  import { ref } from 'vue'
  import { useRouter } from 'vue-router'

  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import colorService from '@/utils/toolUtil'
  import AvatarPickerDialog from '@/views/user/components/AvatarPickerDialog.vue'
  import SignatureDialog from '@/views/user/components/SignatureDialog.vue'
  import { storeToRefs } from 'pinia'

  // 用户
  const loginUserStore = useLoginUserStore()
  const { user } = storeToRefs(loginUserStore)
  const router = useRouter()
  const avatarDialogVisible = ref(false)

  // 个性签名编辑
  const signatureDialogVisible = ref(false)

  const openSignatureDialog = () => {
    signatureDialogVisible.value = true
  }

  const handleSignatureUpdated = (updatedUser: User) => {
    if (loginUserStore.user) {
      loginUserStore.setUser({
        ...loginUserStore.user,
        personalSignature: updatedUser.personalSignature,
        personalStatus: updatedUser.personalStatus,
      })
    }
  }

  // 进入后台管理界面（新标签页打开）
  const handleGoSystemClick = () => {
    const route = router.resolve('/system')
    window.open(route.href, '_blank')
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

  .user-info-center {
    min-width: 0;
    overflow: hidden;
  }

  .signature-row {
    display: flex;
    align-items: flex-start;
    gap: 4px;
    cursor: pointer;
    overflow: hidden;

    .signature-emoji {
      font-size: 16px;
      line-height: 1.25;
      flex-shrink: 0;
    }

    .signature-text {
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
      font-size: small;
    }

    .signature-edit-icon {
      opacity: 0;
      transition: opacity 0.15s;
      flex-shrink: 0;
      align-self: center;
      color: rgba(0, 0, 0, 0.6);
    }

    &:hover .signature-edit-icon {
      opacity: 1;
    }
  }
</style>
