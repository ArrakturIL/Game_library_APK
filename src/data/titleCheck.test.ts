import { describe, expect, it } from 'vitest'
import { checkDue, currentOffers, fillCandidates, offerPatch, saveOffers, skipOffer, titlesToCheck } from './titleCheck'
import type { Game } from './types'

const store = () => {
  const m = new Map<string, string>()
  return { getItem: (k: string) => m.get(k) ?? null, setItem: (k: string, v: string) => void m.set(k, v) }
}
const g = (id: string, title: string, extra: Partial<Game> = {}) => ({ id, title, updatedAt: 1, categories: [], ...extra }) as Game

describe('title check on the phone', () => {
  it('checks once a day, only games without a BGG id', () => {
    const s = store()
    const games = [g('a', 'Каркасон'), g('b', 'Каркасон'), g('c', 'Азул', { bggId: 1 })]
    expect(checkDue(1000, s)).toBe(true)
    const titles = titlesToCheck(games, s)
    expect(titles).toEqual(['Каркасон'])
    saveOffers(games, titles, [{ i: 0, to: 'Каркассон' }], 1000, s)
    expect(checkDue(2000, s)).toBe(false)
    expect(currentOffers(games, s).map((o) => o.id)).toEqual(['a', 'b'])
  })
  it('forgets offers that were declined or already fixed', () => {
    const s = store()
    const games = [g('a', 'Каркасон'), g('b', 'Пандемя')]
    saveOffers(games, ['Каркасон', 'Пандемя'], [{ i: 0, to: 'Каркассон' }, { i: 1, to: 'Пандемия' }], 1, s)
    skipOffer({ id: 'a', from: 'Каркасон', to: 'Каркассон' }, s)
    expect(titlesToCheck(games, s)).toEqual(['Пандемя'])
    expect(currentOffers([games[0], g('b', 'Пандемия')], s)).toEqual([])
  })
})

describe('filling empty fields', () => {
  it('offers only what the game lacks and never overwrites', () => {
    const s = store()
    const games = [g('a', 'Каркасон', { minPlayers: 2, categories: [] }), g('b', 'Азул', { minPlayers: 2, minMinutes: 30, minAge: 8, complexity: 1.8, categories: ['Семейные'] })]
    expect(fillCandidates(games, s).map((x) => x.id)).toEqual(['a'])
    saveOffers(games, ['Каркасон'], [{ i: 0, to: 'Каркассон' }], 1, s, { a: { minPlayers: 3, maxPlayers: 5, minAge: 7, categories: ['Семейные'] } })
    const [o] = currentOffers(games, s)
    expect(o).toMatchObject({ id: 'a', to: 'Каркассон', fill: { maxPlayers: 5, minAge: 7, categories: ['Семейные'] } })
    expect(offerPatch(games[0], o)).toEqual({ title: 'Каркассон', maxPlayers: 5, minAge: 7, categories: ['Семейные'] })
    // человек сам вписал возраст — из предложения он пропадает
    expect(currentOffers([{ ...games[0], minAge: 10 } as Game], s)[0].fill).toEqual({ maxPlayers: 5, categories: ['Семейные'] })
  })
})
