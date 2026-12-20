// Records the Paytm-integration concept (concept.html), paced to the narration lines.
const { chromium } = require('playwright');
const fs = require('fs');
const DIR = '/tmp/claude-0/s/512451722531/scratchpad/integ/';
const lines = JSON.parse(fs.readFileSync(DIR + 'audio/manifest.json'));

const FINGER = `
(() => {
  const install = () => {
    const c = document.createElement('div');
    Object.assign(c.style, { position: 'fixed', left: '-80px', top: '-80px', width: '40px', height: '40px', borderRadius: '50%',
      background: 'rgba(11,27,51,0.28)', border: '3px solid rgba(255,255,255,0.9)', boxShadow: '0 2px 8px rgba(0,0,0,.25)',
      zIndex: 2147483647, pointerEvents: 'none', transform: 'translate(-50%,-50%)' });
    document.documentElement.appendChild(c);
    window.__finger = c;
    document.addEventListener('mousemove', (e) => { c.style.left = e.clientX + 'px'; c.style.top = e.clientY + 'px'; }, true);
    document.addEventListener('mousedown', (e) => {
      c.style.background = 'rgba(0,166,219,0.55)';
      const r = document.createElement('div');
      Object.assign(r.style, { position: 'fixed', left: e.clientX + 'px', top: e.clientY + 'px', width: '44px', height: '44px', borderRadius: '50%',
        border: '3px solid rgba(0,166,219,0.9)', transform: 'translate(-50%,-50%) scale(.4)', zIndex: 2147483646, pointerEvents: 'none',
        transition: 'transform 380ms ease-out, opacity 480ms ease-out' });
      document.documentElement.appendChild(r);
      requestAnimationFrame(() => { r.style.transform = 'translate(-50%,-50%) scale(1.6)'; r.style.opacity = '0'; });
      setTimeout(() => { r.remove(); c.style.background = 'rgba(11,27,51,0.28)'; }, 600);
    }, true);
  };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', install); else install();
})();`;

(async () => {
  const browser = await chromium.launch();
  const context = await browser.newContext({
    viewport: { width: 1920, height: 1080 },
    recordVideo: { dir: DIR + 'rec/', size: { width: 1920, height: 1080 } },
  });
  await context.addInitScript(FINGER);
  const t0 = Date.now();
  const page = await context.newPage();
  const now = () => (Date.now() - t0) / 1000;
  const sleep = (ms) => page.waitForTimeout(ms);
  const K = (js) => page.evaluate(js);

  async function moveTo(sel) {
    const b = await page.locator(sel).first().boundingBox();
    await page.mouse.move(b.x + b.width / 2, b.y + b.height / 2, { steps: 20 });
    await sleep(150);
  }
  async function tap(sel) {
    await moveTo(sel);
    await page.mouse.down(); await sleep(70); await page.mouse.up();
    await sleep(300);
  }

  const timeline = [];
  let lineEnd = 0;
  async function line(n, actions) {
    const start = Math.max(now(), lineEnd);
    while (now() < start) await sleep(40);
    timeline.push({ line: n, start: +start.toFixed(2) });
    await actions();
    lineEnd = start + lines[n - 1].seconds + 0.5;
  }

  await page.goto('file://' + DIR + 'concept.html');
  await page.mouse.move(980, 620);
  await sleep(1500);

  await line(1, async () => { await sleep(1500); await moveTo('#s-home .card'); });
  await line(2, async () => {
    const tiles = ['t-scan', null, 't-check', 't-report', null];
    for (let i = 0; i < 5; i++) {
      await K(`K.touch(${i})`);
      if (tiles[i]) await K(`K.hl('${tiles[i]}')`);
      await sleep(1150);
    }
  });
  await line(3, async () => {
    await K(`K.panel('scan'); ['t-scan','t-check','t-report'].forEach(t => K.hl(t, false));`);
    await sleep(500);
    await tap('#t-scan');
    await sleep(2200);
    await tap('#qrframe');
  });
  await line(4, async () => {
    await sleep(1200);
    await moveTo('#b-pay');
    await sleep(2600);
    await tap('#btn-dontpay');
  });
  await line(5, async () => {
    await K(`K.panel('collect'); K.reset('s-home');`);
    await sleep(900);
    await K(`K.notif()`);
    await sleep(1400);
    await tap('#notif');
    await sleep(1500);
    await moveTo('#b-collect');
  });
  await line(6, async () => {
    await K(`K.panel('share'); K.reset('s-msg');`);
    await sleep(1400);
    await moveTo('#bubble');
    await page.mouse.down(); await sleep(700); await page.mouse.up();
    await K(`K.sheet('share', true)`);
    await sleep(1200);
    await moveTo('#app-kavach');
  });
  await line(7, async () => {
    await tap('#app-kavach');
    await sleep(1800);
    await moveTo('#vsteps');
  });
  await line(8, async () => {
    await K(`K.panel('pass'); K.reset('s-home');`);
    await sleep(600);
    await tap('#t-pass');
    await sleep(1100);
    await tap('#txn-fraud');
    await sleep(900);
    await moveTo('#btn-report');
  });
  await line(9, async () => {
    await tap('#btn-report');
    await sleep(2500);
    await moveTo('#b-dispute');
    await sleep(3500);
    await tap('#btn-1930');
  });
  await line(10, async () => {
    await K(`K.panel('p4b'); K.reset('s-p4b');`);
    await sleep(1800);
    await tap('#t-verify');
  });
  await line(11, async () => { await sleep(600); await moveTo('#b-verify'); await sleep(1500); await moveTo('#sb'); });
  await line(12, async () => {
    await K(`window.__finger.style.opacity = '0'`);
    await K(`K.phone(false); K.full('arch', true);`);
    for (const id of ['a1', 'ar1', 'a2', 'ar2', 'a3']) { await sleep(900); await K(`K.reveal('${id}')`); }
  });
  await line(13, async () => {
    for (const id of ['ar3', 'a4']) { await sleep(800); await K(`K.reveal('${id}')`); }
    await sleep(6500);
    for (const id of ['ar4', 'a5']) { await K(`K.reveal('${id}')`); await sleep(800); }
  });
  await line(14, async () => {
    await K(`K.full('arch', false); K.full('roll', true);`);
    await sleep(1400);
    await K(`K.reveal('r1')`);
  });
  await line(15, async () => {
    await K(`K.reveal('r2')`);
    await sleep(5200);
    await K(`K.reveal('r3')`);
  });
  await line(16, async () => {
    await K(`K.full('roll', false); K.reset('s-home'); K.phone(true); K.panel('overview');`);
    await sleep(900);
    await K(`[0,1,2,3,4].forEach(i => K.touch(i))`);
  });
  while (now() < lineEnd + 1.2) await sleep(40);

  const total = now();
  const video = page.video();
  await context.close();
  fs.copyFileSync(await video.path(), DIR + 'integration.webm');
  fs.writeFileSync(DIR + 'timeline.json', JSON.stringify({ total: +total.toFixed(2), lines: timeline }, null, 2));
  console.log('total', total.toFixed(1), JSON.stringify(timeline));
  await browser.close();
})();
