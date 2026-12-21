import { canApplyCover } from './covers'
import type { NastolkiDB } from './db'
import type { Game, Library, NewGame } from './types'

const now = () => Date.now()
const uuid = () => crypto.randomUUID()

/**
 * «Мои игры» этого телефона (строка без кода). Создаётся при первом запуске.
 * Телефон со старой схемой (его библиотека сама была общей, с кодом) переводится на новую:
 * код становится отдельной общей библиотекой, свои игры остаются в «Моих играх»,
 * чужие копии убираются — они вернутся из общей библиотеки от своих хозяев.
 */
export async function ensureLibrary(db: NastolkiDB): Promise<Library> {
  return db.transaction('rw', db.libraries, db.games, async () => {
    const rows = await db.libraries.toArray()
    let mine = rows.find((r) => !r.code)
    const legacy = rows.find((r) => r.code && r.deviceId)
    const t = now()
    if (legacy) {
      const deviceId = legacy.deviceId!
      if (!mine) {
        mine = { id: uuid(), name: 'Моя библиотека', deviceId, me: legacy.me, createdAt: legacy.createdAt, updatedAt: t }
        await db.libraries.add(mine)
      }
      const games = await db.games.where('libraryId').equals(legacy.id).toArray()
      for (const g of games) {
        if (!g.ownerId || g.ownerId === deviceId) await db.games.update(g.id, { libraryId: mine.id, dirty: 1 })
        else await db.games.delete(g.id)
      }
      await db.libraries.put({
        id: legacy.id,
        name: legacy.name === 'Моя библиотека' ? 'Общая библиотека' : legacy.name,
        code: legacy.code,
        admin: legacy.admin,
        gone: legacy.gone,
        members: [],
        cursors: {},
        joined: false,
        createdAt: legacy.createdAt,
        updatedAt: t,
      })
    }
    if (mine) {
      if (mine.deviceId) return mine
      const deviceId = uuid()
      await db.libraries.update(mine.id, { deviceId })
      return { ...mine, deviceId }
    }
    const lib: Library = { id: uuid(), name: 'Моя библиотека', deviceId: uuid(), createdAt: t, updatedAt: t }
    await db.libraries.add(lib)
    return lib
  })
}

/** Подпись новой игры: профиль, если вошли. */
async function ownerOf(db: NastolkiDB, libraryId: string): Promise<Pick<Game, 'ownerId' | 'ownerName'>> {
  const lib = await db.libraries.get(libraryId)
  return lib?.accountId ? { ownerId: lib.accountId, ownerName: lib.me } : {}
}

export async function addGame(db: NastolkiDB, libraryId: string, input: NewGame): Promise<Game> {
  const owner = await ownerOf(db, libraryId)
  const title = input.title.trim()
  if (!title) throw new Error('У игры должно быть название')
  const t = now()
  const game: Game = {
    ...input,
    ...owner,
    title,
    id: uuid(),
    libraryId,
    categories: input.categories ?? [],
    barcodes: input.barcodes ?? [],
    source: input.source ?? 'manual',
    createdAt: t,
    updatedAt: t,
    dirty: 1,
  }
  await db.games.add(game)
  return game
}

/** Массовое добавление (импорт): одной транзакцией. */
export async function addGames(db: NastolkiDB, libraryId: string, inputs: NewGame[]): Promise<number> {
  const owner = await ownerOf(db, libraryId)
  const t = now()
  const games: Game[] = inputs
    .filter((i) => i.title.trim())
    .map((input) => ({
      ...input,
      ...owner,
      title: input.title.trim(),
      id: uuid(),
      libraryId,
      categories: input.categories ?? [],
      barcodes: input.barcodes ?? [],
      source: input.source ?? 'manual',
      createdAt: t,
      updatedAt: t,
      dirty: 1 as const,
    }))
  await db.games.bulkAdd(games)
  return games.length
}

export async function updateGame(
  db: NastolkiDB,
  id: string,
  patch: Partial<Omit<Game, 'id' | 'libraryId' | 'createdAt' | 'dirty' | 'ownerId' | 'ownerName'>>,
): Promise<void> {
  const changed = await db.games.update(id, {
    ...patch,
    ...(Object.hasOwn(patch, 'coverUrl') ? { autoCover: undefined } : {}),
    updatedAt: now(),
    dirty: 1,
  })
  if (!changed) throw new Error(`Игра не найдена: ${id}`)
}

/** Сравнить в одной транзакции: ручная замена или синхронизация могли прийти, пока искали. */
export async function saveAutoCover(
  db: NastolkiDB, expected: Game, library: Pick<Library, 'id' | 'accountId'>, found: NonNullable<Game['autoCover']>,
): Promise<boolean> {
  return db.transaction('rw', db.games, db.libraries, async () => {
    const owner = await db.libraries.get(library.id)
    const cur = await db.games.get(expected.id)
    if (!owner || owner.code || owner.accountId !== library.accountId || !cur || cur.deletedAt !== undefined ||
        cur.libraryId !== owner.id || (cur.ownerId && cur.ownerId !== owner.accountId) ||
        cur.title !== expected.title || !canApplyCover(cur, expected.coverUrl, found)) return false
    return !!await db.games.update(cur.id, { coverUrl: found.url, autoCover: found, updatedAt: now(), dirty: 1 })
  })
}

export async function deleteGame(db: NastolkiDB, id: string): Promise<void> {
  const t = now()
  await db.games.update(id, { deletedAt: t, updatedAt: t, dirty: 1 })
}

/** Живые (не удалённые) игры библиотеки, по алфавиту. */
export async function listGames(db: NastolkiDB, libraryId: string): Promise<Game[]> {
  const all = await db.games.where('libraryId').equals(libraryId).toArray()
  return all
    .filter((g) => g.deletedAt === undefined)
    .sort((a, b) => a.title.localeCompare(b.title, 'ru', { numeric: true, sensitivity: 'base' }))
}

/** Собрать игры в одну серию (стопка в картотеке) или убрать из серии (name пустое). Дополнениями они перестают быть. */
export async function setSeries(db: NastolkiDB, ids: string[], name?: string): Promise<void> {
  const series = name?.trim() || undefined
  await db.transaction('rw', db.games, async () => {
    for (const id of ids) await updateGame(db, id, { series, ...(series ? { expansionOf: undefined } : {}) })
  })
}

/** Сделать игры дополнениями к base (своей коробки нет) или вернуть им коробки (base не задан). */
export async function setExpansionOf(db: NastolkiDB, ids: string[], base?: string): Promise<void> {
  await db.transaction('rw', db.games, async () => {
    if (base) await updateGame(db, base, { expansionOf: undefined })
    for (const id of ids) if (id !== base) await updateGame(db, id, { expansionOf: base, ...(base ? { series: undefined } : {}) })
  })
}
