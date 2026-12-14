import type { Table } from 'dexie'
import type { NastolkiDB } from './db'
import type { Play, Player } from './plays'
import type { Library } from './types'

export type Scoped<T> = T & { scope: string; dirty: 0 | 1 }
export type JournalCursor = { players: number; plays: number }
export type JournalPage = { players: Player[]; plays: Play[]; cursors: JournalCursor; more: boolean }
export type JournalPush = { players: Player[]; plays: Play[]; cursors?: JournalCursor }
export type JournalCheckpoint = { scope: string; cursors: JournalCursor }
export const LOCAL_JOURNAL = 'local'
export const ownScope = (accountId: string) => 'account:' + accountId
const circlePrefix = (accountId: string, circleId: string) => JSON.stringify([accountId, circleId])
const sharedScope = (accountId: string, circleId: string, owner: string) => circlePrefix(accountId, circleId) + ':' + owner
const currentLibrary = (db: NastolkiDB) => db.libraries.filter(l => !l.code).first()
export async function currentScope(db: NastolkiDB) {
  const id = (await currentLibrary(db))?.accountId
  return id ? ownScope(id) : LOCAL_JOURNAL
}
export const editJournal = <T,>(db: NastolkiDB, fn: (scope: string) => Promise<T>) =>
  db.transaction('rw', db.libraries, db.journalPlayers, db.journalPlays, async () => fn(await currentScope(db)))

/** Signed-out entries are claimed once; cached entries of another profile are never uploaded. */
export async function claimLocal(db: NastolkiDB, accountId: string) {
  const scope = ownScope(accountId)
  const claim = async <T extends Player | Play>(table: Table<Scoped<T>, [string, string]>) => {
    for (const row of await table.where('scope').equals(LOCAL_JOURNAL).toArray()) {
      const prev = await table.get([scope, row.id])
      if (!prev || row.updatedAt > prev.updatedAt) await table.put({ ...row, scope, dirty: 1 })
      await table.delete([LOCAL_JOURNAL, row.id])
    }
  }
  await claim(db.journalPlayers)
  await claim(db.journalPlays)
}

export async function journalPending(db: NastolkiDB, scope: string) {
  return (await db.journalPlayers.where('[scope+dirty]').equals([scope, 1]).count()) +
    (await db.journalPlays.where('[scope+dirty]').equals([scope, 1]).count())
}

export async function journalBatch(db: NastolkiDB, scope: string): Promise<JournalPush> {
  let bytes = 0
  const prepare = <T,>(rows: Scoped<T>[]): T[] => {
    const batch: T[] = []
    for (const { scope: _s, dirty: _d, ...row } of rows) {
      bytes += JSON.stringify(row).length
      if (bytes > 500_000) break
      batch.push(row as T)
    }
    return batch
  }
  return {
    players: prepare(await db.journalPlayers.where('[scope+dirty]').equals([scope, 1]).limit(200).toArray()),
    plays: prepare(await db.journalPlays.where('[scope+dirty]').equals([scope, 1]).limit(200).toArray()),
    cursors: (await db.journalCheckpoints.get(scope))?.cursors,
  }
}

export async function sharedCursors(db: NastolkiDB, account: string, circle: Library) {
  const prefix = circlePrefix(account, circle.id) + ':'
  const rows = await db.journalCheckpoints.where('scope').startsWith(prefix).toArray()
  return Object.fromEntries(rows.map(r => [r.scope.slice(prefix.length), r.cursors]))
}

export async function applyJournal(db: NastolkiDB, scope: string, page: JournalPage, sent?: JournalPush) {
  const reconcile = async <T extends Play | Player>(table: Table<Scoped<T>, [string, string]>, remote: T[], uploaded: T[] = []) => {
    for (const row of uploaded) {
      const current = await table.get([scope, row.id])
      if (current?.updatedAt === row.updatedAt) await table.put({ ...current, dirty: 0 })
    }
    for (const row of remote) {
      const current = await table.get([scope, row.id])
      if (!current || current.updatedAt < row.updatedAt) await table.put({ ...row, scope, dirty: 0 })
    }
  }
  await reconcile(db.journalPlayers, page.players, sent?.players)
  await reconcile(db.journalPlays, page.plays, sent?.plays)
  await db.journalCheckpoints.put({ scope, cursors: page.cursors })
}

export async function clearShared(db: NastolkiDB, account: string, circle: string, members: string[] = []) {
  const prefix = circlePrefix(account, circle) + ':'
  const keep = new Set(members.map(owner => sharedScope(account, circle, owner)))
  const stale = (scope: string) => !keep.has(scope)
  await db.journalPlayers.where('scope').startsWith(prefix).and(r => stale(r.scope)).delete()
  await db.journalPlays.where('scope').startsWith(prefix).and(r => stale(r.scope)).delete()
  await db.journalCheckpoints.where('scope').startsWith(prefix).and(r => stale(r.scope)).delete()
}

export async function applyShared(db: NastolkiDB, account: string, circle: string, members: string[], pages: Record<string, JournalPage>) {
  await clearShared(db, account, circle, members)
  for (const owner of members) {
    if (owner !== account && Object.hasOwn(pages, owner)) await applyJournal(db, sharedScope(account, circle, owner), pages[owner])
  }
}

export async function sharedPlays(db: NastolkiDB, circle: Library | undefined): Promise<(Play & { ownerName: string })[]> {
  if (!circle?.code || circle.gone || !circle.joined) return []
  const account = (await currentLibrary(db))?.accountId
  if (!account) return []
  const groups = await Promise.all((circle.members ?? []).filter(m => m.id !== account).map(async m =>
    (await db.journalPlays.where('scope').equals(sharedScope(account, circle.id, m.id)).toArray())
      .filter(p => !p.deletedAt).map(p => ({ ...p, id: m.id + '/' + p.id, ownerName: m.name }))))
  return groups.flat()
}
