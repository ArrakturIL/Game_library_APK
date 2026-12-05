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
  }
}

export const db = new NastolkiDB()
