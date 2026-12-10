---
name: nastolki-feature-draft-first
description: "Workflow for any new feature in «Настолки»: ask the owner's vision first (one batch of short questions), build in a branch, show a draft (preview deploy or debug APK plus screenshots on S24 and iPhone), merge to main only after the owner says yes, then add a «Что нового» entry for big changes. Use whenever the task adds new behavior or a new screen, not for bug fixes."
---

# Новая функция: черновик → «да» → выкладка

Новая функция доходит до телефонов людей только после «да» владельца. Внутри ветки — полная свобода в коде, но
**дизайн экранов — эталон PWA один к одному** (скилл `nastolki-design-port`): своё оформление не придумывать,
предлагать склейкой «как в PWA | как предлагаю» и ждать «да».

## Шаги
1. Если нужно его мнение — спросить **пачкой коротких вопросов**, а пока ждёшь — делать по самому обоснованному варианту.
2. Сделать в отдельной ветке (`gpt/<что>` у GPT, `claude/<что>` у Claude).
3. Черновик:
   - PWA: PR → CI выкладывает превью Pages (адрес в логе CI, «Deployment alias URL», вид `https://<ветка>.nastolki-6kv.pages.dev`);
   - APK: отладочная сборка из GitHub Actions (артефакт).
4. Показать владельцу: скрины на S24 и iPhone, что изменится, что решил сам (решения — в `docs/DECISIONS.md`).
5. **Только после его «да»** — мерж в `main` (PWA выкладывается сама) или выпуск APK.
6. Крупное заметное обновление → запись «Что нового»: PWA `src/data/whatsNew.ts` (новая запись в начало, id = дата,
   при двух в день — `2026-12-08b`). Мелочи туда не писать.

## Заметки
- Новые идеи из разговоров — в бэклог `docs/STATUS.md`.
- Крупные попутные переделки — отдельным PR, чтобы черновик было легко смотреть.
