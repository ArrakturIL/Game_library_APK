import Dexie, { type EntityTable } from 'dexie'
import type { Game, Library } from './types'
import type { Play, Player } from './plays'

export class NastolkiDB extends Dexie {
  games!: EntityTable<Game, 'id'>
  libraries!: EntityTable<Library, 'id'>
  players!: EntityTable<Player, 'id'>
  plays!: EntityTable<Play, 'id'>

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
    // v3: игровой стол — игроки и журнал партий (пока только на телефоне)
    this.version(3).stores({ players: 'id, updatedAt', plays: 'id, at, gameId, updatedAt' })
  }
}

export const db = new NastolkiDB()
