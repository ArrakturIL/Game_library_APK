import type { NastolkiDB } from './db'
import { ensureLibrary } from './library'
import type { Game, Library } from './types'

/**
 * Облако «Настолок», вариант А (06.12.2026):
 * - профиль (логин и пароль) хранит «Мои игры» — они одинаковые на всех телефонах этого профиля;
 * - общая библиотека (код) — это полки её участников: свои игры туда не копируются,
 *   а чужие приходят только для просмотра.
 */

/** Сколько игр отправлять одним запросом (сервер принимает до 200). */
const CHUNK = 200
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
}

export interface CloudApi {
  register(login: string, password: string, name: string): Promise<Session>
  login(login: string, password: string): Promise<Session>
  logout(token: string): Promise<unknown>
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
    rename: (token, name) => post('/api/profile', { token, name }),
    profileSync: (token, since, changes) => post('/api/profile/sync', { token, since, changes }),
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
  await db.transaction('rw', db.games, db.libraries, async () => {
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

/**
 * Выйти из профиля на этом телефоне: сначала всё неотправленное уходит в облако,
 * потом игры профиля и общие библиотеки убираются с телефона (в облаке всё остаётся).
 */
export async function logOut(db: NastolkiDB, api: CloudApi): Promise<void> {
  const mine = await signedIn(db)
  await syncProfile(db, api)
  if (await db.games.where('libraryId').equals(mine.id).filter((g) => g.dirty === 1).count())
    throw new Error('Не все изменения ушли в облако. Проверь интернет и попробуй ещё раз.')
  await api.logout(mine.token).catch(() => undefined)
  const circles = await listCircles(db)
  await db.transaction('rw', db.games, db.libraries, async () => {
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

/** «Мои игры» ↔ профиль: отправить свои правки, забрать сделанные на других телефонах. */
export async function syncProfile(db: NastolkiDB, api: CloudApi): Promise<{ sent: number; received: number }> {
  let mine = await ensureLibrary(db)
  if (!mine.token || !mine.accountId) return { sent: 0, received: 0 }
  let sent = 0
  let received = 0
  for (let guard = 0; guard < 1000; guard++) {
    const batch = await db.games
      .where('libraryId')
      .equals(mine.id)
      .filter((g) => g.dirty === 1)
      .limit(CHUNK)
      .toArray()
      .then((all) => bySize(all))
    let res: ProfileSync
    try {
      res = await api.profileSync(mine.token!, mine.seq ?? 0, batch.map(toWire))
    } catch (e) {
      return relogin(db, mine, e)
    }
    sent += batch.length
    await db.transaction('rw', db.games, db.libraries, async () => {
      // Отправленное больше не «грязное», если его не успели поменять за время запроса.
      for (const g of batch) {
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
    mine = { ...mine, seq: res.seq, me: res.name }
    const left = await db.games.where('libraryId').equals(mine.id).filter((g) => g.dirty === 1).count()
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
      const names = new Map(res.members.map((m) => [m.id, m.name]))
      await db.transaction('rw', db.games, db.libraries, async () => {
        for (const { owner, game } of res.games) {
          if (owner === mine.accountId) continue // свои игры и так в «Моих играх»
          const id = foreignId(cur.id, owner, game.id)
          const local = await db.games.get(id)
          if (local && local.updatedAt >= game.updatedAt) continue
          await db.games.put({ ...game, id, libraryId: cur.id, ownerId: owner, ownerName: names.get(owner), dirty: 0 })
          received++
        }
        // Вышел участник — его полки исчезают; сменил имя — подпись меняется.
        const theirs = await db.games.where('libraryId').equals(cur.id).toArray()
        for (const g of theirs) {
          if (!g.ownerId || !names.has(g.ownerId)) await db.games.delete(g.id)
          else if (g.ownerName !== names.get(g.ownerId)) await db.games.update(g.id, { ownerName: names.get(g.ownerId) })
        }
        await db.libraries.update(cur.id, { name: res.name, members: res.members, cursors: res.cursors, syncedAt: Date.now() })
      })
      cur = { ...cur, cursors: res.cursors }
      if (!res.more) break
    }
  } catch (e) {
    if (e instanceof CloudError && (e.status === 404 || e.status === 403)) {
      await db.libraries.update(cur.id, { gone: true })
      throw new CloudError(e.status === 404 ? GONE_MESSAGE : e.message, e.status)
    }
    return relogin(db, mine, e)
  }
  return received
}

/** Всё сразу: свои игры, потом каждая общая библиотека. Ошибка одной библиотеки не мешает остальным. */
export async function syncAll(db: NastolkiDB, api: CloudApi): Promise<void> {
  const mine = await ensureLibrary(db)
  if (!mine.token) return
  await syncProfile(db, api)
  let first: unknown
  for (const c of await listCircles(db)) {
    if (c.gone) continue
    await syncCircle(db, api, c).catch((e) => {
      first ??= e
    })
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
  await db.transaction('rw', db.games, db.libraries, async () => {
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
