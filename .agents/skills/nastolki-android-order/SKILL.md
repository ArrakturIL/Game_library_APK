---
name: nastolki-android-order
description: "Rules for keeping the «Настолки» Android project tidy: where code, tests, images, fonts and scripts go (data / ui / feature packages), size limits for files, images and the APK, code style, one branch and one draft PR per task, commit and CI rules (no [skip ci] on code, stop after two identical failures), prerelease tags for Obtainium, and how STATUS is written. Use before creating any file in android/, before every commit, push, CI rerun or APK release."
---

# Порядок в Android-проекте

Полный свод — `AGENTS.md`, раздел 12. Здесь — чек-лист перед действием.

## Перед тем как создать файл
- Без экрана (база, сеть, JSON, правила) → `data/<тема>/`. Экран → `feature/<экран>/`. Общий вид (шрифт, цвет,
  элемент на 2+ экранах) → `ui/`. Переходы → только `LocalCatalog.kt`. Тест — тот же пакет в `src/test`.
- Картинка уже есть в PWA (`src/assets/scene/`)? Берёшь её, имя `room_<имя>.webp`. Есть ли такая же в
  `res/drawable-nodpi/` под другим именем? Тогда используешь существующую.
- Новая картинка, значок, текст или окно, которых нет в PWA → не делать, сначала склейка и «да» владельца.

## Лимиты
| Что | Предел |
|---|---|
| Файл Kotlin | 400 строк (больше — режь при правке) |
| Одна `@Composable` | 100 строк |
| Картинка WebP | 250 КБ, ×2 от размера на S24 |
| Все картинки | 4 МБ |
| Звук | 100 КБ |
| APK | 30 МБ; +1 МБ за PR — объяснить |

## Перед коммитом
- Одно изменение на коммит, функция и тесты — разные коммиты. Сообщение по-русски.
- Локально: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` и
  `python3 tools/room-cloud-migration-check.py` (из `android/`).
- `[skip ci]` — только если коммит меняет одни документы.
- Не коммитить: `build/`, APK, ключи, логи, скриншоты QA, временные скрипты.

## Ветки и CI
- Одна ветка `gpt/<тема>` от свежего `main`, сразу черновой PR. Не больше одной открытой Android-ветки.
- CI красный → читаешь лог, находишь причину. Второе падение по той же причине → **стоп и вопрос владельцу**.
- Эмулятор — только ручной запуск workflow Android с галочкой. Логику проверяют Robolectric-тесты.

## Релиз APK
- Только CI (`android-release.yml`): Actions → «Android release» → Run workflow, версия + «Опубликовать»,
  или тег `v<версия>-preview` на коммит в `main` с зелёным CI. Локальные APK в релизы не выкладывать.
- `versionCode` = из версии (`0.1.11` → `111`), версия только растёт. `applicationId` и путь `MainActivity` не трогать.
- Ключ `android/signing/preview.p12` и пароль-секрет `ANDROID_KEYSTORE_PASSWORD` не трогать и не пересоздавать.
  Workflow упал на ключе или пароле — не обходить, сказать владельцу.

## После работы
- `docs/STATUS.md` → раздел «Нативное приложение»: переписать сводку (до 30 строк), не добавлять дневник.
- Решения — одной-двумя строками в `docs/DECISIONS.md`.
