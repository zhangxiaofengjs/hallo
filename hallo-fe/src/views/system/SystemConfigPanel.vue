<template>
  <div class="config-panel">
    <div class="config-page-card">
      <!-- Tab 导航 -->
      <v-tabs v-model="activeTab" color="primary" class="config-tabs">
        <v-tab v-for="tab in tabData" :key="tab.tabKey" :value="tab.tabKey" :ripple="false">
          <v-icon size="18" class="mr-2">{{ TAB_ICON_MAP[tab.tabKey] }}</v-icon>
          {{ tab.tabTitle }}
        </v-tab>
      </v-tabs>

      <!-- 配置内容 -->
      <div class="config-page-card__body">
        <div v-if="loading || tabData.length === 0" class="d-flex align-center justify-center pa-8">
          <v-progress-circular indeterminate color="primary" />
        </div>

        <div v-else-if="error" class="pa-4">
          <v-alert type="error" variant="tonal">{{ error }}</v-alert>
        </div>

        <template v-for="tab in tabData" :key="tab.tabKey">
          <template v-if="activeTab === tab.tabKey">
            <div v-for="card in tab.cards" :key="card.title" class="config-section">
              <div class="config-card__header">
                <h3 class="config-card__title">{{ card.title }}</h3>
              </div>
              <div class="config-card__rows-grid">
                <div v-if="tab.tabKey === 'ai'" class="config-card__row--full bot-avatar-field">
                  <span class="config-setting-name">机器人头像：</span>
                  <div
                    class="bot-avatar-wrap"
                    :class="{ 'bot-avatar-wrap--editable': cardStateMap[card.title]?.editing }"
                    :title="cardStateMap[card.title]?.editing ? '选择头像' : undefined"
                    @click="cardStateMap[card.title]?.editing && (botAvatarDialogVisible = true)"
                  >
                    <v-avatar
                      size="48"
                      :color="botAvatarPreviewUrl ? undefined : 'primary'"
                      :image="botAvatarPreviewUrl"
                      :text="botAvatarPreviewUrl ? undefined : '🤖'"
                      class="bot-avatar"
                    />
                    <div class="bot-avatar-overlay">
                      <v-icon icon="mdi-camera" size="18" color="white" />
                    </div>
                  </div>
                </div>
                <div
                  v-for="item in card.items"
                  :key="item.id"
                  class="config-card__row config-card__row--inline-input"
                  :class="{ 'config-card__row--full': item.editType === 'long_text' }"
                >
                  <div class="config-card__row-left">
                    <span class="config-setting-name">{{ item.comment }}：</span>
                  </div>
                  <div class="config-card__row-right">
                    <template v-if="item.editType === 'boolean'">
                      <div
                        class="config-switch-wrap"
                        :style="{ '--switch-opacity': cardStateMap[card.title]?.editing ? 1 : 0.6 }"
                      >
                        <v-switch
                          :model-value="item.newValue === 'true'"
                          color="primary"
                          hide-details
                          class="config-switch"
                          :style="
                            !cardStateMap[card.title]?.editing
                              ? { pointerEvents: 'none' }
                              : undefined
                          "
                          @update:modelValue="item.newValue = String($event)"
                        />
                      </div>
                    </template>
                    <template v-else-if="item.editType === 'long_text'">
                      <v-textarea
                        v-model="item.newValue"
                        color="primary"
                        variant="outlined"
                        density="compact"
                        hide-details
                        rows="5"
                        :readonly="!cardStateMap[card.title]?.editing"
                        class="config-long-text-input"
                      />
                    </template>
                    <template v-else-if="cardStateMap[card.title]?.editing">
                      <v-text-field
                        v-model="item.newValue"
                        type="text"
                        :inputmode="getInputMode(item)"
                        color="primary"
                        variant="outlined"
                        density="compact"
                        hide-details
                        :rules="getFieldRules(item)"
                        class="config-compact-input"
                      />
                    </template>
                    <span v-else class="value-text">{{ item.newValue }}</span>
                  </div>
                </div>
              </div>
              <div class="config-card__footer">
                <div class="config-card__actions">
                  <template v-if="!cardStateMap[card.title]?.editing">
                    <v-btn
                      color="primary"
                      variant="flat"
                      size="small"
                      @click="startEdit(card.title)"
                    >
                      <v-icon size="16" class="mr-1">mdi-pencil-outline</v-icon>
                      编辑
                    </v-btn>
                  </template>
                  <template v-else>
                    <v-btn
                      color="primary"
                      variant="flat"
                      size="small"
                      :loading="cardStateMap[card.title]?.saving"
                      @click="handleSave(card.title)"
                    >
                      <v-icon size="16" class="mr-1">mdi-content-save-outline</v-icon>
                      保存
                    </v-btn>
                    <v-btn
                      color="grey-darken-1"
                      variant="outlined"
                      size="small"
                      :disabled="cardStateMap[card.title]?.saving"
                      @click="cancelEdit(card.title)"
                    >
                      取消
                    </v-btn>
                  </template>
                </div>
              </div>
            </div>
          </template>
        </template>
      </div>
    </div>

    <!-- 机器人头像选择（子对话框） -->
    <AvatarPickerDialog
      v-model="botAvatarDialogVisible"
      :current-avatar="typeof botAvatarDraft === 'string' ? botAvatarDraft : botAvatar"
      @select="handleBotAvatarSelect"
    />
  </div>
</template>

<script setup lang="ts">
  import AvatarPickerDialog from '@/components/AvatarPickerDialog.vue'
  import { useToast } from '@/composables/useToast'
  import systemConfigService, {
    type ConfigCard,
    type SystemConfigItem,
  } from '@/services/systemConfigService'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import '@styles/common.less'
  import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
  import { useTheme } from 'vuetify'

  interface EditRow extends SystemConfigItem {
    originalValue: string
    newValue: string
  }

  interface CardWithItems extends ConfigCard {
    items: EditRow[]
  }

  interface CardState {
    editing: boolean
    saving: boolean
  }

  /** 图标映射 */
  const TAB_ICON_MAP: Record<string, string> = {
    general: 'mdi-cog-outline',
    storage: 'mdi-database-outline',
    voice: 'mdi-phone-outline',
    ai: 'mdi-robot-outline',
  }

  const tabData = ref<{ tabKey: string; tabTitle: string; cards: CardWithItems[] }[]>([])
  const activeTab = ref('')
  const loading = ref(false)
  const error = ref('')
  const cardStateMap = ref<Record<string, CardState>>({})

  const toast = useToast()
  const theme = useTheme()
  const botAvatarBorderColor = computed(() => theme.current.value.colors.primary)

  // ---- 机器人头像（随 AI 设置卡片保存，选图时仅保留草稿）----
  const botAvatar = ref('')
  const botAvatarDraft = ref<string | File | null>(null)
  const botAvatarDialogVisible = ref(false)
  const botAvatarPreviewUrl = ref<string | undefined>()
  let botAvatarObjectUrl = ''

  const clearBotAvatarDraft = () => {
    if (botAvatarObjectUrl) URL.revokeObjectURL(botAvatarObjectUrl)
    botAvatarObjectUrl = ''
    botAvatarDraft.value = null
    botAvatarPreviewUrl.value = resolveAvatarUrl(botAvatar.value)
  }

  onBeforeUnmount(() => {
    if (botAvatarObjectUrl) URL.revokeObjectURL(botAvatarObjectUrl)
  })

  const loadBotAvatar = async () => {
    try {
      botAvatar.value = await systemConfigService.getBotAvatar()
      botAvatarPreviewUrl.value = resolveAvatarUrl(botAvatar.value)
    } catch {
      // 拉取失败保持空，头像区显示占位
    }
  }

  const handleBotAvatarSelect = (selection: string | File) => {
    if (botAvatarObjectUrl) URL.revokeObjectURL(botAvatarObjectUrl)
    botAvatarObjectUrl = selection instanceof File ? URL.createObjectURL(selection) : ''
    botAvatarDraft.value = selection
    botAvatarPreviewUrl.value =
      selection instanceof File ? botAvatarObjectUrl : resolveAvatarUrl(selection)
  }

  const isMaxSizeConfig = (key: string): boolean => key === 'file.max-size'

  const formatForDisplay = (key: string, rawValue: string): string => {
    if (!isMaxSizeConfig(key)) return rawValue
    const bytes = Number(rawValue)
    if (isNaN(bytes)) return rawValue
    const mb = bytes / 1024 / 1024
    return String(Math.round(mb * 100) / 100)
  }

  const toStorageValue = (key: string, displayValue: string): string => {
    if (!isMaxSizeConfig(key)) return displayValue
    const mb = Number(displayValue)
    if (isNaN(mb)) return displayValue
    return String(Math.round(mb * 1024 * 1024))
  }

  /** 是否数值类配置 */
  const isNumeric = (item: SystemConfigItem): boolean =>
    item.editType === 'integer' || item.editType === 'number'

  const getInputMode = (item: SystemConfigItem): 'numeric' | 'decimal' | undefined => {
    if (!isNumeric(item)) return undefined
    return item.editType === 'integer' ? 'numeric' : 'decimal'
  }

  onMounted(async () => {
    await loadData()
    await loadBotAvatar()
  })

  const loadData = async () => {
    loading.value = true
    error.value = ''
    try {
      const result = await systemConfigService.getAll()
      if (result instanceof Error) {
        error.value = result.message
        return
      }
      tabData.value = result.map((tab) => ({
        tabKey: tab.tabKey,
        tabTitle: tab.tabTitle,
        cards: tab.cards.map((card) => ({
          title: card.title,
          items: card.items.map((item) => {
            const displayValue = formatForDisplay(item.key, item.value)
            return {
              id: item.id,
              key: item.key,
              value: item.value,
              comment: item.comment,
              editType: item.editType,
              originalValue: displayValue,
              newValue: displayValue,
            } as EditRow
          }),
        })),
      }))
      if (!activeTab.value && tabData.value.length > 0) {
        activeTab.value = tabData.value[0].tabKey
      }
    } catch (e: any) {
      error.value = e.message || '加载失败'
    } finally {
      loading.value = false
    }
  }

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

  const getCardItems = (cardTitle: string): EditRow[] => {
    const tab = tabData.value.find((t) => t.tabKey === activeTab.value)
    const card = tab?.cards.find((c) => c.title === cardTitle)
    return card?.items ?? []
  }

  const startEdit = (cardTitle: string) => {
    cardStateMap.value[cardTitle] = { editing: true, saving: false }
    if (activeTab.value === 'ai') clearBotAvatarDraft()
  }

  const cancelEdit = (cardTitle: string) => {
    getCardItems(cardTitle).forEach((item) => {
      item.newValue = item.originalValue
    })
    cardStateMap.value[cardTitle] = { editing: false, saving: false }
    if (activeTab.value === 'ai') clearBotAvatarDraft()
  }

  const handleSave = async (cardTitle: string) => {
    const items = getCardItems(cardTitle)
    for (const item of items) {
      if (!item.newValue || item.newValue.trim() === '') {
        toast.error(`${item.comment}: 值不能为空`)
        return
      }
      const rules = getFieldRules(item)
      for (const rule of rules) {
        const result = rule(item.newValue)
        if (result !== true) {
          toast.error(`${item.comment}: ${result}`)
          return
        }
      }
    }

    cardStateMap.value[cardTitle] = { ...cardStateMap.value[cardTitle], saving: true }
    try {
      const changed = items.filter((row) => row.newValue !== row.originalValue)
      const botAvatarChanged =
        activeTab.value === 'ai' &&
        (botAvatarDraft.value instanceof File ||
          (typeof botAvatarDraft.value === 'string' && botAvatarDraft.value !== botAvatar.value))
      // 一次批量请求保存本 tab 所有变更项，避免逐条保存出现部分成功/失败
      await systemConfigService.updateBatch(
        changed.map((row) => ({ id: row.id, value: toStorageValue(row.key, row.newValue) }))
      )
      const draft = botAvatarDraft.value
      if (botAvatarChanged && draft !== null) {
        toast.error(`暂时不好用`)
        return
        // const avatar =
        //   draft instanceof File
        //     ? await fileService.uploadAvatar(draft, botAvatar.value)
        //     : String(draft)
        // await systemConfigService.updateBotAvatar(avatar)
        // botAvatar.value = avatar
      }
      clearBotAvatarDraft()
      items.forEach((item) => {
        item.originalValue = item.newValue
      })
      cardStateMap.value[cardTitle] = { editing: false, saving: false }
      toast.success(`保存成功（${changed.length + (botAvatarChanged ? 1 : 0)} 项）`)
    } catch (e: any) {
      toast.error(e.message || '保存失败')
    } finally {
      cardStateMap.value[cardTitle] = { ...cardStateMap.value[cardTitle], saving: false }
    }
  }
</script>

<style lang="less" scoped>
  @import '@styles/variables.less';

  .config-panel {
    padding: 16px;
  }

  .config-page-card {
    background: #fff;
    border: 1px solid @border-color;
    border-radius: 8px;
    overflow: hidden;

    &__body {
      padding: 20px;
    }
  }

  .config-tabs :deep(.v-tab) {
    font-weight: normal;
    color: #000;
    transition: color 0.2s ease;

    &--selected {
      color: rgb(var(--v-theme-primary));
      font-weight: 500;
    }
  }
  .config-tabs {
    margin-bottom: 0;
    padding: 0 20px;
    border-bottom: 1px solid @border-color;
  }

  .config-section {
    margin: 0;
    background: #fff;
    border: 1px solid @border-color;
    border-radius: 8px;
    padding: 16px 20px;
  }

  .config-card {
    &__header {
      display: flex;
      align-items: center;
      justify-content: space-between;
      margin-bottom: 24px;
    }

    &__title {
      margin: 0;
      font-size: 1rem;
      font-weight: 600;
      color: @text-color;
    }

    &__rows-grid {
      display: grid;
      grid-template-columns: repeat(2, minmax(0, 1fr));
      align-items: start;
      gap: 24px 40px;
    }

    &__row {
      display: flex;
      flex-direction: column;
      align-items: flex-start;
      gap: 5px;
      min-width: 0;

      &--full {
        grid-column: 1 / -1;
      }

      &-left {
        display: flex;
        align-items: flex-start;
        gap: 12px;
        color: #6b7280;
        font-size: 0.875rem;
        overflow-wrap: anywhere;
      }

      &-right {
        width: 100%;
        min-width: 0;
      }
    }

    &__footer {
      display: flex;
      justify-content: flex-start;
      margin-top: 24px;
    }

    &__actions {
      display: flex;
      align-items: center;
      gap: 8px;
    }
  }

  @media (max-width: 900px) {
    .config-card__rows-grid {
      grid-template-columns: 1fr;
    }
  }

  .config-switch-wrap {
    display: flex;
    align-items: center;
    height: 24px;

    :deep(input:disabled + .v-selection-control__input) {
      opacity: 0.6 !important;
    }
  }

  .config-compact-input {
    width: 100%;
  }

  .config-compact-input :deep(.v-field) {
    height: 32px;
  }

  .config-compact-input :deep(.v-field__input) {
    padding-top: 0;
    font-size: 0.875rem;
  }

  .value-text {
    color: @text-color;
    font-size: 0.875rem;
    overflow-wrap: anywhere;
  }

  .config-long-text-input {
    width: 100%;

    :deep(.v-field__input) {
      font-size: 0.875rem;
      font-family: 'Consolas', 'Monaco', monospace;
      white-space: pre;
      overflow-wrap: normal;
      overflow-x: auto;
      overflow-y: auto;
      resize: vertical;
    }

    :deep(textarea.v-field__input) {
      display: block;
    }
  }

  .config-long-text-input:deep(.v-field--disabled),
  .config-long-text-input:deep(.v-field--readonly) {
    opacity: 1;
  }

  // ---- 机器人头像（AI 设置卡片内联行）----
  .bot-avatar-field {
    display: flex;
    align-items: center;
    gap: 12px;

    .config-setting-name {
      color: #6b7280;
      font-size: 0.875rem;
    }
  }

  .bot-avatar-wrap {
    position: relative;
    width: 48px;
    height: 48px;
    flex-shrink: 0;
    line-height: 0;

    &::after {
      content: '';
      position: absolute;
      inset: 0;
      border: 2px solid v-bind(botAvatarBorderColor);
      border-radius: 4px;
      opacity: 0;
      pointer-events: none;
    }

    &--editable {
      cursor: pointer;

      &::after {
        opacity: 1;
      }

      &:hover .bot-avatar-overlay {
        opacity: 1;
      }
    }
  }

  .bot-avatar {
    width: 100%;
    height: 100%;
    box-shadow: 0 2px 10px rgba(0, 0, 0, 0.18);
  }

  .bot-avatar-overlay {
    position: absolute;
    inset: 0;
    border-radius: 4px;
    background: rgba(0, 0, 0, 0.4);
    display: flex;
    align-items: center;
    justify-content: center;
    opacity: 0;
    transition: opacity 0.18s;
    pointer-events: none;
  }
</style>
