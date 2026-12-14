# «Настолки» для Android

Нативное приложение: Kotlin + Jetpack Compose, локальная база Room, то же облако, что у PWA.
Дизайн — PWA один к одному (`docs/gpt/4-ДИЗАЙН-ПЕРЕНОС.md`). Правила работы — `AGENTS.md` в корне, раздел 12.

## Где что лежит

```
android/
  app/src/main/java/app/nastolki/prototype/
    MainActivity.kt          вход в приложение
    LocalCatalog.kt          оболочка: какой экран открыт, переходы между ними
    data/                    «бэкенд в телефоне», без экранов
      catalog/               база Room, модель игры, импорт и экспорт
      cloud/                 запросы к облаку, синхронизация, шифрование сессии, фоновая отправка
      lookup/                поиск по названию и штрихкоду, правила скана
      party/                 игроки, партии, журнал, логика часов и жеребьёвки
    ui/                      дизайн-система сцены: шрифты, цвета, RoomArt, бумага, кнопки, геометрия
    feature/                 экраны, по папке на экран
      room/                  комната: шкаф, стол, шапка, низ, камера, коробка на столе
      shelves/               полки, корешки, картотека
      filters/               поднос фильтров и случайный выбор
      card/                  карточка и правка игры, фото обложки
      importing/             импорт через ИИ
      profile/               профиль и общие библиотеки
      lookup/                окно поиска и камера штрихкода
      tools/                 инструментарий: кто первый, счёт, журнал, часы, кубики
  app/src/main/res/          картинки (drawable-nodpi), шрифты, звуки, xml
  app/src/test/              JVM-тесты (Robolectric), пакеты повторяют main
  app/schemas/               схемы базы Room, по версиям
  tools/                     скрипты проверки (миграции, подпись APK, скриншот запуска)
```

## Сборка и проверка

Нужны JDK 17 или 21 и Android SDK 35.

```sh
cd android
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
python3 tools/room-cloud-migration-check.py
```

То же самое запускает CI (`.github/workflows/android.yml`) на каждый PR, который трогает `android/`.
В CI Gradle заранее скачивает и кэширует SDK Robolectric, чтобы тесты не обращались к Maven во время исполнения.
При обновлении Robolectric или смене SDK тестов сверяй версии SDK в `app/build.gradle.kts`.
Один тест: `./gradlew :app:testDebugUnitTest --tests '*.AgeFilterUiTest'`.

Эмулятор (установка, запуск, скриншот главного экрана) — только вручную: Actions → Android → Run workflow,
галочка «Запустить ещё и эмулятор». Он не блокирует PR и релиз.

## Тестовый канал Obtainium

- Источник: https://github.com/ArrakturIL/Game_library_APK, включены предварительные релизы.
  Фильтр заголовка `^Настолки Android Preview v`, фильтр APK `^nastolki-compose-preview\.apk$`.
- Идентификатор приложения `app.nastolki.prototype.compose.preview`. Не менять: иначе Obtainium поставит
  его как новое приложение, и база на телефоне останется в старом.
- Выпуск только из CI (`.github/workflows/android-release.yml`): Actions → Android release → Run workflow,
  версия (`0.1.11`) и галочка «Опубликовать». Или тег `v0.1.11-preview` на коммит в `main`. Внутри: тесты,
  `:app:assemblePreview`, подпись, сверка сертификата, prerelease. `versionCode` из версии (`0.1.11` → `111`).
- Ключ: `signing/preview.p12` (PKCS#12, AES-256), пароль — секрет `ANDROID_KEYSTORE_PASSWORD`, сертификат закреплён
  в `signing/preview-cert.sha256`. Если ключа нет, первый ручной запуск из `main` создаёт его сам.
- Локально `assemblePreview` без `ANDROID_KEYSTORE_FILE`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`,
  `ANDROID_KEY_PASSWORD` останавливается с понятной ошибкой.

Звуки футляра регенерируются: `python3 tools/render-case-audio.py app/src/main/res/raw`.
