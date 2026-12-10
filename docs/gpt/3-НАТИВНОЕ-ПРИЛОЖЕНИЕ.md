# 3. ТЗ: нативное Android-приложение «Настолки»

**Репозиторий:** https://github.com/ArrakturIL/Game_library_APK · **PWA:** https://nastolki-6kv.pages.dev

Это **полноценное ТЗ** на нативное Android-приложение **с нуля и бесплатно**: **Kotlin + Jetpack Compose**,
без WebView и без Capacitor. Приложение синхронизируется с **тем же облаком**, что и PWA (Cloudflare Pages Functions + D1):
владелец (Samsung Galaxy S24 Ultra) и семья на Android работают в APK, iPhone семьи и друзей — в PWA, и все видят
одни и те же игры.

Правила работы — `AGENTS.md` в корне репо (ты и Claude работаете на равных, ограничитель — только владелец).
Процедуры (проверки, миграции, выкладка, отчёт) — скиллы в `.agents/skills/`.
Поведение и данные сверяй с **кодом PWA** (`src/`): если документ и код расходятся, верь коду и поправь документ.
Документ составлен по состоянию `main` на 10.12.2026.

---

## 0. Старт

1. Прочитать `AGENTS.md`, этот файл, `docs/STATUS.md`, посмотреть код PWA (`src/data`, `src/server`, `src/scene`).
2. Записать в `docs/STATUS.md` раздел «Нативное приложение» с планом этапов (раздел 12) и вести его.
3. Если есть вопросы к владельцу (раздел 13) — задать **одной пачкой** и сразу начинать каркас, не дожидаясь ответов:
   всё, что не требует его действий, делай по самому обоснованному варианту.
4. Первый показ владельцу — отладочный APK из GitHub Actions + скриншоты на S24 Ultra.

---

## 1. Цели

1. **Полноценное нативное приложение** с функциями PWA: каталог на полках, поиск, картотека, фильтры, кубик «случайно»,
   открытая игра, добавление (вручную, ИИ-импорт, штрихкод, BGG), профиль и общие библиотеки, экспорт,
   **инструментарий партии** (кто первый, счёт, журнал партий, кубики, песочные часы, «пыль» на давно не игранных).
2. **Дизайн — переработать и доработать.** Нынешняя сцена PWA (комната, механический стеллаж, стол с сукном, латунь) —
   отправная точка и источник ассетов. Владелец хочет лучше: предлагай свои решения, используй бесплатные open-source
   библиотеки и свободные ресурсы (раздел 2.1), показывай черновиком.
3. **Синхронизация с PWA** через существующий API (раздел 4). Сервер можно расширять (например, синхронизация журнала
   партий), только обратно совместимо — PWA на айфонах не должна сломаться.
4. **Local-first:** всё работает без сети, догоняет при появлении сети.
5. **Всё бесплатно:** open-source библиотеки, бесплатный Cloudflare, сборка APK в GitHub Actions (публичный репо — минуты
   бесплатны), выдача через GitHub Releases + Obtainium (раздел 10).

**Сильные стороны натива — использовать на полную:** быстрый холодный старт, плавные 120 Гц анимации на S24,
нативный сканер штрихкодов, системное «назад» и predictive back, данные не чистятся браузером, фоновая синхронизация,
мультитач без ограничений (кто первый — сколько угодно пальцев), вибрация (haptics), виджет на главный экран,
ярлыки приложения, NFC-метки на коробках, уведомления, тема по обоям (Material You) как опция.

**Не делаем:** iOS-натив (айфоны остаются на PWA). Магазины приложений и публичную раздачу APK решает владелец, когда дойдёт.

---

## 2. Архитектура

```
android/                      ← отдельная папка в том же репозитории
  settings.gradle.kts, build.gradle.kts, gradle/libs.versions.toml
  app/
    src/main/java/app/nastolki/
      data/        Room (GameEntity, LibraryEntity, DAO), репозиторий, импорт/экспорт, фильтры
      net/         CloudApi (OkHttp + kotlinx.serialization), LookupApi (BGG/штрихкоды/обложки/ИИ)
      sync/        SyncEngine (порт src/data/sync.ts), SyncScheduler (WorkManager + триггеры)
      scene/       Compose-сцена: Stage, Cabinet, Shelf, Box, Table, Filters, GameOnTable, Drawer (картотека)
      sheets/      панели-пергаменты: форма игры, добавление, импорт, скан, профиль, BGG-поиск
      scan/        CameraX + ML Kit Barcode
      ui/theme/    шрифты, цвета, «гравировка», «чернила»
    src/main/res/drawable-nodpi/   ассеты сцены (webp)
    src/main/res/font/             kurale, pt_serif(_bold), marck_script, bad_script (.ttf)
    src/test/ , src/androidTest/
```

**Базовый стек (последние стабильные версии на момент старта, зафиксировать в `libs.versions.toml`):**

| Что | Чем |
|---|---|
| Язык / UI | Kotlin 2.x, Jetpack Compose (BOM), Material 3 только как база (вид — свой, не «материальный») |
| Навигация | одна Activity, состояние сцены в ViewModel; панели — свои оверлеи, системное «назад» через `BackHandler`/predictive back |
| Локальная база | Room (+ KSP), Flow для живых списков |
| Настройки устройства | DataStore Preferences (вид полок, «Любимые», «Частые», кэш цветов корешков, «что нового» прочитано) |
| Сеть | OkHttp + kotlinx.serialization (JSON); Retrofit по желанию |
| Картинки | Coil 3 (дисковый кэш), уменьшенные копии обложек ~480 px |
| Фон | WorkManager (разовые задачи с ограничением «есть сеть») |
| Камера / штрихкод | CameraX + ML Kit Barcode Scanning (**bundled**-модель, не требует Play Services) |
| DI | ручной (один `AppContainer`), без Hilt — проще и быстрее сборка |
| Тесты | JUnit + kotlinx-coroutines-test + Room in-memory; MockWebServer для API; Compose UI tests |

- `minSdk 26` (Android 8), `targetSdk` — последний стабильный. Edge-to-edge (обязателен на новых targetSdk).
- `applicationId` = `app.nastolki` (меняется только с потерей установок — выбрать один раз).
- Только портрет.

### 2.1. Бесплатные библиотеки и ресурсы (поощряются)

Всё ниже бесплатно. Перед подключением проверь лицензию (Apache-2.0 / MIT / BSD / ISC / OFL / CC0 — ок) и актуальность.
Выбор за тобой: это кандидаты, а не обязательный список.

| Зачем | Кандидаты |
|---|---|
| Картинки и кэш обложек | **Coil 3** (Apache-2.0) |
| Размытие/стекло, глубина сцены | **Haze** (Apache-2.0) |
| Анимации-иллюстрации | **Lottie for Compose** (Apache-2.0); **Rive** (рантайм MIT, редактор с бесплатным тарифом) |
| 3D: коробки, кубики, стол | **SceneView** (Apache-2.0, на Google **Filament**, Apache-2.0) — настоящие 3D-кубики и коробки с толщиной |
| Зум обложки, жесты | **Telephoto** (Apache-2.0) |
| Перетаскивание (порядок игроков, полки) | **Reorderable** (Calvin-LL, Apache-2.0) |
| Графики статистики журнала | **Vico** (Apache-2.0) |
| Конфетти/салют победителю | **Konfetti** (ISC) |
| Цветовые темы из обложки/обоев | **MaterialKolor** (MIT), Palette из AndroidX (Apache-2.0) |
| Штрихкоды | **ML Kit Barcode (bundled)** — бесплатно, но закрытый код; открытая замена — **zxing-cpp** (Apache-2.0) |
| Сеть, JSON | OkHttp / **Ktor client** (Apache-2.0), kotlinx.serialization |
| База | Room или **SQLDelight** (Apache-2.0) |
| Иконки | **Phosphor** (MIT), **Tabler Icons** (MIT), **Lucide** (ISC) |
| Шрифты | Google Fonts (OFL): Kurale, PT Serif, Marck Script, Bad Script и любые другие с кириллицей |
| Текстуры (дерево, сукно, кожа, бумага) | **Poly Haven**, **ambientCG** (CC0) |
| Игровая графика, звуки | **Kenney** (CC0); Freesound — только CC0 |

Свои рисунки владелец делает в ChatGPT (скилл `nastolki-game-assets`) — предлагай, какие нужны.
Платные SDK и сервисы — нет (бюджет $0).

---

## 3. Модель данных

### 3.1. Игра (как её видит облако — «wire»-формат)

Это **точный** формат PWA (`src/data/types.ts`, тип `Game` без `libraryId` и `dirty`). Сервер хранит игру **целиком как JSON**
(`profile_games.data`) и отдаёт обратно как есть.

```jsonc
{
  "id": "3f2b…",            // строка ≤ 64, у новых игр — UUID v4. Обязательно.
  "title": "Каркассон",     // строка, обязательно, непустая
  "year": 2000,             // ?
  "bggId": 822,             // ? номер игры на BoardGameGeek
  "coverUrl": "https://cf.geekdo-images.com/…",  // ? https-ссылка ИЛИ "data:image/jpeg;base64,…" (фото коробки, ≤ 60 000 знаков, квадрат 360 px)
  "minPlayers": 2, "maxPlayers": 5,     // ?
  "minMinutes": 30, "maxMinutes": 45,   // ?
  "minAge": 7,                          // ?
  "complexity": 1.9,        // ? 1–5 как «weight» у BGG; уровни: <2.2 лёгкая, <3.4 средняя, иначе сложная
  "categories": ["Семейные"],  // всегда массив (может быть пустым)
  "played": true,           // ? undefined = не отмечали
  "note": "…",              // ?
  "barcodes": ["4620011810012"],  // всегда массив; цифры 8–14
  "source": "manual",       // manual | bgg | ai-import | bgg-collection | barcode
  "createdAt": 1733400000000,     // мс
  "updatedAt": 1733400000000,     // мс, обязательно; по нему решаются конфликты
  "deletedAt": 1733500000000,     // ? мягкое удаление: запись живёт, чтобы удаление дошло до всех
  "ownerId": "uuid-профиля",       // ? чья копия
  "ownerName": "Саша"              // ? подпись владельца
}
```

Отсутствующее поле = «не знаем» (в JSON его просто нет, не `null`). Базовые категории (тот же список в промпте ИИ):
`Семейные, Пати, Стратегии, Кооперативы, Дуэльные, Детские, Карточные, Абстрактные, Приключения, Детективы` + свои метки.

> **Важно: сохранять незнакомые поля.** Если PWA завтра добавит поле (например, для «Партии»), а APK его не знает
> и при правке перезапишет игру без него — поле пропадёт у всех. Поэтому в Room храни **исходный JSON целиком**
> (`raw: String`) рядом с разобранными полями, а при отправке бери `raw`, накладывай свои изменения и отправляй.
> Тот же принцип — для ответов сервера: незнакомые ключи игнорировать (`ignoreUnknownKeys = true`), но не терять.

### 3.2. Room

```kotlin
@Entity(tableName = "games", indices = [Index("libraryId"), Index("dirty"), Index("bggId")])
data class GameEntity(
  @PrimaryKey val id: String,          // для чужих игр: "$circleId/$ownerId/$gameId" (как foreignId в PWA)
  val libraryId: String,               // "Мои игры" или id общей библиотеки
  val title: String,
  val titleNorm: String,               // нижний регистр, ё→е, одиночные пробелы — для поиска и дублей
  val year: Int?, val bggId: Int?, val coverUrl: String?,
  val minPlayers: Int?, val maxPlayers: Int?, val minMinutes: Int?, val maxMinutes: Int?,
  val minAge: Int?, val complexity: Double?,
  val categories: List<String>, val barcodes: List<String>,   // TypeConverter → JSON
  val played: Boolean?, val note: String?, val source: String,
  val createdAt: Long, val updatedAt: Long, val deletedAt: Long?,
  val ownerId: String?, val ownerName: String?,
  val dirty: Boolean,                  // правка ещё не ушла в облако (только для своих игр)
  val raw: String,                     // исходный wire-JSON целиком
)

@Entity(tableName = "libraries")
data class LibraryEntity(
  @PrimaryKey val id: String,
  val name: String,
  val code: String?,                   // null у «Моих игр»; у общей — 10 символов без дефиса
  // «Мои игры»:
  val accountId: String?, val login: String?, val token: String?, val me: String?, val seq: Long?,
  // общая библиотека:
  val admin: String?,                  // ключ создателя: сменить код / удалить для всех
  val gone: Boolean,                   // код больше не действует (удалили, сменили, выгнали)
  val joined: Boolean,
  val members: String?,                // JSON [{id,name}]
  val cursors: String?,                // JSON {accountId: seq}
  val syncedAt: Long?, val createdAt: Long, val updatedAt: Long,
)
```

- «Мои игры» — одна строка без `code`, создаётся при первом запуске.
- Список на полках: свои (`libraryId == mine`) или выбранная общая библиотека; `deletedAt == null`;
  сортировка как в PWA: `Collator` для `ru`, без учёта регистра, числа по значению («Игра 2» < «Игра 10»).
- Только на устройстве (DataStore): `view` (что на полках), `shelves` («Любимые» до 4 + счётчики открытий для «Частых»,
  полураспад 30 дней — `src/data/shelves.ts`), кэш цветов корешков, прочитанная запись «Что нового».

---

## 4. API-контракт (по `src/server/api.ts`, `lookup.ts`, `covers.ts`, `gameInfo.ts`, `titles.ts`, `img.ts`)

**База:** `https://nastolki-6kv.pages.dev` (вынести в `BuildConfig`). CORS нативу не мешает.

**Облако библиотек:** все запросы `POST`, тело JSON, ответ JSON. Ошибка — HTTP-код + `{"error": "текст для человека по-русски"}`
(текст можно показывать как есть). Ключ входа (`token`) передаётся **в теле**, не в заголовке.

| Код | Что значит | Что делать |
|---|---|---|
| 400 | неверный запрос | показать `error` |
| 401 | профиль не найден / ключ протух | стереть `token`, показать «Вход устарел — войди в профиль ещё раз» |
| 403 | тебя нет в этой библиотеке / не создатель | общая библиотека → `gone = true` |
| 404 | кода нет (библиотеку удалили или сменили код) | `gone = true`, «Код больше не действует…» |
| 409 | логин занят | показать |
| 429 | лимит (10 неудач в час с IP и т.п.) | показать, не повторять автоматически |
| 0 / сеть | нет связи | тихо, повторить позже |

### 4.1. Профиль

| Эндпоинт | Тело | Ответ |
|---|---|---|
| `/api/register` | `{login, password, name}` | `201 {id, name, login, token}` |
| `/api/login` | `{login, password}` | `{id, name, login, token}` |
| `/api/logout` | `{token}` | `{ok:true}` |
| `/api/profile` | `{token, name}` | `{id, name}` — сменить подпись игр |

- Логин: 3–30 знаков, буквы (любые), цифры, `. - _`, первым — буква/цифра; хранится в нижнем регистре.
- Пароль ≥ 6 знаков. Почты нет.
- `token` хранить в Room/DataStore; исключить из системного бэкапа (`dataExtractionRules`).

### 4.2. Синхронизация (основной запрос)

`POST /api/sync`
```jsonc
// запрос
{
  "token": "…",
  "since": 123,                 // курсор «Моих игр»: до какого seq уже получено (0 — с начала)
  "changes": [ /* wire-игры с dirty, ≤ 200 шт. и ≤ ~1,5 МБ JSON, каждая ≤ 80 000 знаков */ ],
  "circles": [                  // ≤ 20 общих библиотек, только joined && !gone
    { "code": "ABCDEFGHJK", "cursors": { "<accountId>": 57, "…": 0 } }
  ]
}
// ответ
{
  "name": "Саша",               // актуальная подпись профиля
  "seq": 130, "more": false,    // новый курсор «Моих игр»; more=true → спросить ещё раз
  "games": [ /* свои игры, изменённые на других устройствах */ ],
  "circles": [
    { "code": "ABCDEFGHJK", "id": "…", "name": "Семья",
      "members": [{ "id": "…", "name": "Мама" }, …],
      "cursors": { "<accountId>": 61, … },
      "more": false,
      "games": [ { "owner": "<accountId>", "game": { /* wire */ } }, … ] },
    { "code": "ZZZ…", "status": 404, "error": "Библиотеки с таким кодом нет. Проверь код." }   // ошибка одной библиотеки
  ]
}
```
- Ответ режется по размеру (≤ 500 игр и ~3 МБ на всё) → флаг `more`. Повторять, пока `more == false` и неотправленного нет.
- Свои игры в `circles[].games` **не приходят** (они и так в «Моих играх»).

### 4.3. Остальное облако

| Эндпоинт | Тело | Ответ |
|---|---|---|
| `/api/profile/sync` | `{token, since, changes}` | `{name, seq, more, games}` — только свои игры (перед выходом, перед входом в библиотеку) |
| `/api/libraries` | `{token, name}` | `201 {id, name, code, admin}` — создать общую; **`admin` сохранить** (менять код/удалять) |
| `/api/join` | `{token, code}` | `{id, name}` — войти по коду |
| `/api/circle` | `{token, code, cursors}` | как элемент `circles[]` выше — полки одной библиотеки сразу после входа |
| `/api/leave` | `{token, code}` | `{ok:true}` |
| `/api/rekey` | `{code, admin}` | `{code}` — новый код (только создатель) |
| `/api/delete` | `{code, admin}` | `{ok:true}` — удалить общую для всех (только создатель; **спросить подтверждение**) |

**Код библиотеки:** 10 символов из `ABCDEFGHJKMNPQRSTUVWXYZ23456789` (без 0/O/1/I/L). Показывать как `ABCDE-FGHJK`.
При вводе: верхний регистр, выкинуть всё кроме `A-Z0-9`. Ссылка-приглашение: `https://nastolki-6kv.pages.dev/#join=ABCDE-FGHJK`
— из вставленного текста код доставать так же, как `findCode()` в `api.ts` (ссылка, «голый» код или целое сообщение).

### 4.4. Справочники (GET, без токена, лимит ~600 запросов в час с IP, ответы кэшируются на сервере)

| Эндпоинт | Ответ |
|---|---|
| `/api/barcode?code=4620011810012` | `{code, name?, candidates:[{id, name, year?, thumbnail?, image?, confidence?}], verified}` — `id` = bggId |
| `/api/bgg/search?q=каркассон` | `{hits:[{id, name, year?, isExpansion}]}` |
| `/api/bgg/thing?ids=822,13` (≤ 20) | `{things:[{id, name, altNames[], year?, minPlayers?, maxPlayers?, minMinutes?, maxMinutes?, minAge?, weight?, image?, thumbnail?, categories[], mechanics[], subdomains[], isExpansion}]}` |
| `/api/bgg/collection?user=<ник>` | `200 {games:[{id, name, year?, image?, thumbnail?}]}` или **`202 {pending:true}`** — BGG собирает, повторять раз в ~5 с до ~2 мин |
| `/api/cover?title=…&alt=…&bggId=…&code=…` | `{url: string\|null, source?: "bgg"\|"gameupc"\|"wikipedia"}` |
| `/api/gameinfo?title=…&year=…&bggId=…` | `{info: {ruTitle?, minPlayers?, maxPlayers?, minMinutes?, maxMinutes?, minAge?, complexity?, categories?} \| null}` — ИИ Cloudflare, запасной источник |
| `POST /api/titles` `{titles:[…≤150]}` | `{fixes:[{i, to}]}` — опечатки в названиях (не чаще 6 раз в сутки) |
| `/api/img?u=<https-ссылка на обложку>` | сама картинка (прокси для geekdo-images / wikimedia / gameupc) |

- `/api/bgg/*` отвечает `503 {error, off:true}`, если на сервере нет токена BGG → показать «поиск BGG не подключён»
  и предложить «Заполнить по названию» (`/api/gameinfo`) или ввод вручную.
- Нативу `/api/img` не нужен для цвета корешка (Coil читает пиксели любой картинки), но можно использовать как зеркало.
- **Ключи внешних сервисов в APK не класть никогда.** Всё через наш сервер.

---

## 5. Синхронизация на устройстве (порт `src/data/sync.ts`)

Алгоритм `syncAll` — переносить один в один, это проверено в бою:

1. Нет `token` у «Моих игр» → ничего не делать (без профиля всё живёт локально).
2. Общие библиотеки с `joined == false` (добавлены, но ещё не вошли) → `/api/join`, затем `/api/circle`.
3. Цикл (страховка — не больше 1000 кругов):
   - `batch` = свои игры с `dirty == true`, не больше 200 штук и ~1,5 МБ JSON (но хотя бы одна);
   - `POST /api/sync` с `since = mine.seq`, `changes = batch`, `circles = [{code, cursors}]`;
   - **применить свои:** для каждой отправленной — снять `dirty`, **если она не изменилась за время запроса**
     (сравнить `updatedAt`); для каждой пришедшей — записать, если локальной нет или `local.updatedAt < remote.updatedAt`
     (`libraryId = mine`, `ownerId = accountId`, `ownerName = res.name`, `dirty = false`); сохранить `seq`, `me = name`;
   - **применить каждую общую:** ошибка 404/403 → `gone = true`; иначе для каждой `{owner, game}` (кроме `owner == я`)
     id = `"$circleId/$owner/${game.id}"`, записать если новее; игры участников, которых больше нет в `members`, удалить;
     сменилось имя — обновить `ownerName`; сохранить `name`, `members`, `cursors`, `syncedAt`;
   - выйти, если `!more` (ни у своих, ни у общих) и неотправленного не осталось (или батч был пуст).
4. 401 → стереть `token`, сообщить «Вход устарел».

**Когда синхронизировать** (лимиты бесплатные, считать каждый запрос!):
- при запуске; при возврате в приложение (`ON_START`) — **если с прошлого удачного раза прошло ≥ 60 с**;
- при появлении сети (`ConnectivityManager` callback) — с тем же условием;
- через ~3 с после правки (несколько правок подряд — один запрос); правки и ручное «Обновить» — всегда;
- пока приложение на экране — раз в 5 минут.
- Фон при закрытом приложении (WorkManager): **только разовая задача «дослать неотправленное»** с ограничением `CONNECTED`.
  **Не ставить периодическую синхронизацию каждые 15 минут** — это ~100 запросов в сутки на человека,
  1 000 человек съедят весь бесплатный лимит Functions (100 тыс./сутки). Если очень нужно — не чаще раза в 6–12 часов.
- Одновременно — только одна синхронизация (Mutex); запрос во время работы → ещё один круг после.

### 5.1. Конфликты и часы
- **Побеждает последняя правка** по `updatedAt` (сервер принимает запись, только если она новее сохранённой).
- Часы телефона могут отставать. При каждой правке ставить `updatedAt = max(now, old.updatedAt + 1)`,
  чтобы своя правка не проиграла собственной старой версии.
- Удаление = `deletedAt = now, updatedAt = now, dirty = true`. Физически не удалять свои игры, пока не дошло до облака.
- Чужие игры (из общих библиотек) **только просмотр**: править, удалять и отмечать «играли» может хозяин.
- Два одинаковых экземпляра в общей библиотеке (у разных людей) — показываются оба, с пометкой «×2» и подписью «чья».

### 5.2. Вход, выход, библиотеки
- **Вход / регистрация:** все игры, что уже были на телефоне без профиля, получают `ownerId/ownerName` профиля
  и `dirty = true`, `seq = 0` → полный `syncAll`.
- **Выход:** сначала `/api/profile/sync` (дослать всё). Если что-то осталось неотправленным — **не выходить**,
  сказать «Не все изменения ушли в облако. Проверь интернет». Потом `/api/logout`, стереть с телефона игры профиля
  и общие библиотеки (в облаке всё остаётся).
- **Создать общую:** сперва `/api/profile/sync` (мои игры должны быть в облаке), потом `/api/libraries`, сохранить `admin`.
- **Войти по коду:** `/api/profile/sync` → `/api/join` → `/api/circle` (с пагинацией по `more`).
- **Выйти из общей:** `/api/leave` (404/401 — не ошибка), удалить её игры и строку с телефона.

---

## 6. Офлайн

- Всё читается и пишется в Room. Сеть нужна только для облака и справочников.
- Неотправленное помечено `dirty`; индикатор — медаль со счётом в шапке (как в PWA) мерцает только при ручном обновлении.
- Справочники без сети: штрихкод запоминается в «Разобрать потом» (как `scanLater` в PWA), обложки догружаются позже.

---

## 7. Сцена в Compose

Ниже — как устроена сцена в PWA сейчас (`docs/DESIGN.md`, вкус владельца — `AGENTS.md`, раздел 9). **Это база для
переработки, а не жёсткие требования:** владелец хочет переработать и доработать дизайн. Предлагай улучшения
(3D-коробки на SceneView, живой свет лампы, глубина, тактильный отклик, плавные переходы), показывай черновиком.
Что владелец уже требовал и что стоит сохранить, пока он не скажет иначе: коробки на полках квадратные, с толщиной,
стоят вертикально, ровно, по алфавиту; на корешке только цвет и название; поверх обложки ничего не писать.

### 7.1. Кадр и масштаб
- PWA рисует сцену в кадре **шириной 390** «пикселей сцены» и растягивает на ширину экрана (`src/useStageScale.ts`).
  В Compose: `val u = screenWidthDp / 390f` и все размеры сцены задавать в «единицах сцены» × `u`.
- Высота — на весь экран (edge-to-edge): фон-комната уходит под статус-бар и жестовую полосу,
  **шапка и кнопки — внутри `WindowInsets.safeDrawing`**. На S24 Ultra это 412×915 dp.
- Шкаф **всегда 4 ряда**. Если высоты мало — стол уходит под нижние кнопки (ряд прячется только на очень маленьких экранах).

### 7.2. Шапка
- Деревянная табличка `plaque` по центру (название полок: «Мои игры» / имя общей библиотеки, Marck Script, гравировка),
  тап — переключатель полок. Справа медаль `medal` со счётом игр. На iPhone в PWA они висят на латунных цепочках —
  в нативе по месту, главное не под вырезом камеры.
- «Найти» превращает табличку в латунное поле поиска (`nameplate`): по мере набора подходящие коробки подсвечиваются,
  остальные гаснут, шкаф сам доезжает до первой подходящей.

### 7.3. Механический стеллаж
- Неподвижная рамка `cab_frame`, внутри окно с прокруткой рядов `cab_row` (в PWA окно 230.9×353.4 при кадре 390, ряд 91.93).
  `LazyColumn` + `rememberSnapFlingBehavior` — ряды встают ровно. Вся страница не прокручивается никогда.
- Ряд = 2 ячейки шириной 99; коробки стоят **вертикально, корешком к нам, одной высоты (64), ровно, по алфавиту**,
  слева направо, сверху вниз; между коробками 1, поля по 2. Ширина корешка 21–27 — **зависит только от id игры**,
  чтобы новая игра сдвигала соседей, но не меняла их вид.
- Чтобы одна и та же игра выглядела **одинаково в PWA и APK**, перенести хеш один в один (`src/scene/layout.ts`):
  ```kotlin
  fun fnv1a(s: String): Long {                      // как в JS: по UTF-16 code units, 32 бита без знака
    var h = 0x811c9dc5.toInt()
    for (ch in s) { h = h xor ch.code; h *= 0x01000193 }
    return h.toLong() and 0xffffffffL
  }
  fun rand(key: String, salt: String) = fnv1a("$salt:$key").toDouble() / 0xffffffffL.toDouble()
  val spineWidth = (21 + rand(game.id, "w") * 6).roundToInt()
  val palette = PALETTE[(fnv1a(game.id) % PALETTE.size).toInt()]
  ```
  Палитра `[фон, надпись]`: `#9B1D20/#F7E6C4, #173A5E/#F2D27A, #EDE4CF/#2B2118, #1F5A40/#F3E6C4, #E0922A/#2A1608, #26262B/#EBC765,
  #5E2D73/#F6E7C8, #B8461C/#FFF1D6, #0F5F68/#F8E7B8, #F0C232/#3A1D0A, #6E1A33/#F3D9A4, #C8D2D9/#1B2833`.
  Есть обложка — цвет корешка берётся из неё (`src/data/coverColor.ts`: преобладающий насыщенный цвет, надпись — светлая
  или тёмная по контрасту), кэшировать по URL.
- Коробка рисуется в `Canvas`/`drawBehind`: плоский бок цвета игры, верхняя грань (скошенная полоска 3, светлее),
  шов крышки на 74% высоты, тёмные рёбра слева/справа, тень. Название — **PT Serif Bold 9**, вертикально снизу вверх,
  в 1–2 строки, ужимать под высоту (`src/scene/fit.ts`). **Обложку на корешок не ставить.**
- Неподходящие под фильтр/поиск коробки — затемнены (≈ яркость 0.32, насыщенность 0.4), найденные — золотой ореол.
- Латунная рейка справа показывает положение в шкафу.
- Боковые узкие колонки: слева «Любимые» (до 4, сердце на столе), справа «Частые» (по открытиям) — коробки лицом.

### 7.4. Стол = фильтры
Предметы на сукне (`table_cut`): мипл (игроки), песочные часы (время), гирька (сложность), плитка (возраст), карты
(категории), отметка «играли», «чьи» (в общей библиотеке). Тап открывает «поднос» с вариантами над предметом;
выбранное видно на золотой медальке. Кубик `die` в углу — случайная игра среди подходящих, «Ещё раз» — другая.
Под столом: «Подходит N · сбросить».

**Логика фильтров (`src/data/filters.ts`) — точно так же:**
- шаги: игроки `1,2,3,4,5+`; минуты `20,45,90`; возраст `8,10,12`; сложность — лёгкая/средняя/сложная;
- **незаполненное поле игры не скрывает её** (лучше показать лишнее, чем потерять игру);
- игроки N: `minPlayers ≤ N ≤ maxPlayers`; «5+»: `maxPlayers ≥ 5`;
- время T: `(minMinutes ?: maxMinutes) ≤ T`; возраст A: `minAge ≤ A`;
- категории — **все отмеченные сразу (И)**; «играли» — `played == выбор`; «чьи» — `ownerId`.
- случайная: равновероятно среди подходящих, «ещё раз» не повторяет текущую, если есть другие.

### 7.5. Открытая игра
Тап по коробке: коробка слетает с полки, «камера» наезжает на стол, шкаф уходит в тень (затемнение слоем, без blur).
Коробка ложится на сукно **обложкой вверх** (с толщиной и тенью); нет обложки — коробка цвета игры с названием.
Вокруг — предметы с параметрами игры (игроки, время — от 120 мин в часах, сложность числом и словом, возраст), под коробкой
категории, сверху табличка с названием (Marck Script, ужимается), «владелец: X» для чужих.
Кнопки: «На полку», «Уже играли», «Ещё раз», сердце («Любимые»), «Правка», заметка-пергамент.
**Тап по пустому месту и системное «назад» — коробка возвращается на полку.** Поверх обложки ничего не писать.

### 7.6. Нижняя панель и панели
«Картотека» (ящик `drawer`): все игры по алфавиту, карточки `kc_card` стопками на букву, вкладка у первой карточки (`kc_div`),
цифры — «#», вся латиница одним разделом «A–Z» в конце; быстрый переход по буквам; тап — шкаф доезжает до игры, она ложится на стол.
«Добавить» (`AddChooser`: «Много сразу» / «По одной»), большая красная «Найти» (`redbtn`), «Профиль» (кожаная папка `folder`:
слева табличка с именем, справа карточки библиотек, свайп между страницами).
Панели — пергамент `panel`; поля ввода PT Serif, заголовки Kurale/Marck Script, кнопки Bad Script на `redbtn`.

### 7.7. Ассеты
Готовые WebP — в репо `src/assets/scene/` (копировать в `res/drawable-nodpi/`):
`room, cab_frame, cab_row, table_cut, plaque, nameplate, medal, redbtn, roundbtn, panel, note, pin, drawer, kc_card, kc_div,
folder, box_blank, meeple, hourglass, weight, tile, cards, die`.
Для «Партии» (если дойдёт) — `design/partiya/*.webp` в папке проекта и PNG-оригиналы на компьютере владельца
(`assets\01-closed-ledger.png` … `08-quill-and-inkwell.png`). Оригиналы всех рисунков: `C:\Users\arrak\OneDrive\Desktop\Game_Library_APK\assets\`.
Для экранов высокой плотности (S24 ≈ ×3.5) при необходимости пережать из PNG-оригиналов в больший размер (скилл `nastolki-game-assets`).
Шрифты — `.ttf` с Google Fonts (OFL) в `res/font/`.

---

## 8. Добавление игр

### 8.1. Вручную
Форма-пергамент: название (обязательно), год, игроки от–до, время от–до, возраст, сложность (уровень → число:
лёгкая 1.5, средняя 2.8, сложная 4), категории (базовые + свои), «играли», заметка, штрихкоды, «Сфотографировать обложку»
(квадрат из центра кадра, 360×360 JPEG, `data:`-ссылка ≤ 60 000 знаков — как `src/data/coverPhoto.ts`).

### 8.2. Импорт через ИИ (основной способ первого наполнения)
- В приложении — **тот же промпт**, что в PWA (`src/data/aiPrompt.ts`, константа `AI_PROMPT`), кнопка «Скопировать».
  Человек отдаёт его своему ИИ (ChatGPT, Claude, Gemini), ИИ просит фото полок, распознаёт и отдаёт файл.
- Приём: файл (`ACTION_OPEN_DOCUMENT`, `application/json` и `text/*`), вставка текста, «Поделиться» в приложение (`ACTION_SEND`).
- Разбор — порт `parseImport()` из `src/data/importExport.ts`:
  - JSON достаётся из ответа целиком, из блока ```` ```json ```` или между первой `{`/`[` и последней `}`/`]`;
  - принимается `{games:[…]}` или просто массив;
  - поля чистятся (числа в разумных пределах, min/max переставляются, если перепутаны, сложность 1–5 с шагом 0.1,
    год ≥ 1800, штрихкоды 8–14 цифр, категории приводятся к базовым без учёта регистра, `coverUrl` — только https/data);
  - **дубли:** совпадение по `bggId`, по нормализованному названию или по опечатке (`src/data/similar.ts`) →
    не добавлять, а **дополнить пустые поля** существующей («есть („Каркассон“) · дополню»);
  - предпросмотр «вот что будет добавлено» → «Сохранить».

**JSON-схема файла** (её же выдаёт экспорт «Сохранить копию библиотеки»):
```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "title": "nastolki-library v1",
  "type": "object",
  "required": ["format", "version", "games"],
  "properties": {
    "format": { "const": "nastolki-library" },
    "version": { "const": 1 },
    "library": { "type": "string" },
    "exportedAt": { "type": "string", "format": "date-time" },
    "games": {
      "type": "array",
      "items": {
        "type": "object",
        "required": ["title"],
        "properties": {
          "title": { "type": "string", "minLength": 1 },
          "year": { "type": "integer", "minimum": 1800, "maximum": 2100 },
          "bggId": { "type": "integer", "minimum": 1 },
          "coverUrl": { "type": "string" },
          "minPlayers": { "type": "integer", "minimum": 1, "maximum": 100 },
          "maxPlayers": { "type": "integer", "minimum": 1, "maximum": 100 },
          "minMinutes": { "type": "integer", "minimum": 1, "maximum": 6000 },
          "maxMinutes": { "type": "integer", "minimum": 1, "maximum": 6000 },
          "minAge": { "type": "integer", "minimum": 1, "maximum": 99 },
          "complexity": { "type": "number", "minimum": 1, "maximum": 5 },
          "categories": { "type": "array", "items": { "type": "string" } },
          "played": { "type": "boolean" },
          "note": { "type": "string" },
          "barcodes": { "type": "array", "items": { "type": "string", "pattern": "^\\d{8,14}$" } }
        }
      }
    }
  }
}
```
Экспорт не пишет служебные поля (`id, libraryId, createdAt, updatedAt, deletedAt, source, dirty, ownerId, ownerName`)
и пустые массивы. Файл — через `ACTION_CREATE_DOCUMENT` или «Поделиться».

### 8.3. Штрихкод (CameraX + ML Kit)
- Форматы: EAN-13, EAN-8, UPC-A, UPC-E. Режимы «Одна игра» и «Подряд» (найденные встают на полки сами,
  ненайденные — в «Разобрать потом»).
- Цепочка (порт `src/data/resolveCode.ts`), каждый следующий шаг — запасной:
  1. своя библиотека (код уже привязан к игре) → открыть её; нет обложки — подставить из базы кодов;
  2. `/api/barcode` → кандидат с `verified` или `confidence ≥ 50` → `/api/bgg/thing` → карточка;
     уверенно, если `verified` или кандидат один с `confidence ≥ 80`, иначе спросить «это она?»;
     BGG недоступен → карточка из базы кодов + недостающее из `/api/gameinfo`;
  3. есть только название → похожая игра на полке? («На полке есть похожая „…“, это она?») → поиск по названию;
  4. ничего → ввод вручную.
- Найденный вручную код **привязывается к игре навсегда** (`barcodes`).
- 12-значные UPC хранить как EAN-13 с нулём впереди (так делает PWA).

### 8.4. BoardGameGeek
- Поиск по названию (`/api/bgg/search` → выбор → `/api/bgg/thing`), импорт коллекции по нику (`/api/bgg/collection`, ждать 202).
- Сложность = `weight`, категории BGG маппить на базовые как в `src/data/bgg.ts`.
- Логотип «Powered by BGG» (`src/assets/powered-by-bgg.png`) показывать там, где данные BGG (условия их API).

### 8.5. Обложки и подсказки ИИ
- Автопоиск обложки для игр без неё (в фоне, после импорта): `/api/cover` (BGG → база кодов → Википедия), только в пустое поле.
- Раз в сутки — `/api/titles` (опечатки) и `/api/gameinfo` для игр с ≥ 2 пустыми параметрами → «подсказки: N» под столом,
  «Применить» / «Нет» / «Применить все». **Без нажатия ничего не меняется.**

### 8.6. Инструментарий партии («игровой стол»)
В PWA (`src/scene/PlayRoom.tsx`, `src/data/plays.ts`, `src/data/firstPlayer.ts`) — второй экран рядом с библиотекой
(свайп вбок): раскрытый кейс-органайзер, в ячейках инструменты. Сделать то же, а лучше — с силой натива.
- **Кто первый:** все кладут пальцы на экран, под каждым встаёт мипл своего цвета; через ~1,5 с без изменений свет лампы
  обегает миплы и выбирает одного. Режимы: первый / порядок хода / команды. Цвета миплов:
  `#D23A2A #2F6FD0 #F2C230 #8A4FC8 #F07F22 #F4F0E6 #2B2B2B #E35A9A #3FB8B0 #7BC043`, команд — первые четыре.
  Случайность — криптографическая (`SecureRandom`). В нативе нет лимита iPhone в 5 касаний — поддержать 10.
- **Блокнот счёта:** столбцы — игроки, строки — раунды; «больше/меньше лучше»; «Конец партии» → запись в журнал.
  Победители — все с лучшим счётом (`winnersByScore`).
- **Журнал партий:** лента партий, игроки с победами, игры по частоте, «давно не доставали». Сводка: последняя партия,
  партий за месяц, чемпион.
- **Кубики:** в PWA — 3D с физикой (three.js + cannon-es), бросок тапом, сумма на медали. В нативе — SceneView/Filament
  или своя отрисовка; звук стука, вибрация.
- **Песочные часы:** тап переворачивает (сколько насыпалось — столько и сыплется обратно), 30 с / 1 / 2 мин / своё,
  «Сброс», звон в конце, песок рисуется кодом.
- **Пыль:** коробка без партий **180 дней** (или 180 дней на полке без единой партии) покрывается пылью на полке;
  пока журнал пуст — пыли нет.

**Данные** (как в PWA, тот же формат — пригодится для общей синхронизации):
```kotlin
data class Player(val id: String, val name: String, val color: String,
                  val createdAt: Long, val updatedAt: Long, val deletedAt: Long? = null)
data class PlaySeat(val pid: String?, val name: String, val color: String, val score: Double?, val win: Boolean?)
data class Play(val id: String, val gameId: String?, val gameTitle: String, val at: Long, val minutes: Int?,
                val seats: List<PlaySeat>, val note: String?, val createdAt: Long, val updatedAt: Long, val deletedAt: Long? = null)
```
**Сейчас журнал и игроки живут только на телефоне** (в облаке их нет). Если делаешь синхронизацию журнала —
это расширение сервера: новые таблицы/эндпоинты по образцу `profile_games` (курсор `seq`, «побеждает последняя правка»,
мягкое удаление; **не класть партии в `profile_games`** — старые клиенты покажут их коробками на полке), миграция D1, тесты, и поддержка в PWA, чтобы айфоны тоже видели журнал. Отдельным PR, обратно совместимо.

---

## 9. «Что нового»
После крупного обновления один раз показать записку (пергамент) со списком изменений. Новичку (первый запуск) — не показывать.
Тексты держать в одном месте (`res/values/whats_new.xml` или Kotlin-список), id записи = дата.

---

## 10. Сборки APK: CI → GitHub Releases → Obtainium, плюс Android Studio у владельца

Схема (решено владельцем 10.12): **работаем параллельно.** GPT пишет код и пушит в репозиторий, GitHub Actions бесплатно
собирает подписанный APK и выкладывает его в **GitHub Releases**. На телефоне владельца (S24 Ultra) стоит **Obtainium**
(open-source), который следит за Releases и обновляет приложение в одно касание. Параллельно владелец открывает тот же
репозиторий на ПК в **Android Studio** и запускает в эмуляторе. Пока основной исполнитель APK — **GPT**: ТЗ рассчитано на то,
что он ведёт всё сам (код, CI, релизы, отчёты).

### 10.1. Workflow `.github/workflows/android.yml`
Репозиторий в формате **SHA-256 — `actions/checkout` не работает**, клонировать вручную.

```yaml
name: android
on:
  push:
    branches: [main]
    paths: ['android/**', '.github/workflows/android.yml']
  pull_request:
    paths: ['android/**', '.github/workflows/android.yml']
  workflow_dispatch:
permissions:
  contents: write            # нужно для GitHub Release
jobs:
  build:
    runs-on: ubuntu-latest
    defaults: { run: { working-directory: android } }
    env:
      VERSION_CODE: ${{ github.run_number }}
      VERSION_NAME: 1.0.${{ github.run_number }}
    steps:
      - name: Checkout (SHA-256 repo)
        working-directory: .
        run: |
          git clone --no-checkout --depth=1 "https://github.com/${GITHUB_REPOSITORY}.git" .
          git fetch --depth=1 origin "${GITHUB_REF}"
          git checkout --detach FETCH_HEAD
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: 17 }
      - uses: gradle/actions/setup-gradle@v4
      - name: Signing key
        env: { KEYSTORE_B64: '${{ secrets.ANDROID_KEYSTORE_B64 }}' }
        if: env.KEYSTORE_B64 != ''
        run: echo "$KEYSTORE_B64" | base64 -d > app/release.jks
      - name: Check and build
        env:
          KEYSTORE_PASSWORD: ${{ secrets.ANDROID_KEYSTORE_PASSWORD }}
          KEY_ALIAS: ${{ secrets.ANDROID_KEY_ALIAS }}
          KEY_PASSWORD: ${{ secrets.ANDROID_KEY_PASSWORD }}
        run: ./gradlew lint testDebugUnitTest assembleRelease
      - name: APK name
        run: cp app/build/outputs/apk/release/app-release.apk "nastolki-${VERSION_NAME}.apk"
      - uses: actions/upload-artifact@v4          # черновик из PR — скачать из Actions
        with: { name: nastolki-apk, path: 'android/nastolki-*.apk' }
      - name: GitHub Release (только main)
        if: github.event_name == 'push' && github.ref == 'refs/heads/main' && hashFiles('android/app/release.jks') != ''
        env: { GH_TOKEN: '${{ github.token }}' }
        run: |
          gh release create "apk-v${VERSION_NAME}" "nastolki-${VERSION_NAME}.apk" \
            --repo "$GITHUB_REPOSITORY" --target "$GITHUB_SHA" \
            --title "Настолки ${VERSION_NAME}" --notes "Сборка ${GITHUB_SHA::7}. Что нового — в приложении."
```
- **`versionCode` растёт каждой сборкой** (`github.run_number`), `versionName` = `1.0.<номер>` — Obtainium и Android
  ставят обновление только поверх меньшей версии. В `build.gradle.kts` читать `VERSION_CODE`/`VERSION_NAME`
  из окружения, по умолчанию `1` / `1.0-dev` (для Android Studio).
- Release подписывается **одним и тем же ключом** (10.2). Нет ключа в секретах → сборка идёт, но релиз не публикуется
  (APK с другим ключом не встанет поверх старого).
- Android SDK на `ubuntu-latest` уже есть. `gradle-wrapper.jar` закоммитить. `setup-java`/`setup-gradle` репозиторий
  не клонируют, SHA-256 им не мешает.
- Релизы APK — с тегами `apk-v…`; PWA выкладывается отдельно и релизов не использует.

### 10.2. Ключ подписи (один раз, бесплатно)
- Создать: `keytool -genkeypair -v -keystore nastolki.jks -keyalg RSA -keysize 4096 -validity 36500 -alias nastolki`.
- Положить в секреты репо (Settings → Secrets and variables → Actions): `ANDROID_KEYSTORE_B64` (файл в base64),
  `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. Если у GPT есть права — сам через
  `gh secret set`; если нет — дать владельцу готовые команды (это единственный шаг, где он нужен).
- **Резервная копия `.jks` и паролей — у владельца**, не в репо. Потеря ключа = обновления не встанут поверх старой версии.

### 10.3. Obtainium на телефоне (S24 Ultra и семья)
Obtainium — бесплатное open-source приложение, ставит и обновляет APK прямо из GitHub Releases.
1. Поставить Obtainium: https://github.com/ImranR98/Obtainium/releases → последний `app-arm64-v8a-release.apk`
   (или через F-Droid).
2. В Obtainium: «Добавить приложение» → URL `https://github.com/ArrakturIL/Game_library_APK` → «Добавить».
   Если спросит, какой файл — `nastolki-….apk` (фильтр APK: `nastolki-.*\.apk`).
3. «Установить». Android один раз попросит разрешить установку из Obtainium.
4. Дальше Obtainium сам проверяет новые релизы и показывает «Обновить» — одно касание.
5. В «Настолках»: «Профиль» → войти тем же логином, что в PWA. Игры подтянутся.

### 10.4. Android Studio на ПК владельца (параллельно)
Проект `android/` должен **открываться и собираться в Android Studio без дополнительных настроек**: Gradle wrapper
в репо, без обязательного `local.properties`, без секретов (без ключа собирается debug; подпись — только в CI).
1. Поставить Git for Windows (свежий: репо в формате SHA-256) и Android Studio (последняя стабильная).
2. Клонировать **вне OneDrive** (сборка создаёт тысячи файлов):
   `git clone https://github.com/ArrakturIL/Game_library_APK.git C:\dev\Game_library_APK`
3. Android Studio → Open → `C:\dev\Game_library_APK\android` → дождаться Gradle Sync.
4. Device Manager → создать эмулятор (Pixel 8 Pro или похожий, ~412×915 dp) → Run ▶.
5. Обновиться до свежего кода: в папке репо `git pull` (или Git → Pull в Studio; если встроенный Git в Studio
   ругается на SHA-256 — делать `git pull` в терминале).

### 10.5. Черновики и выкладка
- Ветка/PR → APK как артефакт в Actions (скачать вручную) — для проверки нового до мержа.
- Мерж в `main` → GitHub Release → у владельца в Obtainium «Обновить».
- Новый дизайн и новые функции — сначала черновиком (артефакт PR или скриншоты), в `main` после «да» владельца.
- Для людей вне семьи (магазины, публичные ссылки) — решает владелец.

### 10.6. Установка файлом без Obtainium (запасной вариант)
1. Скачать `nastolki-….apk` со страницы Releases.
2. Открыть файл → «Разрешить установку из этого источника» → «Установить».
3. Play Protect может предупредить «неизвестное приложение» → «Всё равно установить».

---

## 11. Тесты

- **Юнит:** фильтры, рандом, хеш/палитра/ширины корешков (сверить с PWA на одинаковых id — эталонные значения
  посчитать прогоном `src/scene/layout.ts` в Node), разбор импорта (взять кейсы из `src/data/importExport.test.ts`),
  нормализация кода библиотеки и `findCode`, слияние при синхронизации (кейсы из `src/data/sync.test.ts`).
- **API:** MockWebServer: 401/403/404/429, `more`-пагинация, ошибка одной библиотеки в `circles`.
- **Контракт с живым сервером:** пробный профиль `probe-…` → создать игру в APK → увидеть её в PWA → поправить в PWA →
  увидеть в APK → удалить → удаление дошло → **удалить пробные данные**.
- **UI:** главный сценарий в Compose UI test; скриншоты на S24 Ultra (412×915 dp) и маленьком экране (360×800 dp).
- **400 игр:** прокрутка шкафа без рывков, поиск мгновенный.

---

## 12. План этапов

Каждый этап: рабочий код в `main` (папка `android/`), APK из CI, скриншоты на S24 Ultra, отчёт владельцу.
Новый дизайн и новые функции на телефонах людей — после его «да» (черновик APK он ставит сам).

1. **Каркас:** проект `android/`, тема, шрифты, ассеты, `android.yml` с подписью, пустая сцена (библиотека + игровой стол)
   на S24. Первые варианты нового дизайна — скриншотами.
2. **Каталог локально:** база, форма игры, коробки на полках, открытая игра, поиск, картотека, удаление.
3. **Фильтры и кубик «случайно»**, боковые полки «Любимые»/«Частые».
4. **Профиль и синхронизация:** вход/регистрация, `syncAll`, общие библиотеки, коды, офлайн. Живая проверка PWA ↔ APK.
5. **Импорт через ИИ и экспорт.**
6. **Штрихкод и BGG**, обложки, подсказки ИИ.
7. **Инструментарий:** кто первый, счёт, журнал, кубики, часы, пыль. По желанию — синхронизация журнала (сервер + PWA).
8. **Нативные плюсы:** виджет, ярлыки, NFC-метки на коробках, уведомления, вибрация.
9. **Полировка и QA**, «Что нового», инструкция установки для семьи.

---

## 13. Вопросы владельцу (одной пачкой, работу не останавливать)

1. Какие направления нового дизайна тебе интересны (оставить комнату и доработать / смелее, с 3D-коробками и кубиками)?
   Пришли примеры, что нравится.
2. Название и иконка на телефоне: «Настолки», нынешний кубик — ок?
3. Ключ подписи APK: положишь секреты сам по командам из 10.2 или дашь GPT права на `gh secret set`?
4. Синхронизировать журнал партий между телефонами (и с айфонами)?

---

## 14. Подводные камни (уже наступали)

- **SHA-256 репозиторий** → в любом workflow клонировать вручную (раздел 10.1).
- **`wrangler.toml` не коммитить** — перебьёт привязку D1 в настройках Pages.
- **Лимиты бесплатного Cloudflare** — каждый запрос на счету; один `/api/sync` на всё, не чаще раза в минуту.
- **Затирание полей** — хранить `raw` JSON (раздел 3.1).
- **Часы телефона** — `updatedAt = max(now, old + 1)`.
- **Большие обложки** — оригиналы BGG по 0,1–4 МБ; на полке и столе только уменьшенные копии (~480 px), кэш на диске.
- **Фото обложки** в игре — `data:`-ссылка до 60 000 знаков; запись игры на сервере ≤ 80 000 знаков JSON.
- **BGG** требует токен и не любит частые запросы — только через наш сервер (кэш в D1). Сайт BGG проверяет на ботов — не обходить.
- **Старый формат** (до профилей): в D1 есть старая таблица `games` и библиотеки без `admin` — нативу они не нужны, не трогать.
- **Ничего в облаке не удалять** без согласия владельца (это коллекции людей).
