# Tá Cuiar Padel Team — Web App

Responsive web version (phone, tablet and desktop) of the Android app in
[`../app`](../app). It is an installable PWA built with **Vite + React +
TypeScript** and offers the same features:

| Tab | What it does |
| --- | --- |
| **Missa** | Next Saturday game, live countdown, open/closed status (Thursday 15:00 → Saturday 10:30), Top‑32 counter, one-tap self enrolment |
| **Inscrições** | Enrol players (main list of 32 + reserves R1…), pre-fix pairs, cancel with the fines reminder |
| **Duplas** | Animated pair draw and court draw, courts 1‑4 (Masculino) and 5‑8 (Misto), pre-fixed pairs, tap-to-swap players |
| **Bot WA** | WhatsApp assistant: paste a WhatsApp list, add players, check "X joga sábado?", build the official list, send per-player status via `wa.me` |
| **Clube** | Athlete registration, Hall of Fame (with photos), club rules & fines, payment details (IBAN / Multicaixa Express) |

Admin / Utilizador modes, the "Forçar Abertura" bypass, "Simular 35 Jogadores"
and the other admin functions work the same as on Android.

Layout: bottom navigation and bottom-sheet dialogs on phones; a side rail,
multi-column dashboard, sticky enrolment form and side-by-side courts on
desktop.

## Run it

```bash
cd web
npm install
npm run dev        # http://localhost:5173
```

```bash
npm test           # unit tests (draw logic, schedule, bot parser, WhatsApp text)
npm run build      # production build in web/dist
npm run preview    # serve the build
```

## Two backends

**Modo Local (default, no setup).** With no Firebase variables, everything is
stored in the browser (`localStorage`) and the WhatsApp bot uses a built-in
offline parser (understands "Inscreve o João e a Ana (F) 923…", pasted lists,
"O Ivan joga sábado?", "Cria a lista…"). Good for trying the app or for a
single organiser on one device.

**Firebase (shared with the Android app).** Copy `.env.example` to `.env` and
fill in the web-app config from Firebase Console → Project settings → Your
apps → *Add app → Web*. The web app then uses:

- **Firebase Auth** — Google sign-in (popup, redirect fallback) and SMS phone
  sign-in. Enable both providers and add your web domain under
  *Authentication → Settings → Authorized domains*.
- **Cloud Firestore** — the same named database and paths as Android
  (`users/{uid}`, `inscriptions`, `winners`, `bot_messages`), so the existing
  [`../firestore.rules`](../firestore.rules) apply unchanged and data syncs
  live between phone app and web.
- **Firebase AI Logic (Gemini)** — the same system prompt, JSON schema and
  primary/fallback models as `PadelWhatsAppBotEngine.kt`.
- **App Check** (optional) — set `VITE_RECAPTCHA_ENTERPRISE_SITE_KEY` with a
  reCAPTCHA Enterprise *web* key if enforcement is on.

## Deploy

The build is static and relocatable (`base: './'`). The repo's
`firebase.json` now includes a `hosting` section pointing at `web/dist`:

```bash
cd web && npm run build && cd .. && firebase deploy --only hosting
```

Any static host (Netlify, Vercel, GitHub Pages, nginx…) works too.

## Differences from the Android app

- The pair/court draw is saved on the device, so a page refresh keeps it
  (Android keeps it in memory only).
- Hall of Fame photos picked on the web are stored in that browser; the
  Firestore document gets a short `local-img:` reference (rules cap
  `imageUri` at 500 chars). Pasting an `https://` image link also works.
- WhatsApp messages open through `wa.me` links (WhatsApp app on phones,
  WhatsApp Web/Desktop on computers) instead of Android share intents.
- Pair generation: with fewer than 8 mixed pairs but more than 8 pairs in
  total, the original Android logic kept moving male pairs from courts 1‑4 to
  the mixed courts until those were full (e.g. 3 mixed + 6 male pairs ended as
  8 on courts 5‑8 and 1 on courts 1‑4). This is fixed in both apps: male pairs
  only move when courts 1‑4 would overflow (`src/lib/pairing.ts` here,
  `app/.../data/CourtAllocation.kt` on Android).

## Project layout

```
src/
  lib/        pure logic: types, schedule, pairing/draw, WhatsApp text (+ tests)
  data/       repository contract, localStorage + Firestore backends, auth
  ai/         bot prompt/schema, Gemini engine, offline engine (+ tests)
  state/      PadelStore — port of PadelViewModel
  screens/    Auth, Missa, Inscrições, Duplas, Bot WA, Clube
  ui/         icons, dialog, toasts, category picker
public/       PWA manifest, service worker, icons
```
