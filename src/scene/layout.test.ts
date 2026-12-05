import { describe, expect, it } from 'vitest'
import type { Game } from '../data/types'
import { boxColors, layoutCubbies, rowsOf } from './layout'

const g = (id: string): Game => ({
  id, libraryId: 'l', title: id, categories: [], barcodes: [], source: 'manual', createdAt: 0, updatedAt: 0,
})

describe('layoutCubbies', () => {
  it('places every game exactly once, in order', () => {
    const games = Array.from({ length: 57 }, (_, i) => g(`game-${i}`))
    const placed = layoutCubbies(games).flatMap((c) => c.boxes.map((b) => b.game.id))
    expect(placed).toEqual(games.map((x) => x.id))
  })

  it('is stable: same games give the same layout', () => {
    const games = Array.from({ length: 20 }, (_, i) => g(`x${i}`))
    expect(layoutCubbies(games)).toEqual(layoutCubbies(games))
  })

  it('keeps boxes inside the cubby', () => {
    const cubbies = layoutCubbies(Array.from({ length: 80 }, (_, i) => g(`y${i}`)))
    for (const c of cubbies) {
      if (c.kind === 'stack') expect(c.boxes.reduce((s, b) => s + b.h, 0)).toBeLessThanOrEqual(70)
      else expect(c.boxes.reduce((s, b) => s + b.w + 1, 0)).toBeLessThanOrEqual(96)
    }
  })

  it('a game keeps its colour', () => {
    expect(boxColors(g('abc'))).toEqual(boxColors(g('abc')))
  })
})

describe('rowsOf', () => {
  it('pads an empty cabinet to four rows', () => {
    expect(rowsOf([])).toHaveLength(4)
  })
  it('pairs cubbies into rows', () => {
    const c = layoutCubbies(Array.from({ length: 30 }, (_, i) => g(`z${i}`)))
    expect(rowsOf(c, 0).flat()).toEqual(c)
  })
})
