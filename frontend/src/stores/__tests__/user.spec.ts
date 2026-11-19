import { beforeEach, describe, expect, it, vi } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'

/** 模拟 uni 全局对象中的存储与路由方法 */
const storage = new Map<string, unknown>()
let relaunched: string[] = []

function installUni() {
  ;(globalThis as unknown as { uni: unknown }).uni = {
    getStorageSync: (key: string) => storage.get(key) ?? '',
    setStorageSync: (key: string, value: unknown) => storage.set(key, value),
    removeStorageSync: (key: string) => storage.delete(key),
    clearStorageSync: () => storage.clear(),
    reLaunch: (options: { url: string }) => relaunched.push(options.url),
  }
}

// 先安装 uni 全局对象，再 import store
installUni()

const mockLogin = vi.fn()
const mockLogout = vi.fn()
vi.mock('../../api', () => ({
  authApi: { login: mockLogin, logout: mockLogout },
}))

// vi.mock 提升后会先注册 authApi mock，这里再 import store 才能拿到 mock 版本
const { useUserStore } = await import('../user')

describe('useUserStore', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    storage.clear()
    relaunched = []
    mockLogin.mockReset()
    mockLogout.mockReset()
  })

  it('初始状态从本地存储读取令牌、昵称和角色', () => {
    storage.set('access_token', 'stored-token')
    storage.set('display_name', '已缓存学生')
    storage.set('role', 'STUDENT')

    const store = useUserStore()

    expect(store.token).toBe('stored-token')
    expect(store.displayName).toBe('已缓存学生')
    expect(store.role).toBe('STUDENT')
  })

  it('本地无缓存时初始角色默认为 STUDENT 且令牌为空', () => {
    const store = useUserStore()

    expect(store.token).toBe('')
    expect(store.displayName).toBe('')
    expect(store.role).toBe('STUDENT')
  })

  it('isReviewer 和 isAdmin getter 根据角色返回', () => {
    const studentStore = useUserStore()
    studentStore.role = 'STUDENT'
    expect(studentStore.isReviewer).toBe(false)
    expect(studentStore.isAdmin).toBe(false)

    const reviewerStore = useUserStore()
    reviewerStore.role = 'REVIEWER'
    expect(reviewerStore.isReviewer).toBe(true)
    expect(reviewerStore.isAdmin).toBe(false)

    const adminStore = useUserStore()
    adminStore.role = 'ADMIN'
    expect(adminStore.isReviewer).toBe(false)
    expect(adminStore.isAdmin).toBe(true)
  })

  it('login 成功后写入状态并持久化到本地存储，清除弹窗标记', async () => {
    mockLogin.mockResolvedValue({
      token: 'new-access',
      refreshToken: 'new-refresh',
      userId: 1,
      studentNo: '2024000000',
      displayName: '测试学生',
      role: 'STUDENT',
    })
    storage.set('notice_popup_shown', true)

    const store = useUserStore()
    await store.login('2024000000', 'Sdu@2026')

    expect(mockLogin).toHaveBeenCalledWith('2024000000', 'Sdu@2026')
    expect(store.token).toBe('new-access')
    expect(store.displayName).toBe('测试学生')
    expect(store.role).toBe('STUDENT')
    expect(storage.get('access_token')).toBe('new-access')
    expect(storage.get('refresh_token')).toBe('new-refresh')
    expect(storage.get('display_name')).toBe('测试学生')
    expect(storage.get('role')).toBe('STUDENT')
    expect(storage.has('notice_popup_shown')).toBe(false)
  })

  it('logout 先调用后端刷新令牌撤销，再清理本地存储并跳转登录页', async () => {
    storage.set('access_token', 'valid-token')
    storage.set('refresh_token', 'valid-refresh')
    storage.set('display_name', '测试学生')
    storage.set('role', 'STUDENT')
    mockLogout.mockResolvedValue(undefined)

    const store = useUserStore()
    store.token = 'valid-token'
    await store.logout()

    expect(mockLogout).toHaveBeenCalledWith('valid-refresh')
    expect(store.token).toBe('')
    expect(storage.size).toBe(0)
    expect(relaunched).toEqual(['/pages/login/index'])
  })

  it('logout 后端撤销失败时仍能退出本地登录态（网络故障不阻塞）', async () => {
    storage.set('refresh_token', 'broken-refresh')
    mockLogout.mockRejectedValue(new Error('network down'))

    const store = useUserStore()
    store.token = 'some-token'
    await store.logout()

    expect(mockLogout).toHaveBeenCalledWith('broken-refresh')
    expect(store.token).toBe('')
    expect(storage.size).toBe(0)
    expect(relaunched).toEqual(['/pages/login/index'])
  })

  it('logout 本地无刷新令牌时直接清理存储，不调用后端', async () => {
    storage.delete('refresh_token')
    mockLogout.mockRejectedValue(new Error('不应被调用'))

    const store = useUserStore()
    store.token = 'orphan-token'
    await store.logout()

    expect(mockLogout).not.toHaveBeenCalled()
    expect(store.token).toBe('')
    expect(storage.size).toBe(0)
    expect(relaunched).toEqual(['/pages/login/index'])
  })
})
