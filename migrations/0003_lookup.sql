-- Кэш ответов BGG и баз штрихкодов: чтобы не дёргать чужие сервисы лишний раз.
-- key: bgg:s:<запрос> | bgg:t:<номер игры> | bc:<штрихкод>; at — когда записали (мс).
CREATE TABLE IF NOT EXISTS lookup_cache (
  key TEXT PRIMARY KEY,
  value TEXT NOT NULL,
  at INTEGER NOT NULL
);
