/**
 * 将错误对象解析为用户可读的中文消息
 */
export function resolveError(error: any): string {
  // Axios 错误：通过 code 字段区分
  const code = error?.code
  if (code === 'ERR_NETWORK') {
    return '无法连接服务器，请检查网络'
  }
  if (code === 'ECONNABORTED') {
    return '请求超时，请稍后重试'
  }
  // 有响应但状态码非 2xx
  if (error?.response) {
    const status = error.response.status
    if (status === 500 || status === 502 || status === 503) {
      return '服务器出现错误，请稍后重试'
    }
    // 尝试取后端返回的 message
    const data = error.response.data
    if (data?.message) return data.message
    return `请求失败（${status}）`
  }
  // BizError 或其他已有中文消息
  if (error?.message) return error.message
  return '发生未知错误，请重试'
}
