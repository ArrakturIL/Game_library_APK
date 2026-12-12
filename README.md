# Настолки

Библиотека настольных игр: каталог своей коллекции, поиск, фильтры и случайный выбор игры.
PWA: ставится на экран «Домой» на iPhone и Android. Нативное Android-приложение (Kotlin + Compose) — в папке `android/`,
сборка и выпуск — `android/README.md`, правила для агентов — `AGENTS.md`.

Статус и планы: [docs/STATUS.md](docs/STATUS.md). Решения: [docs/DECISIONS.md](docs/DECISIONS.md). Дизайн: [docs/DESIGN.md](docs/DESIGN.md).

## Запуск

Нужен Node.js 22+.

```bash
npm install
npm run dev        # разработка: http://localhost:5173
npm run check      # lint + typecheck + тесты + сборка (то же, что в CI)
npm run build      # сборка PWA в dist/
npm run preview    # посмотреть собранную PWA
```

## Выкладка
Каждый пуш в `main` после проверок выкладывается на Cloudflare Pages (проект `nastolki`, отдельный аккаунт «Настолок»):
https://nastolki-6kv.pages.dev. Нужен секрет репозитория `CLOUDFLARE_API_TOKEN` (права: Cloudflare Pages — Edit).

## Облако
API живёт рядом с сайтом: Cloudflare Pages Functions (`functions/api/[[path]].ts` → `src/server/api.ts`),
база — D1 `nastolki` (привязка `DB` настроена в проекте Pages, не в коде). Схема — `migrations/`; новую миграцию
применяем к D1 вручную (через API или `wrangler d1 execute nastolki --remote --file ...`), затем выкладываем код.
Локально с облаком: `npx wrangler pages dev` с временным `wrangler.toml` (привязка D1 `DB`, `pages_build_output_dir = "dist"`).

## BoardGameGeek и штрихкоды
`/api/bgg/*` (поиск, игры по номеру, коллекция по нику) и `/api/barcode` — в `src/server/lookup.ts`, ответы кэшируются
в D1 (`lookup_cache`, миграция 0003). Штрихкоды: GameUPC → UPCitemdb, ключи не нужны. Для BGG нужен токен —
секрет `BGG_TOKEN` в проекте Pages. Пока его нет, `/api/bgg/*` отвечает 503 `{ off: true }`, приложение это понимает.
`/api/cover` (`src/server/covers.ts`) ищет обложку: BGG → GameUPC → Викиданные/Википедия, кэш в `lookup_cache`.

### Как получить токен BGG (делает владелец, бесплатно)
1. Войти на https://boardgamegeek.com (или зарегистрироваться).
2. Открыть https://boardgamegeek.com/applications → зарегистрировать приложение:
   название «Nastolki», тип — **некоммерческое** (non-commercial), описание: «Personal board game catalog (PWA):
   search games by name and import a user's own collection. Requests go through a server with caching.»
3. Дождаться одобрения (BGG проверяет вручную, может занять несколько дней).
4. В одобренном приложении создать токен (Tokens → Create) и скопировать его.
5. Cloudflare, аккаунт «Настолок» → Workers & Pages → `nastolki` → Settings → Variables and Secrets → Add:
   тип **Secret**, имя `BGG_TOKEN`, значение — токен, окружение Production → Save.
6. Сказать Claude: он перевыложит сайт (переменные подхватываются только новой выкладкой) и проверит поиск.

## PWA на iPhone
Открыть https://nastolki-6kv.pages.dev в Safari → «Поделиться» → «На экран „Домой“».

## Android
Нативное приложение: Obtainium → источник https://github.com/ArrakturIL/Game_library_APK, с пре-релизами
(релизы собирает CI, `.github/workflows/android-release.yml`). Или PWA: открыть https://nastolki-6kv.pages.dev в Chrome → меню → «Установить приложение».
