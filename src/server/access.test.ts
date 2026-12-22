import { describe, expect, it } from 'vitest'
import { CODE_LIFE } from './access'
import { MAX_FAILED_PER_HOUR, handle } from './api'
import { memoryDb } from './testDb'

type Db = ReturnType<typeof memoryDb>
const T = 1_000_000
const call = async (db: Db, path: string, body: unknown, now = T, ip = '1.1.1.1') => {
  const res = await handle(new Request(`https://x.test/api/${path}`, { method: 'POST', body: JSON.stringify(body) }), db, ip, now)
  return { status: res.status, body: (await res.json()) as Record<string, any> }
}
let ip = 0
const person = async (db: Db, login: string) =>
  (await call(db, 'register', { login, password: 'secret1', name: login }, T, `9.9.${++ip}.1`)).body as { id: string; token: string }

/** Мама и Артур в одной библиотеке (создала мама), Дима — чужой. */
async function family() {
  const db = memoryDb()
  const mom = await person(db, 'мама')
  const son = await person(db, 'артур')
  const dima = await person(db, 'дима')
  const lib = (await call(db, 'libraries', { token: mom.token, name: 'Семейство' })).body
  await call(db, 'join', { token: son.token, code: lib.code })
  return { db, mom, son, dima, lib }
}
const trusting = async () => {
  const f = await family()
  await call(f.db, 'access/trust', { token: f.mom.token, helpers: [f.son.id] })
  return f
}
const codeFor = async (db: Db, token: string, account: string, now = T) => (await call(db, 'access/code', { token, account }, now)).body.code as string
const login = async (db: Db, name: string, password: string, now = T) => call(db, 'login', { login: name, password }, now, `8.8.${++ip}.1`)

describe('доверенные', () => {
  it('выбрать можно только людей из своих библиотек, не больше двух', async () => {
    const { db, mom, son, dima } = await family()
    const before = (await call(db, 'access', { token: mom.token })).body
    expect(before).toEqual({ owner: false, trusted: [], trustedBy: [], people: [{ id: son.id, name: 'артур', libraries: ['Семейство'] }] })
    expect((await call(db, 'access/trust', { token: mom.token, helpers: [dima.id] })).status).toBe(403)
    expect((await call(db, 'access/trust', { token: mom.token, helpers: [mom.id] })).status).toBe(403)
    expect((await call(db, 'access/trust', { token: mom.token, helpers: ['a', 'b', 'c'] })).status).toBe(400)
    expect((await call(db, 'access/trust', { token: mom.token, helpers: [son.id] })).body.trusted).toEqual([{ id: son.id, name: 'артур' }])
    expect((await call(db, 'access', { token: son.token })).body.trustedBy).toEqual([{ id: mom.id, name: 'мама' }])
  })

  it('доверие переживает выход из библиотеки и снимается вместе с выданным кодом', async () => {
    const { db, mom, son, lib } = await trusting()
    await call(db, 'leave', { token: son.token, code: lib.code })
    expect((await call(db, 'access', { token: mom.token })).body.people).toEqual([{ id: son.id, name: 'артур', libraries: [] }])
    const code = await codeFor(db, son.token, mom.id)
    await call(db, 'access/trust', { token: mom.token, helpers: [] })
    expect((await call(db, 'access/recover', { login: 'мама', code, password: 'новый12' })).status).toBe(401)
    expect((await call(db, 'access/code', { token: son.token, account: mom.id })).status).toBe(403)
  })

  it('код не даёт ни создатель библиотеки, ни кто-то ещё, кого не выбирали', async () => {
    const { db, mom, son, dima } = await family()
    expect((await call(db, 'access/code', { token: mom.token, account: son.id })).status).toBe(403)
    expect((await call(db, 'access/code', { token: dima.token, account: mom.id })).status).toBe(403)
    expect((await call(db, 'access/code', { token: dima.token, login: 'мама' })).status).toBe(403)
    expect((await call(db, 'access/code', { token: 'нет', account: mom.id })).status).toBe(401)
  })
})

describe('сброс', () => {
  it('код задаёт новый пароль один раз, старый пароль больше не подходит', async () => {
    const { db, mom, son } = await trusting()
    const code = await codeFor(db, son.token, mom.id)
    const typed = `${code.slice(0, 5)}-${code.slice(5)}`.toLowerCase()
    expect((await call(db, 'access/recover', { login: 'мама', code: typed, password: '123' })).status).toBe(400)
    const res = await call(db, 'access/recover', { login: ' Мама ', code: typed, password: 'новый12' }, T + 5)
    expect(res.body).toMatchObject({ id: mom.id, name: 'мама', login: 'мама' })
    expect((await call(db, 'profile/sync', { token: res.body.token })).status).toBe(200)
    expect((await call(db, 'access/recover', { login: 'мама', code, password: 'другой12' })).status).toBe(401)
    expect((await login(db, 'мама', 'secret1')).status).toBe(401)
    expect((await login(db, 'мама', 'новый12')).status).toBe(200)
  })

  it('код живёт час, новый отменяет прежний, к чужому профилю не подходит', async () => {
    const { db, mom, son } = await trusting()
    const first = await codeFor(db, son.token, mom.id)
    const second = await codeFor(db, son.token, mom.id)
    const tryCode = (l: string, code: string, now = T) => call(db, 'access/recover', { login: l, code, password: 'новый12' }, now)
    expect((await tryCode('мама', first)).status).toBe(401)
    expect((await tryCode('артур', second)).status).toBe(401)
    expect((await tryCode('мама', second, T + CODE_LIFE)).status).toBe(401)
    expect((await tryCode('мама', second, T + CODE_LIFE - 1)).status).toBe(200)
  })

  it('перебор останавливается, и ответ не выдаёт, есть ли такой логин', async () => {
    const { db } = await trusting()
    const guess = (l: string) => call(db, 'access/recover', { login: l, code: 'AAAAABBBBB', password: 'новый12' })
    expect((await guess('мама')).body).toEqual((await guess('никого')).body)
    for (let i = 2; i < MAX_FAILED_PER_HOUR; i++) await guess('мама')
    expect((await guess('мама')).status).toBe(429)
  })

  it('отметка видна каждому телефону отдельно, «Это не я» есть только у вошедших до сброса', async () => {
    const { db, mom, son } = await trusting()
    const thief = (await call(db, 'access/recover', { login: 'мама', code: await codeFor(db, son.token, mom.id), password: 'чужой12' }, T + 5)).body
    expect((await call(db, 'access', { token: thief.token })).body.reset).toEqual({ at: T + 5, by: 'артур', canDeny: false })
    await call(db, 'access/seen', { token: thief.token })
    expect((await call(db, 'access', { token: thief.token })).body.reset).toBeUndefined()
    expect((await call(db, 'access', { token: mom.token })).body.reset).toEqual({ at: T + 5, by: 'артур', canDeny: true })

    expect((await call(db, 'access/deny', { token: thief.token, password: 'мой12345' })).status).toBe(403)
    expect((await call(db, 'access/deny', { token: mom.token, password: 'мой12345' })).status).toBe(200)
    expect((await call(db, 'profile/sync', { token: thief.token })).status).toBe(401)
    expect((await login(db, 'мама', 'чужой12')).status).toBe(401)
    expect((await login(db, 'мама', 'мой12345')).status).toBe(200)
    // Тому, чьим кодом вошёл чужой, вход больше не доверен; отметка закрыта.
    const after = (await call(db, 'access', { token: mom.token })).body
    expect(after.trusted).toEqual([])
    expect(after.reset).toBeUndefined()
    expect((await call(db, 'access/deny', { token: mom.token, password: 'ещё12345' })).status).toBe(403)
  })
})

describe('хозяин приложения', () => {
  it('даёт код по логину только тем, у кого нет доверенного', async () => {
    const { db, mom, son, dima } = await trusting()
    await db.prepare('UPDATE accounts SET app_owner = 1 WHERE id = ?').bind(son.id).run()
    expect((await call(db, 'access', { token: son.token })).body.owner).toBe(true)
    expect((await call(db, 'access/code', { token: son.token, login: 'мама' })).status).toBe(409)
    expect((await call(db, 'access/code', { token: son.token, login: 'никого' })).status).toBe(404)
    expect((await call(db, 'access/code', { token: son.token, login: 'артур' })).status).toBe(400)
    const given = (await call(db, 'access/code', { token: son.token, login: 'Дима' })).body
    expect(given).toMatchObject({ name: 'дима', expiresAt: T + CODE_LIFE })
    // Доверенный появился раньше, чем код пригодился: код хозяина больше не действует.
    const lib = (await call(db, 'libraries', { token: mom.token, name: 'Клуб' })).body
    await call(db, 'join', { token: dima.token, code: lib.code })
    await call(db, 'access/trust', { token: dima.token, helpers: [mom.id] })
    expect((await call(db, 'access/recover', { login: 'дима', code: given.code, password: 'новый12' })).status).toBe(401)
  })
})

describe('смена пароля', () => {
  it('нужен старый пароль; другие телефоны выходят, этот остаётся', async () => {
    const { db, mom } = await family()
    const other = (await login(db, 'мама', 'secret1')).body
    expect((await call(db, 'access/password', { token: mom.token, old: 'мимо', password: 'новый12' })).status).toBe(403)
    expect((await call(db, 'access/password', { token: mom.token, old: 'secret1', password: '1' })).status).toBe(400)
    expect((await call(db, 'access/password', { token: mom.token, old: 'secret1', password: 'новый12' })).status).toBe(200)
    expect((await call(db, 'profile/sync', { token: mom.token })).status).toBe(200)
    expect((await call(db, 'profile/sync', { token: other.token })).status).toBe(401)
    expect((await login(db, 'мама', 'новый12')).status).toBe(200)
  })
})
