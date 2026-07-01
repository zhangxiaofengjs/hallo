<template>
  <v-card flat class="pa-2 d-flex align-center" color="blue-lighten-5">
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
      <div v-if="user?.status !== undefined" class="text-caption text-medium-emphasis text-left">
        今天心情不错
      </div>
    </div>

    <v-menu location="bottom">
      <template v-slot:activator="{ props: menuProps }">
        <v-btn icon="mdi-menu-down" size="small" variant="text" v-bind="menuProps"></v-btn>
      </template>

      <v-list density="compact" min-width="150">
        <v-list-item
          v-if="user?.role === UserRoleEnum.ADMIN"
          prepend-icon="mdi-shield-account"
          title="后台管理"
          @click="handleGoSystemClick"
        />
      </v-list>
    </v-menu>
    <!-- 头像选择 -->
    <AvatarPickerDialog
      v-model="avatarDialogVisible"
      :current-avatar="user?.avatar"
      @success="handleAvatarUpdated"
    />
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
  import { storeToRefs } from 'pinia'

  // 用户

  const loginUserStore = useLoginUserStore()

  const { user } = storeToRefs(loginUserStore)

  const router = useRouter()

  const avatarDialogVisible = ref(false)

  //进入后台管理界面

  const handleGoSystemClick = () => {
    router.push('/system')
  }

  const handleAvatarUpdated = (updatedUser: User) => {
    if (loginUserStore.user) {
      loginUserStore.setUser({ ...loginUserStore.user, avatar: updatedUser.avatar })
    }
  }
</script>

<style lang="less" scoped>
  @import '@styles/variables.less';

  .avatar-clickable {
    cursor: pointer;
    transition: transform 0.2s ease;

    &:hover {
      transform: scale(1.15);
    }
  }
</style>
