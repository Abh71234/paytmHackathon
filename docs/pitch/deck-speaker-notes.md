# Kavach AI: pitch deck speaker notes

The same text is in each slide's speaker notes.

## Slide 1: Kavach AI

Hi, we're Team Kavach. Kavach means shield. Kavach AI makes trust visible inside Paytm: a clear second opinion before you pay, and a guide that gets you back on track when a payment goes wrong.

## Slide 2: Team Kavach: trust as a product feature

We are Abhishek Agarwal and Manish Singh. Our theme is cross-cutting plays: trust as a product feature. And this is not a mock-up. We built a working prototype with a tool-calling AI agent, thirty-nine automated tests and an evaluation suite.

## Slide 3: UPI made paying easy, and scams easier

Who has the problem? Everyday UPI users, especially first-time users, seniors and people in smaller towns, and small merchants who rely on a Soundbox. Today they cope by forwarding messages to family, guessing, or searching for a helpline that often turns out to be fake. Risk checks run silently in the background, and after a fraud the path is full of jargon.

## Slide 4: Losses hit those least able to absorb them

So what? The losses are huge, and they land on the people least able to absorb them. Money is moved through mule accounts within hours, so every minute after a fraud matters. Merchants hand over goods against edited payment screenshots. And people who get burned go back to cash.

## Slide 5: People need help at two moments

Now what? People need help at two moments. Before paying: is this safe, in plain words, in my language, in seconds. And after something goes wrong: exactly where to complain, by when, with the paperwork ready, inside the golden hour.

## Slide 6: But today's defences stay silent

But today's defences don't talk to the user. Risk engines work silently in the backend. FAQ bots are generic and mostly English. Rules can't read a screenshot or a QR image. And a plain chatbot on a large language model can hallucinate, and give different answers to the same question. That is not acceptable when money is involved.

## Slide 7: Therefore: Kavach, a trust layer in Paytm

Therefore, we built Kavach: a trust layer inside Paytm. Check Before You Pay gives a red, amber or green verdict on any message, link, QR code or screenshot, with reasons, in English, Hinglish, Hindi or Kannada. Fix My Transaction turns a failed or fraudulent payment into the right route, the deadline, and a ready-to-file 1930 packet. AI is core: Gemini reads screenshots and vernacular scam scripts that rules miss, and our tools ground every answer in facts.

## Slide 8: Live prototype: verdict plus the reasons

Here's the live prototype. A fake KYC message gets HIGH RISK, ninety-nine out of a hundred, because the link puts the Paytm name on a lookalike domain. And the user sees exactly how Kavach decided: every tool it ran, and what each one found.

## Slide 9: So: fewer scams paid, faster recovery

So, the impact. Users pause before paying a scammer. Victims file inside the golden hour, with everything pre-filled. Merchants check the settlement ledger before handing over goods. And Paytm gets fewer support tickets and more confident users.

## Slide 10: AI system design: an agent with a referee

Here is how we built the AI. Every request goes through three stages. First, a planner runs fixed tool calls: extract payment details, scan for scam patterns, check every UPI ID and link, and look up the transaction. Second, if Gemini is available, it acts as an agent. Using function calling over the same seven tools, it investigates what rules can't, like text inside a screenshot or a complaint in Hindi. Third, a deterministic policy makes the final decision from the evidence, and every step is shown to the user.

## Slide 11: The model helps but can't overrule evidence

We designed it so the model can help but never overrule the evidence. It can never lower a risk level. On text alone, it can raise a warning only to caution. The route, deadlines and 1930 packet always come from a fixed catalogue. The agent loop is capped at six turns and forty seconds, personal data is masked before the model sees anything, and on any failure Kavach falls back to the deterministic answer.

## Slide 12: Measured on every build, with a holdout

And we measure it. Fifty-seven labelled cases, split into a development set and a holdout set we never tuned on, run on every build. Scam accuracy went from fifty-seven to ninety-five percent, and on the holdout from forty-three to eighty-six, with zero scams marked safe, and the same answer every time.

## Slide 13: The problem in numbers

The problem in numbers. Indians lost about twenty-two thousand eight hundred crore rupees to cyber fraud in 2024, three times the year before, and about the same again in 2025. There were over twelve lakh UPI fraud incidents in the last full financial year, roughly three and a half thousand every day. And fast reporting works: the 1930 system has saved over eleven thousand crore rupees.

## Slide 14: The solution in numbers

The solution in numbers: ninety-five percent offline accuracy, zero dangerous misses, a verdict in under five milliseconds without the model, the same answer every time, seven tools, four languages, thirty-nine automated tests, and a 1930 packet in one click.

## Slide 15: Market and capture: start with Paytm's base

Market and capture. UPI processed over two hundred and eighteen billion transactions last financial year. Paytm already has eight and a half crore monthly transacting users and over one and a half crore merchant device subscriptions. In twelve to twenty-four months, we aim for fifteen to twenty percent of those users to use Kavach every month: that's one point three to one point seven crore people. By our estimate, about seventy-eight crore rupees of UPI fraud a year hits Paytm users. Stopping a quarter of it keeps around twenty crore rupees a year in their pockets.

## Slide 16: Why Paytm wins this

Why Paytm? It owns the anxious moments: the QR scan, the pay screen, the passbook and the Soundbox. It serves both sides of the counter. It has the data our tools need, from fraud reports to verified merchant names and the settlement ledger. And it has the brand and the bank partners to make this the default.

## Slide 17: Five places Kavach shows up in Paytm

Kavach isn't a separate app. It shows up at five moments where users already are. In Scan and Pay, a warning appears before the PIN screen, and Don't pay becomes the main button. On collect requests, it says plainly that approving sends money. Users can share any message or screenshot to Paytm Kavach, and the Gemini agent explains it in their language. Every passbook transaction gets a Report a problem button with the details filled in. And in Paytm for Business, merchants can verify a payment against the settlement ledger before handing over goods.

## Slide 18: One service behind Paytm's API gateway

Under the hood, Kavach is one internal service behind Paytm's API gateway, and every surface calls the same three endpoints. To go to production, we swap the prototype's mock data for adapters to Paytm's fraud registry, merchant directory, passbook and settlement ledger. The tools, the policy and the agent stay the same. Complaints go to NPCI's dispute system and to 1930, and Gemini is called only when the rules aren't enough.

## Slide 19: Regulatory route: no new licence needed

Regulation. Kavach is an assistive and grievance-routing layer inside Paytm's existing UPI role. It moves no money itself, so no new licence is needed. It follows NPCI and RBI rules on reversals, compensation and liability, and the DPDP Act on consent and data minimisation. Our open questions: a direct link to the 1930 system, sharing fraud signals with partner banks, and the data terms for the model.

## Slide 20: First pilot: 60 days to prove or kill

Our first pilot runs for sixty days. Days one to thirty: our React app ships as a Paytm mini app, for fifty thousand users in two or three high-fraud districts and two thousand merchants, while we label real cases and calibrate. Days thirty-one to sixty: the warnings move into the native pay, collect and passbook screens behind a feature flag, with an A B test of one lakh users and ten thousand merchants. We continue if dispute filing gets at least thirty-five percent faster and retention of warned users rises by twenty-five percent. We kill it if genuine checkouts drop by more than one percent.

## Slide 21: What we need

What we need: a product manager, two engineers, a risk analyst and a compliance reviewer. Three to five lakh rupees for the pilot. Access to anonymised fraud reports, merchant names and the passbook. And support from Paytm's risk team, the partner banks and the 1930 team.

## Slide 22: Make trust visible

Kavach makes trust visible at every payment. Our ask: approve a sixty-day pilot. Thank you.
