<template>
  <div class="image-bubble">
    <template v-if="attachment">
      <v-img
        :src="fileService.getFileUrl(attachment)"
        width="240"
        height="180"
        max-height="320"
        cover
        class="rounded cursor-pointer"
        @click="$emit('click')"
      >
        <template v-slot:placeholder>
          <div class="d-flex align-center justify-center fill-height bg-grey-lighten-3">
            <v-progress-circular indeterminate color="grey" size="24" />
          </div>
        </template>
        <template v-slot:error>
          <div class="d-flex align-center justify-center fill-height bg-grey-lighten-3">
            <v-icon icon="mdi-image-off" color="grey" size="32" />
          </div>
        </template>
      </v-img>
    </template>
    <div
      v-else
      class="d-flex align-center justify-center bg-grey-lighten-3 rounded"
      style="width: 240px; height: 180px"
    >
      <v-icon icon="mdi-image-off" color="grey" size="32" />
    </div>
  </div>
</template>

<script lang="ts" setup>
import fileService from '@/services/fileService'
import type { FileAttachment } from '@/types/message'

defineProps<{
  attachment: FileAttachment | null
}>()

defineEmits<{
  click: []
}>()
</script>
