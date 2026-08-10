import { globalToast } from '@/composables/useToast'
import { resolveError } from '@/utils/errorUtil'

class LogUtil {
  constructor(private debug: boolean = true) {}

  /**
   * 记录错误并显示 Toast 提示
   * @param err 错误对象
   * @param showToast 是否显示 Toast，默认为 true
   * @param customMessage 自定义错误消息
   */
  public error(err: any, showToast: boolean = true, customMessage?: string): void {
    if (this.debug) {
      const msg = err instanceof Error ? err.message : String(err)
      console.error(`[错误] ${msg}`)
    }

    if (showToast) {
      globalToast.error(customMessage || resolveError(err))
    }
  }

  /**
   * 记录错误但不抛出异常
   * @param message 错误消息
   */
  public log(message: string, ...args: any[]): void {
    if (this.debug) {
      console.info(`[信息] ${message}`, ...args)
    }
  }

  /**
   * 系统错误
   * @param error
   */
  public sysError(error: any): never {
    console.error('系统错误!' + error)
    //TODO 系统错误不抛出，使用vue错误边界处理
    throw new Error('系统错误!' + error)
  }
}

export default new LogUtil()
