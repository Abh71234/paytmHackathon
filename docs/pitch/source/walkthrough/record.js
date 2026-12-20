// Records a narrated-length product walkthrough of the running Kavach app (frontend :5173, backend :8080).
const { chromium } = require('playwright');
const fs = require('fs');
const DIR = '/tmp/claude-0/s/512451722531/scratchpad/product/';
const lines = JSON.parse(fs.readFileSync(DIR + 'audio/manifest.json'));

const CURSOR = `
(() => {
  const install = () => {
    if (document.getElementById('__cursor')) return;
    const c = document.createElement('div');
    c.id = '__cursor';
    c.innerHTML = '<svg width="26" height="26" viewBox="0 0 24 24"><path d="M4 2 L4 20 L9 15 L12.5 22 L15.5 20.5 L12 13.8 L19 13.8 Z" fill="#111" stroke="#fff" stroke-width="1.5"/></svg>';
    Object.assign(c.style, { position: 'fixed', left: '-50px', top: '-50px', zIndex: 2147483647, pointerEvents: 'none', transition: 'none' });
    document.documentElement.appendChild(c);
    document.addEventListener('mousemove', (e) => { c.style.left = e.clientX - 4 + 'px'; c.style.top = e.clientY - 2 + 'px'; }, true);
    document.addEventListener('mousedown', (e) => {
      const r = document.createElement('div');
      Object.assign(r.style, { position: 'fixed', left: e.clientX - 18 + 'px', top: e.clientY - 18 + 'px', width: '36px', height: '36px',
        borderRadius: '50%', background: 'rgba(0,166,219,0.35)', border: '2px solid rgba(0,166,219,0.9)', zIndex: 2147483646,
        pointerEvents: 'none', transform: 'scale(0.3)', transition: 'transform 350ms ease-out, opacity 450ms ease-out' });
      document.documentElement.appendChild(r);
      requestAnimationFrame(() => { r.style.transform = 'scale(1.4)'; r.style.opacity = '0'; });
      setTimeout(() => r.remove(), 600);
    }, true);
  };
  const zoom = () => { if (document.body) document.body.style.zoom = '1.5'; };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', zoom); else zoom();
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', install); else install();
})();`;

(async () => {
  const browser = await chromium.launch();
  const context = await browser.newContext({
    viewport: { width: 1920, height: 1080 },
    recordVideo: { dir: DIR + 'rec/', size: { width: 1920, height: 1080 } },
  });
  await context.addInitScript(CURSOR);
  const t0 = Date.now();
  const page = await context.newPage();
  const now = () => (Date.now() - t0) / 1000;
  const sleep = (ms) => page.waitForTimeout(ms);
  let mx = 960, my = 540;

  async function scrollTo(sel, block = 'center') {
    await page.locator(sel).first().evaluate((el, b) => el.scrollIntoView({ behavior: 'smooth', block: b }), block);
    await sleep(800);
  }
  async function scrollTop() {
    await page.evaluate(() => window.scrollTo({ top: 0, behavior: 'smooth' }));
    await sleep(800);
  }
  async function moveTo(sel) {
    const loc = page.locator(sel).first();
    await loc.evaluate((el) => {
      const r = el.getBoundingClientRect();
      if (r.top < 60 || r.bottom > window.innerHeight - 40) el.scrollIntoView({ behavior: 'smooth', block: 'center' });
    });
    await sleep(500);
    const b = await loc.boundingBox();
    const x = b.x + Math.min(b.width / 2, 180), y = b.y + b.height / 2;
    await page.mouse.move(x, y, { steps: 22 });
    mx = x; my = y;
    await sleep(150);
  }
  async function click(sel) {
    await moveTo(sel);
    await page.mouse.down(); await sleep(60); await page.mouse.up();
    await sleep(250);
  }
  async function hover(sel) { await moveTo(sel); }

  const timeline = [];
  let lineEnd = 0;
  async function line(n, actions) {
    const start = Math.max(now(), lineEnd);
    while (now() < start) await sleep(40);
    timeline.push({ line: n, start: +start.toFixed(2) });
    await actions();
    lineEnd = start + lines[n - 1].seconds + 0.5;
  }

  await page.goto('http://localhost:5173');
  await page.click('button:has-text("English")');
  await page.mouse.move(mx, my);
  await sleep(1500);

  // ---------- Check Before You Pay ----------
  await line(1, async () => {
    await sleep(1200);
    await hover('button:has-text("1. Check Before You Pay")');
    await sleep(1800);
    await hover('button:has-text("2. Fix My Transaction")');
  });
  await line(2, async () => {
    await sleep(2500);
    await click('input[type=checkbox]');
  });
  await line(3, async () => {
    await sleep(800);
    await click('button:has-text("OLX Refund QR Trap")');
    await sleep(600);
    await hover('textarea');
  });
  await line(4, async () => {
    await click('button:has-text("Run Kavach Trust Check")');
    await page.waitForSelector('.trace-box');
    await sleep(300);
    await scrollTo('main .card:nth-child(2)', 'start');
    await hover('.badge, [class*=badge]');
    await sleep(1500);
    await hover('.flag-list li:nth-child(1)');
  });
  await line(5, async () => {
    await hover('.dpdp-pill');
    await sleep(2200);
    await scrollTo('.kv-grid');
    await hover('.kv-grid .kv-item');
  });
  await line(6, async () => {
    await click('.trace-box summary');
    await sleep(300);
    await scrollTo('.trace-box');
    await hover('.trace-list li:nth-child(3)');
  });
  await line(7, async () => {
    await scrollTop();
    await click('button:has-text("Hinglish")');
    await click('button:has-text("Run Kavach Trust Check")');
    await sleep(700);
    await scrollTo('main .card:nth-child(2)', 'start');
  });
  await line(8, async () => {
    await scrollTop();
    await click('button:has-text("English")');
    await click('button:has-text("Fake KYC Block SMS")');
    await click('button:has-text("Run Kavach Trust Check")');
    await sleep(700);
    await scrollTo('.flag-list');
    await hover('.flag-list li:nth-child(1)');
  });
  await line(9, async () => {
    await scrollTop();
    await click('button:has-text("Genuine Kirana QR")');
    await click('button:has-text("Run Kavach Trust Check")');
    await sleep(600);
    await hover('main .card:nth-child(2) .badge, main .card:nth-child(2) [class*=badge]');
  });
  await line(10, async () => {
    await click('textarea');
    await page.locator('textarea').fill('');
    await page.keyboard.type('upi://pay?pa=paytmqr28100505@paytm&pn=Ramesh%20Kumar&am=240&tn=Groceries', { delay: 22 });
    await click('button:has-text("Run Kavach Trust Check")');
    await sleep(600);
    await scrollTo('.flag-list');
    await hover('.flag-list li:last-child');
  });
  await line(11, async () => {
    await scrollTo('button:has-text("Already Paid?")');
    await click('button:has-text("Already Paid?")');
    await sleep(700);
    await scrollTo('textarea');
    await hover('textarea');
  });

  // ---------- Fix My Transaction ----------
  await line(12, async () => {
    await scrollTo('.scenario-list', 'start');
    await click('.scenario-card:has-text("Debited but Merchant")');
    await click('button:has-text("Build Guided Dispute Plan")');
    await page.waitForSelector('.trace-box');
    await sleep(300);
    await scrollTo('main .card:nth-child(2)', 'start');
  });
  await line(13, async () => {
    await sleep(1500);
    await scrollTo('.step-item');
    await hover('.step-item');
  });
  await line(14, async () => {
    await scrollTop();
    await click('.scenario-card:has-text("Fake Payment Screenshot")');
    await click('button:has-text("Build Guided Dispute Plan")');
    await sleep(700);
    await scrollTo('main .card:nth-child(2)', 'start');
    await sleep(1500);
    await scrollTo('.step-item');
    await hover('.step-item');
  });
  await line(15, async () => {
    await scrollTop();
    await click('.scenario-card:has-text("Unauthorized Debit")');
    await click('button:has-text("Build Guided Dispute Plan")');
    await sleep(500);
  });
  await line(16, async () => {
    await scrollTo('main .card:nth-child(2)', 'start');
    await hover('.badge, [class*=badge]');
    await sleep(2500);
    await click('.trace-box summary');
    await sleep(300);
    await scrollTo('.trace-box');
    await hover('.trace-list li:nth-child(4)');
  });
  await line(17, async () => {
    await scrollTo('.packet-box');
    await click('button:has-text("Copy 1930 Packet")');
  });
  await line(18, async () => {
    await click('button:has-text("Submit Tracked Dispute Ticket")');
    await page.waitForSelector('.ticket-card');
    await sleep(300);
    await scrollTo('.ticket-card');
    await hover('.ticket-card');
  });
  await line(19, async () => {
    await sleep(3500);
    await page.evaluate(() => window.scrollTo({ top: 0, behavior: 'smooth' }));
    await page.mouse.move(1770, 60, { steps: 30 });
  });
  while (now() < lineEnd + 1.5) await sleep(40);

  const total = now();
  const video = page.video();
  await context.close();
  fs.copyFileSync(await video.path(), DIR + 'walkthrough.webm');
  fs.writeFileSync(DIR + 'timeline.json', JSON.stringify({ total: +total.toFixed(2), lines: timeline }, null, 2));
  console.log('total', total.toFixed(1), JSON.stringify(timeline));
  await browser.close();
})();
