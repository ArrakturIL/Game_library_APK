import 'fake-indexeddb/auto'
import { afterEach, describe, expect, it } from 'vitest'
import { handle } from '../server/api'
import { memoryDb } from '../server/testDb'
import { NastolkiDB } from './db'
import { addGame, addGames, deleteGame, ensureLibrary, listGames, updateGame } from './library'
import { type CloudApi, CloudError, claimOrphans, deleteCloudLibrary, disconnectLibrary, joinLibrary, rekeyLibrary, renameMe, shareLibrary, syncOnce } from './sync'
import { canRemove } from './types'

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
    rekey: (code, admin) => post('/api/rekey', { code, admin }),
    remove: (code, admin) => post('/api/delete', { code, admin }),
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

    const code = await shareLibrary(a, api, 'Я')
    expect(code).toHaveLength(10)
    const libB = await joinLibrary(b, api, code.toLowerCase().replace(/(.{5})/, '$1-'), 'Родители')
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
    await joinLibrary(b, api, await shareLibrary(a, api, 'Я'), 'Родители')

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
    await joinLibrary(b, api, await shareLibrary(a, api, 'Я'), 'Родители')
    expect(await b.games.count()).toBe(650)
  })

  it('keeps local changes when the cloud is unreachable', async () => {
    const a = phone()
    const lib = await ensureLibrary(a)
    const api = localApi()
    await shareLibrary(a, api, 'Я')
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
    await expect(joinLibrary(a, localApi(), 'AAAAA-AAAAA', 'Я')).rejects.toThrow('нет')
    expect((await ensureLibrary(a)).id).toBe(lib.id)
    expect(await titles(a)).toEqual(['Своя'])
  })

  it('marks whose copy each game is, keeps duplicates apart and lets only the owner remove', async () => {
    const api = localApi()
    const a = phone()
    const b = phone()
    await addGame(a, (await ensureLibrary(a)).id, { title: 'Азул' })
    await addGame(b, (await ensureLibrary(b)).id, { title: 'Азул' })
    const libB = await joinLibrary(b, api, await shareLibrary(a, api, 'Я'), 'Родители')
    await addGame(b, libB.id, { title: 'Мафия' })
    await syncOnce(b, api)
    await syncOnce(a, api)

    const libA = await ensureLibrary(a)
    const games = await listGames(a, libA.id)
    expect(games.map((g) => `${g.title}:${g.ownerName}`).sort()).toEqual(['Азул:Родители', 'Азул:Я', 'Мафия:Родители'])
    const theirs = games.find((g) => g.ownerName === 'Родители' && g.title === 'Азул')!
    const mine = games.find((g) => g.ownerName === 'Я')!
    expect(canRemove(mine, libA)).toBe(true)
    expect(canRemove(theirs, libA)).toBe(false)

    await deleteGame(a, mine.id)
    await syncOnce(a, api)
    await syncOnce(b, api)
    expect(await titles(b)).toEqual(['Азул', 'Мафия'])

    await renameMe(b, 'Мама и папа')
    await syncOnce(b, api)
    await syncOnce(a, api)
    expect((await listGames(a, libA.id)).map((g) => g.ownerName)).toEqual(['Мама и папа', 'Мама и папа'])
  })

  it('needs a name before going to the cloud', async () => {
    const a = phone()
    await ensureLibrary(a)
    await expect(shareLibrary(a, localApi(), '  ')).rejects.toThrow('подписать')
  })

  it('leaving with «only mine» removes other people\'s copies from this phone only', async () => {
    const api = localApi()
    const a = phone()
    const b = phone()
    await addGame(a, (await ensureLibrary(a)).id, { title: 'Азул' })
    const code = await shareLibrary(a, api, 'Я')
    await addGame(b, (await ensureLibrary(b)).id, { title: 'Свой у B' })
    await joinLibrary(b, api, code, 'Гость')
    await syncOnce(a, api)
    expect(await titles(b)).toEqual(['Азул', 'Свой у B'])

    const lib = await disconnectLibrary(b, 'mine')
    expect(lib.code).toBeUndefined()
    expect(await titles(b)).toEqual(['Свой у B'])
    // У хозяина и в облаке всё на месте
    await syncOnce(a, api)
    expect(await titles(a)).toEqual(['Азул', 'Свой у B'])
  })

  it('«keep all» makes the kept copies this phone\'s own; switching libraries leaves other people\'s copies behind', async () => {
    const api = localApi()
    const a = phone()
    const b = phone()
    const c = phone()
    await addGame(a, (await ensureLibrary(a)).id, { title: 'Азул' })
    const code = await shareLibrary(a, api, 'Я')
    await joinLibrary(b, api, code, 'Гость')
    const kept = await disconnectLibrary(b, 'all')
    const [g] = await listGames(b, kept.id)
    expect(g.title).toBe('Азул')
    expect(canRemove(g, kept)).toBe(true)

    // C состоит в A, потом переходит в другую библиотеку D: «Азул» хозяина A с собой не берёт.
    await addGame(c, (await ensureLibrary(c)).id, { title: 'Своя у C' })
    await joinLibrary(c, api, code, 'Брат')
    expect(await titles(c)).toEqual(['Азул', 'Своя у C'])
    const d = phone()
    await addGame(d, (await ensureLibrary(d)).id, { title: 'Игра D' })
    const codeD = await shareLibrary(d, api, 'Друг')
    await joinLibrary(c, api, codeD, 'Брат')
    expect(await titles(c)).toEqual(['Игра D', 'Своя у C'])
    await syncOnce(d, api)
    expect(await titles(d)).toEqual(['Игра D', 'Своя у C'])
  })

  it('disconnects one phone, changes the code and deletes the library for everyone', async () => {
    const api = localApi()
    const a = phone()
    const b = phone()
    const c = phone()
    await addGame(a, (await ensureLibrary(a)).id, { title: 'Азул' })
    const code = await shareLibrary(a, api, 'Я')
    await joinLibrary(b, api, code, 'Родители')
    await joinLibrary(c, api, code, 'Брат')

    // C отключается: игры остаются, обмена больше нет, остальные не заметили.
    const libC = await disconnectLibrary(c)
    expect(libC.code).toBeUndefined()
    expect(await titles(c)).toEqual(['Азул'])
    await addGame(c, libC.id, { title: 'Только у брата' })
    await syncOnce(c, api)
    await syncOnce(a, api)
    expect(await titles(a)).toEqual(['Азул'])

    // B не может сменить код, A может; B видит, что код больше не действует.
    await expect(rekeyLibrary(b, api)).rejects.toThrow('только телефон')
    const code2 = await rekeyLibrary(a, api)
    expect(code2).not.toBe(code)
    await expect(syncOnce(b, api)).rejects.toThrow('больше не действует')
    expect((await ensureLibrary(b)).gone).toBe(true)
    await syncOnce(b, api) // дальше молчит, не тратит попытки
    await joinLibrary(b, api, code2, 'Родители')
    expect((await ensureLibrary(b)).gone).toBeFalsy()

    // A удаляет из облака: у A игры остались, у B код не действует.
    await deleteCloudLibrary(a, api)
    expect((await ensureLibrary(a)).code).toBeUndefined()
    expect(await titles(a)).toEqual(['Азул'])
    await expect(syncOnce(b, api)).rejects.toThrow('больше не действует')
    expect(await titles(b)).toEqual(['Азул'])
  })

  it('renaming claims games that went to the cloud before names existed', async () => {
    const api = localApi()
    const a = phone()
    const lib = await ensureLibrary(a)
    await shareLibrary(a, api, 'Я')
    await a.games.add({ id: 'old', libraryId: lib.id, title: 'Старая', categories: [], barcodes: [], source: 'manual', createdAt: 1, updatedAt: 1 })
    await renameMe(a, 'Мастер')
    expect((await a.games.get('old'))?.ownerName).toBe('Мастер')
  })

  it('signs games that were left without an owner', async () => {
    const api = localApi()
    const a = phone()
    const lib = await ensureLibrary(a)
    await shareLibrary(a, api, 'Мастер')
    await a.games.add({ id: 'x', libraryId: lib.id, title: 'Без хозяина', categories: [], barcodes: [], source: 'manual', createdAt: 1, updatedAt: 1 })
    expect(await claimOrphans(a)).toBe(1)
    expect((await a.games.get('x'))?.ownerName).toBe('Мастер')
    expect(await claimOrphans(a)).toBe(0)
  })
})
