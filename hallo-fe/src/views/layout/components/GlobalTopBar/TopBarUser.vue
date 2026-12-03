<template>
  <!-- 用户卡片：头像 + 昵称 + 心情 -->
  <div class="topbar-user" @click="openProfile" title="个人档案">
    <div class="topbar-avatar-wrap" @click.stop="openProfile" title="个人档案">
      <v-badge dot :color="selfStatusColor" location="bottom right" offset-x="-2" offset-y="0">
        <Avatar size="36" :text="loginUser?.nickname" :avatar="loginUser?.avatar" />
      </v-badge>
    </div>
    <div class="topbar-user-meta">
      <div class="topbar-user-name">{{ loginUser?.nickname }}</div>
      <div class="topbar-user-status" title="设置心情" @click.stop="signatureDialogStore.open()">
        <span v-if="loginUser?.personalStatus" class="topbar-user-status-emoji">
          {{ loginUser.personalStatus }}
        </span>
        <span
          class="topbar-user-status-text"
          :class="{
            'topbar-user-status-placeholder':
              !loginUser?.personalSignature && !loginUser?.personalStatus,
          }"
        >
          {{
            loginUser?.personalSignature || (loginUser?.personalStatus ? '' : '说点什么吧...')
          }}
        </span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
  import Avatar from '@/components/Avatar.vue'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useSignatureDialogStore } from '@/stores/signatureDialogStore'
  import { useUserCardStore } from '@/stores/userCardStore'
  import colorService from '@/utils/toolUtil'
  import { storeToRefs } from 'pinia'
  import { computed } from 'vue'

  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)
  const userCardStore = useUserCardStore()
  const signatureDialogStore = useSignatureDialogStore()

  /** 个人档案：点自己 → 把自己作为名片打开（弹窗实例在 MainLayoutView） */
  const openProfile = () => {
    if (loginUser.value) userCardStore.open(loginUser.value)
  }

  // 右上角头像状态点颜色：与通讯录/会话列表一致（基于用户状态）
  const selfStatusColor = computed(() => {
    if (!loginUser.value) return '#a1a1a1'
    return colorService.getStatusColor(loginUser.value)
  })
</script>

<style lang="less" scoped>
  // 用户卡片：头像 + 昵称 + 心情
  .topbar-user {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 3px 6px;
    border-radius: 8px;
    cursor: pointer;
    transition: background-color 0.15s;
    flex-shrink: 0;

    &:hover {
      background: rgba(var(--v-theme-primary), 0.08);
    }
  }

  html.theme-vivid .global-topbar .topbar-user:hover {
    background: rgba(255, 255, 255, 0.12);
  }

  .topbar-avatar-wrap {
    display: flex;
    align-items: center;
    flex-shrink: 0;
    cursor: pointer;
    opacity: 0.9;
    transition: opacity 0.15s;

    &:hover {
      opacity: 1;
    }
  }

  .topbar-user-meta {
    min-width: 0;
    max-width: 150px;
  }

  .topbar-user-name {
    font-size: 13px;
    font-weight: 600;
    color: rgb(var(--v-theme-on-surface));
    line-height: 1.25;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .topbar-user-status {
    display: flex;
    align-items: center;
    gap: 2px;
    margin-top: 5px;
    font-size: 12px;
    color: rgb(var(--v-theme-on-surface));
    line-height: 1.25;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    cursor: pointer;
    border-radius: 4px;
    transition: background-color 0.15s;
  }

  .topbar-user-status:hover {
    background-color: rgba(var(--v-theme-primary), 0.1);
  }

  .topbar-user-status-emoji {
    flex-shrink: 0;
  }

  .topbar-user-status-text {
    color: rgba(var(--v-theme-on-surface), 0.55);
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .topbar-user-status-placeholder {
    color: rgba(var(--v-theme-on-surface), 0.4);
  }
</style>
