import { globalToast } from '@/composables/useToast'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { resolveError } from '@/utils/errorUtil'
import axios, {
  type AxiosInstance,
  type AxiosRequestConfig,
  type AxiosResponse,
  type InternalAxiosRequestConfig,
  AxiosError,
} from 'axios'

class HttpUtil {
  private instance: AxiosInstance

  constructor() {
    // 创建axios实例
    this.instance = axios.create({
      baseURL: '/api', // 通过Vite代理访问后端API
      timeout: 120000,
    })

    // 设置请求拦截器
    this.setupRequestInterceptor()
    // 设置响应拦截器
    this.setupResponseInterceptor()
  }

  // 设置请求拦截器
  private setupRequestInterceptor(): void {
    this.instance.interceptors.request.use(
      (config: InternalAxiosRequestConfig) => {
        const loginUserStore = useLoginUserStore()
        const url = config.url ?? ''
        const isPublicRequest =
          ['/login', '/register', '/register-allow'].includes(url) ||
          url.startsWith('/webhook/event/')
        if (!loginUserStore.loginToken && !isPublicRequest) {
          return Promise.reject(new axios.CanceledError('登录状态已结束'))
        }
        if (loginUserStore.loginToken) {
          config.headers = config.headers || {}
          // 追加token身份
          config.headers.Authorization = `Bearer ${loginUserStore.loginToken}`
        }

        if (loginUserStore.activeSpaceUid) {
          // 追加当前 Space
          config.headers = config.headers || {}
          config.headers['X-Space-Uid'] = loginUserStore.activeSpaceUid
        }
        return config
      },
      (error: AxiosError) => {
        //请求错误
        return Promise.reject(error)
      }
    )
  }
  // 设置响应拦截器
  private setupResponseInterceptor(): void {
    this.instance.interceptors.response.use(
      (response: AxiosResponse) => {
        // 对响应数据做些什么，返回data而不是整个response
        return response
      },
      (error: AxiosError) => {
        if (error.code === 'ERR_CANCELED') return Promise.reject(error)
        // 401：身份失效，或被移出当前空间——后端把这两种情况统一成 401（见 JwtInterceptor）。
        // 两者处理方式相同：清除本地登录态，App.vue 监听到 user 变化后断开 WebSocket 并跳转登录页。
        // 不再读响应体的 code 去分辨二者，一律提示重新登录。
        if (error.response?.status === 401) {
          const loginUserStore = useLoginUserStore()
          // 主动登出后，在途请求可能并发返回 401；Token 已清空时静默结束，避免重复提示。
          if (loginUserStore.loginToken) {
            globalToast.error('请重新登录')
            loginUserStore.logout()
          }
          return Promise.reject(error)
        }
        // 调试日志（保留原始错误信息）
        console.error('[请求错误]', error)
        error.message = resolveError(error)
        return Promise.reject(error)
      }
    )
  }

  // GET请求
  public get<T = any>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return this.instance.get<T>(url, config).then((response) => response.data)
  }

  // POST请求
  public post<T = any>(url: string, data?: any, config?: InternalAxiosRequestConfig): Promise<T> {
    return this.instance.post<T>(url, data, config).then((response) => response.data)
  }

  // PUT请求
  public put<T = any>(url: string, data?: any, config?: InternalAxiosRequestConfig): Promise<T> {
    return this.instance.put<T>(url, data, config).then((response) => response.data)
  }

  // DELETE请求
  public delete<T = any>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return this.instance.delete<T>(url, config).then((response) => response.data)
  }

  // upload请求
  public upload<T = any>(url: string, data?: any, config?: AxiosRequestConfig): Promise<T> {
    return this.instance.post<T>(url, data, config).then((response) => response.data)
  }
}

const httpUtil = new HttpUtil()
export default httpUtil
