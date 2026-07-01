<template>
  <!-- 这里使用了emoji-picker-element仓库 -->
  <v-dialog v-model="visible" max-width="380" persistent>
    <v-card>
      <v-card-title class="d-flex align-center pa-3">
        <span class="text-subtitle-1">表情</span>
        <v-spacer />
        <v-btn icon="mdi-close" variant="text" size="small" @click="visible = false" />
      </v-card-title>
      <v-divider />
      <v-card-text class="pa-0">
        <emoji-picker locale="zh_CN" class="emoji-picker-native" @emoji-click="handleEmojiClick" />
      </v-card-text>
    </v-card>
  </v-dialog>
</template>

<script setup lang="ts">
  import { computed } from 'vue'
  import { Picker } from 'emoji-picker-element'

  // 确保 Picker 被引用，触发自定义元素的注册
  void Picker

  interface Props {
    modelValue: boolean
  }

  const props = defineProps<Props>()
  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    select: [emoji: string]
  }>()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  const handleEmojiClick = (event: CustomEvent) => {
    const unicode = event.detail?.unicode
    if (unicode) {
      emit('select', unicode)
      visible.value = false
    }
  }
</script>

<style scoped>
  .emoji-picker-native {
    --emoji-size: 1.4rem;
    --num-columns: 8;
    width: 100%;
    height: 380px;
  }
</style>
