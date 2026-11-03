<template>
  <Dialog v-model="visible" :title="dialogTitle" :max-width="640" persistent>
    <v-tabs v-model="activeTab" color="primary" class="px-4">
      <v-tab value="basic">基本信息</v-tab>
      <v-tab value="members">成员一览</v-tab>
    </v-tabs>
    <v-divider />

    <v-window
      v-model="activeTab"
      class="space-manage-window"
      :class="{ 'space-manage-window--fixed': activeTab === 'members' }"
    >
      <v-window-item value="basic" class="space-manage-tab">
        <div class="space-manage-tab__scroll">
          <space-basic-panel
            :space="resolvedSpace"
            :show-quota="isSystemMode"
            @updated="handleUpdated"
          />
        </div>
      </v-window-item>

      <v-window-item value="members" class="space-manage-tab">
        <space-member-panel :space-uid="resolvedSpace?.spaceUid ?? ''" :mode="mode" />
      </v-window-item>
    </v-window>
  </Dialog>
</template>

<script setup lang="ts">
  import Dialog from '@/components/Dialog.vue'
  import { useToast } from '@/composables/useToast'
  import systemSpaceService from '@/services/systemSpaceService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import type { SpaceEditableInfo } from '@/types/space'
  import type BizError from '@/utils/bizErrorUtil'
  import SpaceBasicPanel from '@/views/space/SpaceSettingDialog/SpaceBasicPanel.vue'
  import SpaceMemberPanel from '@/views/space/SpaceSettingDialog/SpaceMemberPanel.vue'
  import { computed, ref, watch } from 'vue'

  /**
   * 空间设置弹窗：后台「空间管理」与前台「空间设置」共用。
   *
   * - system：全局 admin，可改配额、可走全局用户搜索加成员；
   * - space：当前空间的管理员/拥有者，只暴露名称/图标/描述与成员维护，配额等平台字段不出现。
   *
   * 前台模式不传 space：弹窗自己从登录态取当前空间，保存后自行回写并持久化，
   * 调用方只需 v-model。打开时按 spaceUid 从后台拉取完整空间信息
   * （基本信息 + 配额 + 用量），本地已有数据先渲染，详情返回后就地覆盖。
   */
  interface Props {
    space?: SpaceEditableInfo | null
    modelValue: boolean
    mode?: 'system' | 'space'
  }

  const props = withDefaults(defineProps<Props>(), { mode: 'system' })

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
  }>()

  const loginUserStore = useLoginUserStore()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  const isSystemMode = computed(() => props.mode === 'system')
  const dialogTitle = computed(() => (isSystemMode.value ? '编辑空间' : '空间设置'))
  const toast = useToast()

  // 弹窗的目标空间：后台取传入的空间，前台取当前激活空间
  const targetSpaceUid = computed(
    () => props.space?.spaceUid ?? loginUserStore.activeSpaceUid ?? ''
  )

  // 本地已有数据（后台列表行 / 登录态），用于详情返回前先渲染
  const localSpace = computed<SpaceEditableInfo | null>(() => {
    if (props.space && props.space.spaceUid === targetSpaceUid.value) return props.space
    const spaces = loginUserStore.user?.spaces ?? []
    return spaces.find((space) => space.spaceUid === targetSpaceUid.value) ?? null
  })

  // 详情兜底：本地完全没有该空间时才用到
  const detailSpace = ref<SpaceEditableInfo | null>(null)

  const resolvedSpace = computed<SpaceEditableInfo | null>(() => {
    if (localSpace.value) return localSpace.value
    return detailSpace.value?.spaceUid === targetSpaceUid.value ? detailSpace.value : null
  })

  /** 打开弹窗时从后台拉一次完整空间信息（基本信息 + 配额 + 用量） */
  const loadSpaceDetail = async () => {
    const spaceUid = targetSpaceUid.value
    if (!spaceUid) {
      detailSpace.value = null
      return
    }
    try {
      const detail = await systemSpaceService.getSpaceDetail(spaceUid)
      const local = localSpace.value
      if (local) {
        // 后台列表行 / 登录态就地刷新，保持列表与弹窗一致
        Object.assign(local, detail)
        detailSpace.value = null
      } else {
        detailSpace.value = detail
      }
    } catch (err) {
      // 拉取失败时保留本地已有信息，不阻塞查看/编辑
      toast.error((err as BizError).message)
    }
  }

  /**
   * 基本信息保存后同步登录态并持久化。后台模式由「空间管理」列表自己维护，
   * 不需要回写登录态，故直接忽略。
   */
  const handleUpdated = (
    patch: Partial<Pick<SpaceEditableInfo, 'name' | 'avatar' | 'description'>>
  ) => {
    if (isSystemMode.value) return
    const spaceUid = resolvedSpace.value?.spaceUid
    if (spaceUid) loginUserStore.updateSpace(spaceUid, patch)
  }

  const activeTab = ref<'basic' | 'members'>('basic')

  watch(
    [visible, targetSpaceUid],
    ([currentVisible, spaceUid], previous) => {
      if (!currentVisible) return
      // 只有「打开」时才重置页签，切换空间保持当前页签
      if (!previous?.[0]) activeTab.value = 'basic'
      if (spaceUid) void loadSpaceDetail()
    },
    { immediate: true }
  )
</script>

<style scoped>
  /* 基本信息随内容撑高，最多到 68vh，超出才滚动；不固定高度就不出现多余滚动条 */
  .space-manage-window {
    max-height: 68vh;
    overflow-y: auto;
  }

  /* 成员一览需要确定高度，成员列表才能在内部独立滚动 */
  .space-manage-window--fixed {
    height: 60vh;
    overflow: hidden;
  }

  .space-manage-tab {
    padding: 20px;
  }

  .space-manage-window--fixed .space-manage-tab {
    display: flex;
    flex-direction: column;
    height: 100%;
    overflow: hidden;
  }

  .space-manage-tab__scroll {
    min-height: 0;
  }
</style>
