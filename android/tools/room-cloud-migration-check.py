#!/usr/bin/env python3
"""Exercise the actual 1→2→3 SQL against Room's checked-in contracts; no Android/device/cloud needed."""
import json
import re
import sqlite3
from pathlib import Path

ANDROID = Path(__file__).resolve().parents[1]
SCHEMAS = ANDROID / "app/schemas/app.nastolki.prototype.data.catalog.CatalogDatabase"
SOURCE = ANDROID / "app/src/main/java/app/nastolki/prototype/data/catalog/CatalogDatabase.kt"


JOURNAL = SOURCE.parent.parent / "party/JournalRoom.kt"


def schema(version):
    return json.loads((SCHEMAS / f"{version}.json").read_text())["database"]["entities"]


def create(conn, version):
    for entity in schema(version):
        conn.execute(entity["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
        for index in entity.get("indices", []):
            conn.execute(index["createSql"].replace("${TABLE_NAME}", entity["tableName"]))


def fingerprint(conn):
    def types(sql):
        return list(conn.execute(sql))

    return {
        (table, kind, name): types(pragma)
        for table, in conn.execute("SELECT name FROM sqlite_schema WHERE type = 'table' ORDER BY name")
        for kind, name, pragma in [
            ("cols", table, f"PRAGMA table_info('{table}')"),
            *[("index", index[1], f"PRAGMA index_info('{index[1]}')")
              for index in conn.execute(f"PRAGMA index_list('{table}')")],
        ]
    }


def check():
    src = SOURCE.read_text()
    body = src.split("val catalogMigration1To2Statements = listOf(", 1)[1].split(
        "internal object CatalogMigration1To2", 1)[0]
    statements = re.findall(r'"""([^"]+)"""', body)
    assert len(statements) == 8, "SQL extraction picked the wrong block"
    existing = [
        ("same", "mine", "каркассон", 5, None, '{"id":"same","future":{"x":1}}', 0),
        ("deleted", "mine", "удалено", 8, 8, '{"id":"deleted","deletedAt":8}', 1),
        ("mine-only", "mine", "азул", 9, None, '{"id":"mine-only","future":true}', 1),
    ]
    migrated = sqlite3.connect(":memory:")
    fresh = sqlite3.connect(":memory:")
    create(migrated, 1)
    create(fresh, 2)
    migrated.executemany("INSERT INTO games VALUES (?, ?, ?, ?, ?, ?, ?)", existing)
    for statement in statements:
        migrated.execute(statement)
    assert fingerprint(migrated) == fingerprint(fresh), "Migration differs from Room v2 schema"
    assert sorted(migrated.execute(
        "SELECT id,libraryId,titleNorm,updatedAt,deletedAt,raw,dirty FROM games"
    )) == sorted(existing), "Migration lost or changed a local record"
    assert migrated.execute("SELECT count(*) FROM cloud_profile").fetchone() == (0,)
    assert migrated.execute("SELECT count(*) FROM cloud_circles").fetchone() == (0,)

    # Test the actual observable Room query: membership isolates caches, own rows are included,
    # old tombstones are not visible and own and foreign rows can use the same original primary id.
    query = re.search(r'@Query\("""(SELECT \* FROM games\s+WHERE deletedAt IS NULL.*?)"""\)', src, re.S)[1]
    migrated.executemany(
        "INSERT INTO cloud_circles VALUES (?, ?, 'ABCDEFGHJK', NULL, '[]', '{}', 1, ?, NULL)",
        [("one", "Семья", 0), ("two", "Друзья", 0), ("gone", "Старая", 1)],
    )
    for library in ("one", "two", "gone", "unknown"):
        migrated.execute("INSERT INTO games VALUES ('same', ?, 'другая игра', 1, NULL, '{}', 0, 'person', 'Имя')",
                         (library,))
    for library, expected in [
        ("one", {"mine", "one"}), ("two", {"mine", "two"}), ("gone", {"mine"}),
        ("unknown", {"mine"}), ("mine", {"mine"}),
    ]:
        rows = list(migrated.execute(query, {"query": "", "library": library}))
        assert {row[1] for row in rows} == expected, (library, rows)
        assert all(row[0] != "deleted" for row in rows), rows
    print("Room 1→2: schema, raw documents, tombstones, dirty flags and scoped reads preserved.")

    old_rows = list(migrated.execute("SELECT * FROM games ORDER BY libraryId,id"))
    fresh_v3 = sqlite3.connect(":memory:")
    create(fresh_v3, 3)
    journal_src = JOURNAL.read_text().split("internal object CatalogMigration2To3", 1)[1].split(
        "internal data class JournalCursor", 1)[0]
    journal_sql = re.findall(r'db.execSQL\("([^"]+)"\)', journal_src)
    assert len(journal_sql) == 2
    for statement in journal_sql:
        migrated.execute(statement)
    assert fingerprint(migrated) == fingerprint(fresh_v3), "Migration differs from Room v3 schema"
    assert list(migrated.execute("SELECT * FROM games ORDER BY libraryId,id")) == old_rows
    migrated.executemany(
        "INSERT INTO party_rows VALUES (?, ?, 'shared-id', 1, '{}', 1)",
        [("account:a", "players"), ("account:a", "plays"), ("account:b", "plays")],
    )
    assert migrated.execute("SELECT count(*) FROM party_rows").fetchone() == (3,)
    print("Room 2→3: journal schema matches; games are unchanged and profile/kind keys are isolated.")


if __name__ == "__main__":
    check()
