import Dexie, { type EntityTable } from 'dexie'
import type { Game, Library } from './types'

export class NastolkiDB extends Dexie {
  games!: EntityTable<Game, 'id'>
  libraries!: EntityTable<Library, 'id'>

  constructor(name = 'nastolki') {
    super(name)
    this.version(1).stores({
      games: 'id, libraryId, title, updatedAt, bggId, *barcodes, *categories',
      libraries: 'id, code',
    })
    // v2: облако. dirty = изменение ещё не отправлено; всё, что было до облака, считаем неотправленным.
    this.version(2)
      .stores({ games: 'id, libraryId, title, updatedAt, bggId, *barcodes, *categories, dirty' })
      .upgrade((tx) => tx.table('games').toCollection().modify({ dirty: 1 }))
  }
}

export const db = new NastolkiDB()
