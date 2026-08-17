<template>
  <v-dialog v-model="visible" max-width="420">
    <v-card class="signature-dialog-card" :ref="setDialogCardRef">
      <v-card-title
        :ref="setTitleRef"
        class="d-flex align-center pa-3 font-weight-bold"
        style="cursor: move; user-select: none"
      >
        设置心情配方
        <v-spacer />
        <v-btn icon="mdi-close" variant="text" size="small" @click="visible = false" />
      </v-card-title>
      <v-divider />

      <v-card-text class="pa-3 signature-dialog-content">
        <!-- 个性状态 -->
        <div class="status-grid">
          <div
            v-for="preset in statusPresets"
            :key="preset.label"
            class="status-preset-item"
            :class="{ 'status-preset-item--selected': isPresetSelected(preset.emoji) }"
            @click="selectPreset(preset.emoji)"
          >
            <span class="status-preset-emoji">{{ preset.emoji }}</span>
            <span class="status-preset-label">{{ preset.label }}</span>
          </div>
          <!-- 自定义表情按钮 -->
          <div
            class="status-preset-item status-preset-custom"
            :class="{ 'status-preset-item--selected': isCustomEmoji }"
            @click="emojiPickerVisible = true"
          >
            <span v-if="isCustomEmoji" class="status-preset-emoji">
              {{ editingPersonalStatus }}
            </span>
            <v-icon v-else icon="mdi-magnify" size="24" class="text-medium-emphasis" />
            <span class="status-preset-label">{{ isCustomEmoji ? '已自定义' : '自定义' }}</span>
            <v-icon
              v-if="isCustomEmoji"
              icon="mdi-close-circle"
              size="16"
              class="custom-clear-btn"
              @click.stop="editingPersonalStatus = ''"
            />
          </div>
        </div>

        <v-divider class="my-3" />

        <!-- 个性签名 -->
        <div class="textarea-wrapper">
          <v-textarea
            v-model="editingSignature"
            variant="outlined"
            placeholder="说点什么吧..."
            :maxlength="100"
            counter
            rows="3"
            no-resize
            hide-details="auto"
            class="signature-textarea"
          />
          <!-- 清除按钮 -->
          <transition name="fade-scale">
            <v-icon
              v-if="editingSignature"
              icon="mdi-close-circle"
              size="20"
              class="textarea-clear-btn"
              @click.stop="editingSignature = ''"
            />
          </transition>
        </div>
      </v-card-text>

      <v-divider />
      <v-card-actions class="pa-3">
        <v-spacer />
        <v-btn
          variant="flat"
          color="grey"
          size="small"
          :disabled="submitting"
          @click="visible = false"
        >
          取消
        </v-btn>
        <v-btn
          variant="flat"
          color="primary"
          size="small"
          :loading="submitting"
          @click="saveSignature"
        >
          保存
        </v-btn>
      </v-card-actions>
    </v-card>

    <EmojiPickerComponent v-model="emojiPickerVisible" @select="onEmojiSelect" />
  </v-dialog>
</template>

<script setup lang="ts">
  import EmojiPickerComponent from '@/components/EmojiPickerComponent.vue'
  import { useDialogController } from '@/composables/useDialogController'
  import userService from '@/services/userService'
  import type { User } from '@/types/user'
  import { computed, ref, watch } from 'vue'

  interface Props {
    modelValue: boolean
    currentSignature?: string
    currentPersonalStatus?: string
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    success: [user: User]
  }>()

  // 预设状态
  const statusPresets = [
    { emoji: '😊', label: '美滋滋儿' },
    { emoji: '🍔', label: '疯狂星期四' },
    { emoji: '🍌', label: '焦虑像香蕉' },
    { emoji: '🍓', label: '莓有烦恼' },
    { emoji: '🍍', label: '菠萝菠萝蜜' },
    { emoji: '🐟️', label: '已读就不回你' },
    { emoji: '🐢', label: '急了也没用' },
  ]

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })
  const emojiPickerVisible = ref(false)
  const editingSignature = ref('')
  const editingPersonalStatus = ref('')
  const submitting = ref(false)

  // 可拖拽对话框
  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
  function setDialogCardRef(el: any) {
    dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }
  function setTitleRef(el: any) {
    titleRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }

  watch(visible, (val) => {
    if (val) {
      editingSignature.value = props.currentSignature || ''
      editingPersonalStatus.value = props.currentPersonalStatus || ''
    }
  })

  // 是否为预设之一
  const isPresetSelected = (emoji: string) => {
    return editingPersonalStatus.value === emoji
  }

  // 是否为自定义表情（有值但不是预设）
  const isCustomEmoji = computed(() => {
    const status = editingPersonalStatus.value
    if (!status) return false
    return !statusPresets.some((p) => p.emoji === status)
  })

  // 点击预设：选中或取消
  const selectPreset = (emoji: string) => {
    if (editingPersonalStatus.value === emoji) {
      editingPersonalStatus.value = ''
    } else {
      editingPersonalStatus.value = emoji
      // 选择预设时，自动替换输入框为预设的文字
      editingSignature.value = statusPresets.find((p) => p.emoji === emoji)?.label || ''
    }
  }

  // 选择自定义表情
  const onEmojiSelect = (emoji: string) => {
    editingPersonalStatus.value = emoji
  }

  const saveSignature = async () => {
    const newSignature = editingSignature.value.trim()
    const newPersonalStatus = editingPersonalStatus.value || ''
    if (
      newSignature === (props.currentSignature || '') &&
      newPersonalStatus === (props.currentPersonalStatus || '')
    ) {
      visible.value = false
      return
    }
    submitting.value = true
    try {
      const updatedUser = await userService.updateSignature(newSignature, newPersonalStatus)
      visible.value = false
      emit('success', updatedUser)
    } catch {
      // 更新失败时静默处理
    } finally {
      submitting.value = false
    }
  }

  useDialogController({
    dialogRef: dialogCardRef,
    dragHandleRef: titleRef,
    onClose: () => {
      visible.value = false
    },
    onConfirm: saveSignature,
    confirmDisabled: submitting,
  })
</script>

<style scoped lang="less">
  @import '@styles/common.less';

  // ---- 对话框布局：头部固定，内容区滚动 ----
  .signature-dialog-card {
    display: flex;
    flex-direction: column;
    max-height: 80vh;
    overflow: hidden;
  }

  .signature-dialog-content {
    overflow-y: auto;
    flex: 1;
  }

  // ---- 个性状态预设网格 ----
  .status-grid {
    display: grid;
    grid-template-columns: repeat(4, 1fr);
    gap: 8px;
  }

  .status-preset-item {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    padding: 8px 4px;
    border-radius: 8px;
    border: 2px solid transparent;
    cursor: pointer;
    transition:
      border-color 0.15s,
      background-color 0.15s;
    user-select: none;
    background-color: rgba(var(--v-theme-on-surface), 0.04);

    &:hover {
      background-color: rgba(var(--v-theme-on-surface), 0.08);
    }

    &--selected {
      border-color: rgb(var(--v-theme-primary));
      background-color: rgba(var(--v-theme-primary), 0.08);

      &:hover {
        background-color: rgba(var(--v-theme-primary), 0.14);
      }
    }
  }

  .status-preset-custom {
    min-height: 62px;
    position: relative;
  }

  .custom-clear-btn {
    position: absolute;
    top: 2px;
    right: 2px;
    z-index: 1;
    cursor: pointer;
    color: rgba(var(--v-theme-on-surface), 0.35);
    transition:
      color 0.15s,
      transform 0.15s;

    &:hover {
      color: rgba(var(--v-theme-on-surface), 0.7);
      transform: scale(1.15);
    }
  }

  .status-preset-emoji {
    font-size: 22px;
    line-height: 1.2;
  }

  .status-preset-label {
    font-size: 11px;
    color: rgba(var(--v-theme-on-surface), 0.6);
    margin-top: 2px;
    white-space: nowrap;
  }

  // ---- 个性签名 ----
  .textarea-wrapper {
    position: relative;
    line-height: 0;
  }

  .signature-textarea {
    :deep(.v-field__input) {
      mask-image: none;
      -webkit-mask-image: none;
    }
  }

  // ---- 右下角清除按钮 ----
  .textarea-clear-btn {
    position: absolute;
    bottom: 28px;
    right: 8px;
    z-index: 1;
    cursor: pointer;
    color: rgba(var(--v-theme-on-surface), 0.3);
    transition:
      color 0.2s,
      transform 0.2s;

    &:hover {
      color: rgba(var(--v-theme-on-surface), 0.65);
      transform: scale(1.2);
    }
  }

  // ---- 过渡动画 ----
  .fade-scale-enter-active,
  .fade-scale-leave-active {
    transition:
      opacity 0.2s,
      transform 0.2s;
  }

  .fade-scale-enter-from,
  .fade-scale-leave-to {
    opacity: 0;
    transform: scale(0.5);
  }
</style>
