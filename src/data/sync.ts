import type { NastolkiDB } from './db'
import { ensureLibrary } from './library'
import { canRemove, type Game, type Library } from './types'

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
  createLibrary(id: string, name: string): Promise<{ code: string; admin?: string }>
  rekey(code: string, admin?: string): Promise<{ code: string }>
  remove(code: string, admin?: string): Promise<{ ok: boolean }>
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
    rekey: (code, admin) => post('/api/rekey', { code, admin }),
    remove: (code, admin) => post('/api/delete', { code, admin }),
  }
}

export const GONE_MESSAGE = 'Код больше не действует: библиотеку удалили из облака или сменили код'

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
  if (!lib.code || lib.gone) return { sent: 0, received: 0 }
  let sent = 0
  let received = 0
  for (let guard = 0; guard < 1000; guard++) {
    const batch = await db.games.where('dirty').equals(1).limit(CHUNK).toArray()
    let res: SyncResponse
    try {
      res = await api.sync(lib.code!, lib.syncSeq ?? 0, batch.map(toWire))
    } catch (e) {
      // Код не найден: дальше не стучимся (иначе упрёмся в лимит попыток), ждём решения человека.
      if (e instanceof CloudError && e.status === 404) {
        await db.libraries.update(lib.id, { gone: true })
        throw new CloudError(GONE_MESSAGE, 404)
      }
      throw e
    }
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

/**
 * Перенести игры телефона в другую библиотеку. keep = 'mine' — чужие копии остаются в старой (с телефона уходят).
 * Оставшиеся становятся играми этого телефона. Игры, которые уже лежали в облаке, получают новые id:
 * в облаке id игры привязан к её библиотеке, со старым id новая библиотека её не примет.
 */
async function moveGames(db: NastolkiDB, old: Library, libraryId: string, keep: 'all' | 'mine') {
  const games = await db.games.where('libraryId').equals(old.id).toArray()
  await db.games.bulkDelete(games.map((g) => g.id))
  const moved = games
    .filter((g) => g.deletedAt === undefined && (keep === 'all' || canRemove(g, old)))
    .map((g): Game => {
      const own = !g.ownerId || !old.deviceId || g.ownerId === old.deviceId
      return {
        ...g,
        id: old.code ? crypto.randomUUID() : g.id,
        libraryId,
        dirty: 1,
        ...(own ? {} : { ownerId: old.deviceId, ownerName: old.me }),
      }
    })
  await db.games.bulkPut(moved)
}

/** Выложить библиотеку этого телефона в облако и получить код. */
export async function shareLibrary(db: NastolkiDB, api: CloudApi, name: string): Promise<string> {
  const me = cleanName(name)
  const lib = await ensureLibrary(db)
  if (lib.code) return lib.code
  const { code, admin } = await api.createLibrary(lib.id, lib.name)
  await db.transaction('rw', db.games, db.libraries, async () => {
    await db.libraries.update(lib.id, { code, admin, me, syncSeq: 0, gone: false, updatedAt: Date.now() })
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
    // Переход из одной общей библиотеки в другую: чужие копии остаются там, с собой берём только свои игры.
    await moveGames(db, old, lib.id, 'mine')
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
      // Свои игры + игры без хозяина (попали в облако до подписей) — их считаем своими.
      .filter((g) => (g.ownerId === lib.deviceId && g.ownerName !== me) || !g.ownerId)
      .modify({ ownerId: lib.deviceId, ownerName: me, updatedAt: t, dirty: 1 })
  })
}

/**
 * Отключить этот телефон от общей библиотеки. Все игры остаются на телефоне
 * и становятся обычной библиотекой этого телефона (с новым id, чтобы её можно было выложить заново).
 */
export async function disconnectLibrary(db: NastolkiDB, keep: 'all' | 'mine' = 'all'): Promise<Library> {
  const old = await ensureLibrary(db)
  const t = Date.now()
  const lib: Library = {
    id: crypto.randomUUID(),
    name: old.name,
    deviceId: old.deviceId,
    me: old.me,
    createdAt: old.createdAt,
    updatedAt: t,
  }
  await db.transaction('rw', db.games, db.libraries, async () => {
    await moveGames(db, old, lib.id, keep)
    await db.libraries.delete(old.id)
    await db.libraries.put(lib)
  })
  return lib
}

/** Сменить код (только телефон-создатель). Остальным телефонам понадобится новый код. */
export async function rekeyLibrary(db: NastolkiDB, api: CloudApi): Promise<string> {
  const lib = await current(db)
  if (!lib.code) throw new Error('Библиотека не в облаке')
  const { code } = await api.rekey(lib.code, lib.admin)
  await db.libraries.update(lib.id, { code, gone: false })
  return code
}

/** Удалить библиотеку из облака для всех. На этом телефоне игры остаются. */
export async function deleteCloudLibrary(db: NastolkiDB, api: CloudApi): Promise<void> {
  const lib = await current(db)
  if (!lib.code) return
  await api.remove(lib.code, lib.admin)
  await disconnectLibrary(db)
}

/**
 * Подпись на играх, оставшихся без хозяина (добавлены до подписей или до смены имени).
 * Безопасно звать часто: трогает только такие игры.
 */
export async function claimOrphans(db: NastolkiDB): Promise<number> {
  const lib = await ensureLibrary(db)
  if (!lib.code || !lib.me || !lib.deviceId) return 0
  const t = Date.now()
  return db.games
    .where('libraryId')
    .equals(lib.id)
    .filter((g) => !g.ownerId || (g.ownerId === lib.deviceId && g.ownerName !== lib.me))
    .modify({ ownerId: lib.deviceId, ownerName: lib.me, updatedAt: t, dirty: 1 })
}
