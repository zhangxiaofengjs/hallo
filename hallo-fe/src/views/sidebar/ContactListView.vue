<template>
  <div class="h-100 d-flex flex-column">
    <div class="side-list" :class="{ 'side-list--locked': spaceSwitching }">
      <!-- 切空间骨架屏：只在这次重拉确实慢时才出现（见 watcher 里的延迟门控）。
           与列表同构，避免等待期间整列变空 -->
      <div v-if="showSpaceSkeleton" class="side-skeleton" aria-hidden="true">
        <div v-for="group in 3" :key="group" class="side-skeleton__group">
          <div class="side-skeleton__header"></div>
          <div v-for="row in 3" :key="row" class="side-skeleton__row">
            <div class="side-skeleton__avatar"></div>
            <div class="side-skeleton__name"></div>
          </div>
        </div>
      </div>

      <template v-for="userGroup in contactGroups" :key="userGroup.type">
        <!-- 分组标题：收藏 / 群组 / 好友 -->
        <div class="side-subheader" @click="toggleGroupCollapse(userGroup.type)">
          <v-icon
            :icon="collapsedGroups[userGroup.type] ? 'mdi-chevron-right' : 'mdi-chevron-down'"
            size="18"
            class="side-subheader__chevron"
          />
          <v-icon :icon="getGroupIcon(userGroup.type)" size="18" class="side-subheader__icon" />
          <span class="side-subheader__title">{{ USER_GROUP_TYPE_MAP[userGroup.type] }}</span>
          <div class="side-subheader__actions">
            <v-icon
              v-if="userGroup.type === 'group'"
              class="icon-hover-primary"
              title="添加群组"
              @click.stop="showAddGroupDialog = true"
            >
              mdi-account-multiple-plus
            </v-icon>
            <v-icon
              v-if="userGroup.type === 'friend'"
              class="icon-hover-primary"
              title="添加好友"
              @click.stop="handleAddFriend"
            >
              mdi-account-plus
            </v-icon>
          </div>
        </div>

        <template v-if="!collapsedGroups[userGroup.type]">
          <div
            v-for="user in userGroup.users"
            :key="user.uid"
            class="side-item"
            :class="{
              'side-item--active': user.uid === activeChatUid,
              'side-item--unread': (user.unread ?? 0) > 0,
            }"
            @click="handleContactClick(user)"
          >
            <!-- 头像 + 在线状态点 -->
            <div class="side-item__avatar" @click="handleAvatarClick(user, $event)">
              <v-badge
                dot
                :color="colorService.getStatusColor(user)"
                location="bottom right"
                offset-x="2"
                offset-y="0"
              >
                <Avatar size="32" :text="user.nickname" :avatar="user.avatar" />
              </v-badge>
            </div>

            <!-- 昵称 + @提醒 / 新公告 / 心情 -->
            <div class="side-item__body">
              <div class="side-item__name-row">
                <span class="side-item__name">{{ user.nickname }}</span>
                <span
                  v-if="userGroup.type === 'group' && (user.mentionUnread ?? 0) > 0"
                  class="mention-reminder"
                >
                  [@你]
                </span>
                <transition name="badge-pop">
                  <span
                    v-if="userGroup.type === 'group' && (user.announcementUnread ?? 0) > 0"
                    class="announcement-reminder"
                  >
                    [新公告]
                  </span>
                </transition>
                <transition name="badge-pop">
                  <span
                    v-if="userGroup.type === 'group' && (user.checkinUnread ?? 0) > 0"
                    class="checkin-reminder"
                  >
                    [新签到]
                  </span>
                </transition>
                <v-tooltip
                  v-if="user.personalStatus"
                  :text="user.personalSignature || ''"
                  :disabled="!user.personalSignature"
                  location="bottom"
                >
                  <template v-slot:activator="{ props }">
                    <span v-bind="props" class="contact-emoji-status">
                      {{ user.personalStatus }}
                    </span>
                  </template>
                </v-tooltip>
                <!-- 仅文字、无表情：显示默认图标 -->
                <v-tooltip
                  v-else-if="user.personalSignature"
                  :text="user.personalSignature"
                  location="bottom"
                >
                  <template v-slot:activator="{ props }">
                    <v-icon
                      v-bind="props"
                      icon="mdi-chat-processing"
                      size="22px"
                      class="contact-text-icon text-medium-emphasis"
                    />
                  </template>
                </v-tooltip>
              </div>
            </div>

            <!-- 右侧：未读角标 + 更多操作（仅好友） -->
            <div class="side-item__extra">
              <transition name="badge-pop">
                <span v-if="user.unread" class="side-item__badge">
                  {{ user.unread > 99 ? '99+' : user.unread }}
                </span>
              </transition>
              <v-icon
                v-if="user.uid !== activeChatUid && chatDraftStore.hasDraft(user.uid)"
                icon="mdi-pencil"
                size="16"
                title="草稿"
                class="draft-indicator"
              />
              <!-- TODO 重构 移动-->
              <v-menu
                v-if="userGroup.type === 'friend'"
                location="end"
                :close-on-content-click="true"
                offset="4"
              >
                <template v-slot:activator="{ props: menuProps }">
                  <v-btn
                    v-bind="menuProps"
                    icon="mdi-dots-horizontal"
                    variant="text"
                    size="small"
                    density="comfortable"
                    class="contact-menu-trigger"
                    @click.stop
                  />
                </template>
                <v-list density="compact" class="py-1" min-width="90">
                  <div
                    class="contact-menu-delete-item d-flex align-center px-2 py-2"
                    @click="handleDeleteContact(user)"
                  >
                    <v-icon icon="mdi-account-remove" size="16" color="error" class="mr-1" />
                    <span style="font-size: 13px; color: rgb(var(--v-theme-error))">删除</span>
                  </div>
                </v-list>
              </v-menu>
            </div>
          </div>
        </template>
      </template>
    </div>

    <input-dialog
      v-model="showAddGroupDialog"
      title="添加群组"
      placeholder="请输入群组名称"
      @confirm="handleAddGroup"
    />
  </div>
</template>

<script lang="ts" setup>
  import Avatar from '@/components/Avatar.vue'
  import InputDialog from '@/components/InputDialog.vue'
  import { useComDialog } from '@/composables/useComDialog'
  import { useContactSelectDialog } from '@/composables/useContactSelectDialog'
  import { useToast } from '@/composables/useToast'
  import { USER_GROUP_TYPE_MAP } from '@/constants/userConstant'
  import { UserEnum } from '@/enums/userEnum'
  import groupService from '@/services/groupService'
  import userService from '@/services/userService'
  import { useChatDraftStore } from '@/stores/chatDraftStore'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import { useUserCardStore } from '@/stores/userCardStore'
  import { useUsersStore, type ContactEntry } from '@/stores/usersStore'
  import colorService from '@/utils/toolUtil'
  import '@styles/common.less'
  import { storeToRefs } from 'pinia'
  import { computed, onUnmounted, ref, watch } from 'vue'
  import { useRoute, useRouter } from 'vue-router'

  const router = useRouter()
  const route = useRoute()
  const loginUserStore = useLoginUserStore()
  const chatDraftStore = useChatDraftStore()
  const userCardStore = useUserCardStore()
  const usersStore = useUsersStore()
  const { contactGroups } = storeToRefs(usersStore)

  // 当前正在聊天的联系人
  const activeChatUid = computed(() => route.params.uid as string | undefined)
  const showAddGroupDialog = ref(false)

  // 切空间期间锁住列表交互：新数据到达前旧空间联系人还留在屏上，不能让人点进去
  const spaceSwitching = ref(false)
  // 是否切到骨架屏：只有这次重拉确实慢才会为 true（见 watcher 里的延迟门控）
  const showSpaceSkeleton = ref(false)
  const toast = useToast()
  const collapsedGroups = ref<Record<string, boolean>>({})

  const toggleGroupCollapse = (type: string) => {
    collapsedGroups.value[type] = !collapsedGroups.value[type]
  }

  // 联系人加载由 usersStore 在首次进入/切空间时自行触发，这里只负责过渡动画

  // 骨架屏延迟门控：接口常在 1~2 帧内返回，一上来就切骨架等于把"空列一闪"
  // 换成"骨架一闪"——换哪种中间态都一样难看。只有确实要等超过这个时长，
  // 才认为用户会察觉停顿，此时再由骨架屏接手
  const SKELETON_DELAY_MS = 150
  let skeletonTimer: ReturnType<typeof setTimeout> | null = null
  const cancelSkeletonTimer = () => {
    if (skeletonTimer) {
      clearTimeout(skeletonTimer)
      skeletonTimer = null
    }
  }

  onUnmounted(() => {
    cancelSkeletonTimer()
  })

  // 切换空间：列表数据由 store 重拉，视图只锁交互并按延迟展示骨架屏
  watch(
    () => loginUserStore.activeSpaceUid,
    (spaceUid, previous) => {
      if (!spaceUid || spaceUid === previous) return
      // 旧空间联系人先原地留在屏上（只锁交互、不换内容），等新数据到达一次性换掉。
      // 中途不渲染任何中间态：锚点稳定，观感上就是"列表直接换了一批人"
      spaceSwitching.value = true
      cancelSkeletonTimer()
      skeletonTimer = setTimeout(() => {
        skeletonTimer = null
        // 拉取偏慢：这时才收走旧空间联系人，由骨架屏顶住剩下的等待
        usersStore.clear()
        showSpaceSkeleton.value = true
      }, SKELETON_DELAY_MS)
    }
  )

  // store 加载完成（成功或失败）→ 收尾骨架屏并解锁
  watch(
    () => usersStore.loading,
    (loading) => {
      if (loading) return
      cancelSkeletonTimer()
      showSpaceSkeleton.value = false
      spaceSwitching.value = false
    }
  )

  // 进入聊天时清除该联系人或群组的未读数
  watch(
    () => route.params.uid,
    (uid) => {
      if (uid) usersStore.clearUnread(uid as string)
    }
  )

  // 会话被移除（好友删除/被移出群）或切空间后，当前聊天若已失效则回首页
  watch(
    () => loginUserStore.sessionUids,
    (uids) => {
      const uid = activeChatUid.value
      if (!uid || !uids) return
      if (!uids.has(uid)) router.push({ path: '/', replace: true })
    }
  )

  /**
   * 选择联系人时的动作
   * @param user
   */
  const handleContactClick = (user: ContactEntry) => {
    //跳转到聊天页面
    router.push({
      path: `/chat/${user.type}/${user.uid}`,
    })
  }

  /**
   * 点击联系人头像：好友 → 弹出只读名片；群组 → 不拦截，继续冒泡进入群聊
   */
  const handleAvatarClick = (user: ContactEntry, event: MouseEvent) => {
    if (user.type !== UserEnum.USER) return
    event.stopPropagation()
    userCardStore.open(user, 'contact')
  }

  /**
   * 添加群组
   */
  const handleAddGroup = async (name: string) => {
    try {
      await groupService.addGroup(name)
      await usersStore.refreshContacts()
      showAddGroupDialog.value = false
    } catch (error: any) {
      toast.error(error.message || '添加群组失败')
    }
  }

  const selectContacts = useContactSelectDialog()

  /** 添加好友：先选联系人，再把选中用户加为好友 */
  const handleAddFriend = async () => {
    const users = await selectContacts({ mode: 'addFriend' })
    if (!users?.length) return
    try {
      const uids = users.map((u) => u.uid)
      await userService.addFriends(uids)
      await usersStore.refreshContacts()
    } catch (error: any) {
      toast.error(error.message || '添加好友失败')
    }
  }

  const dialog = useComDialog()

  const handleDeleteContact = (user: ContactEntry) => {
    dialog.showYesNo({
      title: '删除联系人',
      text: `确定要删除联系人"${user.nickname}"吗？（聊天记录仍会保留。）`,
      onConfirm: async () => {
        try {
          await userService.removeFriend(user.uid)
          await usersStore.refreshContacts()
          // 如果正在与该联系人聊天，关闭右侧聊天界面
          if (activeChatUid.value === user.uid) {
            router.push('/')
          }
          toast.success('联系人已删除')
        } catch (error: any) {
          toast.error(error.message || '删除联系人失败')
        }
      },
    })
  }

  const getGroupIcon = (type: string) => {
    switch (type) {
      case 'favorite':
        return 'mdi-star'
      case 'group':
        return 'mdi-account-group'
      case 'friend':
        return 'mdi-account'
      default:
        return 'mdi-folder'
    }
  }
</script>

<style lang="less" scoped>
  @import '@styles/variables.less';

  // 切空间期间锁住交互：此时旧空间联系人还留在屏上（内容不动才不闪），
  // 但点进去会带着新空间的 X-Space-Uid 去请求旧空间的联系人，所以不许点。
  // 纯交互层——没有任何视觉变化
  .side-list--locked {
    pointer-events: none;
  }

  // ===== 切空间骨架屏 =====
  // 与 .side-subheader / .side-item 同构（缩进、行高、头像尺寸一致，见 @styles/sidebar.less），
  // 让切换期间列表的"形状"保持不变，只把内容换掉，观感上就不是"空了一列"
  .side-skeleton__header {
    height: 12px;
    width: 56px;
    margin: 8px 8px 6px;
    border-radius: 6px;
  }

  .side-skeleton__group:first-child .side-skeleton__header {
    margin-top: 0;
  }

  .side-skeleton__row {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 6px 10px;
    max-height: 40px;
  }

  .side-skeleton__avatar {
    flex-shrink: 0;
    width: 32px;
    height: 32px;
    border-radius: 50%;
  }

  .side-skeleton__name {
    width: 62%;
    height: 12px;
    border-radius: 6px;
  }

  // 宽度错落，避免整列看着像同一块复制出来的
  .side-skeleton__row:nth-child(odd) .side-skeleton__name {
    width: 46%;
  }

  .side-skeleton__header,
  .side-skeleton__avatar,
  .side-skeleton__name {
    // on-surface 在鲜艳模式下已被整树翻转，此处无需另写覆盖
    background: rgba(var(--v-theme-on-surface), 0.1);
    animation: skeleton-pulse 1.2s ease-in-out infinite;
  }

  @keyframes skeleton-pulse {
    0%,
    100% {
      opacity: 0.55;
    }
    50% {
      opacity: 1;
    }
  }

  .contact-emoji-status {
    font-size: 14px;
    line-height: 1.25;
    cursor: default;
    flex-shrink: 0;
    margin-left: 4px;
    vertical-align: baseline;
  }

  .contact-text-icon {
    margin-left: 4px;
    vertical-align: baseline;
  }

  .mention-reminder {
    margin-left: 4px;
    font-size: 12px;
    color: #f3543e;
    flex-shrink: 0;
  }

  .draft-indicator {
    flex-shrink: 0;
    color: rgba(var(--v-theme-on-surface), 0.55);
  }

  .announcement-reminder {
    margin-left: 4px;
    font-size: 12px;
    color: #f3543e;
    flex-shrink: 0;
  }

  .checkin-reminder {
    margin-left: 4px;
    font-size: 12px;
    color: #f3543e;
    flex-shrink: 0;
  }

  .badge-pop-enter-active {
    animation: pop-in 0.35s cubic-bezier(0.34, 1.56, 0.64, 1);
  }

  .badge-pop-leave-active {
    animation: pop-out 0.2s ease-in;
  }

  @keyframes pop-in {
    0% {
      transform: scale(0);
      opacity: 0;
    }
    100% {
      transform: scale(1);
      opacity: 1;
    }
  }

  @keyframes pop-out {
    0% {
      transform: scale(1);
      opacity: 1;
    }
    100% {
      transform: scale(0);
      opacity: 0;
    }
  }
  .contact-menu-trigger {
    opacity: 0;
    transition: opacity 0.15s;
  }

  .side-item:hover .contact-menu-trigger,
  .side-item--active .contact-menu-trigger {
    opacity: 1;
  }

  .contact-menu-delete-item {
    margin: 0 4px;
    border-radius: 8px;
    cursor: pointer;
    user-select: none;
  }

  .contact-menu-delete-item:hover {
    background-color: rgba(var(--v-theme-error), 0.08);
  }
</style>
