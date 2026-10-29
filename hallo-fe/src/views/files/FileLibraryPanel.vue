<template>
  <div class="file-library h-100 d-flex flex-column">
    <!-- ===== 顶部：面包屑 + 操作（窄面板分两行：导航一行、搜索一行） ===== -->
    <div class="fl-header">
      <div class="fl-crumbs">
        <template v-if="trashMode">
          <v-icon icon="mdi-delete-outline" size="15" class="fl-crumbs__icon" />
          <span class="fl-crumb fl-crumb--current">回收站</span>
        </template>
        <template v-else>
          <button
            type="button"
            class="fl-crumb"
            :class="{ 'fl-crumb--current': !crumbs.length }"
            @click="goRoot"
          >
            全部文件
          </button>
          <template v-for="(crumb, index) in crumbs" :key="crumb.uid">
            <v-icon icon="mdi-chevron-right" size="13" class="fl-crumbs__sep" />
            <button
              type="button"
              class="fl-crumb"
              :class="{ 'fl-crumb--current': index === crumbs.length - 1 }"
              :title="crumb.name"
              @click="goCrumb(index)"
            >
              {{ crumb.name }}
            </button>
          </template>
        </template>
      </div>

      <div class="fl-actions">
        <v-btn
          v-if="!trashMode"
          icon="mdi-folder-plus"
          variant="text"
          size="small"
          density="comfortable"
          title="新建文件夹"
          @click="openCreateFolder"
        />
        <v-btn
          v-if="!trashMode"
          icon="mdi-upload"
          variant="text"
          size="small"
          density="comfortable"
          color="primary"
          title="上传文件"
          @click="pickFile"
        />
        <v-btn
          :icon="trashMode ? 'mdi-arrow-left' : 'mdi-delete-outline'"
          variant="text"
          size="small"
          density="comfortable"
          :color="trashMode ? 'primary' : undefined"
          :title="trashMode ? '返回文件' : '回收站'"
          @click="toggleTrash"
        />
      </div>
    </div>

    <div v-if="!trashMode" class="fl-searchbar">
      <SearchField
        :model-value="keyword"
        placeholder="搜索当前目录"
        class="fl-search1"
        @update:model-value="onKeywordChange"
      />
    </div>

    <v-progress-linear v-if="uploading" :model-value="uploadPercent" height="2" color="primary" />

    <!-- ===== 内容区 ===== -->
    <div
      class="fl-body"
      :class="{ 'fl-body--drop': dragOver }"
      @dragover.prevent="dragOver = true"
      @dragleave="onDragLeave"
      @drop.prevent="onDrop"
    >
      <div v-if="loading" class="fl-state">
        <v-progress-circular indeterminate size="24" />
      </div>

      <div v-else-if="!items.length" class="fl-state">
        <v-icon
          :icon="trashMode ? 'mdi-delete-empty-outline' : 'mdi-folder-open-outline'"
          size="40"
          class="fl-state__icon"
        />
        <p class="fl-state__text">
          {{ trashMode ? '回收站是空的' : keyword ? '没有匹配的文件' : '这里还没有文件' }}
        </p>
      </div>

      <v-list v-else density="compact" class="fl-list">
        <v-list-item
          v-for="node in items"
          :key="node.uid"
          class="fl-item"
          @dblclick="openNode(node)"
        >
          <template #prepend>
            <v-icon
              :icon="iconOf(node)"
              :color="iconColorOf(node)"
              size="22"
              class="fl-item__icon"
            />
          </template>

          <v-list-item-title class="fl-item__name">
            <span class="fl-item__title" :title="node.name">{{ node.name }}</span>
          </v-list-item-title>
          <v-list-item-subtitle class="fl-item__meta">{{ metaOf(node) }}</v-list-item-subtitle>

          <template #append>
            <DocumentNodeMenu
              :node="node"
              :trash-mode="trashMode"
              @open="openNode(node)"
              @rename="openRename(node)"
              @changed="reload"
            />
          </template>
        </v-list-item>
      </v-list>

      <div v-if="dragOver && !trashMode" class="fl-drop-hint">
        <v-icon icon="mdi-cloud-upload-outline" size="18" />
        松开即可上传到当前目录
      </div>
    </div>

    <input ref="fileInputRef" type="file" multiple hidden @change="onFilePicked" />

    <input-dialog
      v-model="nameDialog.visible"
      :title="nameDialog.title"
      :text="nameDialog.initial"
      placeholder="请输入名称"
      :loading="nameDialog.saving"
      @confirm="submitName"
    />
  </div>
</template>

<script lang="ts" setup>
  import InputDialog from '@/components/InputDialog.vue'
  import SearchField from '@/components/SearchField.vue'
  import { useToast } from '@/composables/useToast'
  import documentService from '@/services/documentService'
  import { DocumentNodeTypeEnum, type DocumentNode } from '@/types/document'
  import { formatDate } from '@/utils/dateUtil'
  import { fileIconFromName, formatFileSize } from '@/utils/fileUtil'
  import DocumentNodeMenu from '@/views/files/components/DocumentNodeMenu.vue'
  import { useDocumentDownload } from '@/views/files/composables/useDocumentDownload'
  import { computed, onMounted, reactive, ref } from 'vue'

  const toast = useToast()
  const { download } = useDocumentDownload()

  const crumbs = ref<DocumentNode[]>([])
  const items = ref<DocumentNode[]>([])
  const keyword = ref('')
  const loading = ref(false)
  const trashMode = ref(false)

  const uploading = ref(false)
  const uploadPercent = ref(0)
  const dragOver = ref(false)
  const fileInputRef = ref<HTMLInputElement>()

  const currentParentUid = computed(() => crumbs.value[crumbs.value.length - 1]?.uid ?? null)

  // ---------- 数据加载 ----------
  // 空间切换时 store 会清空 Tab（文件库 Tab 一并关闭），本组件随之卸载，无需再监听空间变化

  const load = async () => {
    loading.value = true
    try {
      if (trashMode.value) {
        items.value = await documentService.listTrash()
      } else if (!crumbs.value.length) {
        const roots = await documentService.listRoots()
        items.value = keyword.value
          ? roots.filter((node) => node.name.toLowerCase().includes(keyword.value.toLowerCase()))
          : roots
      } else {
        items.value = await documentService.listChildren(
          currentParentUid.value as string,
          keyword.value
        )
      }
    } catch (error) {
      toast.errorFn('加载文件库失败')(error)
    } finally {
      loading.value = false
    }
  }

  const reload = load

  /** 关键词经 SearchField 防抖后才回传，直接按新关键词重查 */
  const onKeywordChange = async (value: string) => {
    keyword.value = value
    await reload()
  }

  // ---------- 目录导航 ----------

  const openNode = async (node: DocumentNode) => {
    if (!isFolder(node)) {
      await download(node)
      return
    }
    crumbs.value.push(node)
    keyword.value = ''
    await reload()
  }

  const goRoot = async () => {
    crumbs.value = []
    keyword.value = ''
    await reload()
  }

  const goCrumb = async (index: number) => {
    crumbs.value = crumbs.value.slice(0, index + 1)
    keyword.value = ''
    await reload()
  }

  const toggleTrash = async () => {
    trashMode.value = !trashMode.value
    keyword.value = ''
    await reload()
  }

  onMounted(reload)

  // ---------- 展示 ----------

  const isFolder = (node: DocumentNode) => node.type === DocumentNodeTypeEnum.FOLDER

  const iconOf = (node: DocumentNode) =>
    isFolder(node) ? 'mdi-folder' : fileIconFromName(node.name)

  const iconColorOf = (node: DocumentNode) => (isFolder(node) ? 'amber-darken-2' : 'grey-darken-1')

  const metaOf = (node: DocumentNode) => {
    if (trashMode.value) {
      return node.deletedTime
        ? `删除于 ${formatDate(node.deletedTime, 'yyyy-MM-dd HH:mm')}`
        : '回收站'
    }
    if (isFolder(node)) {
      return node.updatedTime
        ? `文件夹 · ${formatDate(node.updatedTime, 'yyyy-MM-dd HH:mm')}`
        : '文件夹'
    }
    const size = node.fileSize != null ? formatFileSize(node.fileSize) : ''
    const time = node.updatedTime ? formatDate(node.updatedTime, 'yyyy-MM-dd HH:mm') : ''
    return [size, time].filter(Boolean).join(' · ') || '文件'
  }

  // ---------- 上传 ----------

  const pickFile = () => fileInputRef.value?.click()

  const onFilePicked = async (event: Event) => {
    const input = event.target as HTMLInputElement
    await uploadFiles(input.files)
    input.value = ''
  }

  const onDragLeave = (event: DragEvent) => {
    const related = event.relatedTarget as Node | null
    const current = event.currentTarget as HTMLElement
    if (!related || !current.contains(related)) {
      dragOver.value = false
    }
  }

  const onDrop = async (event: DragEvent) => {
    dragOver.value = false
    if (trashMode.value) {
      return
    }
    await uploadFiles(event.dataTransfer?.files ?? null)
  }

  const uploadFiles = async (files: FileList | null) => {
    const list = files ? Array.from(files) : []
    if (!list.length) {
      return
    }
    uploading.value = true
    uploadPercent.value = 0
    let succeeded = 0
    for (let index = 0; index < list.length; index += 1) {
      const file = list[index]
      try {
        await documentService.upload(currentParentUid.value, file, (percent) => {
          uploadPercent.value = Math.round(((index + percent / 100) / list.length) * 100)
        })
        succeeded += 1
      } catch (error) {
        toast.errorFn(`${file.name} 上传失败`)(error)
      }
    }
    uploading.value = false
    uploadPercent.value = 0
    if (succeeded) {
      toast.success(`已上传 ${succeeded} 个文件`)
      await reload()
    }
  }

  // ---------- 新建 / 重命名 ----------

  const nameDialog = reactive({
    visible: false,
    title: '',
    initial: '',
    saving: false,
    mode: 'create' as 'create' | 'rename',
    target: null as DocumentNode | null,
  })

  const openCreateFolder = () => {
    Object.assign(nameDialog, {
      visible: true,
      title: '新建文件夹',
      initial: '',
      mode: 'create',
      target: null,
    })
  }

  const openRename = (node: DocumentNode) => {
    Object.assign(nameDialog, {
      visible: true,
      title: '重命名',
      initial: node.name,
      mode: 'rename',
      target: node,
    })
  }

  const submitName = async (name: string) => {
    nameDialog.saving = true
    try {
      if (nameDialog.mode === 'create') {
        await documentService.createFolder(currentParentUid.value, name)
        toast.success('文件夹已创建')
      } else if (nameDialog.target) {
        await documentService.rename(nameDialog.target.uid, name)
        toast.success('已重命名')
      }
      nameDialog.visible = false
      await reload()
    } catch (error) {
      toast.errorFn('操作失败')(error)
    } finally {
      nameDialog.saving = false
    }
  }
</script>

<style lang="less" scoped>
  .file-library {
    background: rgb(var(--v-theme-surface));
    min-width: 0;
  }

  // ===== 顶部 =====
  .fl-header {
    display: flex;
    align-items: center;
    gap: 6px;
    padding: 6px 8px 4px 10px;
    flex-shrink: 0;
  }

  .fl-crumbs {
    display: flex;
    align-items: center;
    gap: 2px;
    min-width: 0;
    flex: 1 1 auto;
    overflow: hidden;
  }

  .fl-crumbs__icon {
    margin-right: 2px;
    color: rgba(var(--v-theme-on-surface), 0.6);
  }

  .fl-crumbs__sep {
    color: rgba(var(--v-theme-on-surface), 0.3);
    flex-shrink: 0;
  }

  .fl-crumb {
    border: none;
    background: transparent;
    padding: 2px 5px;
    border-radius: 4px;
    font-size: 12.5px;
    color: rgba(var(--v-theme-on-surface), 0.7);
    cursor: pointer;
    max-width: 120px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    font-family: inherit;

    &:hover {
      background: rgba(var(--v-theme-on-surface), 0.06);
    }
  }

  .fl-crumb--current {
    color: rgb(var(--v-theme-on-surface));
    font-weight: 600;
    cursor: default;

    &:hover {
      background: transparent;
    }
  }

  .fl-actions {
    display: flex;
    align-items: center;
    gap: 0;
    flex-shrink: 0;
  }

  .fl-searchbar {
    padding: 0 10px 6px;
    flex-shrink: 0;
  }

  .fl-search {
    :deep(.v-field) {
      // compact 密度默认控件高 40px，配 13px 正文显得框空；该变量由 .v-field__input 继承使用
      --v-input-control-height: 32px;
      border-radius: 6px;
      font-size: 13px;
    }

    // 图标默认 24px，随控件高度一起收小，避免字小图标大
    :deep(.v-icon) {
      font-size: 18px;
    }
  }

  // ===== 内容 =====
  .fl-body {
    position: relative;
    flex: 1 1 0;
    overflow-y: auto;
    padding: 2px 4px 16px;
    transition: background-color 0.15s;
  }

  .fl-body--drop {
    background: rgba(var(--v-theme-primary), 0.06);
    outline: 2px dashed rgba(var(--v-theme-primary), 0.4);
    outline-offset: -6px;
  }

  .fl-state {
    height: 100%;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 8px;
    padding: 24px 12px;
    color: rgba(var(--v-theme-on-surface), 0.5);
  }

  .fl-state__icon {
    color: rgba(var(--v-theme-on-surface), 0.25);
  }

  .fl-state__text {
    margin: 0;
    font-size: 12.5px;
    text-align: center;
  }

  .fl-list {
    background: transparent;
  }

  .fl-item {
    border-radius: 6px;
    cursor: default;
    min-height: 46px;

    &:hover {
      background: rgba(var(--v-theme-on-surface), 0.04);
    }
  }

  .fl-item__icon {
    margin-right: 10px;
  }

  .fl-item__name {
    font-size: 13px;
    display: flex;
    align-items: center;
    gap: 3px;
    min-width: 0;
  }

  .fl-item__title {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .fl-item__meta {
    font-size: 11.5px;
    opacity: 0.7;
  }

  .fl-drop-hint {
    position: sticky;
    bottom: 8px;
    margin: 8px auto 0;
    width: fit-content;
    display: flex;
    align-items: center;
    gap: 6px;
    padding: 6px 12px;
    border-radius: 999px;
    font-size: 12px;
    color: rgb(var(--v-theme-primary));
    background: rgb(var(--v-theme-surface));
    box-shadow: 0 2px 12px rgba(0, 0, 0, 0.12);
  }
</style>
