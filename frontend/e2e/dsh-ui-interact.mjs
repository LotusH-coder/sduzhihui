import { chromium } from '@playwright/test';
import fs from 'node:fs/promises';
const OUT = 'C:/Users/warie/Documents/deepseek-harness/default-workspace/sduzhihui/.screenshots';
const browser = await chromium.launch({ channel: 'msedge', headless: true });
const ctx = await browser.newContext({ viewport: { width: 1440, height: 950 }, locale: 'zh-CN' });
const page = await ctx.newPage();
const errs = [];
page.on('pageerror', e => errs.push('PAGEERROR ' + e.message));
page.on('console', m => { if (m.type() === 'error') errs.push('CONSOLE ' + m.text()); });

async function login(no) {
  await page.goto('http://localhost:5173/#/pages/login/index', { waitUntil: 'networkidle' });
  const inputs = page.getByRole('textbox');
  await inputs.nth(0).fill(no);
  await inputs.nth(1).fill('Sdu@2026');
  await page.getByText('进入个人空间').click();
  await page.waitForTimeout(2500);
}
function r(name, ok, d='') { console.log(`[${ok?'PASS':'FAIL'}] ${name} ${d}`); }

// ===== 学生：综测录入对话框 =====
await login('2024000000');
await page.goto('http://localhost:5173/#/pages/assessment/index', { waitUntil: 'networkidle' });
await page.waitForTimeout(2000);
await page.getByText('+ 录入综测记录').click().catch(()=>{});
await page.waitForTimeout(900);
const dialogText = await page.locator('body').innerText();
r('综测录入对话框打开', /计分项目|素质类别|类别/.test(dialogText), dialogText.split('\n').slice(-14).join(' | ').slice(0, 260));
await page.screenshot({ path: `${OUT}/10-assessment-dialog.png` });
// 关闭
await page.keyboard.press('Escape').catch(()=>{});

// ===== 学生：实验页新建课程 =====
await page.goto('http://localhost:5173/#/pages/experiment/index', { waitUntil: 'networkidle' });
await page.waitForTimeout(1800);
await page.getByText('+ 新建课程').click().catch(()=>{});
await page.waitForTimeout(700);
const expText = await page.locator('body').innerText();
r('实验页新建课程对话框', /课程名称/.test(expText), expText.split('\n').slice(-12).join(' | ').slice(0, 220));
await page.screenshot({ path: `${OUT}/11-experiment-dialog.png` });

// ===== 学生：导入页上传（选择文件） =====
await page.goto('http://localhost:5173/#/pages/import/index', { waitUntil: 'networkidle' });
await page.waitForTimeout(1500);
const chooserPromise = page.waitForEvent('filechooser', { timeout: 6000 }).catch(() => null);
await page.getByText('上传 Excel 或 PDF').click().catch(()=>{});
const chooser = await chooserPromise;
if (chooser) {
  await chooser.setFiles('C:/Users/warie/Documents/deepseek-harness/default-workspace/sduzhihui/x/docs/项目总结/用户提供文档/实验安排表.xlsx');
  await page.waitForTimeout(6000);
  const t = await page.locator('body').innerText();
  r('导入页上传后出现候选', /待确认|确认加入|课程候选|行/.test(t), t.split('\n').filter(l=>l.trim()).slice(0,12).join(' | ').slice(0,300));
  await page.screenshot({ path: `${OUT}/12-import-candidates.png`, fullPage: false });
} else r('导入页上传后出现候选', false, '未触发文件选择器');

// ===== 管理员：新建学生账号 UI =====
await ctx.clearCookies();
await page.evaluate(() => localStorage.clear()).catch(()=>{});
await login('9999000000');
await page.waitForTimeout(1500);
const adminText = await page.locator('body').innerText();
r('管理员页加载学生列表', /学生账号管理/.test(adminText) && adminText.length > 200, `len=${adminText.length}`);
await page.screenshot({ path: `${OUT}/13-admin-full.png`, fullPage: true });

console.log('\n错误汇总:', errs.length ? errs.slice(0,6).join(' | ') : '无');
await browser.close();
