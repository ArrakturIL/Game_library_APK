import 'fake-indexeddb/auto'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { NastolkiDB } from './db'
import { addGame, addGames, deleteGame, ensureLibrary, listGames, updateGame } from './library'
import { complexityLevel } from './types'

let db: NastolkiDB

beforeEach(() => {
  db = new NastolkiDB(`test-${crypto.randomUUID()}`)
})
afterEach(async () => {
  await db.delete()
})

describe('library', () => {
  it('creates one library per device and reuses it', async () => {
    const a = await ensureLibrary(db)
    const b = await ensureLibrary(db)
    expect(b.id).toBe(a.id)
    expect(await db.libraries.count()).toBe(1)
  })

  it('adds games with defaults and lists them alphabetically in Russian order', async () => {
    const lib = await ensureLibrary(db)
    await addGame(db, lib.id, { title: '  Эволюция ' })
    await addGame(db, lib.id, { title: 'Каркассон', minPlayers: 2, maxPlayers: 5 })
    await addGame(db, lib.id, { title: 'Ёлки-палки' })
    const games = await listGames(db, lib.id)
    expect(games.map((g) => g.title)).toEqual(['Ёлки-палки', 'Каркассон', 'Эволюция'])
    expect(games[1]).toMatchObject({ categories: [], barcodes: [], source: 'manual' })
  })

  it('sorts numbers inside titles naturally: 2 before 10', async () => {
    const lib = await ensureLibrary(db)
    for (const t of ['Игра 10', 'Игра 2', 'игра 1']) await addGame(db, lib.id, { title: t })
    expect((await listGames(db, lib.id)).map((g) => g.title)).toEqual(['игра 1', 'Игра 2', 'Игра 10'])
  })

  it('rejects a game without a title', async () => {
    const lib = await ensureLibrary(db)
    await expect(addGame(db, lib.id, { title: '   ' })).rejects.toThrow()
  })

  it('soft-deletes so the deletion can sync later', async () => {
    const lib = await ensureLibrary(db)
    const g = await addGame(db, lib.id, { title: 'Манчкин' })
    await deleteGame(db, g.id)
    expect(await listGames(db, lib.id)).toEqual([])
    expect((await db.games.get(g.id))?.deletedAt).toBeTypeOf('number')
  })

  it('bumps updatedAt on edit', async () => {
    const lib = await ensureLibrary(db)
    const g = await addGame(db, lib.id, { title: 'Codenames' })
    await new Promise((r) => setTimeout(r, 5))
    await updateGame(db, g.id, { played: true })
    const after = await db.games.get(g.id)
    expect(after?.played).toBe(true)
    expect(after!.updatedAt).toBeGreaterThan(g.updatedAt)
  })

  it('finds games by barcode via the index', async () => {
    const lib = await ensureLibrary(db)
    await addGame(db, lib.id, { title: 'Азул', barcodes: ['4607029030145'] })
    const found = await db.games.where('barcodes').equals('4607029030145').first()
    expect(found?.title).toBe('Азул')
  })
})

describe('addGames', () => {
  it('adds many games at once and skips empty titles', async () => {
    const lib = await ensureLibrary(db)
    const n = await addGames(db, lib.id, [{ title: 'Азул', source: 'ai-import' }, { title: ' ' }, { title: 'Брасс' }])
    expect(n).toBe(2)
    const games = await listGames(db, lib.id)
    expect(games.map((g) => [g.title, g.source])).toEqual([['Азул', 'ai-import'], ['Брасс', 'manual']])
  })
})

describe('complexityLevel', () => {
  it('maps BGG weight to three levels', () => {
    expect(complexityLevel(undefined)).toBeUndefined()
    expect(complexityLevel(1.2)).toBe('easy')
    expect(complexityLevel(2.5)).toBe('medium')
    expect(complexityLevel(3.9)).toBe('hard')
  })
})
