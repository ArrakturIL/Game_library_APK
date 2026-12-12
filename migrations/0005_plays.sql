-- Журнал партий: независимые последовательности изменений для каждого профиля.
-- Составной ключ не позволяет одному профилю перезаписать запись другого.
CREATE TABLE IF NOT EXISTS players (
  account_id TEXT NOT NULL,
  id TEXT NOT NULL,
  seq INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  data TEXT NOT NULL,
  PRIMARY KEY (account_id, id)
);
CREATE INDEX IF NOT EXISTS players_seq ON players (account_id, seq);
CREATE TABLE IF NOT EXISTS plays (
  account_id TEXT NOT NULL,
  id TEXT NOT NULL,
  seq INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  data TEXT NOT NULL,
  PRIMARY KEY (account_id, id)
);
CREATE INDEX IF NOT EXISTS plays_seq ON plays (account_id, seq);
