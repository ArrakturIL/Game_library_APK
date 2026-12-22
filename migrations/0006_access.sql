-- Сброс пароля через доверенных (владелец, 22.12.2026). Старый код эти таблицы и колонки не трогает.
-- Кому профиль доверил выдать код для входа.
CREATE TABLE IF NOT EXISTS trusted (
  account_id TEXT NOT NULL,
  helper_id TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  PRIMARY KEY (account_id, helper_id)
);
CREATE INDEX IF NOT EXISTS trusted_helper ON trusted (helper_id);
-- Одноразовый код: у профиля только один, новый заменяет прежний. Хранится только хеш.
CREATE TABLE IF NOT EXISTS reset_codes (
  account_id TEXT PRIMARY KEY,
  code_hash TEXT NOT NULL,
  helper_id TEXT NOT NULL,
  expires_at INTEGER NOT NULL
);
-- Последний сброс: когда и чьим кодом.
ALTER TABLE accounts ADD COLUMN reset_at INTEGER;
ALTER TABLE accounts ADD COLUMN reset_by TEXT;
-- Хозяин приложения (ставится руками в базе): даёт код тем, у кого нет доверенного.
ALTER TABLE accounts ADD COLUMN app_owner INTEGER NOT NULL DEFAULT 0;
-- Какой сброс на этом телефоне уже отметили «Понятно»: отметка своя у каждого входа, чужой её не спрячет.
ALTER TABLE sessions ADD COLUMN reset_seen INTEGER;
