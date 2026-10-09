<template>
  <Dialog v-model="visible" title="群公告" :max-width="600" persistent :show-close="false">
    <template #title-actions>
      <v-btn
        color="grey"
        variant="flat"
        size="small"
        class="mr-2"
        prepend-icon="mdi-check-all"
        @click="handleReadAll"
      >
        全部已读
      </v-btn>
      <v-btn
        color="primary"
        variant="flat"
        size="small"
        prepend-icon="mdi-plus"
        @click="$emit('createClick')"
      >
        新建
      </v-btn>
    </template>
    <div
      v-if="localItems.length > 10"
      class="d-flex align-center pa-2 mx-3 mt-2 rounded"
      style="background: #fff3e0; color: #e65100; font-size: 13px"
    >
      <v-icon icon="mdi-alert-circle-outline" size="18" class="mr-1" color="#e65100" />
      <span>公告数量较多（{{ localItems.length }}条），建议及时清理不用的公告</span>
    </div>
    <v-card-text class="pt-1 pb-2 announcement-list">
      <div v-if="localItems.length === 0" class="text-center text-medium-emphasis py-4">
        暂无公告
      </div>
      <div v-for="item in localItems" :key="item.id" class="announcement-item">
        <div class="d-flex align-start">
          <Avatar
            :text="item.createdUserNickname"
            :avatar="item.createdUserAvatar"
            size="36"
            class="text-subtitle-2 mr-2"
          />
          <div class="flex-grow-1" style="min-width: 0">
            <div class="d-flex align-center ga-2" style="height: 36px">
              <span class="font-weight-bold" style="font-size: 15px">
                {{ item.createdUserNickname }}
              </span>
              <v-chip v-if="item.pinned === 1" size="small" color="primary" variant="tonal">
                <v-icon start icon="mdi-pin" size="14" />
                置顶
              </v-chip>
            </div>
            <template v-if="editingId === item.id">
              <v-textarea
                ref="editTextareaRef"
                v-model="editContent"
                variant="outlined"
                placeholder="请输入公告内容..."
                hide-details
                rows="4"
                class="mt-1"
              />
              <div class="d-flex justify-end mt-2 ga-2">
                <v-btn color="grey" variant="flat" size="small" @click="cancelEdit">取消</v-btn>
                <v-btn color="primary" variant="flat" size="small" @click="saveEdit">保存</v-btn>
              </div>
            </template>
            <template v-else>
              <div class="announcement-content" v-html="toolService.linkifyContent(item.content)" />
              <div class="d-flex align-center mt-1 ga-2">
                <span class="text-body-2 text-medium-emphasis">
                  {{ formatDate(item.updatedTime, 'yyyy-MM-dd HH:mm') }}
                </span>
                <!-- 创建者：显示已读人数 -->
                <v-chip
                  v-if="item.editable === 1"
                  size="small"
                  :color="item.readCount === item.userCount ? 'success' : 'primary'"
                  variant="tonal"
                  class="read-count-chip"
                  @click="handleReadStatus(item.id)"
                >
                  {{ item.readCount }}/{{ item.userCount }}人已读
                </v-chip>
                <!-- 非创建者：显示自己已读/未读 -->
                <template v-else>
                  <v-chip v-if="item.read === 1" size="small" color="success" variant="tonal">
                    已读
                  </v-chip>
                  <v-chip v-else size="small" color="grey" variant="tonal">未读</v-chip>
                </template>
                <v-spacer />
                <div class="d-flex ga-1">
                  <v-tooltip text="查看详情" color="primary">
                    <template #activator="{ props }">
                      <v-btn
                        v-bind="props"
                        icon="mdi-eye"
                        size="small"
                        variant="text"
                        density="compact"
                        class="icon-hover-primary"
                        @click="$emit('view', item.id)"
                      />
                    </template>
                  </v-tooltip>
                  <v-tooltip
                    v-if="item.editable !== 1 && item.read === 0"
                    text="标记已读"
                    color="primary"
                  >
                    <template #activator="{ props }">
                      <v-btn
                        v-bind="props"
                        icon="mdi-check"
                        size="small"
                        variant="text"
                        density="compact"
                        class="icon-hover-primary"
                        @click="handleMarkRead(item.id)"
                      />
                    </template>
                  </v-tooltip>
                  <template v-if="item.editable === 1">
                    <v-tooltip
                      :key="'pin-' + item.id + '-' + item.pinned"
                      :text="item.pinned === 1 ? '取消置顶' : '置顶'"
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
                          @click="handleTogglePin(item.id)"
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
                          @click="startEdit(item.id, item.content)"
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
                          @click="handleDelete(item.id)"
                        />
                      </template>
                    </v-tooltip>
                  </template>
                </div>
              </div>
            </template>
          </div>
        </div>
      </div>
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
  import { ref, watch, nextTick } from 'vue'
  import Avatar from '@/components/Avatar.vue'
  import Dialog from '@/components/Dialog.vue'
  import type { Announcement } from '@/types/announcement'
  import toolService from '@/utils/toolUtil'
  import { formatDate } from '@/utils/dateUtil'

  const props = defineProps<{
    modelValue: boolean
    items: Announcement[]
  }>()

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    close: []
    createClick: []
    update: [id: number, content: string]
    delete: [id: number]
    pin: [id: number]
    read: [id: number]
    readAll: []
    readStatus: [id: number]
    view: [id: number]
  }>()

  const visible = ref(false)
  watch(
    () => props.modelValue,
    (val) => {
      visible.value = val
    }
  )
  watch(visible, (val) => {
    emit('update:modelValue', val)
    if (!val) emit('close')
  })

  const localItems = ref<Announcement[]>([])
  watch(
    () => props.items,
    (val) => {
      localItems.value = [...val]
    },
    { immediate: true }
  )

  const handleMarkRead = (id: number) => {
    emit('read', id)
  }

  const handleReadStatus = (id: number) => {
    emit('readStatus', id)
  }

  const editingId = ref(0)
  const editContent = ref('')
  const editTextareaRef = ref()

  const startEdit = (id: number, content: string) => {
    editingId.value = id
    editContent.value = content
    nextTick(() => {
      editTextareaRef.value?.[0]?.focus()
    })
  }

  const cancelEdit = () => {
    editingId.value = 0
    editContent.value = ''
  }

  const saveEdit = () => {
    if (editContent.value.trim()) {
      emit('update', editingId.value, editContent.value.trim())
      editingId.value = 0
      editContent.value = ''
    }
  }

  const handleDelete = (id: number) => {
    emit('delete', id)
  }

  const handleTogglePin = (id: number) => {
    emit('pin', id)
  }

  const handleReadAll = () => {
    emit('readAll')
  }

  const handleClose = () => {
    visible.value = false
  }
</script>

<style scoped>
  .announcement-item {
    padding: 8px 0;
    border-bottom: 1px solid #f0f0f0;
  }

  .announcement-item:last-child {
    border-bottom: none;
  }

  .announcement-content {
    white-space: pre-wrap;
    word-break: break-word;
    line-height: 1.6;
    font-size: 15px;
    /* 主题自适应文字色：浅色=深字，黑夜=白字（原硬编码 #333 在黑夜模式不可见） */
    color: rgba(var(--v-theme-on-surface), 0.87);
    display: -webkit-box;
    -webkit-line-clamp: 3;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }

  .announcement-content :deep(.content-link) {
    color: rgb(var(--v-theme-primary));
    text-decoration: underline;
  }

  .read-count-chip {
    cursor: pointer;
    transition: opacity 0.15s;
  }

  .read-count-chip:hover {
    opacity: 0.75;
  }

  .announcement-list {
    max-height: 480px;
    overflow-y: auto;
  }
</style>
