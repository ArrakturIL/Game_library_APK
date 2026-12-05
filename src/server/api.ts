/**
 * Облачный API «Настолок» (Cloudflare Pages Functions + D1).
 * Код библиотеки — единственный ключ: у кого он есть, тот видит и меняет игры.
 * Модуль не зависит от Cloudflare: тесты гоняют его на node:sqlite.
 */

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

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' },
  })
const fail = (status: number, error: string) => json({ error }, status)

interface LibraryRow {
  id: string
  name: string
  admin: string | null
}

async function sha256(text: string): Promise<string> {
  const buf = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text))
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, '0')).join('')
}
const newAdminKey = () => [...crypto.getRandomValues(new Uint8Array(24))].map((b) => b.toString(16).padStart(2, '0')).join('')

/** Менять код и удалять может только создатель (у него ключ). Библиотеки, выложенные до ключей, — любой с кодом. */
async function isAdmin(lib: LibraryRow, key: unknown): Promise<boolean> {
  if (lib.admin === null) return true
  return typeof key === 'string' && key.length <= 100 && (await sha256(key)) === lib.admin
}

async function count(db: Db, key: string, hour: number): Promise<number> {
  const row = await db.prepare('SELECT n FROM attempts WHERE key = ? AND hour = ?').bind(key, hour).first<{ n: number }>()
  return row?.n ?? 0
}
async function bump(db: Db, key: string, hour: number): Promise<void> {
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

  if (path === '/api/libraries') {
    const id = str(body.id, 64)
    const name = str(body.name, 80) ?? 'Моя библиотека'
    if (!id) return fail(400, 'Нет id библиотеки')
    const key = `create:${ip}`
    if ((await count(db, key, hour)) >= MAX_CREATED_PER_HOUR) return fail(429, 'Слишком много новых библиотек. Попробуй через час.')
    if (await db.prepare('SELECT 1 AS x FROM libraries WHERE id = ?').bind(id).first()) return fail(409, 'Библиотека уже в облаке')
    for (let i = 0; i < 5; i++) {
      const code = makeCode()
      const admin = newAdminKey()
      try {
        await db
          .prepare('INSERT INTO libraries (id, code, name, created_at, admin) VALUES (?, ?, ?, ?, ?)')
          .bind(id, code, name, now, await sha256(admin))
          .run()
        await bump(db, key, hour)
        return json({ code, admin }, 201)
      } catch (e) {
        if (!String(e).includes('UNIQUE')) throw e
        // Совпал код (почти невероятно) — пробуем другой; совпал id — гонка двух запросов.
        if (await db.prepare('SELECT 1 AS x FROM libraries WHERE id = ?').bind(id).first()) return fail(409, 'Библиотека уже в облаке')
      }
    }
    return fail(500, 'Не удалось выдать код')
  }

  if (path === '/api/join') {
    const lib = await byCode(db, body.code, ip, hour)
    if (lib instanceof Response) return lib
    return json({ id: lib.id, name: lib.name })
  }

  if (path === '/api/rekey' || path === '/api/delete') {
    const lib = await byCode(db, body.code, ip, hour)
    if (lib instanceof Response) return lib
    if (!(await isAdmin(lib, body.admin))) return fail(403, 'Это может сделать только телефон, который выложил библиотеку')
    if (path === '/api/delete') {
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

  if (path === '/api/sync') {
    const lib = await byCode(db, body.code, ip, hour)
    if (lib instanceof Response) return lib
    const since = Number.isSafeInteger(body.since) ? (body.since as number) : 0
    const changes = cleanGames(body.changes ?? [])
    if (typeof changes === 'string') return fail(400, changes)

    if (changes.length) {
      // Одним запросом: последняя правка побеждает (по updatedAt), чужие библиотеки не трогаем.
      await db
        .prepare(
          `INSERT INTO games (id, library_id, seq, updated_at, data)
           SELECT json_extract(j.value, '$.id'), ?1,
                  (SELECT COALESCE(MAX(seq), 0) FROM games WHERE library_id = ?1) + j.key + 1,
                  json_extract(j.value, '$.updatedAt'), json(j.value)
           FROM json_each(?2) AS j WHERE true
           ON CONFLICT (id) DO UPDATE SET seq = excluded.seq, updated_at = excluded.updated_at, data = excluded.data
           WHERE games.library_id = excluded.library_id AND excluded.updated_at > games.updated_at`,
        )
        .bind(lib.id, JSON.stringify(changes))
        .run()
    }

    const { results } = await db
      .prepare('SELECT seq, data FROM games WHERE library_id = ? AND seq > ? ORDER BY seq LIMIT ?')
      .bind(lib.id, since, PULL_LIMIT + 1)
      .all<{ seq: number; data: string }>()
    const more = results.length > PULL_LIMIT
    const page = more ? results.slice(0, PULL_LIMIT) : results
    return json({
      name: lib.name,
      seq: page.length ? page[page.length - 1].seq : since,
      more,
      games: page.map((r) => JSON.parse(r.data) as WireGame),
    })
  }

  return fail(404, 'Нет такого адреса')
}
