import { beforeEach, describe, expect, it, vi } from 'vitest'
import { request } from '../http'

/** 记录每次请求的配置，便于断言 URL、请求头与重试次数 */
type CapturedOptions = {
  url: string
  method?: string
  header?: Record<string, string>
  data?: unknown
  success: (result: { statusCode: number; data: unknown }) => void
  fail: (error: unknown) => void
}

const storage = new Map<string, unknown>()
let captured: CapturedOptions[] = []
let handler: (options: CapturedOptions) => void
let relaunched: string[] = []

// http.ts 只在调用时访问全局 uni，因此可在此处注入测试替身
;(globalThis as unknown as { uni: unknown }).uni = {
  getStorageSync: (key: string) => storage.get(key) ?? '',
  setStorageSync: (key: string, value: unknown) => storage.set(key, value),
  clearStorageSync: () => storage.clear(),
  request: (options: CapturedOptions) => {
    captured.push(options)
    handler(options)
  },
  reLaunch: (options: { url: string }) => relaunched.push(options.url),
}

const ok = (data: unknown, statusCode = 200) => ({ statusCode, data: { code: 0, message: 'ok', data } })

describe('request', () => {
  beforeEach(() => {
    storage.clear()
    captured = []
    relaunched = []
    handler = () => {
      throw new Error('未设置请求处理器')
    }
  })

  it('拼接基础地址并携带访问令牌，成功后返回业务数据', async () => {
    storage.set('access_token', 'token-1')
    handler = (options) => options.success(ok([{ id: 1 }]))

    const result = await request<{ id: number }[]>({ url: '/tasks', method: 'GET' })

    expect(result).toEqual([{ id: 1 }])
    expect(captured[0].url).toBe('/api/tasks')
    expect(captured[0].header?.Authorization).toBe('Bearer token-1')
    expect(captured[0].header?.['Content-Type']).toBe('application/json')
  })

  it('未登录时不携带 Authorization 请求头', async () => {
    handler = (options) => options.success(ok(null))

    await request<void>({ url: '/semesters', method: 'GET' })

    expect(captured[0].header?.Authorization).toBeUndefined()
  })

  it('业务码非 0 时抛出后端错误信息', async () => {
    handler = (options) => options.success({ statusCode: 200, data: { code: 1001, message: '参数错误', data: null } })

    await expect(request({ url: '/courses', method: 'GET' })).rejects.toThrow('参数错误')
  })

  it('网络失败时统一提示网络异常', async () => {
    handler = (options) => options.fail(new Error('timeout'))

    await expect(request({ url: '/tasks', method: 'GET' })).rejects.toThrow('网络异常，请稍后重试')
  })

  it('401 时刷新令牌并仅重试一次', async () => {
    storage.set('access_token', 'expired-token')
    storage.set('refresh_token', 'refresh-1')

    let token = 'expired-token'
    handler = (options) => {
      if (options.url === '/api/auth/refresh') {
        expect(options.data).toEqual({ refreshToken: 'refresh-1' })
        token = 'fresh-token'
        storage.set('access_token', token)
        storage.set('refresh_token', 'refresh-2')
        options.success(ok({ token: 'fresh-token', refreshToken: 'refresh-2' }))
        return
      }
      if (options.header?.Authorization === 'Bearer expired-token') {
        options.success({ statusCode: 401, data: { code: 401, message: '令牌过期', data: null } })
        return
      }
      options.success(ok({ id: 9 }))
    }

    const result = await request<{ id: number }>({ url: '/tasks', method: 'GET' })

    expect(result).toEqual({ id: 9 })
    expect(captured.map((item) => item.url)).toEqual(['/api/tasks', '/api/auth/refresh', '/api/tasks'])
    expect(captured[2].header?.Authorization).toBe('Bearer fresh-token')
    expect(storage.get('access_token')).toBe('fresh-token')
    expect(storage.get('refresh_token')).toBe('refresh-2')
  })

  it('刷新失败时清除登录态并跳转登录页', async () => {
    storage.set('access_token', 'expired-token')
    storage.set('refresh_token', 'refresh-1')

    handler = (options) => {
      if (options.url === '/api/auth/refresh') {
        options.success({ statusCode: 401, data: { code: 401, message: '刷新令牌失效', data: null } })
        return
      }
      options.success({ statusCode: 401, data: { code: 401, message: '令牌过期', data: null } })
    }

    await expect(request({ url: '/tasks', method: 'GET' })).rejects.toThrow('登录已过期，请重新登录')
    expect(storage.size).toBe(0)
    expect(relaunched).toEqual(['/pages/login/index'])
  })

  it('无刷新令牌时不发起刷新请求，直接返回登录过期', async () => {
    storage.set('access_token', 'expired-token')
    handler = (options) => options.success({ statusCode: 401, data: { code: 401, message: '令牌过期', data: null } })

    await expect(request({ url: '/tasks', method: 'GET' })).rejects.toThrow('登录已过期，请重新登录')
    expect(captured.map((item) => item.url)).toEqual(['/api/tasks'])
    expect(relaunched).toEqual(['/pages/login/index'])
  })

  it('刷新接口自身返回 401 时不重复刷新，直接清理登录态', async () => {
    storage.set('access_token', 'expired-token')
    handler = (options) => options.success({ statusCode: 401, data: { code: 401, message: '登录已过期', data: null } })

    await expect(request({ url: '/auth/logout', method: 'POST' })).rejects.toThrow('登录已过期')
    expect(captured.map((item) => item.url)).toEqual(['/api/auth/logout'])
    expect(storage.size).toBe(0)
  })
})
