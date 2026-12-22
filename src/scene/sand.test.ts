import { describe, expect, it } from 'vitest'
import { COLS, ROWS, Sand, gravity, type SandFrame } from './sand'

const seeded = () => { let s = 7; return () => (s = (s * 16807) % 2147483647) / 2147483647 }
const still: SandFrame = { top: 0, running: false, upside: false, angle: 0 }
const grains = (s: Sand) => s.grid.reduce((n, v) => n + (v ? 1 : 0), 0)

describe('песок', () => {
  it('«вниз» поворачивается вместе с часами', () => {
    expect(gravity(0)[1]).toBeCloseTo(1, 6)
    expect(gravity(180)[1]).toBeCloseTo(-1, 6)
  })
  it('кончается вместе со временем, песчинки не теряются и не выходят за стекло', () => {
    const s = new Sand(seeded())
    s.step(1 / 60, { ...still, top: 1, running: true })
    const all = grains(s)
    expect(all).toBeGreaterThan(1000)
    for (let i = 0; i <= 300; i++) s.step(1 / 60, { ...still, top: Math.max(0, 1 - i / 240), running: i < 240 })
    expect(s.inTop).toBe(0)
    expect(grains(s)).toBe(all)
    for (let i = 0; i < COLS * ROWS; i++) if (s.grid[i]) expect(s.inside[i]).toBe(1)
  })
})
