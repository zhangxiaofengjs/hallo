<template>
  <v-layout class="h-100">
    <v-navigation-drawer permanent :width="drawerWidth" class="left-panel">
      <v-container fluid class="h-100 pa-0 d-flex flex-column">
        <h-user-info class="flex-grow-0 flex-shrink-0" />
        <h-user-status class="flex-grow-0 flex-shrink-0 ma-2" />
        <v-divider></v-divider>
        <router-view name="contactList"></router-view>
      </v-container>
      <div class="drawer-resize-handle" @mousedown="startResize"></div>
    </v-navigation-drawer>

    <v-main>
      <router-view name="chat" />
    </v-main>
  </v-layout>
</template>

<script lang="ts" setup>
  import { ref, onUnmounted } from 'vue'
  import HUserInfo from '@/views/user/UserInfoView.vue'
  import HUserStatus from '@/views/user/UserStatusView.vue'

  const MIN_WIDTH = 220
  const MAX_WIDTH = 420
  const drawerWidth = ref(280)

  let isResizing = false

  const startResize = (e: MouseEvent) => {
    isResizing = true
    document.addEventListener('mousemove', onMouseMove)
    document.addEventListener('mouseup', stopResize)
    document.body.style.cursor = 'col-resize'
    document.body.style.userSelect = 'none'
    e.preventDefault()
  }

  const onMouseMove = (e: MouseEvent) => {
    if (!isResizing) return
    const newWidth = Math.min(MAX_WIDTH, Math.max(MIN_WIDTH, e.clientX))
    drawerWidth.value = newWidth
  }

  const stopResize = () => {
    isResizing = false
    document.removeEventListener('mousemove', onMouseMove)
    document.removeEventListener('mouseup', stopResize)
    document.body.style.cursor = ''
    document.body.style.userSelect = ''
  }

  onUnmounted(() => {
    stopResize()
  })
</script>

<style lang="less" scoped>
  @import '@styles/variables.less';

  .left-panel {
    background: linear-gradient(135deg, #e3f2fd 50%, #bbdefb 90%, #90caf9 100%) !important;
  }

  .drawer-resize-handle {
    position: absolute;
    top: 0;
    right: 0;
    width: 4px;
    height: 100%;
    cursor: col-resize;
    z-index: 10;

    &:hover {
      background-color: rgba(0, 0, 0, 0.12);
    }
  }
</style>
