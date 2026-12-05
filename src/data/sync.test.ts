import 'fake-indexeddb/auto'
import { afterEach, describe, expect, it } from 'vitest'
import { handle } from '../server/api'
import { memoryDb } from '../server/testDb'
import { NastolkiDB } from './db'
import { addGame, addGames, deleteGame, ensureLibrary, listGames, updateGame } from './library'
import { type CloudApi, CloudError, joinLibrary, shareLibrary, syncOnce } from './sync'

/** Клиент, который ходит прямо в обработчик сервера поверх SQLite: настоящий протокол без сети. */
function localApi(server = memoryDb()): CloudApi {
  const post = async (path: string, body: unknown) => {
    const res = await handle(new Request(`https://x.test${path}`, { method: 'POST', body: JSON.stringify(body) }), server, '1.1.1.1')
    const data = await res.json()
    if (!res.ok) throw new CloudError(data.error, res.status)
    return data
  }
  return {
    createLibrary: (id, name) => post('/api/libraries', { id, name }),
    join: (code) => post('/api/join', { code }),
    sync: (code, since, changes) => post('/api/sync', { code, since, changes }),
  }
}

const phones: NastolkiDB[] = []
const phone = () => {
  const db = new NastolkiDB(`phone-${crypto.randomUUID()}`)
  phones.push(db)
  return db
}
afterEach(async () => {
  await Promise.all(phones.splice(0).map((p) => p.delete()))
})
const titles = async (db: NastolkiDB) => listGames(db, (await ensureLibrary(db)).id).then((gs) => gs.map((g) => g.title))
const tick = () => new Promise((r) => setTimeout(r, 2))

describe('cloud sync between two phones', () => {
  it('shares a library, joins by code and merges games from both phones', async () => {
    const api = localApi()
    const a = phone()
    const b = phone()
    const libA = await ensureLibrary(a)
    await addGames(a, libA.id, [{ title: 'Каркассон' }, { title: 'Азул' }])
    await addGame(b, (await ensureLibrary(b)).id, { title: 'Мафия' })

    const code = await shareLibrary(a, api)
    expect(code).toHaveLength(10)
    const libB = await joinLibrary(b, api, code.toLowerCase().replace(/(.{5})/, '$1-'))
    expect(libB.id).toBe(libA.id)
    expect(await titles(b)).toEqual(['Азул', 'Каркассон', 'Мафия'])

    await syncOnce(a, api)
    expect(await titles(a)).toEqual(['Азул', 'Каркассон', 'Мафия'])
    expect(await a.games.where('dirty').equals(1).count()).toBe(0)
  })

  it('carries edits and deletions, the later edit wins', async () => {
    const api = localApi()
    const a = phone()
    const b = phone()
    const lib = await ensureLibrary(a)
    const g = await addGame(a, lib.id, { title: 'Азул' })
    await joinLibrary(b, api, await shareLibrary(a, api))

    await updateGame(b, g.id, { note: 'нет одной плитки' })
    await tick()
    await updateGame(a, g.id, { note: 'плитку нашли' })
    await syncOnce(b, api)
    await syncOnce(a, api)
    await syncOnce(b, api)
    expect((await b.games.get(g.id))?.note).toBe('плитку нашли')

    await deleteGame(b, g.id)
    await syncOnce(b, api)
    await syncOnce(a, api)
    expect(await titles(a)).toEqual([])
  })

  it('sends big libraries in chunks', async () => {
    const api = localApi()
    const a = phone()
    const lib = await ensureLibrary(a)
    await addGames(a, lib.id, Array.from({ length: 650 }, (_, i) => ({ title: `Игра ${i}` })))
    const b = phone()
    await joinLibrary(b, api, await shareLibrary(a, api))
    expect(await b.games.count()).toBe(650)
  })

  it('keeps local changes when the cloud is unreachable', async () => {
    const a = phone()
    const lib = await ensureLibrary(a)
    const api = localApi()
    await shareLibrary(a, api)
    await addGame(a, lib.id, { title: 'Офлайн' })
    const down: CloudApi = { ...api, sync: () => Promise.reject(new CloudError('Нет связи с облаком', 0)) }
    await expect(syncOnce(a, down)).rejects.toThrow('Нет связи')
    expect(await a.games.where('dirty').equals(1).count()).toBe(1)
    await syncOnce(a, api)
    expect(await a.games.where('dirty').equals(1).count()).toBe(0)
  })

  it('reports a wrong code and leaves the phone as it was', async () => {
    const a = phone()
    const lib = await ensureLibrary(a)
    await addGame(a, lib.id, { title: 'Своя' })
    await expect(joinLibrary(a, localApi(), 'AAAAA-AAAAA')).rejects.toThrow('нет')
    expect((await ensureLibrary(a)).id).toBe(lib.id)
    expect(await titles(a)).toEqual(['Своя'])
  })
})
