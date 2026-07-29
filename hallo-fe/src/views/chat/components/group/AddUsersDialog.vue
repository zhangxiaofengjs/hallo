<template>
  <v-dialog v-model="visible" max-width="500" persistent>
    <v-card>
      <v-card-title class="font-weight-bold">联系人一览</v-card-title>
      <v-divider />
      <v-card-text>
        <v-text-field
          v-model="searchKeyword"
          label="查找联系人"
          placeholder="输入姓名、昵称或邮件"
          prepend-inner-icon="mdi-magnify"
          variant="outlined"
          density="compact"
          hide-details
          clearable
          single-line
        />
      </v-card-text>
      <v-card-text class="overflow-y-auto pt-2 pb-2" style="max-height: 50vh">
        <v-list v-if="filteredUsers.length > 0" class="mt-2" density="compact">
          <v-list-item
            v-for="user in filteredUsers"
            :key="user.uid"
            :ripple="false"
            @click="toggleUserSelection(user)"
          >
            <template v-slot:prepend>
              <div class="d-flex align-center">
                <v-checkbox
                  :model-value="isSelected(user)"
                  hide-details
                  density="compact"
                  class="mr-2"
                />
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
            <v-list-item-title class="ml-2">{{ user.nickname }}</v-list-item-title>
          </v-list-item>
        </v-list>
        <div v-else class="text-center text-medium-emphasis py-4">
          {{ searchKeyword ? '未找到匹配的联系人' : '暂无可用联系人' }}
        </div>
      </v-card-text>
      <v-divider />
      <v-card-actions>
        <v-spacer />
        <v-btn color="grey" variant="flat" size="small" @click="handleClose">
          取消
        </v-btn>
        <v-btn color="primary" variant="flat" size="small" @click="handleConfirm">
          确定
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
  confirm: [selectedUids: string[]]
}>()

const visible = ref(false)
watch(() => props.modelValue, (val) => { visible.value = val })
watch(visible, (val) => { emit('update:modelValue', val) })

const searchKeyword = ref('')
const selectedUids = ref<string[]>([])

watch(visible, (val) => {
  if (val) {
    selectedUids.value = []
    searchKeyword.value = ''
  }
})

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

const toggleUserSelection = (user: User) => {
  const index = selectedUids.value.indexOf(user.uid)
  if (index >= 0) {
    selectedUids.value.splice(index, 1)
  } else {
    selectedUids.value.push(user.uid)
  }
}

const isSelected = (user: User): boolean => {
  return selectedUids.value.includes(user.uid)
}

const handleConfirm = () => {
  emit('confirm', selectedUids.value)
  visible.value = false
}

const handleClose = () => {
  visible.value = false
}
</script>
