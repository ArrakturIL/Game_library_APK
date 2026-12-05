-- Профили и общие библиотеки из профилей (вариант А, 06.12.2026).
-- Игры принадлежат профилю; общая библиотека (libraries + code) показывает игры своих участников.
-- Старая таблица games (общие библиотеки до профилей) не трогается: телефоны перенесут свои игры сами.
CREATE TABLE IF NOT EXISTS accounts (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  login TEXT UNIQUE,
  pass_hash TEXT
);
-- Ключ входа телефона: хранится только хеш.
CREATE TABLE IF NOT EXISTS sessions (
  token_hash TEXT PRIMARY KEY,
  account_id TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS sessions_account ON sessions (account_id);
CREATE TABLE IF NOT EXISTS profile_games (
  account_id TEXT NOT NULL,
  id TEXT NOT NULL,
  seq INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  data TEXT NOT NULL,
  PRIMARY KEY (account_id, id)
);
CREATE INDEX IF NOT EXISTS profile_games_seq ON profile_games (account_id, seq);
CREATE TABLE IF NOT EXISTS members (
  library_id TEXT NOT NULL,
  account_id TEXT NOT NULL,
  joined_at INTEGER NOT NULL,
  PRIMARY KEY (library_id, account_id)
);
CREATE INDEX IF NOT EXISTS members_account ON members (account_id);
