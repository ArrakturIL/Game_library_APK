import { describe, expect, it } from 'vitest'
import { cleanProductName, findExisting, mapCategories, pickTitle, toNewGame } from './bgg'
import type { BggThing } from '../server/bggXml'
import type { Game } from './types'

const thing = (extra: Partial<BggThing> = {}): BggThing => ({ id: 13, name: 'CATAN', altNames: [], categories: [], mechanics: [], subdomains: [], isExpansion: false, series: [], expands: [], ...extra })

describe('BGG → карточка', () => {
  it('prefers a Russian title', () => {
    expect(pickTitle(thing({ altNames: ['Catane', 'Колонізатори', 'Колонизаторы'] }))).toBe('Колонизаторы')
    expect(pickTitle(thing({ altNames: ['Catane'] }))).toBe('CATAN')
  })
  it('maps BGG genres to our categories', () => {
    expect(mapCategories(thing({ subdomains: ['familygames', 'strategygames'], categories: ['Card Game', 'Deduction'], mechanics: ['Cooperative Game'], maxPlayers: 4 })).sort()).toEqual(
      ['Детективы', 'Карточные', 'Кооперативы', 'Семейные', 'Стратегии'].sort(),
    )
    expect(mapCategories(thing({ minPlayers: 2, maxPlayers: 2 }))).toEqual(['Дуэльные'])
  })
  it('builds a full card with barcode and cover', () => {
    const g = toNewGame(thing({ year: 1995, minPlayers: 3, maxPlayers: 4, weight: 2.29, image: 'https://i', thumbnail: 'https://t' }), { barcode: '123', source: 'barcode' })
    expect(g).toMatchObject({ title: 'CATAN', year: 1995, bggId: 13, coverUrl: 'https://i', complexity: 2.29, barcodes: ['123'], source: 'barcode' })
  })
  it('finds games already on the shelf by BGG id or title', () => {
    const games = [{ title: 'Колонизаторы', bggId: undefined }, { title: 'Каркассон', bggId: 822 }] as Game[]
    expect(findExisting(games, { title: 'CATAN', altTitles: ['Колонизаторы'] })?.title).toBe('Колонизаторы')
    expect(findExisting(games, { title: 'Carcassonne', bggId: 822 })?.title).toBe('Каркассон')
    expect(findExisting(games, { title: 'Azul', bggId: 230802 })).toBeUndefined()
  })
  it('cleans product names from barcode databases', () => {
    expect(cleanProductName('Catan Board Game 5th Edition by Catan Studio')).toBe('Catan')
    expect(cleanProductName('Настольная игра Кодовые имена (Codenames)')).toBe('Кодовые имена')
  })
})
