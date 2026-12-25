import { describe, expect, it } from 'vitest'
import { leanOf } from './tilt'

describe('наклон телефона', () => {
  it('в обычном положении в руке комната стоит прямо', () => {
    const [x, y] = leanOf(45, 0)
    expect(x).toBeCloseTo(0)
    expect(y).toBeCloseTo(0)
  })

  it('слушается руки там, где телефон держат, а не стоит у предела', () => {
    for (const beta of [35, 45, 55, 65]) expect(leanOf(beta + 8, 0)[1] - leanOf(beta - 8, 0)[1]).toBeGreaterThan(0.2)
    expect(leanOf(50, 12)[0] - leanOf(50, -12)[0]).toBeGreaterThan(0.6)
  })

  it('у вертикали не замирает и не прыгает, хотя углы датчика перескакивают', () => {
    // Телефон чуть не дошёл до вертикали и чуть перешёл её: gamma при этом меняет знак и величину.
    const before = leanOf(89, 5)
    const after = leanOf(91, -5)
    expect(Math.abs(before[0] - after[0])).toBeLessThan(0.05)
    expect(Math.abs(before[1] - after[1])).toBeLessThan(0.05)
    expect(leanOf(85, 20)[0]).toBeGreaterThan(leanOf(85, 0)[0])
  })

  it('никогда не выходит за единицу', () => {
    for (const b of [-180, -90, 0, 90, 180]) for (const g of [-90, -45, 0, 45, 90]) for (const v of leanOf(b, g)) expect(Math.abs(v)).toBeLessThan(1)
  })
})
