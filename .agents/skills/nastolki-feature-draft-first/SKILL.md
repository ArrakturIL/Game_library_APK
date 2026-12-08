---
name: nastolki-feature-draft-first
description: "Workflow for any new feature in «Настолки»: ask the owner's vision first (one batch of short questions), build in a branch, show a draft (preview deploy or debug APK plus screenshots on S24 and iPhone), merge to main only after the owner says yes, then add a «Что нового» entry for big changes. Use whenever the task adds new behavior or a new screen, not for bug fixes."
---

# Новая функция: черновик → «да» → выкладка

Владелец злится на самодеятельность. Для **новых функций** (не для багфиксов) — только так:

## Шаги
1. Нет его видения — спросить **пачкой коротких вопросов** в конце этапа. Макеты без спроса не рисовать.
2. Сделать в отдельной ветке `feature/<что>` (или по правилам агента).
3. Черновик:
   - PWA: PR → CI выкладывает превью Pages (адрес в логе CI, «Deployment alias URL», вид `https://<ветка>.nastolki-6kv.pages.dev`);
   - APK: отладочная сборка из GitHub Actions (артефакт).
4. Показать владельцу: скрины на S24 и iPhone, что изменится, что решил сам (решения — в `docs/DECISIONS.md`).
5. **Только после его «да»** — мерж в `main` (PWA выкладывается сама) или выпуск APK.
6. Крупное заметное обновление → запись «Что нового»: PWA `src/data/whatsNew.ts` (новая запись в начало, id = дата,
   при двух в день — `2026-12-08b`). Мелочи туда не писать.

## Не надо
- Ставить новую идею в начало очереди — она идёт в бэклог `docs/STATUS.md`.
- «Улучшать» соседний код попутно.
