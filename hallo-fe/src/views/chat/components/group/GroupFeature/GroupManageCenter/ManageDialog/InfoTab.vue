<template>
  <!-- ===== 信息 tab：群头像 + 群名称 + Webhook ===== -->
  <v-card-text class="manage-tab__fixed pt-4 pb-2">
    <div class="d-flex flex-column ga-4">
      <div class="info-card d-flex align-center ga-3">
        <div
          class="group-avatar-wrap"
          :class="{ 'group-avatar-wrap--clickable': canEditInfo }"
          @click="canEditInfo && (showAvatarPicker = true)"
        >
          <v-avatar
            size="65"
            :color="toolService.getAvatarColor(groupUid)"
            :text="(groupName || '').substring(0, 1)"
            :image="resolveAvatarUrl(groupAvatar)"
          />
          <v-icon
            v-if="canEditInfo"
            icon="mdi-camera"
            size="20"
            color="white"
            class="avatar-camera"
          />
        </div>
        <v-text-field
          v-if="canEditInfo"
          v-model="nameDraft"
          variant="outlined"
          density="compact"
          hide-details
          class="flex-grow-1 group-name-field"
          :readonly="!editingName"
          @keyup.enter="editingName && saveName()"
          @keyup.esc="cancelEditName"
        >
          <template v-slot:append-inner>
            <v-btn
              :icon="editingName ? 'mdi-check' : 'mdi-pencil'"
              color="primary"
              variant="text"
              size="x-small"
              class="edit-icon-btn"
              :title="editingName ? '保存' : '编辑'"
              :loading="saving"
              @click="editingName ? saveName() : startEditName()"
            />
          </template>
        </v-text-field>
        <span v-else class="group-name-text">{{ groupName }}</span>
      </div>
      <div v-if="isOwner" class="info-card d-flex flex-column ga-2">
        <div class="info-label">Webhook 调用地址：</div>
        <WebhookTokenField :group-uid="groupUid" :visible="visible" />
      </div>
    </div>
  </v-card-text>

  <!-- 群头像选择 -->
  <AvatarPickerDialog
    v-model="showAvatarPicker"
    :current-avatar="groupAvatar"
    @select="handleAvatarSelect"
  />
</template>

<script lang="ts" setup>
  import AvatarPickerDialog from '@/components/AvatarPickerDialog.vue'
  import { useToast } from '@/composables/useToast'
  import { GroupRoleEnum } from '@/enums/userEnum'
  import fileService from '@/services/fileService'
  import groupService from '@/services/groupService'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import toolService from '@/utils/toolUtil'
  import WebhookTokenField from './InfoTab/WebhookTokenField.vue'
  import { computed, ref, watch } from 'vue'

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

  // ---------- 群名称编辑 ----------
  const nameDraft = ref(props.groupName)
  const saving = ref(false)
  const editingName = ref(false)

  // 每次打开对话框：草稿重置为当前群名、退出编辑态
  watch(
    () => props.visible,
    (val) => {
      if (val) {
        nameDraft.value = props.groupName
        editingName.value = false
        saving.value = false
      }
    }
  )

  // 远端群名变更时（非编辑态）同步草稿
  watch(
    () => props.groupName,
    (name) => {
      if (!editingName.value) {
        nameDraft.value = name
      }
    }
  )

  const canSaveName = computed(
    () => !!nameDraft.value.trim() && nameDraft.value.trim() !== props.groupName
  )

  const startEditName = () => {
    nameDraft.value = props.groupName
    editingName.value = true
  }

  const cancelEditName = () => {
    nameDraft.value = props.groupName
    editingName.value = false
  }

  // 保存群名称
  const saveName = async () => {
    if (!canSaveName.value) {
      editingName.value = false
      return
    }
    saving.value = true
    try {
      const name = nameDraft.value.trim()
      await groupService.updateGroup(props.groupUid, { name })
      toast.success('群名称保存成功')
      emit('group-updated', { name, avatar: props.groupAvatar })
      editingName.value = false
    } catch (error: any) {
      toast.error(error?.message || '群名称保存失败')
    } finally {
      saving.value = false
    }
  }

  // ---------- 头像选择（确认后即时保存）----------
  const showAvatarPicker = ref(false)

  const handleAvatarSelect = async (selection: string | File) => {
    try {
      let avatar: string
      if (selection instanceof File) {
        const result = await fileService.upload(selection)
        avatar = result.url
      } else {
        avatar = selection
      }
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

  .edit-icon-btn {
    min-width: 0;
    width: 24px;
    height: 24px;
    padding: 0;
    margin: -1px;
    border-radius: 4px;
  }

  :deep(.group-name-field input) {
    font-size: 14px;
  }

  .group-name-text {
    height: 40px;
    display: inline-flex;
    align-items: center;
    font-size: 14px;
  }

  .group-avatar-wrap {
    position: relative;
    display: inline-flex;
  }

  .group-avatar-wrap--clickable {
    cursor: pointer;
  }

  .avatar-camera {
    position: absolute;
    bottom: 2px;
    right: 2px;
    background: rgba(0, 0, 0, 0.45);
    border-radius: 50%;
    padding: 3px;
  }
</style>
