import { create } from 'zustand'
import { api, tokenStore } from '@/lib/api'
import type { UserVO } from '@/types'

interface AuthState {
  user: UserVO | null
  /** 首次拉取用户信息是否完成。未完成时不做登录态判断，避免闪烁 */
  ready: boolean
  login: (username: string, password: string) => Promise<void>
  register: (username: string, password: string, nickname?: string) => Promise<void>
  logout: () => void
  /** 应用启动与登录后调用，用本地令牌换取当前用户 */
  fetchMe: () => Promise<void>
}

export const useAuth = create<AuthState>((set, get) => ({
  user: null,
  ready: false,

  async login(username, password) {
    const token = await api.post<string>('/api/user/login', { username, password }, false)
    tokenStore.set(token)
    await get().fetchMe()
  },

  async register(username, password, nickname) {
    await api.post<number>('/api/user/register', { username, password, nickname }, false)
    await get().login(username, password)
  },

  logout() {
    tokenStore.clear()
    set({ user: null })
  },

  async fetchMe() {
    if (!tokenStore.get()) {
      set({ user: null, ready: true })
      return
    }
    try {
      const user = await api.get<UserVO>('/api/user/me')
      set({ user, ready: true })
    } catch {
      // 令牌失效或过期：清掉本地状态，按未登录处理。
      // 不在这里跳转登录页 —— 浏览类页面本来就允许匿名访问。
      tokenStore.clear()
      set({ user: null, ready: true })
    }
  },
}))
