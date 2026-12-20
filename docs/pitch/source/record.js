// Records the live app, pacing each step to the length of its narration line.
// Writes demo.webm and timeline.json (when each narration line should start, in seconds from video start).
const { chromium } = require('playwright');
const fs = require('fs');
const DIR = '/tmp/claude-0/s/512451722531/scratchpad/video/';
const manifest = JSON.parse(fs.readFileSync(DIR + 'audio/manifest.json'));
const dur = manifest.demo.map((d) => d.seconds);

const KYC = 'Dear customer, your Paytm KYC has expired and your wallet will be blocked today. Update now at paytm-kyc-update.co/verify to avoid suspension.';
const QR = 'upi://pay?pa=sharmamedicals@paytm&pn=Ramesh%20Kumar&am=4999&tn=Refund';

(async () => {
  const browser = await chromium.launch();
  const context = await browser.newContext({
    viewport: { width: 1280, height: 720 },
    recordVideo: { dir: DIR + 'rec/', size: { width: 1280, height: 720 } },
  });
  const t0 = Date.now();
  const page = await context.newPage();
  const now = () => (Date.now() - t0) / 1000;
  const sleep = (ms) => page.waitForTimeout(ms);
  const center = (sel) => page.locator(sel).first().evaluate((el) => el.scrollIntoView({ behavior: 'smooth', block: 'center' }));
  const top = (sel) => page.locator(sel).first().evaluate((el) => el.scrollIntoView({ behavior: 'smooth', block: 'start' }));
  const timeline = [];
  let lineEnd = 0;
  async function line(i, actions) {
    const start = Math.max(now(), lineEnd);
    while (now() < start) await sleep(50);
    timeline.push({ line: i + 1, start: +start.toFixed(2) });
    await actions();
    lineEnd = start + dur[i] + 0.6;
  }
  async function finish(extra = 0) {
    while (now() < lineEnd + extra) await sleep(50);
  }

  await page.goto('http://localhost:5173');
  await page.click('button:has-text("English")');
  await sleep(1200);

  await line(0, async () => {
    await sleep(900);
    await page.check('input[type=checkbox]');
    await sleep(600);
    await page.fill('textarea', '');
    await page.click('textarea');
    await page.type('textarea', KYC, { delay: 18 });
  });
  await line(1, async () => {
    await page.click('form button[type=submit]');
    await page.waitForSelector('.trace-box');
    await sleep(400);
    await top('main .card:nth-child(2)');
  });
  await line(2, async () => {
    await sleep(500);
    await page.click('.trace-box summary');
    await sleep(300);
    await center('.trace-box');
  });
  await line(3, async () => {
    await top('header, .mode-tabs');
    await sleep(800);
    await page.fill('textarea', '');
    await page.type('textarea', QR, { delay: 22 });
    await sleep(300);
    await page.click('form button[type=submit]');
    await sleep(900);
    await center('.flag-list');
  });
  await line(4, async () => {
    await top('header, .mode-tabs');
    await sleep(600);
    await page.click('button:has-text("2. Fix My Transaction")');
    await sleep(900);
    await page.click('.scenario-card:has-text("Unauthorized Debit")');
  });
  await line(5, async () => {
    await sleep(300);
    await page.click('form button[type=submit]');
    await page.waitForSelector('.trace-box');
    await sleep(500);
    await top('main .card:nth-child(2)');
    await sleep(2600);
    await page.click('.trace-box summary');
    await sleep(200);
    await center('.trace-box');
    await sleep(2800);
    await center('.packet-box');
  });
  await finish(1.0);
  const total = now();
  const video = page.video();
  await context.close();
  const src = await video.path();
  fs.copyFileSync(src, DIR + 'demo.webm');
  fs.writeFileSync(DIR + 'timeline.json', JSON.stringify({ total: +total.toFixed(2), lines: timeline }, null, 2));
  console.log(JSON.stringify({ total, timeline }));
  await browser.close();
})();
