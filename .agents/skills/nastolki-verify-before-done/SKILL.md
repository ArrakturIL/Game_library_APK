---
name: nastolki-verify-before-done
description: "Definition of done for «Настолки»: run npm run check (lint, typecheck, vitest, build) for the PWA or ./gradlew lint test assemble for the Android app, then check by eye on Galaxy S24 Ultra and iPhone sizes and on two devices for sync. Use before saying a task is finished, before merging a PR, or before reporting to the owner."
---

# Проверка перед «готово»

Ничего не называть готовым без реального прогона.

## PWA (корень репо)
```bash
npm ci
npm run check        # lint (oxlint) + typecheck (tsc) + тесты (vitest) + сборка
```

## Нативное Android-приложение (`android/`)
```bash
./gradlew lint testDebugUnitTest assembleDebug
./gradlew connectedDebugAndroidTest   # если есть эмулятор
```

## Глазами
- PWA: размеры **Galaxy S24 Ultra (412×915)** и **iPhone 14/15 Pro в Safari (393×659 + безопасная зона)**.
- Android: эмулятор как S24 Ultra (412×915 dp) и маленький (360×800 dp).
- Сценарии: добавление вручную, импорт через ИИ, поиск, фильтры и сброс, кубик, игра на столе, картотека, профиль,
  системное «назад» в каждом окне, **400 игр** (открываются за доли секунды).
- Облако: **два устройства**. Правка, удаление, офлайн → онлайн доходят до второго.

## Выход
Список того, что прогнано и чем. Что не проверено — так и написать в отчёте («не проверено на живом iPhone, нужно от тебя»).
