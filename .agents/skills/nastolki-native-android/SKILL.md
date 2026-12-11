---
name: nastolki-native-android
description: "Full spec for building the native «Настолки» Android app from scratch and for free (Kotlin + Jetpack Compose, open-source libraries) that syncs with the same Cloudflare Pages Functions + D1 cloud as the PWA used on iPhones: data model, exact /api contract, sync algorithm, redesigned scene, play tools (first player, score pad, play journal, dice, hourglass), AI import JSON schema, barcode and BGG, free APK builds in GitHub Actions and sideload install. Use for any work on the Android app, APK, android/ folder or its CI. Repo: https://github.com/ArrakturIL/Game_library_APK"
---

# Нативное Android-приложение

Репозиторий: https://github.com/ArrakturIL/Game_library_APK · PWA: https://nastolki-6kv.pages.dev
Полное ТЗ — [references/SPEC.md](references/SPEC.md). Прочитать целиком перед первой строкой кода.

## Главное
- Это **полноценное приложение с нуля и бесплатно**: Kotlin + Jetpack Compose, бесплатные open-source библиотеки
  (кандидаты — SPEC, раздел 2.1), сборка APK в GitHub Actions, установка файлом.
- Ты и Claude работаете **на равных**; ограничитель — только владелец (`AGENTS.md`, разделы 2 и 5).
- **Дизайн готовый — PWA переносится один к одному** (композиция, элементы, тексты, ассеты, шрифты). Порядок работы
  и список того, что уже разошлось, — скилл `nastolki-design-port` и `docs/gpt/4-ДИЗАЙН-ПЕРЕНОС.md`.
  Владелец: «переработать не в плане компоновки, а в плане эффекта… оживить то, что есть».
- **«Живая комната»** (SPEC, раздел 7.0) — поверх эталона: тени, посадка на столе, свет, физика жестов, пыль, звук
  и вибро. Неподвижный кадр должен совпадать с PWA. Движок — Compose (выбрал владелец 10.12).
  Владельцу — без 3D-моделирования, только пошаговые инструкции.
- Синхронизация с PWA — через существующий API (SPEC, разделы 4–5). Сервер расширять можно, только обратно совместимо.
- **Незнакомые поля игры сохранять** (колонка `raw`), иначе PWA и APK затрут друг другу данные.
- Код — в `android/`, workflow — `.github/workflows/android.yml`, ветки — `gpt/…`. Куда класть файлы, лимиты
  размеров, коммиты, CI и релизы — скилл `nastolki-android-order` (`AGENTS.md`, раздел 12).
- Репо в формате SHA-256 → в workflow клонировать вручную (скилл `nastolki-deploy`).
- Ключ подписи APK — секреты GitHub Actions, резервная копия у владельца.
- Выдача: prerelease в GitHub Releases → Obtainium у владельца (правила тега — `nastolki-android-order`); `versionCode` растёт каждой сборкой;
  `android/` открывается в Android Studio без настроек (SPEC, раздел 10).
- **Пока основной исполнитель APK — ты (GPT):** веди всё сам, от кода до релиза.

## Этапы
Каркас → каталог (экраны — переносом 1:1) → фильтры → профиль и синхронизация → ИИ-импорт → штрихкод и BGG → инструментарий партии →
нативные плюсы (виджет, NFC, уведомления) → полировка. После каждого — скилл `nastolki-verify-before-done`
и отчёт (`nastolki-owner-report`).
