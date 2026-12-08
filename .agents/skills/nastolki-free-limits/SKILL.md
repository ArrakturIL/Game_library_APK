---
name: nastolki-free-limits
description: "Keeping «Настолки» within the Cloudflare free plan ($0 budget): about 100k Functions requests per day, 5M D1 rows read per day, 10k Workers AI neurons per day; one /api/sync request for everything, background sync at most once a minute, small cached cover thumbnails, external lookups only via the server cache. Use when adding any background job, polling, sync timing, image loading or AI call."
---

# Бесплатные лимиты Cloudflare

Бюджет проекта **$0**. Лимиты общие на весь аккаунт «Настолок»:
- Pages Functions — ~**100 тыс. запросов в сутки**;
- D1 — **5 млн прочитанных строк** в сутки, 100 тыс. записанных, 5 ГБ;
- Workers AI — **10 тыс. «нейронов»** в сутки.

## Правила
- Синхронизация — **одним запросом** `/api/sync` (свои игры + все общие библиотеки).
- Фоновые поводы (возврат в приложение, сеть, таймер) — **не чаще раза в минуту**; таймер пока на экране — раз в 5 минут;
  после правки — через ~3 с, одним запросом на несколько правок.
- Android: **не ставить периодический WorkManager каждые 15 минут** (≈100 запросов в сутки на человека → 1 000 человек
  съедят весь лимит). Максимум раз в 6–12 часов или «дослать неотправленное» разово.
- Обложки — маленькие копии на устройстве (~480 px), не оригиналы BGG по 0,1–4 МБ на каждом запуске.
- BGG, штрихкоды, ИИ — только через сервер (кэш в D1 `lookup_cache`).
- Новая фоновая активность → посчитать запросы в сутки на 1 000 активных и записать в `docs/DECISIONS.md`.
