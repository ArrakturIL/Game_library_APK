import { describe, expect, it } from 'vitest'
import { drawerShape, drawerWalls, dye, shrink } from './cardDrawer'

describe('ящик картотеки', () => {
  it('передняя стенка не съедает низкий экран', () => {
    expect(drawerShape(382, 780).front).toBeCloseTo(163, 0)
    expect(drawerShape(382, 560).front).toBeCloseTo(134.4, 1)
  })
  it('карточка на любой глубине ровно между стенками', () => {
    const s = drawerShape(382, 780)
    const { inner } = drawerWalls(s)
    for (const way of [0.1, 0.5, 1]) {
      const y = s.lip * way
      const k = (y - inner[0][1]) / (inner[3][1] - inner[0][1])
      const left = inner[0][0] + (inner[3][0] - inner[0][0]) * k
      const right = inner[1][0] + (inner[2][0] - inner[1][0]) * k
      const w = s.cards * shrink(way)
      expect(s.cardsLeft + (s.cards - w) / 2 - left).toBeCloseTo(2, 0)
      expect(right - (s.cardsLeft + (s.cards + w) / 2)).toBeCloseTo(2, 0)
    }
  })
  it('оттенок бумаги у игры постоянный', () => {
    expect(dye('ref-7')).toBe(dye('ref-7'))
    expect(new Set(Array.from({ length: 40 }, (_, i) => dye(`игра ${i}`))).size).toBe(5)
  })
})
