import 'fake-indexeddb/auto'
import { expect, it } from 'vitest'
import { NastolkiDB } from './db'
import { addGame, ensureLibrary, saveAutoCover, updateGame } from './library'

it('only replaces a matching automatic photo and never the manual edit that raced the lookup', async () => {
  const db = new NastolkiDB('automatic-cover-race')
  try {
    const mine = await ensureLibrary(db)
    const g = await addGame(db, mine.id, { title: 'Шакал' })
    const latest = async () => (await db.games.get(g.id))!
    const photo = { url: 'https://example.test/box.jpg', presentation: 'box-photo' } as const
    const flat = { url: 'https://example.test/front.jpg', presentation: 'flat' } as const
    expect(await saveAutoCover(db, await latest(), mine, photo)).toBe(true)
    const beforeRename = await latest()
    await updateGame(db, g.id, { title: 'Шакал. Остров сокровищ' })
    expect((await db.games.get(g.id))?.autoCover).toEqual(photo)
    expect(await saveAutoCover(db, beforeRename, mine, flat)).toBe(false)
    expect(await saveAutoCover(db, await latest(), { ...mine, accountId: 'other' }, flat)).toBe(false)
    expect(await saveAutoCover(db, await latest(), mine, flat)).toBe(true)
    expect((await db.games.get(g.id))?.autoCover).toEqual(flat)
    await updateGame(db, g.id, { coverUrl: undefined })
    expect(await saveAutoCover(db, await latest(), mine, photo)).toBe(true)
    await updateGame(db, g.id, { coverUrl: photo.url })
    expect((await db.games.get(g.id))?.autoCover).toBeUndefined()
    expect(await saveAutoCover(db, await latest(), mine, flat)).toBe(false)
    expect((await db.games.get(g.id))?.coverUrl).toBe(photo.url)
  } finally {
    await db.delete()
  }
})
