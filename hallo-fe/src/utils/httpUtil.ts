import { useLoginUserStore } from '@/stores/loginUserStore'
import { resolveError } from '@/utils/errorUtil'
import axios, {
  type AxiosInstance,
  type AxiosRequestConfig,
  type AxiosResponse,
  type InternalAxiosRequestConfig,
  AxiosError,
} from 'axios'
import errorService from './logUtil'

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
        if (loginUserStore.loginToken) {
          config.headers = config.headers || {}
          config.headers.Authorization = `Bearer ${loginUserStore.loginToken}`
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
        // 未授权：登录失效，清除本地登录态。
        // App.vue 监听到 user 变化后会自动断开 WebSocket 并跳转登录页
        if (error.response?.status === 401) {
          useLoginUserStore().logout()
        }
        // 调试日志（保留原始错误信息）
        console.error('[请求错误]', error)
        error.message = resolveError(error)
        return Promise.reject(error)
      }
    )
  }

  // GET请求
  public get<T = any>(url: string, config?: InternalAxiosRequestConfig): Promise<T> {
    try {
      // 默认加上当前用户
      return this.instance
        .get<T>(url, config)
        .then((response) => response.data)
        .catch((error) => {
          // 系统错误
          return errorService.sysError(error)
        })
    } catch (error: any) {
      // 系统错误
      return errorService.sysError(error)
    }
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
  public delete<T = any>(url: string, config?: InternalAxiosRequestConfig): Promise<T> {
    return this.instance.delete<T>(url, config).then((response) => response.data)
  }

  // upload请求
  public upload<T = any>(url: string, data?: any, config?: AxiosRequestConfig): Promise<T> {
    return this.instance.post<T>(url, data, config).then((response) => response.data)
  }
}

const httpUtil = new HttpUtil()
export default httpUtil
