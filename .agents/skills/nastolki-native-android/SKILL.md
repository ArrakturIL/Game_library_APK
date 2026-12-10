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
- **Дизайн можно и нужно перерабатывать**: нынешняя сцена PWA — отправная точка. Новое показывать черновиком (APK + скрины).
- **Главная цель — «живая комната»** (SPEC, раздел 7.0): свет по рисованным слоям, физика жестов, пыль, параллакс,
  звук и вибро под материал, 3D только точечно. Начать с прототипа футляра в Compose и в Godot — владелец выбирает
  пальцем на S24. Владельцу — без 3D-моделирования, только пошаговые инструкции.
- Синхронизация с PWA — через существующий API (SPEC, разделы 4–5). Сервер расширять можно, только обратно совместимо.
- **Незнакомые поля игры сохранять** (колонка `raw`), иначе PWA и APK затрут друг другу данные.
- Код — в `android/`, workflow — `.github/workflows/android.yml`, ветки — `gpt/…`.
- Репо в формате SHA-256 → в workflow клонировать вручную (скилл `nastolki-deploy`).
- Ключ подписи APK — секреты GitHub Actions, резервная копия у владельца.
- Выдача: мерж в `main` → GitHub Release → Obtainium у владельца; `versionCode` растёт каждой сборкой;
  `android/` открывается в Android Studio без настроек (SPEC, раздел 10).
- **Пока основной исполнитель APK — ты (GPT):** веди всё сам, от кода до релиза.

## Этапы
Каркас + прототип «живой комнаты» → каталог → фильтры → профиль и синхронизация → ИИ-импорт → штрихкод и BGG → инструментарий партии →
нативные плюсы (виджет, NFC, уведомления) → полировка. После каждого — скилл `nastolki-verify-before-done`
и отчёт (`nastolki-owner-report`).
