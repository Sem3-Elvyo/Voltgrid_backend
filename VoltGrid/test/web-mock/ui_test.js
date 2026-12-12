const { chromium } = require('playwright');
const S = process.argv[2];
const results = [];
const ok = (name, cond, extra = '') => { results.push([cond ? 'PASS' : 'FAIL', name, extra]); };

(async () => {
  const browser = await chromium.launch();
  const ctx = await browser.newContext({ viewport: { width: 1200, height: 900 }, acceptDownloads: true });
  const page = await ctx.newPage();
  const errors = [];
  page.on('pageerror', e => errors.push('pageerror: ' + e.message));
  page.on('console', m => { if (m.type() === 'error' && !/status of 4\d\d/.test(m.text())) errors.push('console: ' + m.text()); });
  const toastText = async () => (await page.locator('.toast').allTextContents()).join(' | ');
  const clearToasts = () => page.evaluate(() => document.querySelectorAll('.toast').forEach(t => t.remove()));

  await page.goto('http://localhost:8099/');
  ok('login screen shown', await page.locator('#auth').isVisible());
  // wrong password
  await page.fill('#loginForm [name=email]', 'demo@voltgrid.com'); await page.fill('#loginForm [name=password]', 'nope');
  await page.click('#loginForm button.btn.primary');
  await page.waitForFunction(() => document.querySelector('#authError').textContent.length > 0);
  ok('wrong password shows error', /Wrong email/.test(await page.textContent('#authError')));
  // demo login
  await page.click('[data-who=driver]'); await page.click('#loginForm button.btn.primary');
  await page.waitForSelector('#app:not([hidden])');
  ok('driver logged in, wallet chip', /1,200\.00/.test(await page.textContent('#walletChip')), await page.textContent('#walletChip'));

  // stations + escaping
  await page.waitForSelector('.station');
  const html = await page.innerHTML('#stationList');
  ok('station name is escaped (no injected <b>)', !html.includes('<b>Central</b>') && html.includes('&lt;b&gt;Central'));
  await page.screenshot({ path: S + '/shot_stations.png' });
  await page.click('[data-act=stationDetail][data-id="1"]');
  await page.waitForSelector('#modal:not([hidden]) h2');
  ok('review text with <script> is escaped', !(await page.innerHTML('#modalBody')).includes('<script>alert'));
  await page.keyboard.press('Escape');
  ok('Escape closes modal', await page.locator('#modal').isHidden());

  // wallet
  await page.click('nav [data-view=wallet]');
  await page.waitForSelector('#payList');
  ok('unpaid session listed', (await page.textContent('#view')).includes('Sessions waiting for payment'));
  // top-up by UPI
  await page.fill('form[data-form=topup] [name=amount]', '300'); await page.fill('form[data-form=topup] [name=upiId]', 'ravi@upi');
  await page.click('form[data-form=topup] button.btn.primary');
  await page.waitForFunction(() => /Payment successful/.test(document.body.innerText));
  ok('UPI top-up success toast with receipt', /Receipt VG/.test(await toastText()));
  await page.waitForFunction(() => /1,500\.00/.test(document.querySelector('#walletChip').textContent));
  ok('wallet chip updated to 1,500.00', true);
  await clearToasts();
  // declined UPI
  await page.fill('form[data-form=topup] [name=upiId]', 'fail@upi');
  await page.click('form[data-form=topup] button.btn.primary');
  await page.waitForSelector('.toast.bad');
  ok('declined UPI shows bank message', /declined/.test(await toastText()));
  await page.waitForFunction(() => document.querySelector('#payList').innerText.includes('FAILED'));
  ok('FAILED payment appears in My payments', true);
  await clearToasts();
  // card tab: bad number
  await page.click('form[data-form=topup] [data-method=CARD]');
  ok('card pane visible, UPI hidden', await page.locator('[data-pane=CARD]').first().isVisible() && await page.locator('[data-pane=UPI]').first().isHidden());
  await page.fill('form[data-form=topup] [name=cardNumber]', '1234123412341234');
  ok('card number auto-spaced', (await page.inputValue('form[data-form=topup] [name=cardNumber]')) === '1234 1234 1234 1234');
  await page.fill('form[data-form=topup] [name=expiry]', '0830'); ok('expiry auto-slash', (await page.inputValue('form[data-form=topup] [name=expiry]')) === '08/30');
  await page.fill('form[data-form=topup] [name=cvv]', '123');
  await page.click('form[data-form=topup] button.btn.primary');
  await page.waitForSelector('.toast.bad');
  ok('bad card number message', /not valid/.test(await toastText()));
  await clearToasts();
  // good card
  await page.fill('form[data-form=topup] [name=cardNumber]', '4242424242424242');
  await page.click('form[data-form=topup] button.btn.primary');
  await page.waitForFunction(() => /Payment successful/.test(document.body.innerText));
  await page.waitForFunction(() => /2,000\.00/.test(document.querySelector('#walletChip').textContent));
  ok('card top-up works, wallet 2,000.00', true);
  await page.screenshot({ path: S + '/shot_wallet.png', fullPage: true });
  // CSV receipt download
  const [dl] = await Promise.all([page.waitForEvent('download'), page.locator('[data-act=receiptCsv]').first().click()]);
  const fs = require('fs'); const p = await dl.path(); const txt = fs.readFileSync(p, 'utf8');
  ok('CSV receipt downloads as Field,Value file', /^Field,Value/.test(txt) && /payment_VG/.test(dl.suggestedFilename()), dl.suggestedFilename());
  // pay unpaid by wallet
  await clearToasts();
  await page.click('[data-act=payDialog]');
  await page.waitForSelector('#modal:not([hidden]) form[data-form=payUnpaid]');
  ok('pay dialog offers Wallet, UPI, Card', (await page.locator('#modalBody .seg button').allTextContents()).join(',') === 'Wallet,UPI,Card');
  await page.screenshot({ path: S + '/shot_paydialog.png' });
  await page.click('#modalBody button.btn.primary');
  await page.waitForFunction(() => /Paid .*576\.00/.test(document.body.innerText));
  ok('unpaid session paid from wallet', true);
  await page.waitForFunction(() => /1,424\.00/.test(document.querySelector('#walletChip').textContent));
  ok('wallet chip 1,424.00 after pay-later', true);
  ok('unpaid box is gone', !(await page.textContent('#view')).includes('Sessions waiting for payment'));
  // history + charging screens
  await page.click('nav [data-view=history]'); await page.waitForSelector('.stat');
  ok('history shows receipt buttons now', await page.locator('[data-act=receiptTxt]').count() === 2);
  await page.click('nav [data-view=charge]'); await page.waitForSelector('form[data-form=startCharge]');
  await page.fill('[name=promo]', 'BADCODE'); await page.click('form[data-form=startCharge] button.btn.primary');
  await page.waitForSelector('.toast.bad'); ok('bad promo code shows server message', /Unknown promo/.test(await toastText()));
  await clearToasts();
  await page.fill('[name=promo]', 'GREEN5'); await page.click('form[data-form=startCharge] button.btn.primary');
  await page.waitForSelector('#chSoc'); ok('charging screen with live status', true);
  await page.screenshot({ path: S + '/shot_charging.png' });
  await page.click('[data-act=stopCharge]'); await page.waitForSelector('form[data-form=startCharge]');
  ok('stop returns to start form', true);

  // admin
  await page.click('[data-act=logout]'); await page.waitForSelector('#auth:not([hidden])');
  await page.click('[data-who=admin]'); await page.click('#loginForm button.btn.primary'); await page.waitForSelector('#app:not([hidden])');
  await page.click('nav [data-view=a_payments]'); await page.waitForSelector('.stat');
  ok('admin payments report shows failed count 1', /1\s*Failed/.test((await page.textContent('#view')).replace(/\s+/g, ' ')) || (await page.locator('.stat').nth(1).innerText()).includes('1'));
  const [dl2] = await Promise.all([page.waitForEvent('download'), page.click('[data-act=paymentsCsv]')]);
  ok('admin exports payments.csv', dl2.suggestedFilename() === 'payments.csv');
  await page.screenshot({ path: S + '/shot_admin_payments.png', fullPage: true });
  await page.click('nav [data-view=a_sessions]'); await page.waitForSelector('[data-act=refund]');
  ok('refund button only on refundable sessions', await page.locator('[data-act=refund]').count() === 2);
  page.once('dialog', d => d.accept());
  await page.click('[data-act=refund]');
  await page.waitForFunction(() => /Refunded .*288\.00/.test(document.body.innerText));
  ok('refund done', true);
  await page.waitForFunction(() => document.querySelectorAll('[data-act=refund]').length === 1);
  ok('refunded session no longer refundable (1 left)', true);
  // driver cannot call admin api
  const r = await page.evaluate(async () => { const t = 'tok1'; const x = await fetch('/api/admin/users', { method: 'POST', headers: { 'X-Token': t } }); return x.status; });
  ok('driver token gets 403 on admin API', r === 403, String(r));

  // mobile layout
  const m = await browser.newContext({ viewport: { width: 390, height: 800 } }); const mp = await m.newPage();
  await mp.goto('http://localhost:8099/'); await mp.click('[data-who=driver]'); await mp.click('#loginForm button.btn.primary'); await mp.waitForSelector('.station');
  await mp.click('nav [data-view=wallet]'); await mp.waitForSelector('#payList');
  const overflow = await mp.evaluate(() => document.documentElement.scrollWidth > window.innerWidth + 1);
  ok('no horizontal page scroll on phone width (wallet)', !overflow);
  await mp.screenshot({ path: S + '/shot_mobile_wallet.png' });

  ok('no JS errors / console errors', errors.length === 0, errors.join(' ; '));
  await browser.close();
  for (const r of results) console.log(r.join('  '));
  console.log(results.filter(r => r[0] === 'FAIL').length ? 'SOME FAILED' : 'ALL PASSED', `(${results.length} checks)`);
})().catch(e => { console.error('TEST CRASH', e); process.exit(1); });
