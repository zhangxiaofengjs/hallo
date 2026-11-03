<template>
  <v-container class="fill-height justify-center" fluid>
    <v-card class="pa-8 text-center" max-width="420" elevation="2">
      <v-icon icon="mdi-shield-lock-outline" size="56" color="warning" class="mb-4" />
      <div class="text-h6 mb-2">无权访问</div>
      <v-btn color="primary" variant="flat" @click="goHome">返回首页</v-btn>
    </v-card>
  </v-container>
</template>

<script setup lang="ts">
  import { useRouter } from 'vue-router'

  const router = useRouter()

  const goHome = () => void router.replace('/')
</script>
