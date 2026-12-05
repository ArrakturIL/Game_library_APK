import type { NastolkiDB } from './db'
import { ensureLibrary } from './library'
import type { Game, Library } from './types'

/** Сколько игр отправлять одним запросом (сервер принимает до 200). */
const CHUNK = 200

type WireGame = Omit<Game, 'libraryId' | 'dirty'>

export interface SyncResponse {
  name: string
  seq: number
  more: boolean
  games: WireGame[]
}

export interface CloudApi {
  createLibrary(id: string, name: string): Promise<{ code: string }>
  join(code: string): Promise<{ id: string; name: string }>
  sync(code: string, since: number, changes: WireGame[]): Promise<SyncResponse>
}

export class CloudError extends Error {
  readonly status: number
  constructor(message: string, status: number) {
    super(message)
    this.status = status
  }
}

/** API на том же домене, что и приложение (Cloudflare Pages Functions). */
export function httpApi(base = ''): CloudApi {
  const post = async <T,>(path: string, body: unknown): Promise<T> => {
    let res: Response
    try {
      res = await fetch(`${base}${path}`, {
        method: 'POST',
        headers: { 'content-type': 'application/json' },
        body: JSON.stringify(body),
      })
    } catch {
      throw new CloudError('Нет связи с облаком', 0)
    }
    const data = (await res.json().catch(() => ({}))) as { error?: string }
    if (!res.ok) throw new CloudError(data.error ?? `Ошибка облака (${res.status})`, res.status)
    return data as T
  }
  return {
    createLibrary: (id, name) => post('/api/libraries', { id, name }),
    join: (code) => post('/api/join', { code }),
    sync: (code, since, changes) => post('/api/sync', { code, since, changes }),
  }
}

const toWire = ({ libraryId: _l, dirty: _d, ...rest }: Game): WireGame => rest

async function current(db: NastolkiDB): Promise<Library> {
  const lib = await db.libraries.toCollection().first()
  if (!lib) throw new Error('Библиотека не создана')
  return lib
}

/**
 * Один обмен с облаком: отправить неотправленное, забрать чужие изменения.
 * Правило конфликтов — побеждает более поздняя правка (updatedAt).
 */
export async function syncOnce(db: NastolkiDB, api: CloudApi, now = Date.now): Promise<{ sent: number; received: number }> {
  let lib = await current(db)
  if (!lib.code) return { sent: 0, received: 0 }
  let sent = 0
  let received = 0
  for (let guard = 0; guard < 1000; guard++) {
    const batch = await db.games.where('dirty').equals(1).limit(CHUNK).toArray()
    const res = await api.sync(lib.code!, lib.syncSeq ?? 0, batch.map(toWire))
    sent += batch.length
    await db.transaction('rw', db.games, db.libraries, async () => {
      // Отправленное больше не «грязное», если его не успели поменять за время запроса.
      for (const g of batch) {
        const now = await db.games.get(g.id)
        if (now && now.updatedAt === g.updatedAt) await db.games.update(g.id, { dirty: 0 })
      }
      for (const remote of res.games) {
        const local = await db.games.get(remote.id)
        if (local && local.updatedAt >= remote.updatedAt) continue
        await db.games.put({ ...remote, libraryId: lib.id, dirty: 0 })
        received++
      }
      await db.libraries.update(lib.id, { syncSeq: res.seq, name: res.name })
    })
    lib = { ...lib, syncSeq: res.seq, name: res.name }
    const left = await db.games.where('dirty').equals(1).count()
    if (!res.more && (left === 0 || batch.length === 0)) break
  }
  await db.libraries.update(lib.id, { syncedAt: now() })
  return { sent, received }
}

const cleanName = (name: string) => {
  const n = name.trim().slice(0, 30)
  if (!n) throw new Error('Напиши, как тебя подписать')
  return n
}

/** Игры этого телефона, у которых ещё нет хозяина, становятся «его» (подпись из me). */
async function claimLocal(db: NastolkiDB, libraryId: string, deviceId: string, me: string) {
  await db.games
    .where('libraryId')
    .equals(libraryId)
    .filter((g) => !g.ownerId)
    .modify({ ownerId: deviceId, ownerName: me, dirty: 1 })
}

/** Выложить библиотеку этого телефона в облако и получить код. */
export async function shareLibrary(db: NastolkiDB, api: CloudApi, name: string): Promise<string> {
  const me = cleanName(name)
  const lib = await ensureLibrary(db)
  if (lib.code) return lib.code
  const { code } = await api.createLibrary(lib.id, lib.name)
  await db.transaction('rw', db.games, db.libraries, async () => {
    await db.libraries.update(lib.id, { code, me, syncSeq: 0, updatedAt: Date.now() })
    await db.games.where('libraryId').equals(lib.id).modify({ dirty: 1 })
    await claimLocal(db, lib.id, lib.deviceId!, me)
  })
  await syncOnce(db, api)
  return code
}

/**
 * Подключить телефон к общей библиотеке по коду.
 * Игры, которые уже были на этом телефоне, добавляются в общую библиотеку.
 */
export async function joinLibrary(db: NastolkiDB, api: CloudApi, rawCode: string, name: string): Promise<Library> {
  const me = cleanName(name)
  const remote = await api.join(rawCode)
  const code = rawCode.toUpperCase().replace(/[^A-Z0-9]/g, '')
  const old = await ensureLibrary(db)
  const t = Date.now()
  const lib: Library = { id: remote.id, name: remote.name, code, me, deviceId: old.deviceId, syncSeq: 0, createdAt: t, updatedAt: t }
  await db.transaction('rw', db.games, db.libraries, async () => {
    await db.games.where('libraryId').equals(old.id).modify({ libraryId: lib.id, dirty: 1 })
    await claimLocal(db, lib.id, old.deviceId!, me)
    await db.libraries.delete(old.id)
    await db.libraries.put(lib)
  })
  await syncOnce(db, api)
  return (await db.libraries.get(lib.id))!
}

/** Сменить подпись этого телефона: она же переписывается на всех его играх. */
export async function renameMe(db: NastolkiDB, name: string): Promise<void> {
  const me = cleanName(name)
  const lib = await ensureLibrary(db)
  const t = Date.now()
  await db.transaction('rw', db.games, db.libraries, async () => {
    await db.libraries.update(lib.id, { me })
    await db.games
      .where('libraryId')
      .equals(lib.id)
      .filter((g) => g.ownerId === lib.deviceId && g.ownerName !== me)
      .modify({ ownerName: me, updatedAt: t, dirty: 1 })
  })
}
