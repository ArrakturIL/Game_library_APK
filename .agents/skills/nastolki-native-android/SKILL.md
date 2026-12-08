---
name: nastolki-native-android
description: "Building the fully native «Настолки» Android app (variant B: Kotlin + Jetpack Compose, Room, OkHttp, CameraX + ML Kit) that syncs with the same Cloudflare Pages Functions + D1 cloud as the PWA used on iPhones; covers data model, exact /api contract, sync algorithm, Compose room scene with existing assets, AI import JSON schema, barcode and BGG, free APK builds in GitHub Actions and sideload install. Use only when the owner explicitly starts the native app or asks about it."
---

# Нативное Android-приложение (вариант Б)

Полное ТЗ — [references/SPEC.md](references/SPEC.md). Читать целиком перед первой строкой кода.

## Главное
- Стартовать **только по прямому слову владельца.** Сначала — 5 вопросов пачкой (SPEC, раздел 13) и план этапов (раздел 12).
- Первый результат — черновик: отладочный APK из GitHub Actions + скрины главного экрана на S24.
- Источник истины — код PWA (`src/`). Документ разошёлся с кодом — верь коду и поправь документ.
- Сервер на первом этапе **не менять**. Клиенты равноправны; **незнакомые поля игры сохранять** (колонка `raw`).
- Хеш, палитра и ширины корешков — точно как `src/scene/layout.ts`, чтобы игра выглядела одинаково в PWA и APK.
- Синхронизация — порт `syncAll` из `src/data/sync.ts`, с лимитами из скилла `nastolki-free-limits`.
- Репо SHA-256 → в Android-workflow клонировать вручную (скилл `nastolki-deploy`).
- Ключ подписи APK — секреты GitHub Actions; резервная копия у владельца. Раздачу семье выбирает владелец.

## Этапы
1. Каркас и пустая сцена → 2. Каталог локально → 3. Фильтры и кубик → 4. Профиль и синхронизация →
5. Импорт через ИИ и экспорт → 6. Штрихкод и BGG → 7. Полировка. После каждого — скилл `nastolki-verify-before-done`
и черновик владельцу (скилл `nastolki-feature-draft-first`).
