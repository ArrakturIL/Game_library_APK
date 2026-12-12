import type { Db } from './api'

type Table = 'players' | 'plays'
type RecordData = Record<string, unknown> & { id: string; updatedAt: number }
const LIMIT = 200
const PAGE = 200
const MAX_BYTES = 2_000_000
const isObject = (v: unknown): v is Record<string, unknown> => !!v && typeof v === 'object' && !Array.isArray(v)
const text = (v: unknown, max: number) => typeof v === 'string' && v.trim().length > 0 && v.length <= max
const timestamp = (v: unknown) => Number.isSafeInteger(v) && (v as number) >= 0
const cursor = (v: unknown) => timestamp(v) ? v as number : 0
const optional = (v: unknown, check: (v: unknown) => boolean) => v == null || check(v)

function clean(raw: unknown, table: Table): RecordData[] | string {
  if (raw === undefined) return []
  if (!Array.isArray(raw) || raw.length > LIMIT) return 'Неверный список журнала'
  const out: RecordData[] = []
  const ids = new Set<string>()
  for (const item of raw) {
    if (!isObject(item)) return 'Неверная запись журнала'
    const { owner: _owner, accountId: _accountId, dirty: _dirty, ...row } = item
    if (!text(row.id, 64) || !timestamp(row.updatedAt) || !timestamp(row.createdAt) ||
        !optional(row.deletedAt, timestamp) || ids.has(row.id as string)) return 'Неверная запись журнала'
    if (table === 'players') {
      if (!text(row.name, 40) || !text(row.color, 40)) return 'Неверный игрок'
    } else {
      if (!text(row.gameTitle, 500) || !timestamp(row.at) ||
          !optional(row.gameId, v => text(v, 64)) ||
          !optional(row.minutes, v => timestamp(v) && (v as number) <= 10080) ||
          !optional(row.note, v => typeof v === 'string' && v.length <= 10000) ||
          !Array.isArray(row.seats) || row.seats.length > 100 ||
          !row.seats.every(s => isObject(s) && text(s.name, 40) && text(s.color, 40) &&
            optional(s.pid, v => text(v, 64)) && optional(s.score, v => typeof v === 'number' && Number.isFinite(v)) &&
            optional(s.win, v => typeof v === 'boolean'))) return 'Неверная партия'
    }
    if (JSON.stringify(row).length > 30000) return 'Слишком большая запись журнала'
    ids.add(row.id as string)
    out.push(row as RecordData)
  }
  return out
}

export function parseJournal(raw: unknown) {
  if (!isObject(raw)) return 'Неверный журнал'
  const players = clean(raw.players, 'players')
  if (typeof players === 'string') return players
  const plays = clean(raw.plays, 'plays')
  if (typeof plays === 'string') return plays
  if (JSON.stringify([players, plays]).length > MAX_BYTES) return 'Слишком большой журнал'
  return { players, plays, cursors: raw.cursors }
}
type JournalInput = Exclude<ReturnType<typeof parseJournal>, string>

async function upsert(db: Db, table: Table, account: string, rows: RecordData[]) {
  if (!rows.length) return
  await db.prepare(`INSERT INTO ${table} (account_id, id, seq, updated_at, data)
    SELECT ?1, json_extract(j.value, '$.id'),
      (SELECT COALESCE(MAX(seq),0) FROM ${table} WHERE account_id = ?1) + j.key + 1,
      json_extract(j.value, '$.updatedAt'), json(j.value)
    FROM json_each(?2) j WHERE true
    ON CONFLICT (account_id, id) DO UPDATE SET seq=excluded.seq, updated_at=excluded.updated_at, data=excluded.data
    WHERE excluded.updated_at > ${table}.updated_at`)
    .bind(account, JSON.stringify(rows)).run()
}

export async function writeJournal(db: Db, account: string, input: JournalInput) {
  await upsert(db, 'players', account, input.players)
  await upsert(db, 'plays', account, input.plays)
}

export function journalBudget() { return { rows: PAGE, bytes: MAX_BYTES } }

async function pull(db: Db, table: Table, account: string, since: number, budget: ReturnType<typeof journalBudget>) {
  if (budget.rows <= 0 || budget.bytes <= 0) return { seq: since, more: true, records: [] as RecordData[] }
  const { results } = await db.prepare(`SELECT seq, data FROM ${table} WHERE account_id=? AND seq>? ORDER BY seq LIMIT ?`)
    .bind(account, since, budget.rows + 1).all<{ seq: number; data: string }>()
  let seq = since
  const records: RecordData[] = []
  for (const row of results) {
    if (budget.rows <= 0 || row.data.length > budget.bytes) break
    records.push(JSON.parse(row.data) as RecordData)
    seq = row.seq
    budget.rows--
    budget.bytes -= row.data.length
  }
  return { seq, more: records.length < results.length, records }
}

export async function pullJournal(db: Db, account: string, raw: unknown, budget: ReturnType<typeof journalBudget>) {
  const c = isObject(raw) ? raw : {}
  const players = await pull(db, 'players', account, cursor(c.players), budget)
  const plays = await pull(db, 'plays', account, cursor(c.plays), budget)
  return {
    cursors: { players: players.seq, plays: plays.seq },
    more: players.more || plays.more,
    players: players.records,
    plays: plays.records,
  }
}
