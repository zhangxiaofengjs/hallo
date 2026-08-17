<template>
  <v-dialog v-model="visible" max-width="500" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title :ref="setTitleRef" class="font-weight-bold d-flex align-center" style="cursor: move; user-select: none;">
        <span>群公告</span>
        <v-spacer />
        <v-chip v-if="item?.pinned === 1" size="small" color="primary" variant="tonal">
          <v-icon start icon="mdi-pin" size="14" />
          置顶
        </v-chip>
        <div v-if="item?.editable === 1" class="d-flex ga-1">
          <v-tooltip :key="'pin-detail-' + item?.id + '-' + item?.pinned" :text="item?.pinned === 1 ? '取消置顶' : '置顶'" color="primary">
            <template #activator="{ props }">
              <v-btn v-bind="props" icon="mdi-pin" size="small" variant="text" density="compact" class="icon-hover-primary" @click="handleTogglePin" />
            </template>
          </v-tooltip>
          <v-tooltip text="编辑" color="primary">
            <template #activator="{ props }">
              <v-btn v-bind="props" icon="mdi-pencil" size="small" variant="text" density="compact" class="icon-hover-primary" @click="startEdit" />
            </template>
          </v-tooltip>
          <v-tooltip text="删除" color="primary">
            <template #activator="{ props }">
              <v-btn v-bind="props" icon="mdi-delete" size="small" variant="text" density="compact" class="icon-hover-primary" @click="handleDelete" />
            </template>
          </v-tooltip>
        </div>
      </v-card-title>
      <v-divider />
      <v-card-text class="pt-4 pb-2">
        <div v-if="item" class="d-flex align-start">
          <v-avatar
            :color="toolService.getAvatarColor(item.createdUserUid)"
            :text="item.createdUserNickname?.substring(0, 1) || '?'"
            :image="item.createdUserAvatar"
            size="38"
            class="text-subtitle-2 mr-3"
          />
          <div class="flex-grow-1" style="min-width: 0;">
            <div class="font-weight-bold" style="font-size: 15px">{{ item.createdUserNickname }}</div>
            <div class="text-body-2 text-medium-emphasis d-flex align-center ga-2 mt-1">
              {{ formatDate(item.updatedTime, 'yyyy-MM-dd HH:mm') }}
              <v-chip
                v-if="item.edited === 1"
                size="small"
                color="#f9a825"
                variant="tonal"
              >
                已编辑
              </v-chip>
            </div>
            <div v-if="isEditing" class="mt-3">
              <v-textarea
                ref="editTextareaRef"
                v-model="editContent"
                variant="outlined"
                placeholder="请输入公告内容..."
                hide-details
                rows="6"
              />
              <div class="d-flex justify-end mt-3 ga-2">
                <v-btn color="grey" variant="flat" size="small" @click="cancelEdit">取消</v-btn>
                <v-btn color="primary" variant="flat" size="small" @click="saveEdit">保存</v-btn>
              </div>
            </div>
            <div v-else class="announcement-content detail-content mt-1" v-html="toolService.linkifyContent(item.content)" />
          </div>
        </div>
        <div v-else class="text-center text-medium-emphasis py-4">
          公告不存在或已被删除
        </div>
      </v-card-text>
      <v-divider />
      <v-card-actions>
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="handleClose">
          关闭
        </v-btn>
      </v-card-actions>
    </v-card>

  </v-dialog>
</template>

<script lang="ts" setup>
import { ref, watch, nextTick } from 'vue'
import { useDialogController } from '@/composables/useDialogController'
import type { Announcement } from '@/types/announcement'
import toolService from '@/utils/toolUtil'
import { formatDate } from '@/utils/dateUtil'

const props = defineProps<{
  modelValue: boolean
  item: Announcement | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  update: [id: number, content: string]
  delete: [id: number]
  pin: [id: number]
}>()

const visible = ref(false)
watch(() => props.modelValue, (val) => { visible.value = val })
watch(visible, (val) => { emit('update:modelValue', val) })

// 可拖拽对话框
const dialogCardRef = ref<HTMLElement | null>(null)
const titleRef = ref<HTMLElement | null>(null)
function setDialogCardRef(el: any) { dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null }
function setTitleRef(el: any) { titleRef.value = el instanceof HTMLElement ? el : el?.$el || null }
const isEditing = ref(false)
const editContent = ref('')
const editTextareaRef = ref()

const startEdit = () => {
  if (props.item) {
    editContent.value = props.item.content
    isEditing.value = true
    nextTick(() => {
      editTextareaRef.value?.focus()
    })
  }
}

const cancelEdit = () => {
  isEditing.value = false
  editContent.value = ''
}

const saveEdit = () => {
  if (props.item && editContent.value.trim()) {
    emit('update', props.item.id, editContent.value.trim())
    isEditing.value = false
    editContent.value = ''
  }
}

const handleDelete = () => {
  if (props.item) {
    emit('delete', props.item.id)
    visible.value = false
  }
}

const handleTogglePin = () => {
  if (props.item) {
    emit('pin', props.item.id)
  }
}

const handleClose = () => {
  visible.value = false
}

useDialogController({
  dialogRef: dialogCardRef,
  dragHandleRef: titleRef,
  onClose: handleClose,
})
</script>

<style scoped>
.announcement-content {
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.8;
  font-size: 15px;
  color: #333;
}

.detail-content {
  max-height: 300px;
  overflow-y: auto;
}

.announcement-content :deep(.content-link) {
  color: rgb(var(--v-theme-primary));
  text-decoration: underline;
}
</style>
