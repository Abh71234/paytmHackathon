const pptxgen = require("pptxgenjs");
const React = require("react");
const ReactDOMServer = require("react-dom/server");
const sharp = require("sharp");
const fa = require("react-icons/fa");
const { applyTheme } = require("/root/.claude/skills/synced/7f502c87-bbff-4059-9977-128aff4e9e06_3255ea54-6ba4-43d3-a657-68d816fe6046/pptx/scripts/apply_theme.js");

const IMG = __dirname + "/img/";
const OUT = process.argv[2] || __dirname + "/Kavach-AI-Pitch.pptx";

const THEME = {
  name: "Kavach Trust",
  headFontFace: "Arial",
  bodyFontFace: "Calibri",
  colors: {
    dk1: "0B1B33", lt1: "FFFFFF", dk2: "002B5C", lt2: "EEF4FA",
    accent1: "00A6DB", accent2: "D7263D", accent3: "E39B00", accent4: "1E9E5A",
    accent5: "5B6B82", accent6: "9ADCF3", hlink: "00A6DB", folHlink: "5B6B82",
  },
};
const HEX = THEME.colors;

const pres = new pptxgen();
pres.layout = "LAYOUT_16x9"; // 10 x 5.625
pres.author = "Team Kavach";
pres.title = "Kavach AI - Pitch";
pres.theme = { headFontFace: THEME.headFontFace, bodyFontFace: THEME.bodyFontFace };
const C = pres.SchemeColor;

// ---------- layouts ----------
const footer = (color) => ({ text: { text: "Team Kavach  |  Paytm Build for India AI Hackathon", options: { x: 0.5, y: 5.2, w: 6, h: 0.25, fontSize: 9, color, margin: 0 } } });
const slideNum = (color) => ({ x: 9.0, y: 5.2, w: 0.5, h: 0.25, fontSize: 9, color, align: "right" });

pres.defineSlideMaster({
  title: "TITLE_DARK",
  background: { color: C.text2 },
  objects: [
    { placeholder: { options: { name: "title", type: "title", x: 0.6, y: 1.55, w: 5.6, h: 1.1, fontSize: 48, bold: true, color: C.background1, valign: "bottom", align: "left", margin: 0 }, text: "" } },
    { placeholder: { options: { name: "body", type: "body", x: 0.6, y: 2.75, w: 5.4, h: 1.0, fontSize: 18, color: C.accent6, valign: "top", align: "left", margin: 0 }, text: "" } },
  ],
});
pres.defineSlideMaster({
  title: "CONTENT",
  background: { color: C.background1 },
  objects: [
    { placeholder: { options: { name: "kicker", type: "body", x: 0.5, y: 0.3, w: 7, h: 0.28, fontSize: 11, bold: true, color: C.accent1, charSpacing: 2, margin: 0 }, text: "" } },
    { placeholder: { options: { name: "title", type: "title", x: 0.5, y: 0.6, w: 9, h: 0.62, fontSize: 28, bold: true, color: C.text2, valign: "top", align: "left", margin: 0 }, text: "" } },
    footer(C.accent5),
  ],
  slideNumber: slideNum(C.accent5),
});
pres.defineSlideMaster({
  title: "CONTENT_DARK",
  background: { color: C.text2 },
  objects: [
    { placeholder: { options: { name: "kicker", type: "body", x: 0.5, y: 0.3, w: 7, h: 0.28, fontSize: 11, bold: true, color: C.accent6, charSpacing: 2, margin: 0 }, text: "" } },
    { placeholder: { options: { name: "title", type: "title", x: 0.5, y: 0.6, w: 9, h: 0.62, fontSize: 28, bold: true, color: C.background1, valign: "top", align: "left", margin: 0 }, text: "" } },
    footer(C.accent6),
  ],
  slideNumber: slideNum(C.accent6),
});

// ---------- helpers ----------
const iconCache = {};
async function icon(name, color) {
  const key = name + color;
  if (!iconCache[key]) {
    const svg = ReactDOMServer.renderToStaticMarkup(React.createElement(fa[name], { color: "#" + color, size: 256 }));
    const png = await sharp(Buffer.from(svg)).resize(256, 256).png().toBuffer();
    iconCache[key] = "image/png;base64," + png.toString("base64");
  }
  return iconCache[key];
}
let objN = 0;
const nm = (s) => `${s}-${++objN}`;

async function iconCircle(slide, name, x, y, d, bg, fg) {
  slide.addShape(pres.shapes.OVAL, { x, y, w: d, h: d, fill: { color: bg }, line: { type: "none" }, objectName: nm("icon-bg") });
  const pad = d * 0.25;
  slide.addImage({ data: await icon(name, fg), x: x + pad, y: y + pad, w: d - 2 * pad, h: d - 2 * pad, objectName: nm("icon"), altText: name.replace(/^Fa/, "") + " icon" });
}
function card(slide, x, y, w, h, fill = C.background2) {
  slide.addShape(pres.shapes.ROUNDED_RECTANGLE, { x, y, w, h, rectRadius: 0.08, fill: { color: fill }, line: { type: "none" }, objectName: nm("card") });
}
function text(slide, t, o) {
  slide.addText(t, Object.assign({ isTextBox: true, margin: 0, fontSize: 14, color: C.text1, valign: "top", objectName: nm("text") }, o));
}
function bullets(items, o = {}) {
  return items.map((t, i) => ({ text: t, options: Object.assign({ bullet: { indent: 12 }, breakLine: i < items.length - 1, paraSpaceAfter: 4 }, o) }));
}
function pill(slide, label, x, y, w, fill, color = C.background1) {
  slide.addShape(pres.shapes.ROUNDED_RECTANGLE, { x, y, w, h: 0.34, rectRadius: 0.17, fill: { color: fill }, line: { type: "none" }, objectName: nm("pill") });
  text(slide, label, { x, y, w, h: 0.34, fontSize: 12, bold: true, color, align: "center", valign: "middle" });
}
function stat(slide, value, label, x, y, w, valueColor = C.text2, labelColor = C.accent5, size = 34) {
  text(slide, value, { x, y, w, h: 0.62, fontSize: size, bold: true, color: valueColor, fontFace: THEME.headFontFace, valign: "bottom" });
  text(slide, label, { x, y: y + 0.68, w, h: 0.6, fontSize: 12, color: labelColor });
}
function source(slide, t, color = C.accent5) {
  text(slide, t, { x: 0.5, y: 4.88, w: 9, h: 0.28, fontSize: 9, color, italic: true });
}
function arrow(slide, x1, y1, x2, y2, color = HEX.accent5) {
  slide.addShape(pres.shapes.LINE, { x: x1, y: y1, w: x2 - x1, h: y2 - y1, line: { color, width: 1.75, endArrowType: "triangle" }, objectName: nm("arrow") });
}
function content(section, kicker, title, dark = false) {
  const s = pres.addSlide({ masterName: dark ? "CONTENT_DARK" : "CONTENT", sectionTitle: section });
  s.addText(kicker, { placeholder: "kicker" });
  s.addText(title, { placeholder: "title" });
  return s;
}

(async () => {
  // ===== 1. Title =====
  pres.addSection({ title: "Intro" });
  let s = pres.addSlide({ masterName: "TITLE_DARK", sectionTitle: "Intro" });
  s.addText("Kavach AI", { placeholder: "title" });
  s.addText("Trust you can see: a second opinion before you pay, and a guide when a payment goes wrong", { placeholder: "body" });
  text(s, "Team Kavach  ·  Abhishek Agarwal, Manish Singh  ·  Paytm Build for India AI Hackathon", { x: 0.6, y: 4.75, w: 7.5, h: 0.3, fontSize: 12, color: C.accent6 });
  await iconCircle(s, "FaShieldAlt", 6.9, 1.05, 2.3, C.accent1, HEX.lt1);
  pill(s, "HIGH RISK", 6.45, 3.65, 1.0, C.accent2);
  pill(s, "CAUTION", 7.55, 3.65, 1.0, C.accent3, C.text1);
  pill(s, "SAFE", 8.65, 3.65, 1.0, C.accent4);
  s.addNotes("Hi, we're Team Kavach. Kavach means shield. Kavach AI makes trust visible inside Paytm: a clear second opinion before you pay, and a guide that gets you back on track when a payment goes wrong.");

  // ===== 2. Team and Theme =====
  s = content("Intro", "1 · TEAM AND THEME", "Team Kavach: trust as a product feature");
  const members = [["AA", "Abhishek Agarwal"], ["MS", "Manish Singh"]];
  members.forEach(([ini, name], i) => {
    const y = 1.55 + i * 1.5;
    card(s, 0.5, y, 4.1, 1.25);
    s.addShape(pres.shapes.OVAL, { x: 0.75, y: y + 0.25, w: 0.75, h: 0.75, fill: { color: C.text2 }, line: { type: "none" }, objectName: nm("avatar") });
    text(s, ini, { x: 0.75, y: y + 0.25, w: 0.75, h: 0.75, fontSize: 18, bold: true, color: C.background1, align: "center", valign: "middle" });
    text(s, name, { x: 1.75, y: y + 0.3, w: 2.7, h: 0.4, fontSize: 20, bold: true, color: C.text2 });
    text(s, "Team Kavach", { x: 1.75, y: y + 0.72, w: 2.7, h: 0.3, fontSize: 13, color: C.accent5 });
  });
  card(s, 5.0, 1.55, 4.5, 2.75, C.text2);
  await iconCircle(s, "FaLayerGroup", 5.3, 1.8, 0.65, C.accent1, HEX.lt1);
  text(s, "Theme 7 · Cross-Cutting Plays", { x: 6.1, y: 1.85, w: 3.3, h: 0.3, fontSize: 13, bold: true, color: C.accent6 });
  text(s, "Trust as a product feature", { x: 6.1, y: 2.15, w: 3.3, h: 0.4, fontSize: 18, bold: true, color: C.background1 });
  text(s, bullets(["Working prototype, not a mock-up", "Spring Boot + React + Gemini tool-calling agent", "39 automated tests and an eval suite"]), { x: 5.3, y: 2.8, w: 4.0, h: 1.4, fontSize: 14, color: C.background1 });
  card(s, 0.5, 4.5, 9.0, 0.42, C.background2);
  text(s, [
    { text: "Built with  ", options: { bold: true, color: C.text2 } },
    { text: "Java 21 · Spring Boot 3.4 · React 19 + Vite · Gemini 3.5 Flash (function calling) · Docker on Render", options: { color: C.text1 } },
  ], { x: 0.7, y: 4.5, w: 8.6, h: 0.42, fontSize: 13, valign: "middle" });
  s.addNotes("We are Abhishek Agarwal and Manish Singh. Our theme is cross-cutting plays: trust as a product feature. And this is not a mock-up. We built a working prototype with a tool-calling AI agent, thirty-nine automated tests and an evaluation suite.");

  // ===== 3. Problem · What =====
  pres.addSection({ title: "Problem" });
  s = content("Problem", "2 · CUSTOMER AND PROBLEM  ·  PROBLEM: WHAT", "UPI made paying easy, and scams easier");
  const cols3 = [
    ["FaUsers", "Who has it", ["First-time UPI users, seniors, Tier 2–4 towns", "Kirana and Soundbox merchants"]],
    ["FaWhatsapp", "How they cope today", ["Forward the message to family", "Guess, or search a helpline that is often fake", "Trust the buyer's phone screen"]],
    ["FaEyeSlash", "What is broken", ["Risk checks run silently: no reasons shown", "After fraud: jargon, and bank, NPCI and 1930 are separate paths"]],
  ];
  for (let i = 0; i < 3; i++) {
    const [ic, head, items] = cols3[i];
    const x = 0.5 + i * 3.07;
    card(s, x, 1.5, 2.86, 3.3);
    await iconCircle(s, ic, x + 0.25, 1.72, 0.6, C.text2, HEX.lt1);
    text(s, head, { x: x + 0.25, y: 2.45, w: 2.4, h: 0.35, fontSize: 17, bold: true, color: C.text2 });
    text(s, bullets(items), { x: x + 0.25, y: 2.88, w: 2.45, h: 1.85, fontSize: 14 });
  }
  s.addNotes("Who has the problem? Everyday UPI users, especially first-time users, seniors and people in smaller towns, and small merchants who rely on a Soundbox. Today they cope by forwarding messages to family, guessing, or searching for a helpline that often turns out to be fake. Risk checks run silently in the background, and after a fraud the path is full of jargon.");

  // ===== 4. Problem · So what =====
  s = content("Problem", "PROBLEM: SO WHAT", "Losses hit those least able to absorb them", true);
  text(s, "₹22,845 cr", { x: 0.5, y: 1.6, w: 4.2, h: 0.9, fontSize: 54, bold: true, color: C.background1, fontFace: THEME.headFontFace, valign: "bottom" });
  text(s, "lost to cyber fraud in India in 2024, about 3× the year before", { x: 0.5, y: 2.6, w: 3.9, h: 0.7, fontSize: 16, color: C.accent6 });
  const conseq = [
    ["FaClock", "Money moves in hours", "Funds hop through mule accounts fast; the first hour is the best chance to freeze them"],
    ["FaStore", "Merchants lose goods", "Edited “payment successful” screenshots when the Soundbox lags"],
    ["FaMoneyBillWave", "Trust breaks", "People who get burned go back to cash for big payments"],
  ];
  for (let i = 0; i < 3; i++) {
    const [ic, head, body] = conseq[i];
    const y = 1.5 + i * 1.12;
    await iconCircle(s, ic, 5.0, y + 0.05, 0.55, C.accent1, HEX.lt1);
    text(s, head, { x: 5.75, y, w: 3.75, h: 0.32, fontSize: 16, bold: true, color: C.background1 });
    text(s, body, { x: 5.75, y: y + 0.34, w: 3.75, h: 0.66, fontSize: 13, color: C.accent6 });
  }
  source(s, "Source: MHA written reply, Lok Sabha, July 2025 (₹22,845 cr in 2024 vs ₹7,465 cr in 2023)", C.accent6);
  s.addNotes("So what? The losses are huge, and they land on the people least able to absorb them. Money is moved through mule accounts within hours, so every minute after a fraud matters. Merchants hand over goods against edited payment screenshots. And people who get burned go back to cash.");

  // ===== 5. Problem · Now what =====
  s = content("Problem", "PROBLEM: NOW WHAT", "People need help at two moments");
  const steps = ["Message or QR arrives", "Pay?", "Money lost", "Golden hour", "Resolution"];
  steps.forEach((t, i) => {
    const x = 0.6 + i * 1.8;
    const hot = i === 1 || i === 3;
    s.addShape(pres.shapes.OVAL, { x: x + 0.55, y: 1.55, w: 0.4, h: 0.4, fill: { color: hot ? C.accent1 : C.background2 }, line: { color: hot ? HEX.accent1 : HEX.accent5, width: 1 }, objectName: nm("dot") });
    text(s, t, { x: x - 0.05, y: 2.02, w: 1.6, h: 0.3, fontSize: 12, bold: hot, color: hot ? C.text2 : C.accent5, align: "center" });
    if (i < steps.length - 1) arrow(s, x + 1.0, 1.75, x + 2.3, 1.75);
  });
  const needs = [
    ["FaSearch", "BEFORE paying", "“Is this safe?”", ["A clear verdict in plain words", "In my language, in seconds", "With the reasons, not just a score"]],
    ["FaHandsHelping", "AFTER it goes wrong", "“What do I do now?”", ["The exact route: bank, NPCI or 1930", "The deadline that applies", "A ready-to-file packet"]],
  ];
  for (let i = 0; i < 2; i++) {
    const [ic, when, q, items] = needs[i];
    const x = 0.5 + i * 4.6;
    card(s, x, 2.55, 4.4, 2.25);
    await iconCircle(s, ic, x + 0.25, 2.75, 0.55, C.text2, HEX.lt1);
    text(s, when, { x: x + 0.95, y: 2.75, w: 3.3, h: 0.28, fontSize: 12, bold: true, color: C.accent1 });
    text(s, q, { x: x + 0.95, y: 3.02, w: 3.3, h: 0.35, fontSize: 18, bold: true, color: C.text2 });
    text(s, bullets(items), { x: x + 0.3, y: 3.5, w: 3.9, h: 1.2, fontSize: 14 });
  }
  s.addNotes("Now what? People need help at two moments. Before paying: is this safe, in plain words, in my language, in seconds. And after something goes wrong: exactly where to complain, by when, with the paperwork ready, inside the golden hour.");

  // ===== 6. Solution · But =====
  pres.addSection({ title: "Solution" });
  s = content("Solution", "SOLUTION: BUT", "But today's defences stay silent");
  text(s, "Today", { x: 0.75, y: 1.45, w: 4, h: 0.3, fontSize: 13, bold: true, color: C.accent2 });
  text(s, "What users need", { x: 5.35, y: 1.45, w: 4, h: 0.3, fontSize: 13, bold: true, color: C.accent4 });
  const gaps = [
    ["Risk engines score silently in the backend", "A verdict with reasons, before paying"],
    ["FAQ bots: generic and mostly English", "English, Hinglish, Hindi, Kannada"],
    ["Rules can't read a screenshot or QR image", "Reads text, links, QR codes and images"],
    ["A plain LLM chatbot can hallucinate", "Answers grounded in tool evidence, repeatable"],
  ];
  for (let i = 0; i < gaps.length; i++) {
    const y = 1.85 + i * 0.75;
    card(s, 0.5, y, 4.3, 0.62);
    card(s, 5.1, y, 4.4, 0.62, "E8F6EE");
    s.addImage({ data: await icon("FaTimesCircle", HEX.accent2), x: 0.68, y: y + 0.16, w: 0.3, h: 0.3, objectName: nm("x"), altText: "Gap" });
    s.addImage({ data: await icon("FaCheckCircle", HEX.accent4), x: 5.28, y: y + 0.16, w: 0.3, h: 0.3, objectName: nm("tick"), altText: "Need" });
    text(s, gaps[i][0], { x: 1.12, y, w: 3.6, h: 0.62, fontSize: 14, valign: "middle" });
    text(s, gaps[i][1], { x: 5.72, y, w: 3.7, h: 0.62, fontSize: 14, valign: "middle" });
  }
  s.addNotes("But today's defences don't talk to the user. Risk engines work silently in the backend. FAQ bots are generic and mostly English. Rules can't read a screenshot or a QR image. And a plain chatbot on a large language model can hallucinate, and give different answers to the same question. That is not acceptable when money is involved.");

  // ===== 7. Solution · Therefore (The Idea) =====
  s = content("Solution", "3 · THE IDEA  ·  SOLUTION: THEREFORE", "Therefore: Kavach, a trust layer in Paytm");
  text(s, "Kavach is built into Paytm's pay and help flows. It checks anything suspicious before you pay, and turns a failed or fraudulent payment into the right complaint route, deadline and ready-to-file packet.", { x: 0.5, y: 1.38, w: 9, h: 0.62, fontSize: 14, color: C.accent5 });
  const feats = [
    ["FaQrcode", "Check Before You Pay", ["Paste an SMS, link, UPI QR or screenshot", "Red / Amber / Green verdict with reasons", "4 languages"]],
    ["FaFileAlt", "Fix My Transaction", ["Finds UTR, amount and UPI ID", "Picks NPCI reversal, RBI or 1930 route", "Pre-filled 1930 packet + tracked ticket"]],
  ];
  for (let i = 0; i < 2; i++) {
    const [ic, head, items] = feats[i];
    const x = 0.5 + i * 3.05;
    card(s, x, 2.15, 2.85, 2.65);
    await iconCircle(s, ic, x + 0.22, 2.35, 0.55, C.text2, HEX.lt1);
    text(s, head, { x: x + 0.22, y: 3.0, w: 2.5, h: 0.32, fontSize: 16, bold: true, color: C.text2 });
    text(s, bullets(items), { x: x + 0.22, y: 3.38, w: 2.5, h: 1.4, fontSize: 13 });
  }
  card(s, 6.6, 2.15, 2.9, 2.65, C.text2);
  await iconCircle(s, "FaRobot", 6.82, 2.35, 0.55, C.accent1, HEX.lt1);
  text(s, "Why AI is core", { x: 6.82, y: 3.0, w: 2.5, h: 0.32, fontSize: 16, bold: true, color: C.background1 });
  text(s, "Gemini reads screenshots, Hinglish scam scripts and messy receipts that rules miss. Tools ground every answer in facts.", { x: 6.82, y: 3.38, w: 2.5, h: 1.35, fontSize: 13, color: C.accent6 });
  s.addNotes("Therefore, we built Kavach: a trust layer inside Paytm. Check Before You Pay gives a red, amber or green verdict on any message, link, QR code or screenshot, with reasons, in English, Hinglish, Hindi or Kannada. Fix My Transaction turns a failed or fraudulent payment into the right route, the deadline, and a ready-to-file 1930 packet. AI is core: Gemini reads screenshots and vernacular scam scripts that rules miss, and our tools ground every answer in facts.");

  // ===== 8. Demo =====
  s = content("Solution", "SOLUTION: DEMO", "Live prototype: verdict plus the reasons");
  const shot = (file, x, w, h, alt) => {
    s.addShape(pres.shapes.RECTANGLE, { x, y: 1.45, w, h, fill: { color: C.background1 }, line: { color: HEX.lt2, width: 1 }, shadow: { type: "outer", color: "0B1B33", opacity: 0.18, blur: 6, offset: 2, angle: 90 }, objectName: nm("frame") });
    s.addImage({ path: IMG + file, x, y: 1.45, w, h, objectName: nm("screenshot"), altText: alt });
  };
  shot("scam-verdict.png", 0.5, 4.1, 3.12, "Kavach verdict: HIGH RISK 99/100 for a fake KYC message");
  shot("scam-trace.png", 5.15, 4.35, 2.19, "How Kavach decided: four tool steps and the policy decision");
  text(s, "Fake KYC SMS → HIGH RISK 99/100, because the link puts “paytm” on a lookalike domain", { x: 0.5, y: 4.68, w: 4.3, h: 0.45, fontSize: 12, color: C.accent5 });
  text(s, "“How Kavach decided”: every tool it ran, what it found, and the policy decision", { x: 5.15, y: 3.75, w: 4.35, h: 0.45, fontSize: 12, color: C.accent5 });
  s.addNotes("Here's the live prototype. A fake KYC message gets HIGH RISK, ninety-nine out of a hundred, because the link puts the Paytm name on a lookalike domain. And the user sees exactly how Kavach decided: every tool it ran, and what each one found.");

  // ===== 9. Solution · So (impact) =====
  s = content("Solution", "SOLUTION: SO", "So: fewer scams paid, faster recovery");
  const impact = [
    ["FaUserShield", "Users", "Pause before paying a scammer, with reasons they understand"],
    ["FaClock", "Victims", "File inside the golden hour, with route and 1930 packet pre-filled"],
    ["FaStore", "Merchants", "Check the settlement ledger before handing over goods"],
    ["FaChartLine", "Paytm", "Fewer support tickets, more confident users and payments"],
  ];
  for (let i = 0; i < 4; i++) {
    const [ic, head, body] = impact[i];
    const x = 0.5 + (i % 2) * 4.6, y = 1.5 + Math.floor(i / 2) * 1.68;
    card(s, x, y, 4.4, 1.48);
    await iconCircle(s, ic, x + 0.25, y + 0.3, 0.7, C.accent1, HEX.lt1);
    text(s, head, { x: x + 1.2, y: y + 0.25, w: 3.0, h: 0.35, fontSize: 18, bold: true, color: C.text2 });
    text(s, body, { x: x + 1.2, y: y + 0.65, w: 3.0, h: 0.7, fontSize: 14 });
  }
  s.addNotes("So, the impact. Users pause before paying a scammer. Victims file inside the golden hour, with everything pre-filled. Merchants check the settlement ledger before handing over goods. And Paytm gets fewer support tickets and more confident users.");

  // ===== 10. AI system design =====
  pres.addSection({ title: "How we built it" });
  s = content("How we built it", "HOW WE BUILT IT · AI SYSTEM DESIGN", "AI system design: an agent with a referee");
  const boxes = [
    ["Input", "Text, link, upi:// QR, screenshot, UTR", C.background2, C.text2, C.text1],
    ["PII mask", "Aadhaar, PAN, phone, account no.", C.background2, C.text2, C.text1],
    ["1 · Planner", "Fixed tool calls, always run", C.text2, C.background1, C.accent6],
    ["2 · Gemini agent", "Function calling over the same tools (optional)", C.accent1, C.background1, C.background1],
    ["3 · Policy", "Decides from tool evidence", C.accent4, C.background1, C.background1],
  ];
  const bw = 1.62, gap = 0.22, by = 1.55, bh = 1.25;
  boxes.forEach(([h, d, fill, hc, dc], i) => {
    const x = 0.5 + i * (bw + gap);
    s.addShape(pres.shapes.ROUNDED_RECTANGLE, { x, y: by, w: bw, h: bh, rectRadius: 0.08, fill: { color: fill }, line: { type: "none" }, objectName: nm("stage") });
    text(s, h, { x: x + 0.1, y: by + 0.12, w: bw - 0.2, h: 0.3, fontSize: 13, bold: true, color: hc });
    text(s, d, { x: x + 0.1, y: by + 0.45, w: bw - 0.2, h: 0.75, fontSize: 11, color: dc });
    if (i < boxes.length - 1) arrow(s, x + bw + 0.02, by + bh / 2, x + bw + gap - 0.02, by + bh / 2);
  });
  // output
  text(s, "→ Verdict or dispute plan  +  “How Kavach decided” trace", { x: 0.5, y: 2.92, w: 9, h: 0.3, fontSize: 13, bold: true, color: C.text2, align: "right" });
  // tools row
  text(s, "7 deterministic tools", { x: 0.5, y: 3.35, w: 4, h: 0.3, fontSize: 13, bold: true, color: C.accent5 });
  const tools = ["extract_payment_entities", "scan_scam_patterns", "check_upi_id", "check_link", "lookup_transaction", "classify_incident", "get_resolution_policy"];
  const tw = tools.map((t) => +(t.length * 0.092 + 0.3).toFixed(2));
  let tx = 0.5, ty = 3.7;
  tools.forEach((t, i) => {
    if (tx + tw[i] > 9.55) { tx = 0.5; ty += 0.45; }
    s.addShape(pres.shapes.ROUNDED_RECTANGLE, { x: tx, y: ty, w: tw[i], h: 0.34, rectRadius: 0.17, fill: { color: C.background2 }, line: { color: HEX.accent6, width: 0.75 }, objectName: nm("tool") });
    text(s, t, { x: tx, y: ty, w: tw[i], h: 0.34, fontSize: 11, fontFace: "Courier New", color: C.text2, align: "center", valign: "middle" });
    tx += tw[i] + 0.12;
  });
  text(s, "Backed by: fraud-report registry · verified merchant names · passbook · official-domain list · NPCI/RBI/1930 resolution catalogue", { x: 0.5, y: 4.62, w: 9, h: 0.3, fontSize: 11, color: C.accent5 });
  s.addNotes("Here is how we built the AI. Every request goes through three stages. First, a planner runs fixed tool calls: extract payment details, scan for scam patterns, check every UPI ID and link, and look up the transaction. Second, if Gemini is available, it acts as an agent. Using function calling over the same seven tools, it investigates what rules can't, like text inside a screenshot or a complaint in Hindi. Third, a deterministic policy makes the final decision from the evidence, and every step is shown to the user.");

  // ===== 11. Guardrails =====
  s = content("How we built it", "HOW WE BUILT IT · GUARDRAILS", "The model helps but can't overrule evidence");
  const rails = [
    ["FaBalanceScale", "Policy rules", ["The model can never lower a risk level", "Text only: it can raise at most to CAUTION; with a screenshot, to HIGH RISK", "Its wording is shown only if it agrees with the final verdict", "Route, deadline, steps and 1930 packet come from a fixed catalogue"]],
    ["FaCogs", "Agent loop limits", ["Function calling in ANY mode, fixed seed", "At most 6 turns, 40 seconds, 8 calls per turn", "Unknown tools rejected; tool output PII-masked", "Any failure → the deterministic answer"]],
  ];
  for (let i = 0; i < 2; i++) {
    const [ic, head, items] = rails[i];
    const x = 0.5 + i * 4.6;
    card(s, x, 1.45, 4.4, 3.35, i === 0 ? C.background2 : C.background2);
    await iconCircle(s, ic, x + 0.25, 1.65, 0.55, i === 0 ? C.accent4 : C.text2, HEX.lt1);
    text(s, head, { x: x + 0.95, y: 1.75, w: 3.3, h: 0.35, fontSize: 18, bold: true, color: C.text2 });
    text(s, bullets(items, { paraSpaceAfter: 6 }), { x: x + 0.3, y: 2.38, w: 3.95, h: 2.35, fontSize: 14 });
  }
  s.addNotes("We designed it so the model can help but never overrule the evidence. It can never lower a risk level. On text alone, it can raise a warning only to caution. The route, deadlines and 1930 packet always come from a fixed catalogue. The agent loop is capped at six turns and forty seconds, personal data is masked before the model sees anything, and on any failure Kavach falls back to the deterministic answer.");

  // ===== 12. Evals =====
  s = content("How we built it", "HOW WE BUILT IT · EVALS", "Measured on every build, with a holdout");
  s.addChart(pres.charts.BAR, [
    { name: "Before (single keyword engine)", labels: ["Scam: all", "Scam: holdout", "Dispute: all"], values: [57.5, 42.9, 82.4] },
    { name: "After (tools + policy)", labels: ["Scam: all", "Scam: holdout", "Dispute: all"], values: [95.0, 85.7, 100] },
  ], {
    x: 0.4, y: 1.4, w: 5.6, h: 3.45, barDir: "col", barGrouping: "clustered",
    chartColors: ["B7C3D3", HEX.accent1],
    showTitle: true, title: "Offline accuracy (%), no LLM", titleFontSize: 12, titleColor: HEX.dk2, titleFontFace: "+mn-lt",
    showValue: true, dataLabelPosition: "outEnd", dataLabelFontSize: 11, dataLabelColor: HEX.dk1, dataLabelFontFace: "+mn-lt", dataLabelFormatCode: "0.0",
    showLegend: true, legendPos: "b", legendFontSize: 11, legendFontFace: "+mn-lt", legendColor: HEX.accent5,
    catAxisLabelColor: HEX.accent5, catAxisLabelFontSize: 11, catAxisLabelFontFace: "+mn-lt",
    valAxisHidden: true, valAxisMaxVal: 110, valAxisMinVal: 0, valGridLine: { style: "none" }, catGridLine: { style: "none" },
    objectName: "eval-chart", altText: "Accuracy before vs after: scam all 57.5 to 95.0, scam holdout 42.9 to 85.7, dispute 82.4 to 100",
  });
  const ev = [["3 → 0", "scams marked SAFE (dangerous misses)"], ["100%", "same answer on every repeat"], ["57 cases", "40 scam + 17 dispute; holdout never tuned on"]];
  ev.forEach(([v, l], i) => stat(s, v, l, 6.4, 1.45 + i * 1.12, 3.1, i === 0 ? C.accent4 : C.text2, C.accent5, 28));
  source(s, "Team-written datasets: regression checks, not a measure of real-world accuracy. Live-Gemini eval runs on demand.");
  s.addNotes("And we measure it. Fifty-seven labelled cases, split into a development set and a holdout set we never tuned on, run on every build. Scam accuracy went from fifty-seven to ninety-five percent, and on the holdout from forty-three to eighty-six, with zero scams marked safe, and the same answer every time.");

  // ===== 13. Numbers · Problem =====
  pres.addSection({ title: "Numbers" });
  s = content("Numbers", "NUMBERS · PROBLEM", "The problem in numbers");
  s.addChart(pres.charts.BAR, [
    { name: "Cyber fraud reported (₹ crore)", labels: ["2021", "2022", "2023", "2024", "2025"], values: [551, 2290, 7465, 22845, 22495] },
  ], {
    x: 0.4, y: 1.4, w: 5.0, h: 3.4, barDir: "col",
    chartColors: [HEX.dk2],
    showTitle: true, title: "Cyber fraud reported in India (₹ crore)", titleFontSize: 12, titleColor: HEX.dk2, titleFontFace: "+mn-lt",
    showValue: true, dataLabelPosition: "outEnd", dataLabelFontSize: 11, dataLabelColor: HEX.dk1, dataLabelFontFace: "+mn-lt", dataLabelFormatCode: "#,##0",
    showLegend: false, catAxisLabelColor: HEX.accent5, catAxisLabelFontSize: 11, catAxisLabelFontFace: "+mn-lt",
    valAxisHidden: true, valAxisMaxVal: 26000, valGridLine: { style: "none" }, catGridLine: { style: "none" },
    objectName: "losses-chart", altText: "Cyber fraud reported by year in crore rupees: 2021 551, 2022 2290, 2023 7465, 2024 22845, 2025 22495",
  });
  const pn = [["12.64 lakh", "UPI fraud incidents in FY25 (₹981 cr), ~3,500 a day"], ["24 lakh", "financial fraud complaints on the national portal in 2025"], ["₹11,158 cr", "saved by fast 1930 reporting (to June 2026): speed works"]];
  pn.forEach(([v, l], i) => stat(s, v, l, 5.9, 1.45 + i * 1.12, 3.6, i === 2 ? C.accent4 : C.accent2, C.accent5, 28));
  source(s, "Sources: MHA replies in Parliament (2021–2025 losses; I4C CFCFRMS savings); Ministry of Finance reply, Dec 2025 (UPI fraud FY25)");
  s.addNotes("The problem in numbers. Indians lost about twenty-two thousand eight hundred crore rupees to cyber fraud in 2024, three times the year before, and about the same again in 2025. There were over twelve lakh UPI fraud incidents in the last full financial year, roughly three and a half thousand every day. And fast reporting works: the 1930 system has saved over eleven thousand crore rupees.");

  // ===== 14. Numbers · Solution =====
  s = content("Numbers", "NUMBERS · SOLUTION", "The solution in numbers");
  const sn = [
    ["95%", "offline scam accuracy (85.7% on holdout)"], ["0", "dangerous misses in evals"], ["< 5 ms", "verdict without the model (server time)"], ["100%", "same answer for the same input, offline"],
    ["7", "deterministic tools the agent can call"], ["4", "languages: English, Hinglish, Hindi, Kannada"], ["39", "automated tests on every build"], ["1 click", "from verdict to pre-filled 1930 packet"],
  ];
  sn.forEach(([v, l], i) => {
    const x = 0.5 + (i % 4) * 2.3, y = 1.5 + Math.floor(i / 4) * 1.7;
    card(s, x, y, 2.1, 1.5);
    text(s, v, { x: x + 0.2, y: y + 0.15, w: 1.8, h: 0.6, fontSize: 30, bold: true, color: i < 4 ? C.accent1 : C.text2, fontFace: THEME.headFontFace, valign: "bottom" });
    text(s, l, { x: x + 0.2, y: y + 0.82, w: 1.75, h: 0.62, fontSize: 12, color: C.accent5 });
  });
  s.addNotes("The solution in numbers: ninety-five percent offline accuracy, zero dangerous misses, a verdict in under five milliseconds without the model, the same answer every time, seven tools, four languages, thirty-nine automated tests, and a 1930 packet in one click.");

  // ===== 15. Numbers · Business / Market =====
  s = content("Numbers", "4 · MARKET AND CAPTURE  ·  NUMBERS: BUSINESS", "Market and capture: start with Paytm's base");
  const funnel = [
    ["Addressable", "Everyone paying by UPI: 218.6 bn transactions, ₹284.7 lakh cr in FY26", 9.0, C.background2, C.text2, C.text1],
    ["Serviceable", "Paytm: 8.5 cr monthly transacting users + 1.57 cr merchant device subscriptions", 8.0, C.accent6, C.text2, C.text1],
    ["Capture in 12–24 months", "1.3–1.7 cr monthly users (15–20% of MTU) + ~30% of device merchants", 7.0, C.text2, C.background1, C.background1],
  ];
  funnel.forEach(([h, d, w, fill, hc, dc], i) => {
    const x = 0.5 + (9.0 - w) / 2, y = 1.45 + i * 0.92;
    s.addShape(pres.shapes.ROUNDED_RECTANGLE, { x, y, w, h: 0.8, rectRadius: 0.08, fill: { color: fill }, line: { type: "none" }, objectName: nm("funnel") });
    text(s, h, { x: x + 0.25, y: y + 0.1, w: w - 0.5, h: 0.28, fontSize: 13, bold: true, color: hc, align: "center" });
    text(s, d, { x: x + 0.25, y: y + 0.4, w: w - 0.5, h: 0.32, fontSize: 13, color: dc, align: "center" });
  });
  card(s, 0.5, 4.27, 9.0, 0.55, "E8F6EE");
  text(s, "Value at stake (estimate): Paytm's ~8% UPI share × ₹981 cr UPI fraud ≈ ₹78 cr/yr hitting Paytm users. Stopping 25% keeps ~₹20 cr/yr with users.", { x: 0.7, y: 4.27, w: 8.6, h: 0.55, fontSize: 13, color: C.text1, valign: "middle" });
  source(s, "Sources: NPCI via media (FY26 UPI); Paytm Q2 FY27 (MTU), Q1 FY27 (devices); NPCI share Nov 2026 via Inc42. Capture and value are team estimates.");
  s.addNotes("Market and capture. UPI processed over two hundred and eighteen billion transactions last financial year. Paytm already has eight and a half crore monthly transacting users and over one and a half crore merchant device subscriptions. In twelve to twenty-four months, we aim for fifteen to twenty percent of those users to use Kavach every month: that's one point three to one point seven crore people. By our estimate, about seventy-eight crore rupees of UPI fraud a year hits Paytm users. Stopping a quarter of it keeps around twenty crore rupees a year in their pockets.");

  // ===== 16. Why Paytm =====
  pres.addSection({ title: "Go-to-market" });
  s = content("Go-to-market", "5 · WHY PAYTM", "Why Paytm wins this");
  const why = [
    ["FaMobileAlt", "Distribution", "Owns the anxious moments: QR scan, pay screen, passbook, Soundbox alert"],
    ["FaStoreAlt", "Both sides of the counter", "8.5 cr users and 1.57 cr merchant devices: protect payer and payee"],
    ["FaDatabase", "Data for the tools", "Fraud reports, verified merchant names, settlement ledger, UDIR reason codes"],
    ["FaHandshake", "Brand and partners", "UPI partner banks, NPCI relationships and a trusted brand"],
  ];
  for (let i = 0; i < 4; i++) {
    const [ic, head, body] = why[i];
    const x = 0.5 + i * 2.3;
    card(s, x, 1.5, 2.1, 3.3);
    await iconCircle(s, ic, x + 0.2, 1.72, 0.65, C.text2, HEX.lt1);
    text(s, head, { x: x + 0.2, y: 2.55, w: 1.75, h: 0.6, fontSize: 16, bold: true, color: C.text2 });
    text(s, body, { x: x + 0.2, y: 3.2, w: 1.75, h: 1.5, fontSize: 13 });
  }
  s.addNotes("Why Paytm? It owns the anxious moments: the QR scan, the pay screen, the passbook and the Soundbox. It serves both sides of the counter. It has the data our tools need, from fraud reports to verified merchant names and the settlement ledger. And it has the brand and the bank partners to make this the default.");

  // ===== Inside the Paytm app: touchpoints =====
  s = content("Go-to-market", "INSIDE THE PAYTM APP · TOUCHPOINTS", "Five places Kavach shows up in Paytm");
  const tps = [
    ["Scan & Pay", "Red / amber / green banner before the PIN screen; “Don't pay” becomes the main button", "Rules only", C.text2],
    ["Collect requests", "“Approving this SENDS ₹9,500 from your account” on the approve screen", "Rules only", C.text2],
    ["Share a message", "Share an SMS, WhatsApp text or screenshot to “Paytm Kavach”; verdict in 4 languages", "Gemini agent", C.accent1],
    ["Passbook", "“Report a problem” on every transaction: details pre-filled, right route, 1930 in one tap", "Rules + AI for free text", C.accent1],
    ["Paytm for Business", "“Verify a payment”: checks the settlement ledger before goods leave the shop", "Rules + AI for screenshots", C.accent1],
  ];
  for (let i = 0; i < tps.length; i++) {
    const [name, what, ai, aiColor] = tps[i];
    const y = 1.42 + i * 0.68;
    card(s, 0.5, y, 9.0, 0.58);
    s.addShape(pres.shapes.OVAL, { x: 0.65, y: y + 0.1, w: 0.38, h: 0.38, fill: { color: C.text2 }, line: { type: "none" }, objectName: nm("num") });
    text(s, String(i + 1), { x: 0.65, y: y + 0.1, w: 0.38, h: 0.38, fontSize: 14, bold: true, color: C.background1, align: "center", valign: "middle" });
    text(s, name, { x: 1.2, y, w: 1.9, h: 0.58, fontSize: 15, bold: true, color: C.text2, valign: "middle" });
    text(s, what, { x: 3.1, y, w: 4.45, h: 0.58, fontSize: 13, valign: "middle" });
    s.addShape(pres.shapes.ROUNDED_RECTANGLE, { x: 7.7, y: y + 0.12, w: 1.65, h: 0.34, rectRadius: 0.17, fill: { color: aiColor }, line: { type: "none" }, objectName: nm("ai-pill") });
    text(s, ai, { x: 7.7, y: y + 0.12, w: 1.65, h: 0.34, fontSize: 10, bold: true, color: C.background1, align: "center", valign: "middle" });
  }
  source(s, "Payment screens use only the fast rule checks, so paying is never slowed down. Every warning shows “How Kavach decided”.");
  s.addNotes("Kavach isn't a separate app. It shows up at five moments where users already are. In Scan and Pay, a warning appears before the PIN screen, and Don't pay becomes the main button. On collect requests, it says plainly that approving sends money. Users can share any message or screenshot to Paytm Kavach, and the Gemini agent explains it in their language. Every passbook transaction gets a Report a problem button with the details filled in. And in Paytm for Business, merchants can verify a payment against the settlement ledger before handing over goods.");

  // ===== Inside the Paytm app: architecture =====
  s = content("Go-to-market", "INSIDE THE PAYTM APP · ARCHITECTURE", "One service behind Paytm's API gateway");
  const ab = [
    ["Paytm app", "Scan & Pay · collect · share · passbook · Paytm for Business", 0.5, 1.75, C.background2, C.text2, C.text1],
    ["API gateway", "Login, rate limits, feature flags, A/B buckets", 2.55, 1.6, C.background2, C.text2, C.text1],
    ["Kavach service", "1 Planner → 2 Gemini agent (only when needed) → 3 Policy. PII masked before any model call", 4.45, 2.2, C.text2, C.background1, C.accent6],
  ];
  ab.forEach(([h, d, x, w, fill, hc, dc], i) => {
    s.addShape(pres.shapes.ROUNDED_RECTANGLE, { x, y: 1.5, w, h: 2.2, rectRadius: 0.08, fill: { color: fill }, line: { type: "none" }, objectName: nm("arch") });
    text(s, h, { x: x + 0.15, y: 1.65, w: w - 0.3, h: 0.35, fontSize: 15, bold: true, color: hc });
    if (i === 2) {
      text(s, [
        { text: "1 Planner", options: { bold: true, color: C.background1, breakLine: true } },
        { text: "2 Gemini agent ", options: { bold: true, color: C.accent1 } },
        { text: "(only when needed)", options: { color: C.accent6, breakLine: true } },
        { text: "3 Policy", options: { bold: true, color: C.background1, breakLine: true } },
        { text: "PII masked before any model call", options: { color: C.accent6 } },
      ], { x: x + 0.15, y: 2.05, w: w - 0.3, h: 1.55, fontSize: 13, paraSpaceAfter: 6 });
      arrow(s, x + w + 0.03, 2.02, x + w + 0.27, 2.02);
      arrow(s, x + w + 0.03, 3.17, x + w + 0.27, 3.17);
    } else {
      text(s, d, { x: x + 0.15, y: 2.05, w: w - 0.3, h: 1.55, fontSize: 13, color: dc });
      arrow(s, x + w + 0.03, 2.6, x + w + 0.27, 2.6);
    }
  });
  [["Paytm systems", "Fraud registry · merchant directory · passbook / UPI switch · settlement ledger", 1.5],
   ["Outside partners", "NPCI UDIR · I4C 1930 (CFCFRMS) · partner banks · Gemini (data kept in India)", 2.65]].forEach(([h, d, y]) => {
    s.addShape(pres.shapes.ROUNDED_RECTANGLE, { x: 6.95, y, w: 2.55, h: 1.05, rectRadius: 0.08, fill: { color: C.background2 }, line: { type: "none" }, objectName: nm("arch") });
    text(s, h, { x: 7.08, y: y + 0.08, w: 2.3, h: 0.3, fontSize: 14, bold: true, color: C.text2 });
    text(s, d, { x: 7.08, y: y + 0.38, w: 2.35, h: 0.65, fontSize: 11, color: C.text1 });
  });
  text(s, "To go from prototype to production", { x: 0.5, y: 3.95, w: 9, h: 0.3, fontSize: 14, bold: true, color: C.accent5 });
  text(s, bullets(["Swap the mock data for adapters to Paytm systems (tools, policy and agent stay the same)", "Rules-only mode for payment screens; real NPCI UDIR and 1930 hand-off; Paytm login instead of a browser ID"]), { x: 0.5, y: 4.27, w: 9, h: 0.65, fontSize: 13 });
  s.addNotes("Under the hood, Kavach is one internal service behind Paytm's API gateway, and every surface calls the same three endpoints. To go to production, we swap the prototype's mock data for adapters to Paytm's fraud registry, merchant directory, passbook and settlement ledger. The tools, the policy and the agent stay the same. Complaints go to NPCI's dispute system and to 1930, and Gemini is called only when the rules aren't enough.");

  // ===== 17. Regulatory =====
  s = content("Go-to-market", "6 · REGULATORY AND PARTNER ROUTE", "Regulatory route: no new licence needed");
  const reg = [
    ["FaUniversity", "Operates within", ["Paytm's existing UPI app (TPAP) and payment aggregator roles", "An assistive and grievance-routing layer: moves no money itself"]],
    ["FaGavel", "Follows", ["NPCI UDIR: auto-reversal of failed payments", "RBI TAT: ₹100/day compensation for delays", "RBI limited liability + 1930 reporting", "DPDP Act: opt-in consent, PII masked"]],
    ["FaQuestionCircle", "Open questions", ["Direct API link to 1930 (I4C) system?", "Sharing fraud signals with partner banks", "Gemini data terms, or on-device model?", "Warning thresholds vs checkout friction"]],
  ];
  for (let i = 0; i < 3; i++) {
    const [ic, head, items] = reg[i];
    const x = 0.5 + i * 3.07;
    card(s, x, 1.5, 2.86, 3.3, i === 2 ? "FDF3E1" : C.background2);
    await iconCircle(s, ic, x + 0.22, 1.7, 0.55, i === 2 ? C.accent3 : C.text2, HEX.lt1);
    text(s, head, { x: x + 0.9, y: 1.82, w: 1.9, h: 0.32, fontSize: 16, bold: true, color: C.text2 });
    text(s, bullets(items), { x: x + 0.22, y: 2.42, w: 2.5, h: 2.3, fontSize: 13 });
  }
  s.addNotes("Regulation. Kavach is an assistive and grievance-routing layer inside Paytm's existing UPI role. It moves no money itself, so no new licence is needed. It follows NPCI and RBI rules on reversals, compensation and liability, and the DPDP Act on consent and data minimisation. Our open questions: a direct link to the 1930 system, sharing fraud signals with partner banks, and the data terms for the model.");

  // ===== 18. First pilot =====
  s = content("Go-to-market", "7 · FIRST PILOT  ·  NUMBERS: 30/60-DAY PLAN", "First pilot: 60 days to prove or kill");
  const phases = [
    ["Days 1–30", "Paytm Mini App", ["Our React app inside Paytm, via “Scam Check” and “Report a problem”", "50k users in 2–3 high-fraud districts; 2k merchants", "Label 2,000 real cases; calibrate"]],
    ["Days 31–60", "Native + A/B test", ["Banners in Scan & Pay, collect requests and passbook, behind a feature flag", "100k users vs control; 10k merchants"]],
  ];
  for (let i = 0; i < 2; i++) {
    const [d, h, items] = phases[i];
    const x = 0.5 + i * 3.05;
    card(s, x, 1.5, 2.85, 3.3);
    pill(s, d, x + 0.22, 1.7, 1.3, i === 0 ? C.accent1 : C.text2);
    text(s, h, { x: x + 0.22, y: 2.17, w: 2.4, h: 0.35, fontSize: 17, bold: true, color: C.text2 });
    text(s, bullets(items, { paraSpaceAfter: 6 }), { x: x + 0.22, y: 2.6, w: 2.45, h: 2.1, fontSize: 13 });
  }
  card(s, 6.6, 1.5, 2.9, 3.3, C.text2);
  text(s, "Prove-or-kill metric", { x: 6.82, y: 1.68, w: 2.5, h: 0.3, fontSize: 13, bold: true, color: C.accent6 });
  text(s, [
    { text: "≥ 35% ", options: { bold: true, color: C.background1, fontSize: 22 } },
    { text: "faster dispute filing", options: { color: C.background1, fontSize: 13, breakLine: true } },
    { text: "≥ 25% ", options: { bold: true, color: C.background1, fontSize: 22 } },
    { text: "uplift in 30-day retention of warned users", options: { color: C.background1, fontSize: 13 } },
  ], { x: 6.82, y: 2.05, w: 2.5, h: 1.6, paraSpaceAfter: 6 });
  text(s, "Kill if: genuine-checkout drop > 1% or no retention lift by day 60", { x: 6.82, y: 3.85, w: 2.5, h: 0.8, fontSize: 12, color: C.accent6 });
  s.addNotes("Our first pilot runs for sixty days. Days one to thirty: our React app ships as a Paytm mini app, for fifty thousand users in two or three high-fraud districts and two thousand merchants, while we label real cases and calibrate. Days thirty-one to sixty: the warnings move into the native pay, collect and passbook screens behind a feature flag, with an A B test of one lakh users and ten thousand merchants. We continue if dispute filing gets at least thirty-five percent faster and retention of warned users rises by twenty-five percent. We kill it if genuine checkouts drop by more than one percent.");

  // ===== 19. What we need =====
  s = content("Go-to-market", "8 · WHAT YOU NEED", "What we need");
  const need = [
    ["FaUserTie", "People", "1 PM, 2 full-stack/AI engineers, 1 fraud/risk analyst, 1 compliance reviewer"],
    ["FaRupeeSign", "Budget", "₹3–5 lakh for 60 days of model inference, monitoring and telemetry"],
    ["FaDatabase", "Data access", "Anonymised fraud reports, verified merchant names, passbook and settlement APIs, UDIR reason codes"],
    ["FaHandshake", "Partners", "Paytm risk and support teams, UPI partner banks, I4C / 1930, Gemini enterprise terms"],
  ];
  for (let i = 0; i < 4; i++) {
    const [ic, head, body] = need[i];
    const x = 0.5 + (i % 2) * 4.6, y = 1.5 + Math.floor(i / 2) * 1.68;
    card(s, x, y, 4.4, 1.48);
    await iconCircle(s, ic, x + 0.25, y + 0.3, 0.7, C.text2, HEX.lt1);
    text(s, head, { x: x + 1.2, y: y + 0.2, w: 3.0, h: 0.35, fontSize: 18, bold: true, color: C.text2 });
    text(s, body, { x: x + 1.2, y: y + 0.6, w: 3.05, h: 0.8, fontSize: 13 });
  }
  s.addNotes("What we need: a product manager, two engineers, a risk analyst and a compliance reviewer. Three to five lakh rupees for the pilot. Access to anonymised fraud reports, merchant names and the passbook. And support from Paytm's risk team, the partner banks and the 1930 team.");

  // ===== 20. Close =====
  pres.addSection({ title: "Close" });
  s = pres.addSlide({ masterName: "TITLE_DARK", sectionTitle: "Close" });
  s.addText("Make trust visible", { placeholder: "title" });
  s.addText("Our ask: approve a 60-day pilot with 100k users and 10k merchants", { placeholder: "body" });
  text(s, "Team Kavach  ·  Abhishek Agarwal, Manish Singh", { x: 0.6, y: 4.75, w: 7.5, h: 0.3, fontSize: 12, color: C.accent6 });
  await iconCircle(s, "FaShieldAlt", 6.9, 1.05, 2.3, C.accent1, HEX.lt1);
  text(s, "Thank you", { x: 6.6, y: 3.6, w: 2.9, h: 0.5, fontSize: 24, bold: true, color: C.background1, align: "center" });
  s.addNotes("Kavach makes trust visible at every payment. Our ask: approve a sixty-day pilot. Thank you.");

  await pres.writeFile({ fileName: OUT });
  await applyTheme(OUT, THEME);
  console.log("wrote", OUT);
})();
