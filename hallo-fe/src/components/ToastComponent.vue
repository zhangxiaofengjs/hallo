<template>
  <!-- 轻量级消息提示 -->
  <v-dialog v-if="type !== 'loading'" v-model="dialog" width="320" no-click-animation persistent>
    <v-card>
      <div class="d-flex align-center pa-3 justify-content-center mx-auto">
        <v-icon :icon="icon" :color="cardColor" size="30"></v-icon>
        <v-card-text class="text-body-3">
          {{ message }}
        </v-card-text>
      </div>

      <template v-slot:actions>
        <v-btn
          class="ms-auto"
          color="primary"
          variant="flat"
          text="Ok"
          size="small"
          @click="close"
        ></v-btn>
      </template>
    </v-card>
  </v-dialog>

  <v-dialog v-if="type === 'loading'" v-model="dialog" max-width="320" persistent>
    <v-list class="py-2" color="primary" elevation="4" rounded="lg">
      <v-list-item :title="message">
        <template v-slot:append>
          <v-progress-circular
            color="primary"
            indeterminate="disable-shrink"
            size="16"
            width="2"
          ></v-progress-circular>
        </template>
      </v-list-item>
    </v-list>
  </v-dialog>
</template>

<script setup lang="ts">
  import { onMounted, ref, computed } from 'vue'

  const dialog = ref(true)

  interface Props {
    id: string
    message: string
    type: 'success' | 'error' | 'info' | 'loading'
    onClose: (id: string) => void
  }

  const props = defineProps<Props>()

  // 根据类型匹配图标
  const icon = computed(() => {
    switch (props.type) {
      case 'success':
        return 'mdi-check-circle'
      case 'error':
        return 'mdi-alert-circle'
      case 'info':
        return 'mdi-information'
      default:
        return 'mdi-information'
    }
  })

  // 根据类型匹配颜色
  const cardColor = computed(() => {
    switch (props.type) {
      case 'success':
        return 'success'
      case 'error':
        return 'error'
      case 'info':
        return 'info'
      default:
        return 'default'
    }
  })

  onMounted(() => {
    if (props.type === 'loading') {
      setTimeout(() => {
        close()
      }, 3000)
    }
  })

  const close = () => {
    props.onClose(props.id)
  }
</script>
