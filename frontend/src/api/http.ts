import type { ApiResponse, LoginResult } from '../types/api'

const BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api'

/** 并发 401 时只发起一次刷新，其余请求等待同一结果 */
let refreshing: Promise<LoginResult> | null = null

async function refreshSession(): Promise<LoginResult> {
  if (!refreshing) {
    refreshing = new Promise<LoginResult>((resolve, reject) => {
      const refreshToken = uni.getStorageSync('refresh_token') as string
      if (!refreshToken) { reject(new Error('登录已过期')); return }
      uni.request({
        url: `${BASE_URL}/auth/refresh`,
        method: 'POST',
        header: { 'Content-Type': 'application/json' },
        data: { refreshToken },
        success: (response) => {
          const body = response.data as ApiResponse<LoginResult>
          if (response.statusCode >= 200 && response.statusCode < 300 && body.code === 0) {
            uni.setStorageSync('access_token', body.data.token)
            uni.setStorageSync('refresh_token', body.data.refreshToken)
            resolve(body.data)
          } else reject(new Error(body?.message || '登录已过期'))
        },
        fail: () => reject(new Error('网络异常，请稍后重试')),
      })
    }).finally(() => { refreshing = null })
  }
  return refreshing
}

function clearSessionAndRedirect() {
  uni.clearStorageSync()
  uni.reLaunch({ url: '/pages/login/index' })
}

export async function request<T>(options: UniApp.RequestOptions): Promise<T> {
  const send = (): Promise<UniApp.RequestSuccessCallbackResult> => new Promise((resolve, reject) => {
    const token = uni.getStorageSync('access_token')
    uni.request({
      ...options,
      url: `${BASE_URL}${options.url}`,
      header: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}), ...options.header },
      success: resolve,
      fail: reject,
    })
  })

  let response: UniApp.RequestSuccessCallbackResult
  try { response = await send() }
  catch { throw new Error('网络异常，请稍后重试') }

  // 访问令牌过期：尝试用刷新令牌续期后重试一次；刷新接口本身失败则直接跳登录
  let body = response.data as ApiResponse<T>
  if (response.statusCode === 401 && !options.url.startsWith('/auth/')) {
    try {
      await refreshSession()
      try { response = await send() }
      catch { throw new Error('网络异常，请稍后重试') }
      body = response.data as ApiResponse<T>
    } catch {
      clearSessionAndRedirect()
      throw new Error('登录已过期，请重新登录')
    }
  }

  if (response.statusCode >= 200 && response.statusCode < 300 && body.code === 0) return body.data
  if (response.statusCode === 401) clearSessionAndRedirect()
  throw new Error(body?.message || '请求失败')
}
