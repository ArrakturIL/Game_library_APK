import { describe, expect, it } from 'vitest'
import { clockwise, pickOrder, pickTeams, shuffle, spinPath } from './firstPlayer'

const seq = (xs: number[]) => {
  let i = 0
  return () => xs[i++ % xs.length]
}

describe('first player', () => {
  it('order is a permutation', () => {
    for (let n = 1; n <= 10; n++) expect([...pickOrder(n)].sort((a, b) => a - b)).toEqual(Array.from({ length: n }, (_, i) => i))
  })
  it('shuffle is deterministic with a seed', () => {
    expect(shuffle([1, 2, 3], seq([0, 0]))).toEqual([2, 3, 1])
  })
  it('teams are balanced', () => {
    for (let n = 2; n <= 10; n++)
      for (const k of [2, 3]) {
        const t = pickTeams(n, k)
        const sizes = Array.from({ length: k }, (_, i) => t.filter((x) => x === i).length)
        expect(Math.max(...sizes) - Math.min(...sizes)).toBeLessThanOrEqual(1)
      }
  })
  it('spin ends on the winner and slows down', () => {
    for (let n = 2; n <= 6; n++)
      for (let w = 0; w < n; w++) {
        const p = spinPath(n, w)
        expect(p[p.length - 1][0]).toBe(w)
        for (let i = 1; i < p.length; i++) {
          expect(p[i][1]).toBeGreaterThanOrEqual(p[i - 1][1])
          expect(p[i][0]).toBe((p[i - 1][0] + 1) % n)
        }
      }
  })
  it('clockwise from the top', () => {
    // сверху, справа, снизу, слева
    expect(clockwise([{ x: 0, y: 10 }, { x: -10, y: 0 }, { x: 0, y: -10 }, { x: 10, y: 0 }], 0, 0)).toEqual([2, 3, 0, 1])
  })
})
