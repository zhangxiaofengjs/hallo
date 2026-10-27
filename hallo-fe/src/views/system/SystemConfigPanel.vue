<template>
  <div class="config-panel ma-3">
    <v-card rounded="0" elevation="0" class="config-card">
      <!-- Tab 导航 -->
      <v-tabs v-model="activeTab" color="primary" class="config-tabs">
        <v-tab v-for="tab in tabData" :key="tab.tabKey" :value="tab.tabKey" :ripple="false">
          <v-icon size="18" class="mr-2">{{ TAB_ICON_MAP[tab.tabKey] }}</v-icon>
          {{ tab.tabTitle }}
        </v-tab>
      </v-tabs>

      <!-- 配置内容 -->
      <div class="config-body">
        <div v-if="loading || tabData.length === 0" class="config-status">
          <v-progress-circular indeterminate color="primary" />
        </div>

        <template v-else>
          <div
            v-for="item in activeItems"
            :key="item.key"
            class="config-item"
            :class="{ 'config-item--full': item.editType === 'long_text' }"
          >
            <span class="config-label text-body-2 text-medium-emphasis">{{ item.comment }}：</span>
            <div class="config-control">
              <div v-if="item.editType === 'boolean'" class="config-switch">
                <v-switch
                  :model-value="item.value === 'true'"
                  color="primary"
                  hide-details
                  :disabled="isItemSaving(item.key)"
                  @update:modelValue="handleBoolChange(item, !!$event)"
                />
              </div>
              <EditableTextArea
                v-else-if="item.editType === 'long_text'"
                :model-value="item.value"
                :placeholder="item.comment"
                :rows="5"
                :auto-grow="false"
                :required="item.required"
                :trim-empty-as-noop="false"
                :validate="makeValidate(item)"
                :on-save="saveItem(item)"
              />
              <EditableAvatar
                v-else-if="item.editType === 'avatar'"
                :avatar="item.value"
                :text="item.comment"
                :size="48"
                owner-type="USER"
                @select="handleAvatarSelect(item, $event)"
              />
              <EditableFileSizeField
                v-else-if="item.editType === 'file_size'"
                :model-value="item.value"
                :placeholder="item.comment"
                :required="item.required"
                :on-save="saveItem(item)"
              />
              <EditableTextField
                v-else
                :model-value="item.value"
                :placeholder="item.comment"
                :required="item.required"
                :trim-empty-as-noop="false"
                :validate="makeValidate(item)"
                :on-save="saveItem(item)"
              />
            </div>
          </div>
        </template>
      </div>
    </v-card>
  </div>
</template>

<script setup lang="ts">
  import EditableAvatar from '@/components/EditableAvatar.vue'
  import EditableFileSizeField from '@/components/EditableFileSizeField.vue'
  import EditableTextArea from '@/components/EditableTextArea.vue'
  import EditableTextField from '@/components/EditableTextField.vue'
  import { useToast } from '@/composables/useToast'
  import systemConfigService, {
    type ConfigTab,
    type SystemConfigItem,
  } from '@/services/systemConfigService'
  import '@styles/common.less'
  import { computed, onMounted, ref, watch } from 'vue'
  import { useRoute, useRouter } from 'vue-router'

  const route = useRoute()
  const router = useRouter()

  /** 当前子 Tab 的 URL query 键（父级菜单用的是 tab，这里用 configTab 区分） */
  const CONFIG_TAB_QUERY_KEY = 'configTab'

  /** 图标映射 */
  const TAB_ICON_MAP: Record<string, string> = {
    general: 'mdi-cog-outline',
    storage: 'mdi-database-outline',
    voice: 'mdi-phone-outline',
    ai: 'mdi-robot-outline',
  }

  const tabData = ref<ConfigTab[]>([])
  const activeTab = ref('')
  const loading = ref(false)

  const toast = useToast()

  /** 当前 Tab 的全部配置项 */
  const activeItems = computed(() => {
    const tab = tabData.value.find((t) => t.tabKey === activeTab.value)
    return tab?.items ?? []
  })

  // Tab 切换 → 同步到 URL 参数（保留父级菜单的 tab 等其它参数）
  watch(activeTab, (tab) => {
    if (!tab || route.query[CONFIG_TAB_QUERY_KEY] === tab) return
    router.replace({ query: { ...route.query, [CONFIG_TAB_QUERY_KEY]: tab } })
  })

  // URL 参数变化（浏览器前进/后退）→ 同步回 Tab
  watch(
    () => route.query[CONFIG_TAB_QUERY_KEY],
    (tab) => {
      if (
        typeof tab === 'string' &&
        tab !== activeTab.value &&
        tabData.value.some((t) => t.tabKey === tab)
      ) {
        activeTab.value = tab
      }
    }
  )

  const getFieldRules = (item: SystemConfigItem) => {
    if (item.editType === 'integer') return [(v: string) => !v || /^\d+$/.test(v) || '必须为整数']
    if (item.editType === 'number')
      return [(v: string) => !v || /^\d+(\.\d+)?$/.test(v) || '必须为数字']
    if (item.editType === 'path')
      return [
        (v: string) =>
          !v || /^([a-zA-Z]:\/|\/\/|\/)(?:[^/:]+(?:\/[^/:]+)*)?$/.test(v) || '请输入有效的路径',
        (v: string) => !v || !/[\\<>"|?*]/.test(v) || '路径不能包含反斜杠和 < > " | ? * 等非法字符',
      ]
    return []
  }

  const makeValidate = (item: SystemConfigItem) => (v: string) => {
    const rules = getFieldRules(item)
    for (const rule of rules) {
      const result = rule(v)
      if (result !== true) return result
    }
    return true
  }

  const itemSavingMap = ref<Record<string, boolean>>({})
  const isItemSaving = (key: string): boolean => !!itemSavingMap.value[key]

  onMounted(() => {
    void loadData()
  })

  const loadData = async () => {
    loading.value = true
    try {
      const result = await systemConfigService.getAll()
      if (result instanceof Error) {
        toast.error(result.message)
        return
      }
      tabData.value = result
      // 优先取 URL 参数定位 Tab（刷新/回退/分享可还原）；缺失或非法时回退第一个 Tab 并归一化 URL
      const queryTab = route.query[CONFIG_TAB_QUERY_KEY]
      const initialTab =
        typeof queryTab === 'string' && tabData.value.some((t) => t.tabKey === queryTab)
          ? queryTab
          : (tabData.value[0]?.tabKey ?? '')
      activeTab.value = initialTab
      if (initialTab && initialTab !== queryTab) {
        router.replace({ query: { ...route.query, [CONFIG_TAB_QUERY_KEY]: initialTab } })
      }
    } catch (e: any) {
      toast.error(e?.message || '加载失败')
    } finally {
      loading.value = false
    }
  }

  const saveItem = (item: SystemConfigItem) => async (value: string | number | null) => {
    const storage = String(value ?? '')
    if (item.required && storage.trim() === '') {
      toast.error(`${item.comment}: 值不能为空`)
      return false
    }
    // 未改动直接退出，不发请求
    if (storage === item.value) return true
    const rules = getFieldRules(item)
    for (const rule of rules) {
      const result = rule(storage)
      if (result !== true) {
        toast.error(`${item.comment}: ${result}`)
        return false
      }
    }
    try {
      await systemConfigService.update({ key: item.key, value: storage })
      item.value = storage
      toast.success('保存成功')
    } catch (e: any) {
      toast.error(e?.message || '保存失败')
      throw e
    }
  }

  /**
   * 头像走的是 select 事件（不是其它字段的 on-save 回调），必须用 $event 把选中的头像
   * 显式递给 saveItem；写成 @select="saveItem(item)" 只会调用工厂函数、丢掉返回的保存函数。
   */
  const handleAvatarSelect = (item: SystemConfigItem, selection: string) =>
    saveItem(item)(selection)

  const handleBoolChange = async (item: SystemConfigItem, val: boolean) => {
    itemSavingMap.value[item.key] = true
    const newVal = String(val)
    try {
      await systemConfigService.update({ key: item.key, value: newVal })
      item.value = newVal
      toast.success('保存成功')
    } catch (e: any) {
      toast.error(e?.message || '保存失败')
    } finally {
      itemSavingMap.value[item.key] = false
    }
  }
</script>

<style lang="less" scoped>
  @import '@styles/variables.less';

  .config-panel {
    display: flex;
    flex-direction: column;
    height: calc(100% - 24px);
    min-height: 0;
  }

  .config-card {
    display: flex;
    flex-direction: column;
    flex: 1;
    min-height: 0;
    overflow: hidden;
  }

  .config-tabs {
    flex-shrink: 0;
    padding: 0 16px;
    border-bottom: 1px solid @border-color;
  }

  /* 配置项网格：默认每行三列，窄屏依次降为两列 / 单列 */
  .config-body {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    align-content: start;
    gap: 20px 24px;
    padding: 20px 16px;

    @media (max-width: 1100px) {
      grid-template-columns: repeat(2, minmax(0, 1fr));
    }

    @media (max-width: 720px) {
      grid-template-columns: 1fr;
    }
  }

  .config-status {
    grid-column: 1 / -1;
    display: flex;
    justify-content: center;
    padding: 32px;
  }

  .config-item {
    display: flex;
    flex-direction: column;
    gap: 6px;
    min-width: 0;

    &--full {
      grid-column: 1 / -1;
    }
  }

  .config-label {
    overflow-wrap: anywhere;
  }

  .config-control {
    min-width: 0;
  }

  .config-switch {
    display: flex;
    align-items: center;
    height: 40px;
  }
</style>
