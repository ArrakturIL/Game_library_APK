---
name: nastolki-d1-migration
description: "Changing the Cloudflare D1 database schema of «Настолки»: add a new migrations/000N_*.sql file with backward-compatible changes only, add server tests on node:sqlite, apply it to the remote D1 manually before deploying code, never commit wrangler.toml. Use when a task needs a new table, column or index in the cloud database."
---

# Миграция D1

Облако общее для PWA (iPhone семьи) и Android-приложения. **Сломал схему — сломал у всех.**

## Шаги
1. Новый файл `migrations/000N_<что>.sql`. Старые миграции не редактировать.
2. Только **совместимые** изменения: `CREATE TABLE IF NOT EXISTS`, `ADD COLUMN` (NULL или DEFAULT), новые индексы.
   Удалить/переименовать колонки и таблицы — **только с согласия владельца** (это коллекции людей).
3. Код сервера работает и до, и после миграции — или миграция применяется строго раньше кода.
4. Тест: сервер тестируется на `node:sqlite` (`src/server/api.test.ts`, `src/server/testDb.ts`).
5. Применить к живой базе **до выкладки**:
   ```bash
   npx wrangler d1 execute nastolki --remote --file migrations/000N_<что>.sql
   ```
   Привязка `DB` задана в настройках проекта Pages. **`wrangler.toml` не коммитить** — перебьёт настройки.
6. Записать в `docs/DECISIONS.md`: что и зачем.

## Текущая схема
`libraries`, `games` (старая, до профилей — не трогать), `attempts`, `lookup_cache`, `accounts`, `sessions`,
`profile_games`, `members` — см. `migrations/0001`–`0004`.
