<template>
  <Dialog v-model="visible" title="群公告" :max-width="500" persistent :show-close="false">
    <template #title-actions>
      <v-chip v-if="item?.pinned === 1" size="small" color="primary" variant="tonal">
        <v-icon start icon="mdi-pin" size="14" />
        置顶
      </v-chip>
      <div v-if="item?.editable === 1" class="d-flex ga-1">
        <v-tooltip
          :key="'pin-detail-' + item?.id + '-' + item?.pinned"
          :text="item?.pinned === 1 ? '取消置顶' : '置顶'"
          color="primary"
        >
          <template #activator="{ props }">
            <v-btn
              v-bind="props"
              icon="mdi-pin"
              size="small"
              variant="text"
              density="compact"
              class="icon-hover-primary"
              @click="handleTogglePin"
            />
          </template>
        </v-tooltip>
        <v-tooltip text="编辑" color="primary">
          <template #activator="{ props }">
            <v-btn
              v-bind="props"
              icon="mdi-pencil"
              size="small"
              variant="text"
              density="compact"
              class="icon-hover-primary"
              @click="startEdit"
            />
          </template>
        </v-tooltip>
        <v-tooltip text="删除" color="primary">
          <template #activator="{ props }">
            <v-btn
              v-bind="props"
              icon="mdi-delete"
              size="small"
              variant="text"
              density="compact"
              class="icon-hover-primary"
              @click="handleDelete"
            />
          </template>
        </v-tooltip>
      </div>
    </template>
    <v-card-text class="pt-4 pb-2">
      <div v-if="item" class="d-flex align-start">
        <Avatar
          :text="item.createdUserNickname"
          :avatar="item.createdUserAvatar"
          size="38"
          class="text-subtitle-2 mr-3"
        />
        <div class="flex-grow-1" style="min-width: 0">
          <div class="font-weight-bold" style="font-size: 15px">{{ item.createdUserNickname }}</div>
          <div class="text-body-2 text-medium-emphasis d-flex align-center ga-2 mt-1">
            {{ formatDate(item.updatedTime, 'yyyy-MM-dd HH:mm') }}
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
          <div
            v-else
            class="announcement-content detail-content mt-1"
            v-html="toolService.linkifyContent(item.content)"
          />
        </div>
      </div>
      <div v-else class="text-center text-medium-emphasis py-4">公告不存在或已被删除</div>
    </v-card-text>
    <template #actions>
      <v-divider />
      <v-card-actions class="pa-3">
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="handleClose">关闭</v-btn>
      </v-card-actions>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
  import Avatar from '@/components/Avatar.vue'
  import Dialog from '@/components/Dialog.vue'
  import { formatDate } from '@/utils/dateUtil'
  import toolService from '@/utils/toolUtil'
  import { useAnnouncementStore } from '@/views/chat/features/announcement/announcementStore'
  import { computed, nextTick, ref, watch } from 'vue'

  const props = defineProps<{
    modelValue: boolean
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
  }>()

  const store = useAnnouncementStore()
  const item = computed(() => store.selectedAnnouncement)

  const visible = ref(false)
  watch(
    () => props.modelValue,
    (val) => {
      visible.value = val
    },
    { immediate: true }
  )
  watch(visible, (val) => {
    emit('update:modelValue', val)
    if (!val) {
      isEditing.value = false
      editContent.value = ''
    }
  })

  const isEditing = ref(false)
  const editContent = ref('')
  const editTextareaRef = ref()

  const startEdit = () => {
    if (item.value) {
      editContent.value = item.value.content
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
    const current = item.value
    if (current && editContent.value.trim()) {
      store.update(current.id, editContent.value.trim())
      isEditing.value = false
      editContent.value = ''
    }
  }

  const handleDelete = () => {
    const current = item.value
    if (current) {
      store.remove(current.id)
      visible.value = false
    }
  }

  const handleTogglePin = () => {
    const current = item.value
    if (current) {
      store.togglePin(current.id)
    }
  }

  const handleClose = () => {
    visible.value = false
  }
</script>

<style scoped>
  .announcement-content {
    white-space: pre-wrap;
    word-break: break-word;
    line-height: 1.8;
    font-size: 15px;
    /* 主题自适应文字色：浅色=深字，黑夜=白字（原硬编码 #333 在黑夜模式不可见） */
    color: rgba(var(--v-theme-on-surface), 0.87);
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
