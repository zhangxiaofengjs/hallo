import { reactive } from 'vue'

interface ErrorDialogState {
  visible: boolean
  message: string
  details?: string
  autoClose?: boolean
  autoCloseDelay?: number
}

const errorDialogState = reactive<ErrorDialogState>({
  visible: false,
  message: '',
  details: '',
  autoClose: false,
  autoCloseDelay: 3500,
})

export function useErrorDialog() {
  /**
   * 譏ｾ遉ｺ髞呵ｯｯ蟇ｹ隸晄｡・
   * @param message 髞呵ｯｯ豸域・
   * @param details 隸ｦ扈・漠隸ｯ菫｡諱ｯ・亥庄騾会ｼ・
   * @param options 驟咲ｽｮ騾蛾｡ｹ
   */
  const showError = (
    message: string,
    details?: string,
    options?: {
      autoClose?: boolean
      autoCloseDelay?: number
    }
  ) => {
    errorDialogState.message = message
    errorDialogState.details = details || ''
    errorDialogState.autoClose = options?.autoClose || false
    errorDialogState.autoCloseDelay = options?.autoCloseDelay || 5000
    errorDialogState.visible = true
  }

  /**
   * 髫占酪髞呵ｯｯ蟇ｹ隸晄｡・
   */
  const hideError = () => {
    errorDialogState.visible = false
  }

  /**
   * 莉朱漠隸ｯ蟇ｹ雎｡荳ｭ謠仙叙菫｡諱ｯ蟷ｶ譏ｾ遉ｺ
   * @param error 髞呵ｯｯ蟇ｹ雎｡
   * @param customMessage 閾ｪ螳壻ｹ画ｶ域・・亥庄騾会ｼ・
   */
  const showErrorFromException = (
    error: any,
    customMessage?: string,
    options?: {
      autoClose?: boolean
      autoCloseDelay?: number
    }
  ) => {
    let message = customMessage || '蜿醍函莠・ｸ荳ｪ髞呵ｯｯ'
    let details = ''

    if (error instanceof Error) {
      if (!customMessage) {
        message = error.message || '譛ｪ遏･髞呵ｯｯ'
      }
      details = error.stack || error.toString()
    } else if (typeof error === 'string') {
      if (!customMessage) {
        message = error
      }
      details = error
    } else if (error && typeof error === 'object') {
      // 螟・炊 API 髞呵ｯｯ蜩榊ｺ・
      if (error.response?.data?.message) {
        if (!customMessage) {
          message = error.response.data.message
        }
        details = JSON.stringify(error.response.data, null, 2)
      } else if (error.message) {
        if (!customMessage) {
          message = error.message
        }
        details = JSON.stringify(error, null, 2)
      } else {
        details = JSON.stringify(error, null, 2)
      }
    } else {
      details = String(error)
    }

    showError(message, details, options)
  }

  return {
    errorDialogState,
    showError,
    hideError,
    showErrorFromException,
  }
}

// 蟇ｼ蜃ｺ蜈ｨ螻螳樔ｾ・
export const globalErrorDialog = useErrorDialog()
