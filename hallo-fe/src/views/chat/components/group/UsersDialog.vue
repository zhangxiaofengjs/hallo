<template>
  <v-dialog v-model="visible" max-width="500" persistent>
    <v-card>
      <v-card-title class="font-weight-bold">群成员</v-card-title>
      <v-divider />
      <v-card-text class="pb-2">
        <v-text-field
          v-model="searchKeyword"
          label="查找成员"
          placeholder="输入姓名、昵称或邮件"
          prepend-inner-icon="mdi-magnify"
          variant="outlined"
          density="compact"
          hide-details
          clearable
          single-line
        />
        <div class="d-flex align-center mt-4 mb-2 pl-4 add-user-row" @click="$emit('add')">
          <v-avatar color="primary" variant="tonal" size="40">
            <v-icon icon="mdi-account-plus" color="primary" />
          </v-avatar>
          <span class="font-weight-bold ml-2">添加成员</span>
        </div>
      </v-card-text>
      <v-divider />
      <v-card-text class="overflow-y-auto pt-2 pb-2" style="max-height: 50vh">
        <v-list v-if="filteredUsers.length > 0" density="compact">
          <v-list-item v-for="user in filteredUsers" :key="user.uid">
            <template v-slot:prepend>
              <div class="d-flex align-center">
                <v-badge
                  dot
                  :color="toolService.getStatusColor(user)"
                  location="bottom right"
                  offset-x="6"
                  offset-y="0"
                >
                  <v-avatar
                    :color="toolService.getAvatarColor(user.uid)"
                    :text="user.nickname?.substring(0, 1) || ''"
                    :image="resolveAvatarUrl(user.avatar)"
                    class="mr-2 text-h6"
                  />
                </v-badge>
              </div>
            </template>
            <v-list-item-title v-text="user.nickname" class="text-truncate" />
            <template v-slot:append>
              <v-btn color="primary" variant="flat" size="small" @click="$emit('remove', user)">
                移除
              </v-btn>
            </template>
          </v-list-item>
        </v-list>
        <div v-else class="text-center text-medium-emphasis py-4">
          {{ searchKeyword ? '未找到匹配的成员' : '暂无成员' }}
        </div>
      </v-card-text>
      <v-divider />
      <v-card-actions>
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="handleClose">
          关闭
        </v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script lang="ts" setup>
import { ref, computed, watch } from 'vue'
import type { User } from '@/types/user'
import toolService from '@/utils/toolUtil'
import { resolveAvatarUrl } from '@/utils/avatarUtil'

const props = defineProps<{
  modelValue: boolean
  users: User[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  add: []
  remove: [user: User]
}>()

const visible = ref(false)
watch(() => props.modelValue, (val) => { visible.value = val })
watch(visible, (val) => { emit('update:modelValue', val) })

const searchKeyword = ref('')

const filteredUsers = computed(() => {
  if (!searchKeyword.value) return props.users
  const keyword = searchKeyword.value.toLowerCase()
  return props.users.filter(
    (u) =>
      u.nickname?.toLowerCase().includes(keyword) ||
      u.account?.toLowerCase().includes(keyword) ||
      u.mail?.toLowerCase().includes(keyword)
  )
})

const handleClose = () => {
  visible.value = false
}
</script>

<style scoped>
.add-user-row {
  cursor: pointer;
}
</style>
