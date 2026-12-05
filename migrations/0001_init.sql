-- Облачная копия библиотек «Настолок» (D1). Применяется один раз к базе nastolki.
CREATE TABLE IF NOT EXISTS libraries (
  id TEXT PRIMARY KEY,
  code TEXT NOT NULL UNIQUE,
  name TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

-- Игра хранится целиком в data (JSON). seq растёт при каждом изменении внутри библиотеки:
-- телефон запрашивает «всё, что новее моего seq».
CREATE TABLE IF NOT EXISTS games (
  id TEXT PRIMARY KEY,
  library_id TEXT NOT NULL,
  seq INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  data TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS games_lib_seq ON games (library_id, seq);

-- Счётчик неудачных попыток ввести код и созданий библиотек (по IP и часу).
CREATE TABLE IF NOT EXISTS attempts (
  key TEXT NOT NULL,
  hour INTEGER NOT NULL,
  n INTEGER NOT NULL,
  PRIMARY KEY (key, hour)
);
