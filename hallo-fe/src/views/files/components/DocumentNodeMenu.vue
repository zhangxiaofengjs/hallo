<template>
  <v-menu location="bottom end">
    <template #activator="{ props: menuProps }">
      <v-btn
        v-bind="menuProps"
        icon="mdi-dots-horizontal"
        variant="text"
        size="small"
        density="comfortable"
        title="更多操作"
      />
    </template>
    <div class="node-menu">
      <template v-if="trashMode">
        <button type="button" class="node-menu__item" @click="restore">还原</button>
        <button
          type="button"
          class="node-menu__item node-menu__item--danger"
          @click="askPurge"
        >
          彻底删除
        </button>
      </template>
      <template v-else>
        <button v-if="isFolder" type="button" class="node-menu__item" @click="emit('open')">
          打开
        </button>
        <button v-else type="button" class="node-menu__item" @click="download(node)">下载</button>
        <button type="button" class="node-menu__item" @click="emit('rename')">重命名</button>
        <button type="button" class="node-menu__item node-menu__item--danger" @click="askDelete">
          删除
        </button>
      </template>
    </div>
  </v-menu>
</template>

<script lang="ts" setup>
  import { useShowYesNoDialog } from '@/composables/useComDialog'
  import { useToast } from '@/composables/useToast'
  import documentService from '@/services/documentService'
  import { DocumentNodeTypeEnum, type DocumentNode } from '@/types/document'
  import { useDocumentDownload } from '@/views/files/composables/useDocumentDownload'
  import { computed } from 'vue'

  const props = defineProps<{
    node: DocumentNode
    /** 回收站模式只提供还原与彻底删除 */
    trashMode: boolean
  }>()

  const emit = defineEmits<{
    open: []
    rename: []
    /** 数据已变更，由父组件重新加载列表 */
    changed: []
  }>()

  const toast = useToast()
  const { download } = useDocumentDownload()
  const { useShowYesNoDialog: showConfirm } = useShowYesNoDialog()

  const isFolder = computed(() => props.node.type === DocumentNodeTypeEnum.FOLDER)

  const askDelete = () => {
    showConfirm({
      title: '删除',
      message: isFolder.value
        ? `「${props.node.name}」及其中的全部内容会移入回收站。`
        : `「${props.node.name}」会移入回收站。`,
      confirmText: '删除',
      danger: true,
      onConfirm: async () => {
        try {
          await documentService.remove(props.node.uid)
        } catch (error) {
          toast.errorFn('删除失败')(error)
          // 抛出让弹窗保持打开，便于重试
          throw error
        }
        toast.success('已移入回收站')
        emit('changed')
      },
    })
  }

  const restore = async () => {
    if (!props.node.deletedBatch) {
      return
    }
    try {
      await documentService.restore(props.node.deletedBatch)
      toast.success('已还原')
      emit('changed')
    } catch (error) {
      toast.errorFn('还原失败')(error)
    }
  }

  const askPurge = () => {
    if (!props.node.deletedBatch) {
      return
    }
    showConfirm({
      title: '彻底删除',
      message: `「${props.node.name}」所在的这批内容将被永久删除，无法恢复。`,
      confirmText: '彻底删除',
      danger: true,
      onConfirm: async () => {
        try {
          await documentService.purge(props.node.deletedBatch as string)
        } catch (error) {
          toast.errorFn('删除失败')(error)
          // 抛出让弹窗保持打开，便于重试
          throw error
        }
        toast.success('已彻底删除')
        emit('changed')
      },
    })
  }
</script>

<style lang="less" scoped>
  // 与顶栏菜单同款，避免 v-list 的默认样式
  .node-menu {
    min-width: 120px;
    padding: 4px 0;
    background: rgb(var(--v-theme-surface));
    border: 1px solid rgba(var(--v-theme-on-surface), 0.1);
    border-radius: 8px;
    box-shadow: 0 2px 10px rgba(0, 0, 0, 0.12);
    overflow: hidden;
  }

  .node-menu__item {
    display: flex;
    align-items: center;
    width: 100%;
    padding: 7px 14px;
    border: none;
    background: transparent;
    font-size: 13px;
    font-family: inherit;
    text-align: left;
    color: rgba(var(--v-theme-on-surface), 0.85);
    cursor: pointer;

    &:hover {
      background: rgba(var(--v-theme-on-surface), 0.08);
    }
  }

  .node-menu__item--danger {
    color: rgb(var(--v-theme-error));
  }
</style>
