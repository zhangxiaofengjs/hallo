<template>
  <!-- ===== 信息 tab：群头像 + 群名称 + Webhook ===== -->
  <v-card-text class="manage-tab__fixed pt-4 pb-2">
    <div class="d-flex flex-column ga-4">
      <div class="info-card d-flex align-center ga-3">
        <EditableAvatar
          :avatar="groupAvatar"
          :text="groupName"
          :size="64"
          :disabled="!canEditInfo"
          owner-type="GROUP"
          :owner-uid="groupUid"
          @select="handleAvatarSelect"
        />
        <EditableTextField
          :model-value="props.groupName"
          required
          :disabled="!canEditInfo"
          :on-save="saveName"
          class="flex-grow-1 group-name-field"
        />
      </div>
      <div v-if="isOwner" class="info-card d-flex flex-column ga-2">
        <div class="info-label">Webhook 调用地址：</div>
        <WebhookTokenField :group-uid="groupUid" :visible="visible" />
      </div>
    </div>
  </v-card-text>
</template>

<script lang="ts" setup>
  import EditableAvatar from '@/components/EditableAvatar.vue'
  import EditableTextField from '@/components/EditableTextField.vue'
  import { useToast } from '@/composables/useToast'
  import { GroupRoleEnum } from '@/enums/userEnum'
  import groupService from '@/services/groupService'
  import { computed } from 'vue'
  import WebhookTokenField from './InfoTab/WebhookTokenField.vue'

  const props = defineProps<{
    /** 对话框可见性：打开时重置改名草稿、退出编辑态 */
    visible: boolean
    groupUid: string
    groupName: string
    groupAvatar?: string
    /** 当前登录用户在群内的角色 */
    myRole?: GroupRoleEnum
  }>()

  const emit = defineEmits<{
    /** 群信息（名称/头像）变更 */
    'group-updated': [info: { name: string; avatar?: string }]
  }>()

  const toast = useToast()

  const canEditInfo = computed(
    () => props.myRole === GroupRoleEnum.OWNER || props.myRole === GroupRoleEnum.ADMIN
  )
  const isOwner = computed(() => props.myRole === GroupRoleEnum.OWNER)

  // 保存群名称（组件空值/未改动时不会调到这里；抛错时组件保持编辑态）
  const saveName = async (name: string) => {
    try {
      await groupService.updateGroup(props.groupUid, { name })
      toast.success('群名称保存成功')
      emit('group-updated', { name, avatar: props.groupAvatar })
    } catch (error: any) {
      toast.error(error?.message || '群名称保存失败')
      throw error
    }
  }

  // ---------- 头像选择（组件内已上传，确认后即时保存）----------
  const handleAvatarSelect = async (avatar: string) => {
    try {
      if (avatar === props.groupAvatar) return
      await groupService.updateGroup(props.groupUid, { avatar })
      toast.success('群头像保存成功')
      emit('group-updated', { name: props.groupName, avatar })
    } catch (error: any) {
      toast.error(error?.message || '群头像保存失败')
    }
  }
</script>

<style scoped>
  .manage-tab__fixed {
    flex: none !important;
  }

  .info-card {
    border: 1px solid rgba(0, 0, 0, 0.12);
    border-radius: 12px;
    padding: 10px 16px;
  }

  :deep(.group-name-field input) {
    font-size: 14px;
  }
</style>
