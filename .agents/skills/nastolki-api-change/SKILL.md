---
name: nastolki-api-change
description: "Rules for changing the «Настолки» cloud API (Cloudflare Pages Functions in src/server, /api/*) that both the PWA and the native Android app use: backward-compatible changes only, server first with tests, clients must preserve unknown game fields, update the API contract docs. Use when adding or changing an endpoint, request or response field, or the game JSON format."
---

# Изменение API (контракт между клиентами)

## Шаги
1. Изменение только **обратно совместимое**: новые поля необязательные, старые не меняют смысл,
   новый эндпоинт вместо переделки старого.
2. Сервер хранит игру **целиком как JSON** (`profile_games.data`) и отдаёт как есть. Клиенты **обязаны сохранять
   незнакомые поля** (Android: колонка `raw` с исходным JSON), иначе PWA и APK затрут друг другу новые поля.
3. Порядок: сервер + тесты (`src/server/*.test.ts`) → выкладка → клиенты.
4. Обновить описание API в `docs/gpt/3-НАТИВНОЕ-ПРИЛОЖЕНИЕ.md` (раздел 4) и в скилле `nastolki-native-android`.
5. Ключи внешних сервисов (BGG и т.п.) — только на сервере, никогда в клиенте.
