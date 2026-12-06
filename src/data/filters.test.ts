import { describe, expect, it } from 'vitest'
import { applyFilters, matches, pickRandom } from './filters'
import type { Game } from './types'

const g = (p: Partial<Game>): Game => ({
  id: p.title ?? 'x', libraryId: 'l', title: 'x', categories: [], barcodes: [], source: 'manual', createdAt: 0, updatedAt: 0, ...p,
})

describe('matches', () => {
  it('players: inside the range', () => {
    const c = g({ minPlayers: 2, maxPlayers: 5 })
    expect(matches(c, { players: 1 })).toBe(false)
    expect(matches(c, { players: 2 })).toBe(true)
    expect(matches(c, { players: 4 })).toBe(true)
    expect(matches(g({ minPlayers: 2, maxPlayers: 3 }), { players: 4 })).toBe(false)
  })
  it('players 5+ means a big company', () => {
    expect(matches(g({ minPlayers: 6, maxPlayers: 10 }), { players: 5 })).toBe(true)
    expect(matches(g({ minPlayers: 2, maxPlayers: 5 }), { players: 5 })).toBe(true)
    expect(matches(g({ minPlayers: 2, maxPlayers: 4 }), { players: 5 })).toBe(false)
  })
  it('time: shortest play must fit', () => {
    expect(matches(g({ minMinutes: 45, maxMinutes: 90 }), { minutes: 60 })).toBe(true)
    expect(matches(g({ minMinutes: 90 }), { minutes: 60 })).toBe(false)
  })
  it('complexity by level', () => {
    expect(matches(g({ complexity: 1.4 }), { complexity: 'easy' })).toBe(true)
    expect(matches(g({ complexity: 3.9 }), { complexity: 'easy' })).toBe(false)
  })
  it('age: youngest player must be old enough', () => {
    expect(matches(g({ minAge: 10 }), { age: 8 })).toBe(false)
    expect(matches(g({ minAge: 8 }), { age: 8 })).toBe(true)
  })
  it('category and played', () => {
    expect(matches(g({ categories: ['Пати'] }), { categories: ['Пати'] })).toBe(true)
    expect(matches(g({ categories: ['Пати'] }), { categories: ['Стратегии', 'Пати'] })).toBe(false)
    expect(matches(g({ categories: ['Пати', 'Стратегии', 'Семейные'] }), { categories: ['Стратегии', 'Пати'] })).toBe(true)
    expect(matches(g({ categories: ['Семейные'] }), { categories: ['Стратегии', 'Пати'] })).toBe(false)
    expect(matches(g({ categories: [] }), { categories: ['Пати'] })).toBe(false)
    expect(matches(g({}), { played: false })).toBe(true)
    expect(matches(g({ played: true }), { played: false })).toBe(false)
  })
  it('missing data does not hide a game', () => {
    expect(matches(g({}), { players: 3, minutes: 30, complexity: 'hard', age: 6 })).toBe(true)
  })
})

describe('applyFilters / pickRandom', () => {
  it('returns all games without filters', () => {
    const list = [g({ title: 'a' }), g({ title: 'b' })]
    expect(applyFilters(list, {})).toBe(list)
  })
  it('picks from the pool and avoids the previous pick', () => {
    expect(pickRandom([], () => 0)).toBeUndefined()
    expect(pickRandom(['a', 'b', 'c'], () => 0.99)).toBe('c')
    expect(pickRandom(['a', 'b'], () => 0, 'a')).toBe('b')
    expect(pickRandom(['a'], () => 0, 'a')).toBe('a')
  })
})
