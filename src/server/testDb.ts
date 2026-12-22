/// <reference types="node" />
// Только для тестов: D1-подобная обёртка над встроенным SQLite из Node.
import { readFileSync } from 'node:fs'
import { DatabaseSync } from 'node:sqlite'
import type { Db, Stmt } from './api'

export function memoryDb(): Db {
  const raw = new DatabaseSync(':memory:')
  for (const f of ['0001_init.sql', '0002_admin.sql', '0003_lookup.sql', '0004_profiles.sql', '0005_plays.sql', '0006_access.sql']) raw.exec(readFileSync(new URL(`../../migrations/${f}`, import.meta.url), 'utf8'))
  const stmt = (sql: string, params: unknown[] = []): Stmt => {
    const p = () => params as (string | number | null)[]
    return {
      bind: (...v) => stmt(sql, v),
      first: async <T,>() => (raw.prepare(sql).get(...p()) as T | undefined) ?? null,
      all: async <T,>() => ({ results: raw.prepare(sql).all(...p()) as T[] }),
      run: async () => raw.prepare(sql).run(...p()),
    }
  }
  return { prepare: (sql) => stmt(sql) }
}
