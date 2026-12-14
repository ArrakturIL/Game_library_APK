import Dexie, { type EntityTable, type Table } from 'dexie'
import type { Game, Library } from './types'
import type { Play, Player } from './plays'
import { LOCAL_JOURNAL, ownScope, type JournalCheckpoint, type Scoped } from './journalStore'

export class NastolkiDB extends Dexie {
  games!: EntityTable<Game, 'id'>
  libraries!: EntityTable<Library, 'id'>
  players!: EntityTable<Player, 'id'>
  plays!: EntityTable<Play, 'id'>
  journalPlayers!: Table<Scoped<Player>, [string, string]>
  journalPlays!: Table<Scoped<Play>, [string, string]>
  journalCheckpoints!: EntityTable<JournalCheckpoint, 'scope'>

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
    this.version(4).stores({
      journalPlayers: '[scope+id], scope, [scope+dirty]',
      journalPlays: '[scope+id], scope, [scope+dirty]',
      journalCheckpoints: 'scope',
    }).upgrade(async tx => {
      const mine = await tx.table<Library>('libraries').filter(l => !l.code).first()
      const scope = mine?.accountId ? ownScope(mine.accountId) : LOCAL_JOURNAL
      for (const [from, to] of [['players', 'journalPlayers'], ['plays', 'journalPlays']]) {
        const legacy = tx.table<Play | Player>(from)
        await tx.table(to).bulkPut((await legacy.toArray()).map(row => ({ ...row, scope, dirty: 1 })))
        await legacy.clear()
      }
    })
  }
}

export const db = new NastolkiDB()
