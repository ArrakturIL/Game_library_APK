/**
 * Вход и пароль: доверенные, одноразовый код, новый пароль, отметка о сбросе.
 * Код даёт тот, кого человек сам выбрал в профиле; если никого не выбрал — хозяин приложения.
 */
import { type AccountRow, type Db, MAX_FAILED_PER_HOUR, MIN_PASSWORD, accountOf, bump, checkPassword, count, fail, hashPassword, json, makeCode, newSession, normalizeCode, normalizeLogin, sha256 } from './api'

export const MAX_TRUSTED = 2
export const CODE_LIFE = 3_600_000
const MAX_CODES_PER_HOUR = 10

interface Person {
  id: string
  name: string
}
interface SessionRow {
  created_at: number
  reset_seen: number | null
  reset_at: number | null
  reset_by: string | null
  app_owner: number
}

const newPassword = (v: unknown): string | Response =>
  typeof v === 'string' && v.length >= MIN_PASSWORD && v.length <= 200 ? v : fail(400, `Пароль — хотя бы ${MIN_PASSWORD} знаков`)

const sessionOf = async (db: Db, tokenHash: string) =>
  (await db
    .prepare('SELECT s.created_at, s.reset_seen, a.reset_at, a.reset_by, a.app_owner FROM sessions s JOIN accounts a ON a.id = s.account_id WHERE s.token_hash = ?')
    .bind(tokenHash)
    .first<SessionRow>())!

const trustedOf = async (db: Db, id: string) =>
  (await db.prepare('SELECT a.id, a.name FROM trusted t JOIN accounts a ON a.id = t.helper_id WHERE t.account_id = ? ORDER BY t.created_at, a.id').bind(id).all<Person>()).results

/** Люди из общих библиотек этого профиля и из каких они библиотек. */
async function neighbours(db: Db, id: string) {
  const { results } = await db
    .prepare(
      `SELECT a.id, a.name, l.name AS library FROM members me
       JOIN members m ON m.library_id = me.library_id AND m.account_id <> me.account_id
       JOIN accounts a ON a.id = m.account_id JOIN libraries l ON l.id = me.library_id
       WHERE me.account_id = ? ORDER BY me.joined_at, l.id, m.joined_at, a.id`,
    )
    .bind(id)
    .all<Person & { library: string }>()
  const people = new Map<string, Person & { libraries: string[] }>()
  for (const r of results) {
    const p = people.get(r.id)
    if (p) p.libraries.push(r.library)
    else people.set(r.id, { id: r.id, name: r.name, libraries: [r.library] })
  }
  return people
}

/** Новый пароль, а все входы, кроме этого, закрыты; неиспользованный код больше не действует. */
async function replacePassword(db: Db, id: string, password: string, tokenHash: string) {
  await db.prepare('UPDATE accounts SET pass_hash = ? WHERE id = ?').bind(await hashPassword(password), id).run()
  await db.prepare('DELETE FROM reset_codes WHERE account_id = ?').bind(id).run()
  await db.prepare('DELETE FROM sessions WHERE account_id = ? AND token_hash <> ?').bind(id, tokenHash).run()
}

async function state(db: Db, acc: AccountRow, tokenHash: string) {
  const s = await sessionOf(db, tokenHash)
  const trusted = await trustedOf(db, acc.id)
  const people = await neighbours(db, acc.id)
  // Доверенный мог выйти из библиотеки: доверие остаётся, пока его не снимут, поэтому он должен быть виден.
  for (const t of trusted) if (!people.has(t.id)) people.set(t.id, { ...t, libraries: [] })
  const { results: trustedBy } = await db
    .prepare('SELECT a.id, a.name FROM trusted t JOIN accounts a ON a.id = t.account_id WHERE t.helper_id = ? ORDER BY a.name, a.id')
    .bind(acc.id)
    .all<Person>()
  let reset: { at: number; by: string; canDeny: boolean } | undefined
  if (s.reset_at !== null && s.reset_seen !== s.reset_at) {
    const by = await db.prepare('SELECT name FROM accounts WHERE id = ?').bind(s.reset_by).first<{ name: string }>()
    reset = { at: s.reset_at, by: by?.name ?? '', canDeny: s.created_at < s.reset_at }
  }
  return json({ owner: s.app_owner === 1, trusted, trustedBy, people: [...people.values()], ...(reset ? { reset } : {}) })
}

/** Запросы этого раздела; undefined — адрес не отсюда. */
export async function handleAccess(path: string, body: Record<string, unknown>, db: Db, ip: string, now: number): Promise<Response | undefined> {
  if (!path.startsWith('/api/access')) return undefined
  const hour = Math.floor(now / 3_600_000)

  // Забыл пароль: логин, код от доверенного и новый пароль. Другие телефоны остаются в профиле и видят отметку.
  if (path === '/api/access/recover') {
    const key = `recover:${ip}`
    if ((await count(db, key, hour)) >= MAX_FAILED_PER_HOUR) return fail(429, 'Слишком много неудачных попыток. Попробуй через час.')
    const password = newPassword(body.password)
    if (password instanceof Response) return password
    const login = normalizeLogin(body.login)
    const code = typeof body.code === 'string' ? normalizeCode(body.code) : ''
    // Удаление и есть проверка: второй раз тот же код не найдётся, даже если два запроса пришли разом.
    const used = login
      ? await db
          .prepare('DELETE FROM reset_codes WHERE account_id = (SELECT id FROM accounts WHERE login = ?) AND code_hash = ? AND expires_at > ? RETURNING account_id, helper_id')
          .bind(login, await sha256(code), now)
          .first<{ account_id: string; helper_id: string }>()
      : null
    if (!used) {
      await bump(db, key, hour)
      return fail(401, 'Код не подошёл. Проверь логин и код или попроси новый.')
    }
    await db
      .prepare('UPDATE accounts SET pass_hash = ?, reset_at = ?, reset_by = ? WHERE id = ?')
      .bind(await hashPassword(password), now, used.helper_id, used.account_id)
      .run()
    const row = (await db.prepare('SELECT id, name, login FROM accounts WHERE id = ?').bind(used.account_id).first())!
    return json({ ...row, token: await newSession(db, used.account_id, now) })
  }

  const acc = await accountOf(db, body.token)
  if (acc instanceof Response) return acc
  const tokenHash = await sha256(body.token as string)

  if (path === '/api/access') return state(db, acc, tokenHash)

  // Кому доверяю вход: весь список сразу.
  if (path === '/api/access/trust') {
    const ids = Array.isArray(body.helpers) ? [...new Set(body.helpers)] : undefined
    if (!ids || !ids.every((x): x is string => typeof x === 'string')) return fail(400, 'Неверный запрос')
    if (ids.length > MAX_TRUSTED) return fail(400, 'Можно выбрать одного или двух')
    const old = new Set((await trustedOf(db, acc.id)).map((p) => p.id))
    const people = await neighbours(db, acc.id)
    if (!ids.every((x) => old.has(x) || people.has(x))) return fail(403, 'Выбрать можно только людей из твоих общих библиотек')
    const keep = JSON.stringify(ids)
    await db.prepare('DELETE FROM trusted WHERE account_id = ? AND helper_id NOT IN (SELECT value FROM json_each(?))').bind(acc.id, keep).run()
    // Код от того, кому больше не доверяют (или от хозяина, раз доверенный появился), не сработает.
    await db.prepare('DELETE FROM reset_codes WHERE account_id = ? AND helper_id NOT IN (SELECT value FROM json_each(?))').bind(acc.id, keep).run()
    for (const x of ids) await db.prepare('INSERT INTO trusted (account_id, helper_id, created_at) VALUES (?, ?, ?) ON CONFLICT DO NOTHING').bind(acc.id, x, now).run()
    return state(db, acc, tokenHash)
  }

  // Дать код: тому, кто мне доверяет, а хозяину приложения — ещё и по логину тем, у кого доверенного нет.
  if (path === '/api/access/code') {
    let target: Person | null
    if (body.login !== undefined) {
      if ((await sessionOf(db, tokenHash)).app_owner !== 1) return fail(403, 'Код может дать только доверенный')
      const login = normalizeLogin(body.login)
      target = login ? await db.prepare('SELECT id, name FROM accounts WHERE login = ?').bind(login).first<Person>() : null
      if (!target) return fail(404, 'Профиля с таким логином нет')
      if (target.id === acc.id) return fail(400, 'Это твой профиль')
      if ((await trustedOf(db, target.id)).length) return fail(409, 'У этого человека есть доверенный: код даст он')
    } else {
      target = await db
        .prepare('SELECT a.id, a.name FROM trusted t JOIN accounts a ON a.id = t.account_id WHERE t.account_id = ? AND t.helper_id = ?')
        .bind(typeof body.account === 'string' ? body.account : '', acc.id)
        .first<Person>()
      if (!target) return fail(403, 'Этот человек больше не доверяет тебе вход')
    }
    const key = `helpcode:${acc.id}`
    if ((await count(db, key, hour)) >= MAX_CODES_PER_HOUR) return fail(429, 'Слишком много кодов. Попробуй через час.')
    await bump(db, key, hour)
    const code = makeCode()
    const expiresAt = now + CODE_LIFE
    await db
      .prepare(
        `INSERT INTO reset_codes (account_id, code_hash, helper_id, expires_at) VALUES (?, ?, ?, ?)
         ON CONFLICT (account_id) DO UPDATE SET code_hash = excluded.code_hash, helper_id = excluded.helper_id, expires_at = excluded.expires_at`,
      )
      .bind(target.id, await sha256(code), acc.id, expiresAt)
      .run()
    return json({ code, expiresAt, name: target.name })
  }

  if (path === '/api/access/password') {
    const password = newPassword(body.password)
    if (password instanceof Response) return password
    const key = `password:${acc.id}`
    if ((await count(db, key, hour)) >= MAX_FAILED_PER_HOUR) return fail(429, 'Слишком много неудачных попыток. Попробуй через час.')
    const row = (await db.prepare('SELECT pass_hash FROM accounts WHERE id = ?').bind(acc.id).first<{ pass_hash: string }>())!
    if (typeof body.old !== 'string' || !(await checkPassword(body.old, row.pass_hash))) {
      await bump(db, key, hour)
      // Не 401: он значит «вход устарел», и приложение вышло бы из профиля.
      return fail(403, 'Старый пароль не подошёл')
    }
    await replacePassword(db, acc.id, password, tokenHash)
    return json({ ok: true })
  }

  if (path === '/api/access/seen') {
    await db.prepare('UPDATE sessions SET reset_seen = (SELECT reset_at FROM accounts WHERE id = account_id) WHERE token_hash = ?').bind(tokenHash).run()
    return json({ ok: true })
  }

  // «Это не я»: телефон, вошедший ДО сброса, задаёт новый пароль без старого и закрывает профиль на всех остальных.
  if (path === '/api/access/deny') {
    const password = newPassword(body.password)
    if (password instanceof Response) return password
    const s = await sessionOf(db, tokenHash)
    if (s.reset_at === null || s.reset_seen === s.reset_at || s.created_at >= s.reset_at) return fail(403, 'Смени пароль обычным способом: через старый')
    await replacePassword(db, acc.id, password, tokenHash)
    await db.prepare('DELETE FROM trusted WHERE account_id = ? AND helper_id = ?').bind(acc.id, s.reset_by).run()
    await db.prepare('UPDATE accounts SET reset_at = NULL, reset_by = NULL WHERE id = ?').bind(acc.id).run()
    return json({ ok: true })
  }

  return undefined
}
