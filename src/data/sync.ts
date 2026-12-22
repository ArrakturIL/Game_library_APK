import type { NastolkiDB } from './db'
import { ensureLibrary } from './library'
import type { Game, Library } from './types'
import { applyJournal, applyShared, claimLocal, clearShared, journalBatch, journalPending, ownScope, sharedCursors, type JournalCursor, type JournalPage, type JournalPush } from './journalStore'

/**
 * Облако «Настолок», вариант А (06.12.2026):
 * - профиль (логин и пароль) хранит «Мои игры» — они одинаковые на всех телефонах этого профиля;
 * - общая библиотека (код) — это полки её участников: свои игры туда не копируются,
 *   а чужие приходят только для просмотра.
 */

/** Сколько игр отправлять одним запросом (сервер принимает до 200). */
const CHUNK = 200
const CIRCLE_BATCH = 20
const MEMBERSHIP_REFRESH = 30 * 60_000
const membershipScan = new WeakMap<NastolkiDB, { token: string; at: number }>()
/** Сколько байт игр отправлять за раз: в D1 один параметр запроса — до 2 МБ, а фото обложки бывают по 80 КБ. */
const CHUNK_BYTES = 1_500_000
/** Партия по размеру: столько игр, сколько влезает в CHUNK_BYTES (но хотя бы одна). */
export function bySize<T>(items: T[], max = CHUNK_BYTES): T[] {
  let total = 0
  const out: T[] = []
  for (const it of items) {
    total += JSON.stringify(it).length
    if (out.length && total > max) break
    out.push(it)
  }
  return out
}

type WireGame = Omit<Game, 'libraryId' | 'dirty'>

export interface Session {
  id: string
  name: string
  login: string
  token: string
}

export interface ProfileSync {
  name: string
  seq: number
  more: boolean
  games: WireGame[]
}

export interface CircleSync {
  id: string
  name: string
  members: { id: string; name: string }[]
  cursors: Record<string, number>
  more: boolean
  games: { owner: string; game: WireGame }[]
  journal?: Record<string, JournalPage>
}

/** Ответ /api/sync по одной общей библиотеке: полки или ошибка (код сменили, тебя убрали…). */
export type CircleResult = { code: string } & (CircleSync | { status: number; error: string })

type Membership = { id: string; name: string; code: string }

export interface FullSync extends ProfileSync {
  memberships?: Membership[]
  circles: CircleResult[]
  journal?: JournalPage
}

type CircleQuery = { code: string; cursors: Record<string, number>; journalCursors?: Record<string, JournalCursor> }

export interface Person {
  id: string
  name: string
}
/** Вход и пароль профиля: кому доверяю, кто доверяет мне, из кого выбирать и был ли сброс. */
export interface Access {
  /** хозяин приложения: может дать код по логину */
  owner: boolean
  trusted: Person[]
  trustedBy: Person[]
  people: (Person & { libraries: string[] })[]
  reset?: { at: number; by: string; canDeny: boolean }
}

export interface CloudApi {
  /** Всё за один запрос: свои игры и полки общих библиотек. */
  sync(token: string, since: number, changes: WireGame[], circles: CircleQuery[], journal?: JournalPush, discoverLibraries?: boolean): Promise<FullSync>
  register(login: string, password: string, name: string): Promise<Session>
  login(login: string, password: string): Promise<Session>
  logout(token: string): Promise<unknown>
  access(token: string): Promise<Access>
  trust(token: string, helpers: string[]): Promise<Access>
  helpCode(token: string, who: { account: string } | { login: string }): Promise<{ code: string; expiresAt: number; name: string }>
  recover(login: string, code: string, password: string): Promise<Session>
  changePassword(token: string, old: string, password: string): Promise<unknown>
  accessSeen(token: string): Promise<unknown>
  denyReset(token: string, password: string): Promise<unknown>
  rename(token: string, name: string): Promise<unknown>
  profileSync(token: string, since: number, changes: WireGame[]): Promise<ProfileSync>
  createLibrary(token: string, name: string): Promise<{ id: string; name: string; code: string; admin?: string }>
  join(token: string, code: string): Promise<{ id: string; name: string }>
  leave(token: string, code: string): Promise<unknown>
  circle(token: string, code: string, cursors: Record<string, number>): Promise<CircleSync>
  rekey(code: string, admin?: string): Promise<{ code: string }>
  remove(code: string, admin?: string): Promise<{ ok: boolean }>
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
    register: (login, password, name) => post('/api/register', { login, password, name }),
    login: (login, password) => post('/api/login', { login, password }),
    logout: (token) => post('/api/logout', { token }),
    access: (token) => post('/api/access', { token }),
    trust: (token, helpers) => post('/api/access/trust', { token, helpers }),
    helpCode: (token, who) => post('/api/access/code', { token, ...who }),
    recover: (login, code, password) => post('/api/access/recover', { login, code, password }),
    changePassword: (token, old, password) => post('/api/access/password', { token, old, password }),
    accessSeen: (token) => post('/api/access/seen', { token }),
    denyReset: (token, password) => post('/api/access/deny', { token, password }),
    rename: (token, name) => post('/api/profile', { token, name }),
    profileSync: (token, since, changes) => post('/api/profile/sync', { token, since, changes }),
    sync: (token, since, changes, circles, journal, discoverLibraries) => post('/api/sync', { token, since, changes, circles, journal, discoverLibraries }),
    createLibrary: (token, name) => post('/api/libraries', { token, name }),
    join: (token, code) => post('/api/join', { token, code }),
    leave: (token, code) => post('/api/leave', { token, code }),
    circle: (token, code, cursors) => post('/api/circle', { token, code, cursors }),
    rekey: (code, admin) => post('/api/rekey', { code, admin }),
    remove: (code, admin) => post('/api/delete', { code, admin }),
  }
}

export const GONE_MESSAGE = 'Код больше не действует: библиотеку удалили или сменили код'
export const RELOGIN_MESSAGE = 'Вход устарел — войди в профиль ещё раз'

const toWire = ({ libraryId: _l, dirty: _d, ...rest }: Game): WireGame => rest
const cleanName = (name: string) => {
  const n = name.trim().slice(0, 30)
  if (!n) throw new Error('Напиши, как тебя подписать')
  return n
}

/** Общие библиотеки этого телефона. */
export const listCircles = (db: NastolkiDB) => db.libraries.filter((l) => !!l.code).toArray()

async function signedIn(db: NastolkiDB): Promise<Library & { token: string; accountId: string }> {
  const mine = await ensureLibrary(db)
  if (!mine.token || !mine.accountId) throw new Error('Сначала войди в профиль')
  return mine as Library & { token: string; accountId: string }
}

/** Профиль на этом телефоне: свои игры подписываются им и уходят в облако. */
async function attach(db: NastolkiDB, s: Session) {
  const mine = await ensureLibrary(db)
  await db.transaction('rw', [db.games, db.libraries, db.journalPlayers, db.journalPlays], async () => {
    await claimLocal(db, s.id)
    await db.libraries.update(mine.id, { accountId: s.id, login: s.login, token: s.token, me: s.name, seq: 0, updatedAt: Date.now() })
    await db.games.where('libraryId').equals(mine.id).modify({ ownerId: s.id, ownerName: s.name, dirty: 1 })
  })
}

export async function register(db: NastolkiDB, api: CloudApi, login: string, password: string, name: string): Promise<void> {
  await attach(db, await api.register(login.trim(), password, cleanName(name)))
  await syncAll(db, api)
}

/** Войти в существующий профиль. Игры, которые уже были на телефоне, добавятся в профиль. */
export async function logIn(db: NastolkiDB, api: CloudApi, login: string, password: string): Promise<void> {
  await attach(db, await api.login(login.trim(), password))
  await syncAll(db, api)
}

/** Забыл пароль: код от доверенного и новый пароль — и телефон сразу в профиле. */
export async function recoverAccess(db: NastolkiDB, api: CloudApi, login: string, code: string, password: string): Promise<void> {
  await attach(db, await api.recover(login.trim(), code, password))
  await syncAll(db, api)
}

/**
 * Выйти из профиля на этом телефоне: сначала всё неотправленное уходит в облако,
 * потом игры профиля и общие библиотеки убираются с телефона (в облаке всё остаётся).
 */
export async function logOut(db: NastolkiDB, api: CloudApi): Promise<void> {
  const mine = await signedIn(db)
  await syncAll(db, api).catch(async (e: unknown) => {
    if (await journalPending(db, ownScope(mine.accountId))) throw e
    await syncProfile(db, api)
  })
  if (await dirtyMine(db, mine).count() || await journalPending(db, ownScope(mine.accountId)))
    throw new Error('Не все изменения ушли в облако. Проверь интернет и попробуй ещё раз.')
  await api.logout(mine.token).catch(() => undefined)
  const circles = await listCircles(db)
  await db.transaction('rw', [db.games, db.libraries, db.journalPlayers, db.journalPlays, db.journalCheckpoints], async () => {
    for (const circle of circles) await clearShared(db, mine.accountId, circle.id)
    for (const lib of [mine, ...circles]) await db.games.where('libraryId').equals(lib.id).delete()
    for (const c of circles) await db.libraries.delete(c.id)
    await db.libraries.put({ id: mine.id, name: mine.name, deviceId: mine.deviceId, createdAt: mine.createdAt, updatedAt: Date.now() })
  })
}

/** Сменить имя, которым подписаны мои игры (у всех участников общих библиотек тоже). */
export async function renameMe(db: NastolkiDB, api: CloudApi, name: string): Promise<void> {
  const me = cleanName(name)
  const mine = await signedIn(db)
  await api.rename(mine.token, me)
  await db.transaction('rw', db.games, db.libraries, async () => {
    await db.libraries.update(mine.id, { me })
    await db.games.where('libraryId').equals(mine.id).modify({ ownerName: me })
  })
}

const relogin = async (db: NastolkiDB, mine: Library, e: unknown) => {
  if (e instanceof CloudError && e.status === 401) {
    await db.libraries.update(mine.id, { token: undefined })
    throw new CloudError(RELOGIN_MESSAGE, 401)
  }
  throw e
}

const dirtyMine = (db: NastolkiDB, mine: Library) =>
  db.games
    .where('libraryId')
    .equals(mine.id)
    .filter((g) => g.dirty === 1)

/** Партия своих правок для отправки. */
const nextBatch = (db: NastolkiDB, mine: Library) =>
  dirtyMine(db, mine)
    .limit(CHUNK)
    .toArray()
    .then((all) => bySize(all))

/** Разложить ответ облака по «Моим играм». Возвращает, сколько игр пришло. */
async function applyProfile(db: NastolkiDB, mine: Library & { accountId: string }, sent: Game[], res: ProfileSync): Promise<number> {
  let received = 0
  await db.transaction('rw', db.games, db.libraries, async () => {
    // Отправленное больше не «грязное», если его не успели поменять за время запроса.
    for (const g of sent) {
      const cur = await db.games.get(g.id)
      if (cur && cur.updatedAt === g.updatedAt) await db.games.update(g.id, { dirty: 0 })
    }
    for (const remote of res.games) {
      const local = await db.games.get(remote.id)
      if (local && local.updatedAt >= remote.updatedAt) continue
      await db.games.put({ ...remote, libraryId: mine.id, ownerId: mine.accountId, ownerName: res.name, dirty: 0 })
      received++
    }
    await db.libraries.update(mine.id, { seq: res.seq, me: res.name, syncedAt: Date.now() })
  })
  return received
}

/** «Мои игры» ↔ профиль: отправить свои правки, забрать сделанные на других телефонах. */
export async function syncProfile(db: NastolkiDB, api: CloudApi): Promise<{ sent: number; received: number }> {
  let mine = await ensureLibrary(db)
  if (!mine.token || !mine.accountId) return { sent: 0, received: 0 }
  let sent = 0
  let received = 0
  for (let guard = 0; guard < 1000; guard++) {
    const batch = await nextBatch(db, mine)
    let res: ProfileSync
    try {
      res = await api.profileSync(mine.token!, mine.seq ?? 0, batch.map(toWire))
    } catch (e) {
      return relogin(db, mine, e)
    }
    sent += batch.length
    received += await applyProfile(db, mine as Library & { accountId: string }, batch, res)
    mine = { ...mine, seq: res.seq, me: res.name }
    const left = await dirtyMine(db, mine).count()
    if (!res.more && (left === 0 || batch.length === 0)) break
  }
  return { sent, received }
}

/** Локальный id чужой игры: одна и та же игра может быть видна в нескольких общих библиотеках. */
export const foreignId = (circleId: string, owner: string, gameId: string) => `${circleId}/${owner}/${gameId}`

/** Полки общей библиотеки: забрать новые игры участников, убрать игры тех, кто вышел. */
export async function syncCircle(db: NastolkiDB, api: CloudApi, circle: Library): Promise<number> {
  const mine = await signedIn(db)
  if (!circle.code || circle.gone) return 0
  let cur = circle
  let received = 0
  try {
    if (!cur.joined) {
      await api.join(mine.token, cur.code!)
      await db.libraries.update(cur.id, { joined: true })
      cur = { ...cur, joined: true }
    }
    for (let guard = 0; guard < 1000; guard++) {
      const res = await api.circle(mine.token, cur.code!, cur.cursors ?? {})
      received += await applyCircle(db, mine.accountId, cur, res)
      cur = { ...cur, cursors: res.cursors }
      if (!res.more) break
    }
  } catch (e) {
    if (e instanceof CloudError && (e.status === 404 || e.status === 403)) return circleGone(db, cur, e)
    return relogin(db, mine, e)
  }
  return received
}

async function circleGone(db: NastolkiDB, circle: Library, e: CloudError): Promise<never> {
  await db.libraries.update(circle.id, { gone: true })
  throw new CloudError(e.status === 404 ? GONE_MESSAGE : e.message, e.status)
}

/** Разложить полки общей библиотеки: новые игры участников, ушедшие участники пропадают. */
async function applyCircle(db: NastolkiDB, me: string, circle: Library, res: CircleSync): Promise<number> {
  let received = 0
  const names = new Map(res.members.map((m) => [m.id, m.name]))
  await db.transaction('rw', db.games, db.libraries, async () => {
    for (const { owner, game } of res.games) {
      if (owner === me) continue // свои игры и так в «Моих играх»
      const id = foreignId(circle.id, owner, game.id)
      const local = await db.games.get(id)
      if (local && local.updatedAt >= game.updatedAt) continue
      await db.games.put({ ...game, id, libraryId: circle.id, ownerId: owner, ownerName: names.get(owner), dirty: 0 })
      received++
    }
    // Вышел участник — его полки исчезают; сменил имя — подпись меняется.
    const theirs = await db.games.where('libraryId').equals(circle.id).toArray()
    for (const g of theirs) {
      if (!g.ownerId || !names.has(g.ownerId)) await db.games.delete(g.id)
      else if (g.ownerName !== names.get(g.ownerId)) await db.games.update(g.id, { ownerName: names.get(g.ownerId) })
    }
    await db.libraries.update(circle.id, { name: res.name, members: res.members, cursors: res.cursors, syncedAt: Date.now() })
  })
  return received
}

/** Restore links, not memberships or admin keys; the server already knows who belongs to each shelf. */
async function restoreMemberships(db: NastolkiDB, me: Library & { token: string }, values: unknown) {
  if (!Array.isArray(values)) return
  const t = Date.now()
  await db.transaction('rw', db.libraries, async () => {
    if ((await db.libraries.get(me.id))?.token !== me.token) return
    for (const row of values as Membership[]) {
      if (!row || typeof row.id !== 'string' || !row.id || row.id === me.id || typeof row.name !== 'string' ||
          typeof row.code !== 'string' || !/^[A-Z2-9]{10}$/.test(row.code)) continue
      const old = await db.libraries.get(row.id)
      if (old?.code === row.code && old.name === row.name && old.joined && !old.gone) continue
      await db.libraries.put({ ...old, id: row.id, name: row.name, code: row.code, joined: true, gone: false,
        createdAt: old?.createdAt ?? t, updatedAt: t })
    }
  })
}

/**
 * Всё сразу и одним запросом: свои игры и полки всех общих библиотек.
 * Ошибка одной библиотеки не мешает остальным. Новые (ещё не вошедшие) библиотеки сначала входят по коду.
 */
export async function syncAll(db: NastolkiDB, api: CloudApi): Promise<void> {
  let mine = await ensureLibrary(db)
  if (!mine.token || !mine.accountId) return
  const me = mine as Library & { token: string; accountId: string }
  const scope = ownScope(me.accountId)
  let first: unknown
  const fresh = (await listCircles(db)).filter((c) => !c.gone && !c.joined)
  for (const c of fresh) await syncCircle(db, api, c).catch((e) => void (first ??= e))

  const previousScan = membershipScan.get(db)
  let discover = previousScan?.token !== me.token || Date.now() - previousScan.at >= MEMBERSHIP_REFRESH
  let queue: string[] | undefined
  for (let guard = 0; guard < 1000; guard++) {
    const active = (await listCircles(db)).filter((c) => !c.gone && c.joined && c.code)
    const scan = discover
    discover = false
    if (!scan) queue ??= active.map(c => c.id)
    const ids = new Set(queue?.splice(0, CIRCLE_BATCH) ?? [])
    const circles = active.filter(c => ids.has(c.id))
    const batch = await nextBatch(db, mine)
    const journal = await journalBatch(db, scope)
    const queries = await Promise.all(circles.map(async c => ({
      code: c.code!, cursors: c.cursors ?? {}, journalCursors: await sharedCursors(db, me.accountId, c),
    })))
    let res: FullSync
    try {
      res = await api.sync(me.token, mine.seq ?? 0, batch.map(toWire), queries, journal, scan || undefined)
    } catch (e) {
      return relogin(db, mine, e)
    }
    if ((await db.libraries.get(me.id))?.token !== me.token) return
    if (scan) {
      await restoreMemberships(db, me, res.memberships)
      membershipScan.set(db, { token: me.token, at: Date.now() })
      queue = (await listCircles(db)).filter(c => c.joined && !c.gone && c.code).map(c => c.id)
    }
    if ((await db.libraries.get(me.id))?.token !== me.token) return
    await applyProfile(db, me, batch, res)
    mine = { ...mine, seq: res.seq, me: res.name }
    const journalTables = [db.libraries, db.journalPlayers, db.journalPlays, db.journalCheckpoints]
    const applyIfCurrent = (fn: () => Promise<void>) => db.transaction('rw', journalTables, async () => {
      if ((await db.libraries.get(me.id))?.token === me.token) await fn()
    })
    if (res.journal) await applyIfCurrent(() => applyJournal(db, scope, res.journal!, journal))
    let more = res.more || !!res.journal?.more
    for (const r of res.circles) {
      const circle = circles.find((c) => c.code === r.code)
      if (!circle) continue
      if ('error' in r) {
        const err = new CloudError(r.error, r.status)
        if (r.status === 404 || r.status === 403) {
          await applyIfCurrent(() => clearShared(db, me.accountId, circle.id))
          await circleGone(db, circle, err).catch((e) => void (first ??= e))
        } else first ??= err
        continue
      }
      await applyCircle(db, me.accountId, circle, r)
      await applyIfCurrent(async () => {
        const current = await db.libraries.get(circle.id)
        if (current?.code !== circle.code || current?.gone || !current?.joined) return
        await applyShared(db, me.accountId, circle.id, r.members.map(m => m.id), r.journal ?? {})
      })
      const circleMore = r.more || Object.values(r.journal ?? {}).some(p => p.more)
      if (circleMore) queue?.push(circle.id)
      more ||= circleMore
    }
    const left = await dirtyMine(db, mine).count()
    const journalLeft = !!res.journal && journal.players.length + journal.plays.length > 0 && await journalPending(db, scope) > 0
    if (!more && !queue?.length && !journalLeft && (left === 0 || batch.length === 0)) break
  }
  if (first) throw first
}

/** Новая общая библиотека («Семья», «Друзья»…): получаем код, мои игры сразу на её полках. */
export async function createCircle(db: NastolkiDB, api: CloudApi, name: string): Promise<Library> {
  const mine = await signedIn(db)
  const n = name.trim().slice(0, 40) || 'Общая библиотека'
  await syncProfile(db, api) // мои игры должны быть в облаке, чтобы появиться на общих полках
  const res = await api.createLibrary(mine.token, n)
  const t = Date.now()
  const circle: Library = { id: res.id, name: res.name, code: res.code, admin: res.admin, members: [], cursors: {}, joined: true, createdAt: t, updatedAt: t }
  await db.libraries.put(circle)
  await syncCircle(db, api, circle)
  return (await db.libraries.get(circle.id))!
}

/** Войти в общую библиотеку по коду. */
export async function joinCircle(db: NastolkiDB, api: CloudApi, rawCode: string): Promise<Library> {
  const mine = await signedIn(db)
  const code = rawCode.toUpperCase().replace(/[^A-Z0-9]/g, '')
  await syncProfile(db, api)
  const res = await api.join(mine.token, code)
  const t = Date.now()
  const old = await db.libraries.get(res.id)
  const circle: Library = { ...old, id: res.id, name: res.name, code, members: old?.members ?? [], cursors: old?.cursors ?? {}, joined: true, gone: false, createdAt: old?.createdAt ?? t, updatedAt: t }
  await db.libraries.put(circle)
  await syncCircle(db, api, circle)
  return (await db.libraries.get(circle.id))!
}

async function forget(db: NastolkiDB, circle: Library) {
  const mine = await ensureLibrary(db)
  await db.transaction('rw', [db.games, db.libraries, db.journalPlayers, db.journalPlays, db.journalCheckpoints], async () => {
    if (mine.accountId) await clearShared(db, mine.accountId, circle.id)
    await db.games.where('libraryId').equals(circle.id).delete()
    await db.libraries.delete(circle.id)
  })
}

/** Выйти из общей библиотеки: мои игры пропадают с её полок у остальных, их игры — с этого телефона. */
export async function leaveCircle(db: NastolkiDB, api: CloudApi, circle: Library): Promise<void> {
  const mine = await ensureLibrary(db)
  if (mine.token && circle.code && !circle.gone) {
    try {
      await api.leave(mine.token, circle.code)
    } catch (e) {
      // Библиотеки уже нет — выходить не из чего; нет связи — пусть человек повторит.
      if (!(e instanceof CloudError && (e.status === 404 || e.status === 401))) throw e
    }
  }
  await forget(db, circle)
}

/** Сменить код (только создатель). Остальным понадобится новый код. */
export async function rekeyCircle(db: NastolkiDB, api: CloudApi, circle: Library): Promise<string> {
  if (!circle.code) throw new Error('Это не общая библиотека')
  const { code } = await api.rekey(circle.code, circle.admin)
  await db.libraries.update(circle.id, { code, gone: false })
  return code
}

/** Удалить общую библиотеку для всех (только создатель). Свои игры у каждого остаются. */
export async function deleteCircle(db: NastolkiDB, api: CloudApi, circle: Library): Promise<void> {
  if (!circle.code) return
  await api.remove(circle.code, circle.admin)
  await forget(db, circle)
}
