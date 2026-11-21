import { expect, test, type Page } from '@playwright/test'
import path from 'node:path'

/**
 * 关键路径 E2E：登录 → 导入 → 确认 → 查询 → 导出。
 * 使用学生演示账号与仓库内的实验安排表样本，验证「确认后才写入」的两阶段导入语义。
 */

const STUDENT_NO = '2024000000'
const PASSWORD = 'Sdu@2026'
const SAMPLE = path.resolve(__dirname, '../../docs/项目总结/用户提供文档/实验安排表.xlsx')

async function login(page: Page) {
  await page.goto('/#/pages/login/index')
  // uni-app H5 的 placeholder 由覆盖层渲染，不是原生属性，改用 textbox 角色定位
  const inputs = page.getByRole('textbox')
  await inputs.nth(0).fill(STUDENT_NO)
  await inputs.nth(1).fill(PASSWORD)
  await page.getByText('进入个人空间').click()
  await expect(page).toHaveURL(/pages\/dashboard/, { timeout: 30_000 })
}

/** 从本地存储读取访问令牌，用于后续接口断言 */
async function accessToken(page: Page): Promise<string> {
  const token = await page.evaluate(() => localStorage.getItem('access_token') ?? '')
  expect(token).not.toBe('')
  return token
}

test('登录成功后进入首页', async ({ page }) => {
  await login(page)
  await expect(page.getByRole('heading', { name: /你好，同学/ })).toBeVisible()
})

test('导入课表 → 确认 → 课表可见 → 导出可用', async ({ page }) => {
  await login(page)

  // 1) 进入导入页并上传实验安排表
  await page.goto('/#/pages/import/index')
  await expect(page.getByText('上传 Excel 或 PDF')).toBeVisible()
  const [chooser] = await Promise.all([
    page.waitForEvent('filechooser'),
    page.getByText('上传 Excel 或 PDF').click(),
  ])
  await chooser.setFiles(SAMPLE)

  // 2) 解析出候选，读取首个课程名称
  await expect(page.getByText('待确认记录')).toBeVisible({ timeout: 40_000 })
  const firstCourse = page.locator('.course-name input').first()
  await expect(firstCourse).toBeVisible()
  const courseName = (await firstCourse.inputValue()).trim()
  expect(courseName).not.toBe('')

  // 3) 确认加入统一课表，状态变为已确认
  await page.getByText('确认加入', { exact: true }).first().click()
  await expect(page.getByText('已确认').first()).toBeVisible({ timeout: 20_000 })

  // 4) 查询：课程已写入课程列表
  const token = await accessToken(page)
  const auth = { Authorization: `Bearer ${token}` }
  const response = await page.request.get('http://localhost:8080/api/courses', { headers: auth })
  expect(response.ok()).toBeTruthy()
  const body = await response.json()
  const matched = (body.data ?? []).find((c: { id: number; courseName: string }) => c.courseName === courseName)
  expect(matched, `课程列表中应包含 ${courseName}`).toBeTruthy()

  // 5) 查询：该课程的课表安排已落库，星期有效
  const scheduleResponse = await page.request.get(
    `http://localhost:8080/api/courses/${matched.id}/schedules`, { headers: auth },
  )
  expect(scheduleResponse.ok()).toBeTruthy()
  const schedules = (await scheduleResponse.json()).data ?? []
  expect(schedules.length).toBeGreaterThan(0)
  expect(schedules[0].weekday).toBeGreaterThanOrEqual(1)
  expect(schedules[0].weekday).toBeLessThanOrEqual(7)

  // 5.1) 统一课表页面可正常打开（数据按学期与周次过滤，这里只验证页面链路可用）
  await page.goto('/#/pages/calendar/index')
  await expect(page.getByText('课程与日程中心')).toBeVisible({ timeout: 20_000 })

  // 6) 导出：综测导出接口在登录态下返回 xlsx
  const exported = await page.request.get('http://localhost:8080/api/assessment/export', { headers: auth })
  expect(exported.ok()).toBeTruthy()
  expect(exported.headers()['content-type']).toContain('spreadsheetml.sheet')
})
