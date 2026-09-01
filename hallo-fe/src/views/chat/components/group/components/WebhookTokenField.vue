<template>
  <v-text-field
    :model-value="webhookEventUrl"
    readonly
    density="compact"
    hide-details
    variant="outlined"
    class="webhook-url-field"
  >
    <template v-slot:append-inner>
      <div class="d-flex align-center webhook-actions">
        <v-btn
          v-if="!webhookTokenRecord"
          icon="mdi-key-plus"
          size="x-small"
          variant="text"
          color="primary"
          :loading="webhookLoading"
          title="取得 Webhook Token"
          @click="handleFetchWebhookToken"
        />
        <template v-else>
          <v-btn
            v-if="webhookPlaintext"
            icon="mdi-content-copy"
            size="x-small"
            variant="text"
            color="primary"
            title="复制调用地址"
            @click="handleCopyWebhookUrl"
          />
          <ConfirmPopover
            title="刷新 Webhook Token"
            message="刷新后旧 Token 立即失效，已配置该 Token 的调用方需要更新。确定刷新吗？"
            @confirm="handleFetchWebhookToken"
          >
            <template v-slot:activator>
              <v-btn
                icon="mdi-refresh"
                size="x-small"
                variant="text"
                color="primary"
                :loading="webhookLoading"
                title="刷新 Webhook Token"
              />
            </template>
          </ConfirmPopover>
          <ConfirmPopover
            title="清空 Webhook Token"
            message="清空后该群组的 Webhook Token 立即失效，此操作不可撤销。确定清空吗？"
            @confirm="handleClearWebhookToken"
          >
            <template v-slot:activator>
              <v-btn
                icon="mdi-delete"
                size="x-small"
                variant="text"
                color="primary"
                :loading="webhookLoading"
                title="清空 Webhook Token"
              />
            </template>
          </ConfirmPopover>
        </template>
      </div>
    </template>
  </v-text-field>
</template>

<script lang="ts" setup>
  import ConfirmPopover from '@/components/ConfirmPopover.vue'
  import { useToast } from '@/composables/useToast'
  import webhookTokenService from '@/services/webhookTokenService'
  import { computed, ref, watch } from 'vue'

  const props = defineProps<{
    groupUid: string
    visible: boolean
  }>()

  const toast = useToast()

  const webhookTokenRecord = ref<{ id: number; caller: string } | null>(null)
  const webhookPlaintext = ref<string | undefined>(undefined)
  const webhookLoading = ref(false)

  const webhookEventUrl = computed(() => {
    if (!webhookTokenRecord.value) return ''
    const token = webhookPlaintext.value ?? '******(只可在获取时查看)'
    return `${window.location.origin}/hallo/api/webhook/event?token=${token}`
  })

  const loadWebhookToken = async () => {
    webhookPlaintext.value = undefined
    try {
      const result = await webhookTokenService.getWebhookToken(props.groupUid)
      webhookTokenRecord.value = result ? { id: result.id, caller: result.caller } : null
    } catch {
      webhookTokenRecord.value = null
    }
  }

  const handleFetchWebhookToken = async () => {
    webhookLoading.value = true
    try {
      const result = await webhookTokenService.issueWebhookToken(props.groupUid)
      webhookTokenRecord.value = { id: result.id, caller: result.caller }
      webhookPlaintext.value = result.token
      toast.success('Webhook Token 已生成')
    } catch (error: any) {
      toast.error(error?.message || 'Webhook Token 生成失败')
    } finally {
      webhookLoading.value = false
    }
  }

  const handleClearWebhookToken = async () => {
    if (!webhookTokenRecord.value) return
    webhookLoading.value = true
    try {
      await webhookTokenService.revokeWebhookToken(webhookTokenRecord.value.id)
      webhookTokenRecord.value = null
      webhookPlaintext.value = undefined
      toast.success('Webhook Token 已清空')
    } catch (error: any) {
      toast.error(error?.message || 'Webhook Token 清空失败')
    } finally {
      webhookLoading.value = false
    }
  }

  const handleCopyWebhookUrl = async () => {
    try {
      await navigator.clipboard.writeText(webhookEventUrl.value)
      toast.success('调用地址已复制')
    } catch {
      toast.error('复制失败，请手动复制')
    }
  }

  watch(
    () => props.visible,
    (val) => {
      if (val) {
        loadWebhookToken()
      } else {
        webhookPlaintext.value = undefined
      }
    },
    { immediate: true }
  )
</script>

<style scoped>
  :deep(.v-field__input) {
    font-family: 'Consolas', 'Monaco', monospace;
    font-size: 12px;
    letter-spacing: 0.3px;
    color: #9e9e9e;
  }

  .webhook-actions :deep(.v-btn) {
    min-width: 0;
    width: 24px;
    height: 24px;
    padding: 0;
    margin: -1px;
    border-radius: 4px;
  }
</style>
