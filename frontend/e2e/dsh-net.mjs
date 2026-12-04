import { chromium } from '@playwright/test';
const browser = await chromium.launch({ channel: 'msedge', headless: true });
const ctx = await browser.newContext({ viewport: { width: 1440, height: 950 }, locale: 'zh-CN' });
const page = await ctx.newPage();
const net = [];
page.on('response', async (r) => {
  const u = r.url();
  if (u.includes('/api/')) net.push(`${r.status()} ${r.request().method()} ${u.replace('http://localhost:5173','')}`);
});
page.on('console', (m) => { if (m.type() === 'error') net.push('CONSOLE: ' + m.text()); });

await page.goto('http://localhost:5173/#/pages/login/index', { waitUntil: 'networkidle' });
const inputs = page.getByRole('textbox');
await inputs.nth(0).fill('2024000000');
await inputs.nth(1).fill('Sdu@2026');
await page.getByText('进入个人空间').click();
await page.waitForTimeout(2500);

for (const key of ['knowledge', 'assessment', 'academic', 'import']) {
  net.length = 0;
  await page.goto(`http://localhost:5173/#/pages/${key}/index`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(2500);
  const txt = await page.locator('body').innerText();
  const errLines = txt.split('\n').filter(l => /失败|错误|异常|无法/.test(l));
  console.log(`\n### ${key}  errLines=${JSON.stringify(errLines).slice(0,200)}`);
  console.log(net.filter(x => !/ 200 /i.test(x)).join('\n'));
}
await browser.close();
