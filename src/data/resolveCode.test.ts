import { describe, expect, it } from 'vitest'
import { resolveCode, type ResolveDeps } from './resolveCode'
import type { BggThing } from '../server/bggXml'
import type { Game } from './types'

const thing: BggThing = { id: 13, name: 'CATAN', altNames: ['Колонизаторы'], minPlayers: 3, maxPlayers: 4, categories: [], mechanics: [], subdomains: [], isExpansion: false, series: [], expands: [] }
const deps = (info: Partial<Awaited<ReturnType<ResolveDeps['lookupBarcode']>>>, things: () => Promise<BggThing[]> = async () => [thing]): ResolveDeps => ({
  lookupBarcode: async (code) => ({ code, candidates: [], verified: false, ...info }),
  thingsBgg: things,
})

describe('resolveCode', () => {
  it('finds the game on our own shelf first', async () => {
    const games = [{ id: 'g', title: 'Азул', barcodes: ['111'] }] as Game[]
    const r = await resolveCode('111', games, deps({}, async () => { throw new Error('should not be called') }))
    expect(r).toMatchObject({ kind: 'have', game: { id: 'g' } })
  })
  it('brings a cover for a game on the shelf that has none', async () => {
    const games = [{ id: 'g', title: 'Catan', barcodes: ['111'] }] as Game[]
    const r = await resolveCode('111', games, deps({ verified: true, candidates: [{ id: 13, name: 'Catan', image: 'https://i' }] }))
    expect(r).toMatchObject({ kind: 'have', cover: 'https://i' })
  })
  it('binds the code to a game already on the shelf instead of a duplicate', async () => {
    const games = [{ id: 'g', title: 'колонизаторы', barcodes: [] as string[] }] as Game[]
    const r = await resolveCode('222', games, deps({ verified: true, candidates: [{ id: 13, name: 'Catan', image: 'https://i' }] }, async () => [{ ...thing, image: 'https://big' }]))
    expect(r).toMatchObject({ kind: 'have', game: { id: 'g' }, cover: 'https://big' })
  })
  it('asks about a similar title on the shelf (a typo)', async () => {
    const games = [{ id: 'g', title: 'Колонизатры', barcodes: [] as string[] }] as Game[]
    const r = await resolveCode('222', games, deps({ verified: true, candidates: [{ id: 13, name: 'Catan' }] }))
    expect(r).toMatchObject({ kind: 'similar', game: { id: 'g' }, draft: { title: 'Колонизаторы' } })
  })
  it('builds a full card from BGG when the code is known', async () => {
    const r = await resolveCode('222', [], deps({ verified: true, candidates: [{ id: 13, name: 'Catan' }] }))
    expect(r).toMatchObject({ kind: 'found', sure: true, draft: { title: 'Колонизаторы', bggId: 13, minPlayers: 3, barcodes: ['222'], source: 'barcode' } })
  })
  it('still gives a card when BGG is not connected', async () => {
    const r = await resolveCode('222', [], deps({ candidates: [{ id: 13, name: 'Catan', year: 1995, image: 'https://i', confidence: 70 }, { id: 5, name: 'X' }] }, async () => { throw new Error('off') }))
    expect(r).toMatchObject({ kind: 'found', sure: false, draft: { title: 'Catan', year: 1995, bggId: 13, coverUrl: 'https://i' } })
  })
  it('treats weak GameUPC guesses as a name to search, not a find', async () => {
    const r = await resolveCode('555', [], deps({ name: 'Twitch', candidates: [{ id: 207, name: 'Twitch', confidence: 36 }, { id: 9, name: 'Drops', confidence: 8 }] }))
    expect(r).toEqual({ kind: 'name', code: '555', name: 'Twitch' })
  })
  it('fills the rest from the built-in AI when BGG is off', async () => {
    const d = { ...deps({ verified: true, candidates: [{ id: 13, name: 'Catan', year: 1995 }] }, async () => { throw new Error('off') }), gameInfo: async () => ({ ruTitle: 'Колонизаторы', minPlayers: 3, maxPlayers: 4, minAge: 10, complexity: 2.3, categories: ['Стратегии'] }) }
    const r = await resolveCode('222', [], d)
    expect(r).toMatchObject({ kind: 'found', draft: { title: 'Колонизаторы', year: 1995, bggId: 13, minPlayers: 3, maxPlayers: 4, minAge: 10, complexity: 2.3, categories: ['Стратегии'] } })
  })
  it('fills a card from a bare product name via AI', async () => {
    const d = { ...deps({ name: 'Настольная игра Соображарий: Москва' }), gameInfo: async () => ({ minPlayers: 2, maxPlayers: 8, minAge: 10, categories: ['Пати'] }) }
    const r = await resolveCode('333', [], d)
    expect(r).toMatchObject({ kind: 'found', sure: false, draft: { title: 'Соображарий: Москва', minPlayers: 2, barcodes: ['333'] } })
  })
  it('falls back to a name, then to nothing', async () => {
    expect(await resolveCode('333', [], deps({ name: 'Codenames Board Game' }))).toEqual({ kind: 'name', code: '333', name: 'Codenames Board Game' })
    expect(await resolveCode('444', [], deps({}))).toEqual({ kind: 'none', code: '444' })
  })
})

describe('mergeFound', () => {
  it('fixes the title, binds the code and fills only empty fields', async () => {
    const { mergeFound } = await import('./resolveCode')
    const game = { id: 'g', title: 'Колонизатры', barcodes: ['1'], categories: ['Семейные'], minPlayers: 2 } as Game
    const patch = mergeFound(game, { title: 'Колонизаторы', bggId: 13, minPlayers: 3, maxPlayers: 4, coverUrl: 'https://i', categories: ['Стратегии'] }, '2')
    expect(patch).toEqual({ title: 'Колонизаторы', barcodes: ['1', '2'], bggId: 13, maxPlayers: 4, coverUrl: 'https://i' })
  })
})
