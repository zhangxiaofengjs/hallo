import loginService from '@/services/loginService'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useUnreadSpaceStore } from '@/stores/unreadSpaceStore'
import type { UserLogin } from '@/types/login'

/**
 * 登录态唯一入口：账号密码登录与 token 自动登录都在此落地。
 * 顺序：先落 token，再用登录响应直接装配（spaces 与激活空间都由后端随登录返回并甄别过，
 * 不再二次请求）。setUser 触发 App.vue 建连，握手要带 X-Space-Uid。
 * 零空间由后端直接拒掉（登录失败），失败清干净再抛。
 * 不管路由跳转与错误呈现，由调用方决定。
 */
export const useLogin = () => {
  const loginUserStore = useLoginUserStore()

  /** 失败先清干净再抛，避免「有 token 没 user」残态 */
  const applyLogin = async (auth: UserLogin): Promise<void> => {
    loginUserStore.setLoginToken(auth.token)
    try {
      loginUserStore.setUser({ ...auth.user, spaces: auth.spaces })
      loginUserStore.applySpaces(auth.spaces, auth.activeSpaceUid)
      // 未读角标快照随登录落地（激活空间置 0）
      useUnreadSpaceStore().applySnapshot(auth.spaces, loginUserStore.activeSpaceUid)
    } catch (error) {
      loginUserStore.logout()
      throw error
    }
  }

  /** 账号密码登录：把前端记住的当前空间带给后端甄别 */
  const login = async (username: string, password: string): Promise<void> => {
    const auth = await loginService.login(
      username,
      password,
      loginUserStore.activeSpaceUid ?? undefined
    )
    await applyLogin(auth)
  }

  /** 免密 token 登录：刷新页面后凭本地 token 自动登录 */
  const loginWithToken = async (userToken: string): Promise<void> => {
    const auth = await loginService.loginWithToken(
      userToken,
      loginUserStore.activeSpaceUid ?? undefined
    )
    await applyLogin(auth)
  }

  return { login, loginWithToken }
}
