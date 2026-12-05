import type { NastolkiDB } from './db'
import type { Game, Library, NewGame } from './types'

const now = () => Date.now()
const uuid = () => crypto.randomUUID()

/** Возвращает библиотеку этого устройства, создавая её при первом запуске. */
export async function ensureLibrary(db: NastolkiDB): Promise<Library> {
  const existing = await db.libraries.toCollection().first()
  if (existing) {
    if (existing.deviceId) return existing
    const deviceId = uuid()
    await db.libraries.update(existing.id, { deviceId })
    return { ...existing, deviceId }
  }
  const t = now()
  const lib: Library = { id: uuid(), name: 'Моя библиотека', deviceId: uuid(), createdAt: t, updatedAt: t }
  await db.libraries.add(lib)
  return lib
}

/** Чьей считать новую игру: в общей библиотеке — этого телефона. */
async function ownerOf(db: NastolkiDB, libraryId: string): Promise<Pick<Game, 'ownerId' | 'ownerName'>> {
  const lib = await db.libraries.get(libraryId)
  return lib?.code && lib.deviceId ? { ownerId: lib.deviceId, ownerName: lib.me } : {}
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
  const changed = await db.games.update(id, { ...patch, updatedAt: now(), dirty: 1 })
  if (!changed) throw new Error(`Игра не найдена: ${id}`)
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
