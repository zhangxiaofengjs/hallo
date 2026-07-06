<template>
  <!-- 确认/取消类弹窗 -->
  <v-dialog max-width="400" persistent no-click-animation :teleport="false" v-model="visible">
    <!-- :model-value="modelValue"  @update:modelValue="newVal => emit('update:modelValue', newVal)" -->
    <v-card>
      <v-card-title class="text-subtitle-1 font-weight-bold">{{ title }}</v-card-title>
      <v-divider></v-divider>
      <v-card-text class="text-body-2">
        {{ message }}
      </v-card-text>

      <v-card-actions>
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="handleCancel">取消</v-btn>
        <v-btn color="primary" variant="flat" size="small" @click="handleConfirm">OK</v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script setup lang="ts">
  import { ref } from 'vue'
  interface Props {
    title: string
    message?: string
    onCancel: () => void
    onConfirm: () => void
  }

  const props = withDefaults(defineProps<Props>(), {})
  const visible = ref(true)

  const handleCancel = () => {
    props.onCancel()
    visible.value = false
  }

  const handleConfirm = () => {
    props.onConfirm()
    visible.value = false
  }
</script>
