import { describe, expect, it } from 'vitest'
import { CODE_ALPHABET, CODE_LENGTH, MAX_FAILED_PER_HOUR, PULL_LIMIT, findCode, formatCode, handle, joinLink, makeCode, normalizeCode } from './api'
import { memoryDb } from './testDb'

const call = async (db: ReturnType<typeof memoryDb>, path: string, body: unknown, ip = '1.1.1.1', now = 1_000_000) => {
  const res = await handle(new Request(`https://x.test${path}`, { method: 'POST', body: JSON.stringify(body) }), db, ip, now)
  return { status: res.status, body: (await res.json()) as Record<string, any> }
}
const game = (id: string, title: string, updatedAt: number, extra: object = {}) => ({ id, title, updatedAt, categories: [], barcodes: [], source: 'manual', createdAt: 1, ...extra })

describe('library codes', () => {
  it('makes 10-letter codes from the unambiguous alphabet', () => {
    for (let i = 0; i < 50; i++) {
      const c = makeCode()
      expect(c).toHaveLength(CODE_LENGTH)
      expect([...c].every((ch) => CODE_ALPHABET.includes(ch))).toBe(true)
    }
  })
  it('accepts codes typed in any case and with separators', () => {
    expect(normalizeCode(' abcde-fghjk ')).toBe('ABCDEFGHJK')
    expect(formatCode('ABCDEFGHJK')).toBe('ABCDE-FGHJK')
  })
  it('finds the code in whatever was pasted', () => {
    const msg = `Код нашей библиотеки в «Настолках»: FJNWS-XZPEF\n${joinLink('https://nastolki-6kv.pages.dev', 'FJNWSXZPEF')}`
    expect(findCode(msg)).toBe('FJNWSXZPEF')
    expect(findCode('Код: fjnws xzpef')).toBe('FJNWSXZPEF')
    expect(findCode('FJNWSXZPEF')).toBe('FJNWSXZPEF')
    expect(findCode('https://nastolki-6kv.pages.dev/#join=FJNWS-XZPEF')).toBe('FJNWSXZPEF')
    expect(findCode('https://nastolki-6kv.pages.dev')).toBeUndefined()
    expect(findCode('привет')).toBeUndefined()
  })
})

let n = 0
const profile = async (db: ReturnType<typeof memoryDb>, name: string) =>
  (await call(db, '/api/register', { login: `user${++n}`, password: 'secret1', name }, `9.9.9.${n}`)).body as { id: string; token: string }

describe('api', () => {
  it('registers with login and password, logs in from another phone, renames, logs out', async () => {
    const db = memoryDb()
    const reg = await call(db, '/api/register', { login: '  Master ', password: 'secret1', name: 'Мастер' })
    expect(reg.status).toBe(201)
    expect(reg.body).toMatchObject({ login: 'master', name: 'Мастер' })
    expect((await call(db, '/api/register', { login: 'MASTER', password: 'другой1' })).status).toBe(409)
    expect((await call(db, '/api/register', { login: 'ab', password: 'secret1' })).status).toBe(400)
    expect((await call(db, '/api/register', { login: 'abc', password: '123' })).status).toBe(400)

    expect((await call(db, '/api/login', { login: 'master', password: 'неверно' })).status).toBe(401)
    const other = await call(db, '/api/login', { login: 'Master', password: 'secret1' })
    expect(other.body).toMatchObject({ id: reg.body.id, name: 'Мастер' })
    expect(other.body.token).not.toBe(reg.body.token)

    expect((await call(db, '/api/profile', { name: 'Мастер К.', token: other.body.token })).body).toEqual({ id: reg.body.id, name: 'Мастер К.' })
    await call(db, '/api/logout', { token: other.body.token })
    expect((await call(db, '/api/profile/sync', { token: other.body.token })).status).toBe(401)
    expect((await call(db, '/api/profile/sync', { token: reg.body.token })).status).toBe(200)
  })

  it('discovers only the signed-in account’s shared libraries on a clean device', async () => {
    const db = memoryDb()
    const owner = await profile(db, 'Хозяин')
    const other = await profile(db, 'Посторонний')
    const registered = await call(db, '/api/register', { login: 'fresh-device', password: 'secret1', name: 'Семьянин' })
    const library = (await call(db, '/api/libraries', { token: owner.token, name: 'Семья' })).body
    expect((await call(db, '/api/join', { token: registered.body.token, code: library.code })).status).toBe(200)
    const login = await call(db, '/api/login', { login: 'fresh-device', password: 'secret1' })
    const args = { since: 0, changes: [], circles: [], discoverLibraries: true }
    const found = await call(db, '/api/sync', { ...args, token: login.body.token })
    expect(found.body.memberships).toEqual([{ id: library.id, name: 'Семья', code: library.code }])
    expect(found.body.circles).toEqual([])
    expect((await call(db, '/api/sync', { ...args, token: other.token, accountId: registered.body.id })).body.memberships).toEqual([])
    expect((await call(db, '/api/sync', { ...args, token: 'bad' })).status).toBe(401)
    expect((await call(db, '/api/sync', { token: login.body.token, circles: [] })).body.memberships).toBeUndefined()
    await call(db, '/api/leave', { token: login.body.token, code: library.code })
    expect((await call(db, '/api/sync', { ...args, token: login.body.token })).body.memberships).toEqual([])
  })

  it('limits failed logins per IP', async () => {
    const db = memoryDb()
    await call(db, '/api/register', { login: 'master', password: 'secret1' })
    for (let i = 0; i < MAX_FAILED_PER_HOUR; i++) expect((await call(db, '/api/login', { login: 'master', password: 'x' })).status).toBe(401)
    expect((await call(db, '/api/login', { login: 'master', password: 'secret1' })).status).toBe(429)
  })

  it('keeps a profile\'s games: last edit wins, deletions travel, pull is paged', async () => {
    const db = memoryDb()
    const { token } = await profile(db, 'Аня')
    const first = await call(db, '/api/profile/sync', { token, since: 0, changes: [game('g1', 'Каркассон', 10), game('g2', 'Азул', 10)] })
    expect(first.body.games.map((g: any) => g.title)).toEqual(['Каркассон', 'Азул'])
    await call(db, '/api/profile/sync', { token, since: first.body.seq, changes: [game('g1', 'Старое', 5), game('g2', 'Азул', 20, { deletedAt: 20 })] })
    const after = await call(db, '/api/profile/sync', { token, since: first.body.seq })
    expect(after.body.games).toEqual([game('g2', 'Азул', 20, { deletedAt: 20 })])

    for (let k = 0; k < 3; k++) {
      const batch = Array.from({ length: 200 }, (_, i) => game(`b${k}-${i}`, `Игра ${k}-${i}`, 10))
      expect((await call(db, '/api/profile/sync', { token, since: 0, changes: batch })).status).toBe(200)
    }
    const p1 = await call(db, '/api/profile/sync', { token, since: 0 })
    expect(p1.body.games).toHaveLength(PULL_LIMIT)
    expect(p1.body.more).toBe(true)
    expect((await call(db, '/api/profile/sync', { token, since: p1.body.seq })).body.more).toBe(false)
  })

  it('a shared library shows the games of its members; leaving takes them away', async () => {
    const db = memoryDb()
    const anya = await profile(db, 'Аня')
    const mom = await profile(db, 'Мама')
    const stranger = await profile(db, 'Чужой')
    await call(db, '/api/profile/sync', { token: anya.token, changes: [game('a1', 'Азул', 10)] })
    await call(db, '/api/profile/sync', { token: mom.token, changes: [game('m1', 'Каркассон', 10)] })
    await call(db, '/api/profile/sync', { token: stranger.token, changes: [game('s1', 'Секрет', 10)] })

    const lib = (await call(db, '/api/libraries', { token: anya.token, name: 'Семья' })).body
    expect(lib.code).toHaveLength(10)
    expect((await call(db, '/api/circle', { token: mom.token, code: lib.code })).status).toBe(403)
    expect((await call(db, '/api/join', { token: mom.token, code: formatCode(lib.code).toLowerCase() })).body).toEqual({ id: lib.id, name: 'Семья' })

    const view = await call(db, '/api/circle', { token: anya.token, code: lib.code, cursors: {} })
    expect(view.body.members.map((m: any) => m.name).sort()).toEqual(['Аня', 'Мама'])
    // Свои игры Аня получает в «Моих играх» — в полки общей библиотеки они второй раз не приходят.
    expect(view.body.games.map((g: any) => `${g.owner === mom.id ? 'Мама' : 'Аня'}:${g.game.title}`).sort()).toEqual(['Мама:Каркассон'])

    // Дальше приходят только новые правки, по курсору каждого участника.
    await call(db, '/api/profile/sync', { token: mom.token, changes: [game('m2', 'Брасс', 11)] })
    const next = await call(db, '/api/circle', { token: anya.token, code: lib.code, cursors: view.body.cursors })
    expect(next.body.games.map((g: any) => g.game.title)).toEqual(['Брасс'])

    // Мама вышла: её больше нет среди участников, и чужие полки ей не видны.
    await call(db, '/api/leave', { token: mom.token, code: lib.code })
    expect((await call(db, '/api/circle', { token: anya.token, code: lib.code })).body.members.map((m: any) => m.name)).toEqual(['Аня'])
    expect((await call(db, '/api/circle', { token: mom.token, code: lib.code })).status).toBe(403)
  })

  it('limits wrong codes per IP per hour', async () => {
    const db = memoryDb()
    const { token } = await profile(db, 'Аня')
    for (let i = 0; i < MAX_FAILED_PER_HOUR; i++) expect((await call(db, '/api/join', { token, code: 'AAAAAAAAAA' })).status).toBe(404)
    expect((await call(db, '/api/join', { token, code: 'AAAAAAAAAA' })).status).toBe(429)
    expect((await call(db, '/api/join', { token, code: 'AAAAAAAAAA' }, '2.2.2.2')).status).toBe(404)
  })

  it('rejects bad input', async () => {
    const db = memoryDb()
    const { token } = await profile(db, 'Аня')
    expect((await call(db, '/api/profile/sync', { token, changes: [{ title: 'без id' }] })).status).toBe(400)
    expect((await call(db, '/api/profile/sync', { token, changes: Array(201).fill(game('x', 'x', 1)) })).status).toBe(400)
    expect((await call(db, '/api/nope', {})).status).toBe(404)
  })

  it('lets only the creator change the code or delete the library', async () => {
    const db = memoryDb()
    const { token } = await profile(db, 'Аня')
    const { code, admin } = (await call(db, '/api/libraries', { token, name: 'Семья' })).body
    expect((await call(db, '/api/rekey', { code, admin: 'чужой' })).status).toBe(403)
    expect((await call(db, '/api/delete', { code })).status).toBe(403)
    const { code: code2 } = (await call(db, '/api/rekey', { code, admin })).body
    expect(code2).not.toBe(code)
    expect((await call(db, '/api/circle', { token, code })).status).toBe(404)
    expect((await call(db, '/api/circle', { token, code: code2 })).status).toBe(200)
    expect((await call(db, '/api/delete', { code: code2, admin })).status).toBe(200)
    expect((await call(db, '/api/join', { token, code: code2 })).status).toBe(404)
  })

  it('/api/sync: own games and every shared library in one request; a wrong code fails only its own part', async () => {
    const db = memoryDb()
    const anya = await profile(db, 'Аня')
    const mom = await profile(db, 'Мама')
    await call(db, '/api/profile/sync', { token: mom.token, changes: [game('m1', 'Каркассон', 10)] })
    const lib = (await call(db, '/api/libraries', { token: anya.token, name: 'Семья' })).body
    await call(db, '/api/join', { token: mom.token, code: lib.code })

    const res = await call(db, '/api/sync', {
      token: anya.token,
      since: 0,
      changes: [game('a1', 'Азул', 10)],
      circles: [{ code: lib.code, cursors: {} }, { code: 'ZZZZZZZZZZ', cursors: {} }],
    })
    expect(res.status).toBe(200)
    expect(res.body.games.map((g: any) => g.title)).toEqual(['Азул'])
    expect(res.body.circles[0].games.map((g: any) => g.game.title)).toEqual(['Каркассон'])
    expect(res.body.circles[1]).toMatchObject({ code: 'ZZZZZZZZZZ', status: 404 })

    // Ничего не поменялось — приходит пусто, курсоры те же.
    const idle = await call(db, '/api/sync', { token: anya.token, since: res.body.seq, circles: [{ code: lib.code, cursors: res.body.circles[0].cursors }] })
    expect(idle.body.games).toEqual([])
    expect(idle.body.circles[0].games).toEqual([])
    expect(idle.body.circles[0].cursors).toEqual(res.body.circles[0].cursors)
  })

  it('pages by size: heavy cover photos do not blow up one response', async () => {
    const db = memoryDb()
    const { token } = await profile(db, 'Аня')
    const photo = 'data:image/jpeg;base64,' + 'A'.repeat(70_000)
    for (let k = 0; k < 3; k++) {
      const batch = Array.from({ length: 20 }, (_, i) => game(`p${k}-${i}`, `Фото ${k}-${i}`, 10, { coverUrl: photo }))
      expect((await call(db, '/api/profile/sync', { token, changes: batch })).status).toBe(200)
    }
    const p1 = await call(db, '/api/sync', { token, since: 0 })
    expect(p1.body.games.length).toBeLessThan(60)
    expect(JSON.stringify(p1.body).length).toBeLessThan(3_200_000)
    expect(p1.body.more).toBe(true)
    const p2 = await call(db, '/api/sync', { token, since: p1.body.seq })
    expect(p1.body.games.length + p2.body.games.length).toBe(60)
    expect(p2.body.more).toBe(false)
  })
})


describe('cloud journal', () => {
  const player = (id: string, updatedAt = 10) => ({ id, name: 'Игрок', color: '#aabbcc', createdAt: 1, updatedAt })
  const play = (id: string, updatedAt = 10, extra: object = {}) => ({
    id, gameTitle: 'Азул', at: 1, seats: [{ name: 'Игрок', color: '#aabbcc', score: 10, win: true }],
    createdAt: 1, updatedAt, ...extra,
  })
  it('syncs changes and tombstones across devices, ignores stale writes and leaves legacy responses unchanged', async () => {
    const db = memoryDb()
    const { token } = await profile(db, 'Аня')
    const first = await call(db, '/api/sync', { token, journal: { players: [player('p')], plays: [play('a'), play('b')] } })
    expect(first.status).toBe(200)
    expect(first.body.journal.plays).toEqual([play('a'), play('b')])
    expect(first.body.journal.players).toEqual([player('p')])
    const next = await call(db, '/api/sync', { token, journal: { cursors: first.body.journal.cursors,
      plays: [play('a', 5), play('b', 20, { deletedAt: 20 })] } })
    expect(next.body.journal.plays).toEqual([play('b', 20, { deletedAt: 20 })])
    expect(next.body.journal.players).toEqual([])
    const old = await call(db, '/api/sync', { token })
    expect(old.status).toBe(200)
    expect(old.body).not.toHaveProperty('journal')
    expect(old.body.games).toEqual([])
  })
  it('scopes writes to the authenticated profile and shared reads to current members', async () => {
    const db = memoryDb()
    const a = await profile(db, 'Аня')
    const b = await profile(db, 'Борис')
    const c = await profile(db, 'Чужой')
    await call(db, '/api/sync', { token: a.token, journal: { plays: [play('same')] } })
    await call(db, '/api/sync', { token: b.token, journal: { plays: [play('same', 99, { owner: a.id, gameTitle: 'Брасс' })] } })
    const { code } = (await call(db, '/api/libraries', { token: a.token })).body
    const before = await call(db, '/api/sync', { token: b.token, circles: [{ code }], journal: {} })
    expect(before.body.circles[0].status).toBe(403)
    await call(db, '/api/join', { token: b.token, code })
    const shared = await call(db, '/api/sync', { token: b.token, circles: [{ code }], journal: {} })
    expect(shared.body.journal.plays[0].gameTitle).toBe('Брасс')
    expect(shared.body.circles[0].journal[a.id].plays).toEqual([play('same')])
    expect(shared.body.circles[0].journal[c.id]).toBeUndefined()
    await call(db, '/api/leave', { token: b.token, code })
    const after = await call(db, '/api/sync', { token: b.token, circles: [{ code }], journal: {} })
    expect(after.body.circles[0].status).toBe(403)
    expect(after.body.circles[0]).not.toHaveProperty('journal')
  })
  it('rejects malformed journal before writing any games or players', async () => {
    const db = memoryDb()
    const { token } = await profile(db, 'Аня')
    const bad = await call(db, '/api/sync', { token, changes: [game('g', 'Азул', 10)],
      journal: { players: [player('p')], plays: [{ id: 'bad' }] } })
    expect(bad.status).toBe(400)
    const next = await call(db, '/api/sync', { token, journal: {} })
    expect(next.body.games).toEqual([])
    expect(next.body.journal.players).toEqual([])
  })
  it('pages journal independently from games without losing records', async () => {
    const db = memoryDb()
    const { token } = await profile(db, 'Аня')
    const rows = Array.from({ length: 200 }, (_, i) => play('p' + i))
    await call(db, '/api/sync', { token, journal: { plays: rows } })
    await call(db, '/api/sync', { token, journal: { plays: [play('last')] } })
    const first = await call(db, '/api/sync', { token, journal: {} })
    expect(first.body.journal.more).toBe(true)
    expect(first.body.journal.plays).toHaveLength(200)
    const second = await call(db, '/api/sync', { token, journal: { cursors: first.body.journal.cursors } })
    expect(second.body.journal.plays).toEqual([play('last')])
    expect(second.body.journal.more).toBe(false)
  })
})
