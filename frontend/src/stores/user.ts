import { defineStore } from 'pinia'
import { authApi } from '../api'

export const useUserStore = defineStore('user', {
  state: () => ({
    token: uni.getStorageSync('access_token') as string || '',
    displayName: uni.getStorageSync('display_name') as string || '',
    role: (uni.getStorageSync('role') as 'STUDENT' | 'REVIEWER' | 'ADMIN') || 'STUDENT',
  }),
  getters: {
    isReviewer: (state) => state.role === 'REVIEWER',
    isAdmin: (state) => state.role === 'ADMIN',
  },
  actions: {
    async login(studentNo: string, password: string) {
      const result = await authApi.login(studentNo, password)
      this.token = result.token; this.displayName = result.displayName; this.role = result.role
      uni.setStorageSync('access_token', result.token)
      uni.setStorageSync('refresh_token', result.refreshToken)
      uni.setStorageSync('display_name', result.displayName)
      uni.setStorageSync('role', result.role)
      uni.removeStorageSync('notice_popup_shown')
    },
    async logout() {
      // 先撤销后端刷新令牌（失败不阻塞退出），再清理本地登录态
      const refreshToken = uni.getStorageSync('refresh_token') as string
      if (refreshToken) { try { await authApi.logout(refreshToken) } catch { /* 本地仍需退出 */ } }
      this.token = ''; uni.clearStorageSync(); uni.reLaunch({ url: '/pages/login/index' })
    },
  },
})
