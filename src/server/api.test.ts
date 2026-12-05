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

describe('api', () => {
  it('creates a library once and lets another phone join by code', async () => {
    const db = memoryDb()
    const created = await call(db, '/api/libraries', { id: 'lib-1', name: 'Полка' })
    expect(created.status).toBe(201)
    expect((await call(db, '/api/libraries', { id: 'lib-1' })).status).toBe(409)
    const joined = await call(db, '/api/join', { code: formatCode(created.body.code).toLowerCase() })
    expect(joined.body).toEqual({ id: 'lib-1', name: 'Полка' })
  })

  it('limits wrong codes per IP per hour', async () => {
    const db = memoryDb()
    for (let i = 0; i < MAX_FAILED_PER_HOUR; i++) expect((await call(db, '/api/join', { code: 'AAAAAAAAAA' })).status).toBe(404)
    expect((await call(db, '/api/join', { code: 'AAAAAAAAAA' })).status).toBe(429)
    expect((await call(db, '/api/join', { code: 'AAAAAAAAAA' }, '2.2.2.2')).status).toBe(404)
    expect((await call(db, '/api/join', { code: 'AAAAAAAAAA' }, '1.1.1.1', 1_000_000 + 3_600_000)).status).toBe(404)
  })

  it('syncs changes: last edit wins, deletions travel, pull is paged by seq', async () => {
    const db = memoryDb()
    const { code } = (await call(db, '/api/libraries', { id: 'lib-1' })).body
    const first = await call(db, '/api/sync', { code, since: 0, changes: [game('g1', 'Каркассон', 10), game('g2', 'Азул', 10)] })
    expect(first.body.games.map((g: any) => g.title)).toEqual(['Каркассон', 'Азул'])
    const since = first.body.seq

    // Старая правка не перетирает новую, новая проходит.
    await call(db, '/api/sync', { code, since, changes: [game('g1', 'Старое', 5), game('g2', 'Азул', 20, { deletedAt: 20 })] })
    const after = await call(db, '/api/sync', { code, since })
    expect(after.body.games).toEqual([game('g2', 'Азул', 20, { deletedAt: 20 })])
    expect((await call(db, '/api/sync', { code, since: after.body.seq })).body.games).toEqual([])
  })

  it('never lets one library overwrite a game of another', async () => {
    const db = memoryDb()
    const a = (await call(db, '/api/libraries', { id: 'A' })).body.code
    const b = (await call(db, '/api/libraries', { id: 'B' })).body.code
    await call(db, '/api/sync', { code: a, since: 0, changes: [game('g1', 'Моя', 10)] })
    await call(db, '/api/sync', { code: b, since: 0, changes: [game('g1', 'Чужая', 99)] })
    const pulled = await call(db, '/api/sync', { code: a, since: 0 })
    expect(pulled.body.games.map((g: any) => g.title)).toEqual(['Моя'])
    expect((await call(db, '/api/sync', { code: b, since: 0 })).body.games).toEqual([])
  })

  it('pages big pulls', async () => {
    const db = memoryDb()
    const { code } = (await call(db, '/api/libraries', { id: 'L' })).body
    for (let k = 0; k < 3; k++) {
      const batch = Array.from({ length: 200 }, (_, i) => game(`g${k}-${i}`, `Игра ${k}-${i}`, 10))
      expect((await call(db, '/api/sync', { code, since: 0, changes: batch })).status).toBe(200)
    }
    const p1 = await call(db, '/api/sync', { code, since: 0 })
    expect(p1.body.games).toHaveLength(PULL_LIMIT)
    expect(p1.body.more).toBe(true)
    const p2 = await call(db, '/api/sync', { code, since: p1.body.seq })
    expect(p2.body.games).toHaveLength(600 - PULL_LIMIT)
    expect(p2.body.more).toBe(false)
  })

  it('rejects bad input', async () => {
    const db = memoryDb()
    const { code } = (await call(db, '/api/libraries', { id: 'L' })).body
    expect((await call(db, '/api/sync', { code, changes: [{ title: 'без id' }] })).status).toBe(400)
    expect((await call(db, '/api/sync', { code, changes: Array(201).fill(game('x', 'x', 1)) })).status).toBe(400)
    expect((await call(db, '/api/nope', {})).status).toBe(404)
  })

  it('lets only the creator change the code or delete the library', async () => {
    const db = memoryDb()
    const { code, admin } = (await call(db, '/api/libraries', { id: 'L' })).body
    await call(db, '/api/sync', { code, since: 0, changes: [game('g1', 'Азул', 1)] })
    expect((await call(db, '/api/rekey', { code, admin: 'чужой' })).status).toBe(403)
    expect((await call(db, '/api/delete', { code })).status).toBe(403)

    const { code: code2 } = (await call(db, '/api/rekey', { code, admin })).body
    expect(code2).not.toBe(code)
    expect((await call(db, '/api/sync', { code, since: 0 })).status).toBe(404)
    expect((await call(db, '/api/sync', { code: code2, since: 0 })).body.games).toHaveLength(1)

    expect((await call(db, '/api/delete', { code: code2, admin })).status).toBe(200)
    expect((await call(db, '/api/join', { code: code2 })).status).toBe(404)
    // id освободился: телефон может выложить библиотеку снова
    expect((await call(db, '/api/libraries', { id: 'L' })).status).toBe(201)
  })
})
