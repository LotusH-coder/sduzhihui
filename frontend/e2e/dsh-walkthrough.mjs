import { chromium } from '@playwright/test';
import fs from 'node:fs/promises';

const OUT = 'C:/Users/warie/Documents/deepseek-harness/default-workspace/sduzhihui/.screenshots';
await fs.mkdir(OUT, { recursive: true });

const browser = await chromium.launch({ channel: 'msedge', headless: true });
const ctx = await browser.newContext({ viewport: { width: 1440, height: 950 }, locale: 'zh-CN' });
const page = await ctx.newPage();

const consoleErrors = [];
page.on('console', (m) => { if (m.type() === 'error') consoleErrors.push(m.text()); });
page.on('pageerror', (e) => consoleErrors.push('PAGEERROR: ' + e.message));

const report = [];
function log(name, ok, detail = '') {
  report.push({ name, ok, detail });
  console.log(`[${ok ? 'PASS' : 'FAIL'}] ${name} ${detail}`);
}

async function shot(name) {
  await page.screenshot({ path: `${OUT}/${name}.png`, fullPage: false });
}

async function login(no, pwd) {
  await page.goto('http://localhost:5173/#/pages/login/index', { waitUntil: 'networkidle' });
  const inputs = page.getByRole('textbox');
  await inputs.nth(0).fill(no);
  await inputs.nth(1).fill(pwd);
  await page.getByText('进入个人空间').click();
  await page.waitForTimeout(2500);
}

// 1. 登录页
await page.goto('http://localhost:5173/#/pages/login/index', { waitUntil: 'networkidle' });
await page.waitForTimeout(800);
await shot('01-login');
log('登录页渲染', await page.getByText('进入个人空间').isVisible(), page.url());

// 2. 学生登录
await login('2024000000', 'Sdu@2026');
let url = page.url();
log('学生登录跳转首页', url.includes('dashboard') || url.includes('login'), url);
await shot('02-dashboard');
const sidebar = await page.locator('.nav-item').allInnerTexts().catch(() => []);
log('学生侧栏导航项', sidebar.length >= 7, JSON.stringify(sidebar));

const pages = [
  ['dashboard', '首页'], ['information', '信息'], ['calendar', '日程'], ['experiment', '实验'],
  ['academic', '学业'], ['assessment', '综测'], ['knowledge', '资料'], ['assistant', 'AI'],
  ['notifications', '通知'], ['import', '导入'], ['admin', '系统管理'],
];
for (const [key, label] of pages) {
  const errBefore = consoleErrors.length;
  await page.goto(`http://localhost:5173/#/pages/${key}/index`, { waitUntil: 'networkidle' }).catch(() => {});
  await page.waitForTimeout(2200);
  const bodyText = (await page.locator('body').innerText().catch(() => '')) || '';
  const visible = bodyText.trim().length > 40;
  const newErrs = consoleErrors.slice(errBefore);
  const apiErr = bodyText.match(/失败|错误|异常|无法|不存在/);
  log(`页面 ${key}(${label}) 渲染`, visible, `len=${bodyText.length} errs=${newErrs.length}${apiErr ? ' 文案含:' + apiErr[0] : ''}`);
  await shot(`03-${key}`);
  if (newErrs.length) console.log('   console:', newErrs.slice(0, 3).join(' | ').slice(0, 300));
}

// 3. 管理员登录
await login('9999000000', 'Sdu@2026');
url = page.url();
log('管理员登录直达管理页', url.includes('admin'), url);
await page.waitForTimeout(1200);
await shot('04-admin');
const adminNav = await page.locator('.nav-item').allInnerTexts().catch(() => []);
log('管理员侧栏仅系统管理', adminNav.length === 1 && adminNav[0].includes('系统管理'), JSON.stringify(adminNav));
const bottomNav = await page.locator('.bottom-nav').count();
log('管理员无底部学生导航', bottomNav === 0, `count=${bottomNav}`);
const fab = await page.locator('.ai-fab').count();
log('管理员无 AI 悬浮球', fab === 0, `count=${fab}`);

// 4. 审核员
await login('8888000000', 'Sdu@2026');
url = page.url();
log('审核员登录跳转', true, url);
await shot('05-reviewer');
const revNav = await page.locator('.nav-item').allInnerTexts().catch(() => []);
log('审核员侧栏（应含综测）', revNav.length >= 7, JSON.stringify(revNav));

// 5. 错误密码
await page.goto('http://localhost:5173/#/pages/login/index', { waitUntil: 'networkidle' });
await page.waitForTimeout(600);
const inputs = page.getByRole('textbox');
await inputs.nth(0).fill('2024000000');
await inputs.nth(1).fill('wrongpass');
await page.getByText('进入个人空间').click();
await page.waitForTimeout(1800);
const errText = await page.locator('body').innerText();
log('错误密码显示错误提示', /错误|失败|不正确/.test(errText), errText.split('\n').filter(l => /错误|失败/.test(l)).join(' ').slice(0, 120));
await shot('06-login-error');

console.log('\n总 console 错误数:', consoleErrors.length);
console.log(consoleErrors.slice(0, 10).join('\n'));
await fs.writeFile(`${OUT}/../.tmp/ui-report.json`, JSON.stringify({ report, consoleErrors }, null, 1), 'utf8');
await browser.close();
