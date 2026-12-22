/**
 * Облачный API «Настолок» (Cloudflare Pages Functions + D1).
 * Игры принадлежат профилю (телефон знает ключ профиля). Общая библиотека — код + список участников:
 * её полки — это игры всех участников. Править игру может только её профиль.
 * Модуль не зависит от Cloudflare: тесты гоняют его на node:sqlite.
 */

import { handleAccess } from './access'
import { journalBudget, parseJournal, pullJournal, writeJournal } from './journal'

export interface Stmt {
  bind(...values: unknown[]): Stmt
  first<T = Record<string, unknown>>(): Promise<T | null>
  all<T = Record<string, unknown>>(): Promise<{ results: T[] }>
  run(): Promise<unknown>
}
export interface Db {
  prepare(sql: string): Stmt
}

/** Без 0/O, 1/I/L — чтобы код можно было продиктовать. 31^10 ≈ 8·10^14 вариантов. */
export const CODE_ALPHABET = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789'
export const CODE_LENGTH = 10
export const MAX_FAILED_PER_HOUR = 10
export const MAX_CREATED_PER_HOUR = 10
export const PUSH_LIMIT = 200
export const PULL_LIMIT = 500
/** Сколько байт игр отдавать в одном ответе: с фото обложек 500 игр — это десятки МБ. Остальное — следующей страницей. */
export const PULL_BYTES = 3_000_000
/** Сколько общих библиотек телефон может проверить одним запросом /api/sync. */
export const SYNC_CIRCLES = 20
// С фото обложки (до ~60 КБ в data:-ссылке) запись игры заметно тяжелее.
const MAX_GAME_BYTES = 80_000

export function makeCode(random: (n: number) => Uint8Array = (n) => crypto.getRandomValues(new Uint8Array(n))): string {
  const out: string[] = []
  // Отбрасываем байты ≥ 248, чтобы буквы выпадали равновероятно (248 = 31·8).
  while (out.length < CODE_LENGTH) {
    for (const b of random(16)) {
      if (b < 248 && out.length < CODE_LENGTH) out.push(CODE_ALPHABET[b % 31])
    }
  }
  return out.join('')
}

/** «abcde-fghjk», «ABCDE FGHJK» → «ABCDEFGHJK». */
export function normalizeCode(raw: string): string {
  return raw.toUpperCase().replace(/[^A-Z0-9]/g, '')
}

/**
 * Достаёт код из чего угодно, что человек вставил: сам код, ссылку с #join=…
 * или целое сообщение «Код нашей библиотеки: ABCDE-FGHJK».
 */
export function findCode(text: string): string | undefined {
  const link = /[#&?]join=([A-Za-z0-9-]+)/.exec(text)
  if (link) {
    const c = normalizeCode(link[1])
    if (c.length === CODE_LENGTH) return c
  }
  const m = /(?<![A-Za-z0-9])([A-HJKMNP-Za-hjkmnp-z2-9]{5})[\s-]?([A-HJKMNP-Za-hjkmnp-z2-9]{5})(?![A-Za-z0-9])/.exec(text)
  return m ? (m[1] + m[2]).toUpperCase() : undefined
}

export function joinLink(origin: string, code: string): string {
  return `${origin}/#join=${formatCode(code)}`
}

export function formatCode(code: string): string {
  return code.length === CODE_LENGTH ? `${code.slice(0, 5)}-${code.slice(5)}` : code
}

export const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' },
  })
export const fail = (status: number, error: string) => json({ error }, status)

interface LibraryRow {
  id: string
  name: string
  admin: string | null
}

export async function sha256(text: string): Promise<string> {
  const buf = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text))
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, '0')).join('')
}
const newAdminKey = () => [...crypto.getRandomValues(new Uint8Array(24))].map((b) => b.toString(16).padStart(2, '0')).join('')

/** Менять код и удалять может только создатель (у него ключ). Библиотеки, выложенные до ключей, — любой с кодом. */
async function isAdmin(lib: LibraryRow, key: unknown): Promise<boolean> {
  if (lib.admin === null) return true
  return typeof key === 'string' && key.length <= 100 && (await sha256(key)) === lib.admin
}

export async function count(db: Db, key: string, hour: number): Promise<number> {
  const row = await db.prepare('SELECT n FROM attempts WHERE key = ? AND hour = ?').bind(key, hour).first<{ n: number }>()
  return row?.n ?? 0
}
export async function bump(db: Db, key: string, hour: number): Promise<void> {
  await db
    .prepare('INSERT INTO attempts (key, hour, n) VALUES (?, ?, 1) ON CONFLICT (key, hour) DO UPDATE SET n = n + 1')
    .bind(key, hour)
    .run()
}

const TOO_MANY = 'Слишком много неверных кодов. Попробуй через час.'

/** Ищет библиотеку по коду, считая неудачные попытки с этого IP. */
async function byCode(db: Db, raw: unknown, ip: string, hour: number): Promise<LibraryRow | Response> {
  const key = `code:${ip}`
  if ((await count(db, key, hour)) >= MAX_FAILED_PER_HOUR) return fail(429, TOO_MANY)
  const code = typeof raw === 'string' ? normalizeCode(raw) : ''
  const lib =
    code.length === CODE_LENGTH
      ? await db.prepare('SELECT id, name, admin FROM libraries WHERE code = ?').bind(code).first<LibraryRow>()
      : null
  if (lib) return lib
  await bump(db, key, hour)
  return fail(404, 'Библиотеки с таким кодом нет. Проверь код.')
}

const str = (v: unknown, max: number): string | undefined =>
  typeof v === 'string' && v.trim() && v.length <= max ? v.trim() : undefined

interface WireGame {
  id: string
  updatedAt: number
  [k: string]: unknown
}

function cleanGames(raw: unknown): WireGame[] | string {
  if (!Array.isArray(raw)) return 'changes должен быть списком'
  if (raw.length > PUSH_LIMIT) return `Не больше ${PUSH_LIMIT} игр за раз`
  const out: WireGame[] = []
  for (const g of raw) {
    if (!g || typeof g !== 'object') return 'Неверная игра'
    const { libraryId: _l, dirty: _d, ...rest } = g as Record<string, unknown>
    if (!str(rest.id, 64) || typeof rest.title !== 'string' || !Number.isFinite(rest.updatedAt)) return 'Неверная игра'
    if (JSON.stringify(rest).length > MAX_GAME_BYTES) return 'Слишком большая запись об игре'
    out.push(rest as WireGame)
  }
  return out
}

const newToken = () => {
  const b = crypto.getRandomValues(new Uint8Array(32))
  return btoa(String.fromCharCode(...b)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

const PBKDF2_ITER = 100_000 // предел PBKDF2 в Cloudflare Workers
const hex = (b: ArrayBuffer | Uint8Array) => [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, '0')).join('')
async function pbkdf2(password: string, salt: Uint8Array<ArrayBuffer>, iter: number): Promise<string> {
  const key = await crypto.subtle.importKey('raw', new TextEncoder().encode(password), 'PBKDF2', false, ['deriveBits'])
  return hex(await crypto.subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt, iterations: iter }, key, 256))
}
export async function hashPassword(password: string): Promise<string> {
  const salt = crypto.getRandomValues(new Uint8Array(16))
  return ['pbkdf2', PBKDF2_ITER, hex(salt), await pbkdf2(password, salt, PBKDF2_ITER)].join(':')
}
export async function checkPassword(password: string, stored: string): Promise<boolean> {
  const [kind, iter, salt, want] = stored.split(':')
  if (kind !== 'pbkdf2' || !salt || !want) return false
  const bytes = new Uint8Array((salt.match(/../g) ?? []).map((h) => parseInt(h, 16)))
  const got = await pbkdf2(password, bytes, Number(iter))
  // Сравнение без раннего выхода.
  let diff = got.length ^ want.length
  for (let i = 0; i < Math.min(got.length, want.length); i++) diff |= got.charCodeAt(i) ^ want.charCodeAt(i)
  return diff === 0
}

/** Логин: 3–30 символов, буквы (любые), цифры, точка, дефис, подчёркивание. Хранится в нижнем регистре. */
export function normalizeLogin(raw: unknown): string | undefined {
  if (typeof raw !== 'string') return undefined
  const v = raw.normalize('NFKC').trim().toLowerCase()
  return /^[\p{L}\p{N}][\p{L}\p{N}._-]{2,29}$/u.test(v) ? v : undefined
}
export const MIN_PASSWORD = 6

export async function newSession(db: Db, accountId: string, now: number): Promise<string> {
  const token = newToken()
  await db.prepare('INSERT INTO sessions (token_hash, account_id, created_at) VALUES (?, ?, ?)').bind(await sha256(token), accountId, now).run()
  return token
}

export interface AccountRow {
  id: string
  name: string
}

export async function accountOf(db: Db, token: unknown): Promise<AccountRow | Response> {
  if (typeof token !== 'string' || token.length < 20 || token.length > 100) return fail(401, 'Профиль не найден')
  const row = await db
    .prepare('SELECT a.id AS id, a.name AS name FROM sessions s JOIN accounts a ON a.id = s.account_id WHERE s.token_hash = ?')
    .bind(await sha256(token))
    .first<AccountRow>()
  return row ?? fail(401, 'Профиль не найден')
}

const isMember = async (db: Db, libraryId: string, accountId: string) =>
  !!(await db.prepare('SELECT 1 AS x FROM members WHERE library_id = ? AND account_id = ?').bind(libraryId, accountId).first())

/** Записать изменения игр профиля: последняя правка побеждает. */
async function upsertProfileGames(db: Db, accountId: string, changes: WireGame[]) {
  if (!changes.length) return
  await db
    .prepare(
      `INSERT INTO profile_games (account_id, id, seq, updated_at, data)
       SELECT ?1, json_extract(j.value, '$.id'),
              (SELECT COALESCE(MAX(seq), 0) FROM profile_games WHERE account_id = ?1) + j.key + 1,
              json_extract(j.value, '$.updatedAt'), json(j.value)
       FROM json_each(?2) AS j WHERE true
       ON CONFLICT (account_id, id) DO UPDATE SET seq = excluded.seq, updated_at = excluded.updated_at, data = excluded.data
       WHERE excluded.updated_at > profile_games.updated_at`,
    )
    .bind(accountId, JSON.stringify(changes))
    .run()
}

/** Бюджет одного ответа: игры набираются, пока не кончится место (но хотя бы одна, чтобы курсор двигался). */
interface Budget {
  games: number
  bytes: number
}
const newBudget = (): Budget => ({ games: PULL_LIMIT, bytes: PULL_BYTES })

async function pullProfile(db: Db, accountId: string, since: number, budget: Budget) {
  if (budget.games <= 0 || budget.bytes <= 0) return { seq: since, more: true, games: [] as WireGame[] }
  const { results } = await db
    .prepare('SELECT seq, data FROM profile_games WHERE account_id = ? AND seq > ? ORDER BY seq LIMIT ?')
    .bind(accountId, since, budget.games + 1)
    .all<{ seq: number; data: string }>()
  const page: typeof results = []
  const limit = budget.games
  for (const r of results) {
    if (page.length >= limit || (page.length && r.data.length > budget.bytes)) break
    page.push(r)
    budget.games--
    budget.bytes -= r.data.length
  }
  const more = page.length < results.length
  return { seq: page.length ? page[page.length - 1].seq : since, more, games: page.map((r) => JSON.parse(r.data) as WireGame) }
}

/** Полки одной общей библиотеки для участника: игры всех участников, у каждого участника свой курсор. */
async function circleSync(db: Db, acc: AccountRow, code: unknown, rawCursors: unknown, ip: string, hour: number, budget: Budget) {
  const lib = await byCode(db, code, ip, hour)
  if (lib instanceof Response) return lib
  if (!(await isMember(db, lib.id, acc.id))) return fail(403, 'Тебя нет в этой библиотеке. Войди по коду ещё раз.')
  const { results: members } = await db
    .prepare('SELECT a.id AS id, a.name AS name FROM members m JOIN accounts a ON a.id = m.account_id WHERE m.library_id = ? ORDER BY m.joined_at, a.id')
    .bind(lib.id)
    .all<AccountRow>()
  const asked = rawCursors && typeof rawCursors === 'object' ? (rawCursors as Record<string, unknown>) : {}
  const cursors: Record<string, number> = {}
  const games: { owner: string; game: WireGame }[] = []
  let more = false
  for (const m of members) {
    const since = cursorOf(asked[m.id])
    // Свои игры участник и так получает в «Моих играх» — не гоняем их второй раз.
    if (m.id === acc.id) {
      cursors[m.id] = since
      continue
    }
    const page = await pullProfile(db, m.id, since, budget)
    cursors[m.id] = page.seq
    more ||= page.more
    for (const g of page.games) games.push({ owner: m.id, game: g })
  }
  return { id: lib.id, name: lib.name, members, cursors, more, games }
}

const cursorOf = (v: unknown) => (Number.isSafeInteger(v) && (v as number) >= 0 ? (v as number) : 0)

export async function handle(req: Request, db: Db, ip: string, now = Date.now()): Promise<Response> {
  const path = new URL(req.url).pathname.replace(/\/+$/, '')
  if (req.method !== 'POST') return fail(405, 'Только POST')
  let body: Record<string, unknown>
  try {
    body = (await req.json()) as Record<string, unknown>
    if (!body || typeof body !== 'object') throw new Error()
  } catch {
    return fail(400, 'Неверный запрос')
  }
  const hour = Math.floor(now / 3_600_000)

  // Новый профиль с логином и паролем (почта не нужна).
  if (path === '/api/register') {
    const login = normalizeLogin(body.login)
    if (!login) return fail(400, 'Логин: от 3 до 30 знаков — буквы, цифры, точка, дефис или подчёркивание')
    const password = typeof body.password === 'string' ? body.password : ''
    if (password.length < MIN_PASSWORD || password.length > 200) return fail(400, `Пароль — хотя бы ${MIN_PASSWORD} знаков`)
    const name = str(body.name, 30) ?? (typeof body.login === 'string' ? body.login.trim().slice(0, 30) : login)
    const key = `profile:${ip}`
    if ((await count(db, key, hour)) >= MAX_CREATED_PER_HOUR) return fail(429, 'Слишком много новых профилей. Попробуй через час.')
    if (await db.prepare('SELECT 1 AS x FROM accounts WHERE login = ?').bind(login).first()) return fail(409, 'Такой логин уже занят')
    const id = crypto.randomUUID()
    try {
      await db
        .prepare('INSERT INTO accounts (id, name, created_at, login, pass_hash) VALUES (?, ?, ?, ?, ?)')
        .bind(id, name, now, login, await hashPassword(password))
        .run()
    } catch (e) {
      if (String(e).includes('UNIQUE')) return fail(409, 'Такой логин уже занят')
      throw e
    }
    await bump(db, key, hour)
    return json({ id, name, login, token: await newSession(db, id, now) }, 201)
  }

  if (path === '/api/login') {
    const key = `login:${ip}`
    if ((await count(db, key, hour)) >= MAX_FAILED_PER_HOUR) return fail(429, 'Слишком много неудачных попыток. Попробуй через час.')
    const login = normalizeLogin(body.login)
    const row = login
      ? await db.prepare('SELECT id, name, login, pass_hash FROM accounts WHERE login = ?').bind(login).first<{ id: string; name: string; login: string; pass_hash: string }>()
      : null
    if (!row || typeof body.password !== 'string' || !(await checkPassword(body.password, row.pass_hash))) {
      await bump(db, key, hour)
      return fail(401, 'Неверный логин или пароль')
    }
    return json({ id: row.id, name: row.name, login: row.login, token: await newSession(db, row.id, now) })
  }

  if (path === '/api/logout') {
    if (typeof body.token === 'string') await db.prepare('DELETE FROM sessions WHERE token_hash = ?').bind(await sha256(body.token)).run()
    return json({ ok: true })
  }

  const access = await handleAccess(path, body, db, ip, now)
  if (access) return access

  // Сменить имя, которым подписаны игры профиля.
  if (path === '/api/profile') {
    const name = str(body.name, 30)
    if (!name) return fail(400, 'Напиши, как тебя подписать')
    const acc = await accountOf(db, body.token)
    if (acc instanceof Response) return acc
    await db.prepare('UPDATE accounts SET name = ? WHERE id = ?').bind(name, acc.id).run()
    return json({ id: acc.id, name })
  }

  // Свои игры профиля: отправить изменения, забрать сделанные с других телефонов этого профиля.
  if (path === '/api/profile/sync') {
    const acc = await accountOf(db, body.token)
    if (acc instanceof Response) return acc
    const changes = cleanGames(body.changes ?? [])
    if (typeof changes === 'string') return fail(400, changes)
    await upsertProfileGames(db, acc.id, changes)
    return json({ name: acc.name, ...(await pullProfile(db, acc.id, cursorOf(body.since), newBudget())) })
  }

  // Всё за один запрос: свои игры (отправить и забрать) и полки всех общих библиотек телефона.
  // Каждый запрос к Functions на счету (бесплатно 100 тыс. в сутки), поэтому фоновая синхронизация ходит только сюда.
  if (path === '/api/sync') {
    const acc = await accountOf(db, body.token)
    if (acc instanceof Response) return acc
    const changes = cleanGames(body.changes ?? [])
    if (typeof changes === 'string') return fail(400, changes)
    const asked = Array.isArray(body.circles) ? body.circles : []
    if (asked.length > SYNC_CIRCLES) return fail(400, `Не больше ${SYNC_CIRCLES} общих библиотек за раз`)
    const journal = body.journal === undefined ? undefined : parseJournal(body.journal)
    if (typeof journal === 'string') return fail(400, journal)
    const partyBudget = journalBudget()
    if (journal) await writeJournal(db, acc.id, journal)
    const ownJournal = journal ? await pullJournal(db, acc.id, journal.cursors, partyBudget) : undefined
    await upsertProfileGames(db, acc.id, changes)
    const budget = newBudget()
    const profile = await pullProfile(db, acc.id, cursorOf(body.since), budget)
    const circles: unknown[] = []
    for (const c of asked as { code?: unknown; cursors?: unknown }[]) {
      const code = c && typeof c === 'object' ? c.code : undefined
      const res = await circleSync(db, acc, code, c?.cursors, ip, hour, budget)
      if (res instanceof Response) {
        const { error } = (await res.json()) as { error: string }
        circles.push({ code, status: res.status, error })
        if (res.status === 429) break
      } else {
        const shared: Record<string, Awaited<ReturnType<typeof pullJournal>>> = Object.create(null)
        if (journal) {
          const raw = (c as { journalCursors?: unknown })?.journalCursors
          const cursors = raw && typeof raw === 'object' ? raw as Record<string, unknown> : {}
          for (const m of res.members) {
            if (m.id !== acc.id) shared[m.id] = await pullJournal(db, m.id, cursors[m.id], partyBudget)
          }
        }
        circles.push({ code, ...res, ...(journal ? { journal: shared } : {}) })
      }
    }
    // A device restoring its profile knows no invitation codes yet. Discover only active memberships of this session.
    const memberships = body.discoverLibraries === true
      ? (await db.prepare('SELECT l.id, l.name, l.code FROM members m JOIN libraries l ON l.id = m.library_id WHERE m.account_id = ? ORDER BY m.joined_at DESC, l.id')
          .bind(acc.id).all<{ id: string; name: string; code: string }>()).results
      : undefined
    return json({ name: acc.name, ...profile, circles, ...(ownJournal ? { journal: ownJournal } : {}), ...(memberships ? { memberships } : {}) })
  }

  if (path === '/api/libraries') {
    const acc = await accountOf(db, body.token)
    if (acc instanceof Response) return acc
    const name = str(body.name, 80) ?? 'Общая библиотека'
    const key = `create:${ip}`
    if ((await count(db, key, hour)) >= MAX_CREATED_PER_HOUR) return fail(429, 'Слишком много новых библиотек. Попробуй через час.')
    const id = crypto.randomUUID()
    for (let i = 0; i < 5; i++) {
      const code = makeCode()
      const admin = newAdminKey()
      try {
        await db
          .prepare('INSERT INTO libraries (id, code, name, created_at, admin) VALUES (?, ?, ?, ?, ?)')
          .bind(id, code, name, now, await sha256(admin))
          .run()
        await db.prepare('INSERT INTO members (library_id, account_id, joined_at) VALUES (?, ?, ?)').bind(id, acc.id, now).run()
        await bump(db, key, hour)
        return json({ id, name, code, admin }, 201)
      } catch (e) {
        if (!String(e).includes('UNIQUE')) throw e
      }
    }
    return fail(500, 'Не удалось выдать код')
  }

  if (path === '/api/join') {
    const acc = await accountOf(db, body.token)
    if (acc instanceof Response) return acc
    const lib = await byCode(db, body.code, ip, hour)
    if (lib instanceof Response) return lib
    await db
      .prepare('INSERT INTO members (library_id, account_id, joined_at) VALUES (?, ?, ?) ON CONFLICT (library_id, account_id) DO NOTHING')
      .bind(lib.id, acc.id, now)
      .run()
    return json({ id: lib.id, name: lib.name })
  }

  if (path === '/api/leave') {
    const acc = await accountOf(db, body.token)
    if (acc instanceof Response) return acc
    const lib = await byCode(db, body.code, ip, hour)
    if (lib instanceof Response) return lib
    await db.prepare('DELETE FROM members WHERE library_id = ? AND account_id = ?').bind(lib.id, acc.id).run()
    return json({ ok: true })
  }

  // Полки одной общей библиотеки (сразу после входа по коду; фон ходит в /api/sync).
  if (path === '/api/circle') {
    const acc = await accountOf(db, body.token)
    if (acc instanceof Response) return acc
    const res = await circleSync(db, acc, body.code, body.cursors, ip, hour, newBudget())
    return res instanceof Response ? res : json(res)
  }

  if (path === '/api/rekey' || path === '/api/delete') {
    const lib = await byCode(db, body.code, ip, hour)
    if (lib instanceof Response) return lib
    if (!(await isAdmin(lib, body.admin))) return fail(403, 'Это может сделать только тот, кто создал библиотеку')
    if (path === '/api/delete') {
      await db.prepare('DELETE FROM members WHERE library_id = ?').bind(lib.id).run()
      await db.prepare('DELETE FROM games WHERE library_id = ?').bind(lib.id).run()
      await db.prepare('DELETE FROM libraries WHERE id = ?').bind(lib.id).run()
      return json({ ok: true })
    }
    for (let i = 0; i < 5; i++) {
      const code = makeCode()
      try {
        await db.prepare('UPDATE libraries SET code = ? WHERE id = ?').bind(code, lib.id).run()
        return json({ code })
      } catch (e) {
        if (!String(e).includes('UNIQUE')) throw e
      }
    }
    return fail(500, 'Не удалось выдать код')
  }

  return fail(404, 'Нет такого адреса')
}
