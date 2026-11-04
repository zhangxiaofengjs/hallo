<template>
  <div>
    <div class="d-flex align-center ga-3 mb-3">
      <EditableAvatar
        :avatar="props.space?.avatar ?? ''"
        :text="props.space?.name ?? ''"
        :size="64"
        owner-type="SPACE"
        :owner-uid="props.space?.spaceUid"
        @select="handleAvatarSelect"
      />
      <div class="space-name-field flex-grow-1">
        <EditableTextField
          :model-value="props.space?.name ?? ''"
          placeholder="请输入空间名称"
          required
          :on-save="saveName"
        />
        <div v-if="props.space?.spaceUid" class="text-caption text-medium-emphasis mt-1">
          ID：{{ props.space?.spaceUid }}
        </div>
      </div>
    </div>
    <label>描述</label>
    <EditableTextArea
      :model-value="props.space?.description ?? ''"
      placeholder="请输入空间描述"
      :rows="6"
      class="mb-3"
      :on-save="saveDesc"
    />

    <!-- 邀请码：前后台空间管理员/拥有者都可生成 -->
    <label>空间邀请码</label>
    <v-text-field
      :model-value="props.space?.inviteCode ?? ''"
      placeholder="尚未生成"
      prepend-inner-icon="mdi-ticket-confirmation-outline"
      variant="outlined"
      density="compact"
      readonly
      hide-details
      class="invite-code-field mb-1"
    >
      <template #append-inner>
        <div class="invite-code-actions">
          <v-icon
            v-if="props.space?.inviteCode"
            class="invite-code-action"
            icon="mdi-content-copy"
            size="18"
            title="复制邀请码"
            @click="copyInviteCode"
          />
          <v-progress-circular
            v-if="generatingInvite"
            indeterminate
            size="16"
            width="2"
            color="primary"
          />
          <v-icon
            v-else
            class="invite-code-action"
            icon="mdi-autorenew"
            size="18"
            :title="props.space?.inviteCode ? '重新生成邀请码' : '生成邀请码'"
            @click="generateInvite"
          />
        </div>
      </template>
    </v-text-field>
    <div class="text-caption text-medium-emphasis mb-3">
      <template v-if="inviteExpiresText">有效期至 {{ inviteExpiresText }}</template>
      <template v-else>生成后，注册时填写邀请码即可自动加入本空间</template>
    </div>

    <!-- 配额是平台级字段，只有后台模式展示 -->
    <template v-if="props.showQuota">
      <label>分配空间</label>
      <EditableFileSizeField
        :model-value="props.space?.quotaBytes ?? null"
        required
        class="mb-3"
        :on-save="saveQuota"
      />
    </template>
    <!-- 用量随基本信息一并返回，由定时任务回填，非实时 -->
    <div v-if="usage" class="mb-3">
      <div class="d-flex align-center mb-1">
        <label class="mb-0">空间使用</label>
        <v-spacer />
        <span class="text-caption text-medium-emphasis">{{ usageText }}</span>
        <v-chip v-if="usage.quotaWarning" color="error" size="x-small" class="ml-2">
          用量告警
        </v-chip>
      </div>
      <v-progress-linear
        :model-value="Math.min(usage.usagePercent ?? 0, 100)"
        :color="usage.quotaWarning ? 'error' : 'primary'"
        height="8"
        rounded
      />
    </div>
  </div>
</template>

<script setup lang="ts">
  import EditableAvatar from '@/components/EditableAvatar.vue'
  import EditableFileSizeField from '@/components/EditableFileSizeField.vue'
  import EditableTextArea from '@/components/EditableTextArea.vue'
  import EditableTextField from '@/components/EditableTextField.vue'
  import { useToast } from '@/composables/useToast'
  import systemSpaceService from '@/services/systemSpaceService'
  import type { SpaceEditableInfo } from '@/types/space'
  import type BizError from '@/utils/bizErrorUtil'
  import { writeClipboardText } from '@/utils/copyUtil'
  import { formatDate } from '@/utils/dateUtil'
  import { formatFileSize } from '@/utils/fileUtil'
  import { computed, ref } from 'vue'

  interface Props {
    space?: SpaceEditableInfo | null
    /** 是否展示「分配空间」字段（仅后台模式） */
    showQuota?: boolean
  }

  const props = withDefaults(defineProps<Props>(), { showQuota: true })

  const emit = defineEmits<{
    updated: [patch: Partial<Pick<SpaceEditableInfo, 'name' | 'avatar' | 'description'>>]
  }>()

  const spaceUid = computed(() => props.space?.spaceUid ?? '')
  const toast = useToast()
  const generatingInvite = ref(false)

  const inviteExpiresText = computed(() =>
    props.space?.inviteExpiresTime
      ? formatDate(props.space.inviteExpiresTime, 'yyyy-MM-dd HH:mm')
      : ''
  )

  // 用量已随基本信息一并返回；配额被编辑后就地重算百分比，避免额外请求
  const usage = computed(() => {
    const space = props.space
    if (!space || space.usedBytes == null) return null
    const quotaBytes =
      space.effectiveQuotaBytes ??
      (space.quotaBytes != null && space.quotaBytes > 0 ? space.quotaBytes : null)
    const usagePercent =
      quotaBytes && quotaBytes > 0
        ? Math.round((space.usedBytes * 100) / quotaBytes)
        : (space.usagePercent ?? null)
    return {
      usedBytes: space.usedBytes,
      quotaBytes,
      usagePercent,
      quotaWarning: space.quotaWarning ?? false,
    }
  })

  const usageText = computed(() => {
    const current = usage.value
    if (!current) return ''
    const quota = current.quotaBytes ? ` / ${formatFileSize(current.quotaBytes)}` : ''
    const percent = current.usagePercent == null ? '-' : `${current.usagePercent}%`
    return `${formatFileSize(current.usedBytes)}${quota}（${percent}）`
  })

  // 保存成功后回写到空间对象，作为各字段的回显来源；同时通知上层同步登录态
  const patchSpace = (patch: Partial<SpaceEditableInfo>) => {
    if (props.space) Object.assign(props.space, patch)
  }

  // ---- 编辑态：逐字段直存 ----
  const saveName = async (value: string) => {
    try {
      const name = value.trim()
      await systemSpaceService.updateSpace({ spaceUid: spaceUid.value, name })
      patchSpace({ name })
      emit('updated', { name })
      toast.success('空间名称已保存')
    } catch (err) {
      toast.error((err as BizError).message)
      throw err
    }
  }

  const saveDesc = async (value: string) => {
    try {
      // 传空串表示清空描述：axios 会丢掉 undefined 字段，后端就收不到「清空」的意图
      const description = value?.trim() ?? ''
      await systemSpaceService.updateSpace({
        spaceUid: spaceUid.value,
        description,
      })
      patchSpace({ description })
      emit('updated', { description })
      toast.success('描述已保存')
    } catch (err) {
      toast.error((err as BizError).message)
      throw err
    }
  }

  const saveQuota = async (quotaBytes: number | null) => {
    try {
      await systemSpaceService.updateSpace({ spaceUid: spaceUid.value, quotaBytes })
      // 清空配额时保留上次的生效配额（全局默认值），避免百分比失去分母
      const patch: Partial<SpaceEditableInfo> = { quotaBytes }
      if (quotaBytes != null) patch.effectiveQuotaBytes = quotaBytes
      patchSpace(patch)
      toast.success('分配空间已保存')
    } catch (err) {
      toast.error((err as BizError).message)
      throw err
    }
  }

  const generateInvite = async () => {
    if (!spaceUid.value) return
    generatingInvite.value = true
    try {
      const detail = await systemSpaceService.generateInviteCode(spaceUid.value)
      patchSpace({
        inviteCode: detail.inviteCode,
        inviteExpiresTime: detail.inviteExpiresTime,
      })
      toast.success('空间邀请码已生成')
    } catch (err) {
      toast.error((err as BizError).message)
    } finally {
      generatingInvite.value = false
    }
  }

  const copyInviteCode = async () => {
    const code = props.space?.inviteCode
    if (!code) return
    const copied = await writeClipboardText(code)
    if (copied) {
      toast.success('邀请码已复制')
    } else {
      toast.error('复制失败，请手动复制')
    }
  }

  const handleAvatarSelect = (selection: string) => {
    patchSpace({ avatar: selection })
    systemSpaceService
      .updateSpace({ spaceUid: spaceUid.value, avatar: selection })
      .then(() => {
        emit('updated', { avatar: selection })
        toast.success('图标已保存')
      })
      .catch((err: BizError) => toast.error(err.message))
  }
</script>

<style scoped>
  .space-name-field {
    min-width: 0;
  }

  .invite-code-field :deep(input) {
    font-size: 14px;
  }

  .invite-code-actions {
    display: flex;
    align-items: center;
    gap: 6px;
  }

  .invite-code-action {
    cursor: pointer;
    opacity: 0.55;
    transition: opacity 0.2s;

    &:hover {
      opacity: 1;
    }
  }
</style>
