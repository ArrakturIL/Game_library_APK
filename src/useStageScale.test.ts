import { describe, expect, it } from 'vitest'
import { fitStage, ROW_H } from './useStageScale'

const PHONES: [string, number, number, number, number][] = [
  ['14 Pro', 393, 852, 59, 34], ['15 Pro', 393, 852, 59, 34], ['17 Pro Max', 440, 956, 62, 34],
  ['13 mini', 375, 812, 50, 34], ['SE', 375, 667, 20, 0], ['S24', 412, 891, 0, 0],
]

describe('fitStage', () => {
  it('современные iPhone и S24: на всю ширину и все четыре ряда шкафа', () => {
    for (const [name, w, h, t, b] of PHONES.filter((p) => p[0] !== 'SE')) {
      const f = fitStage(w, h, t, b)
      expect(f.scale, name).toBeCloseTo(w / 390)
      expect(f.cutRows, name).toBe(0)
    }
  })
  it('вывеска под строкой статуса, кнопки над полоской «домой»', () => {
    for (const [name, w, h, t, b] of PHONES) {
      const f = fitStage(w, h, t, b)
      expect((f.top + 6) * f.scale, name).toBeGreaterThanOrEqual(t)
      expect(f.mid + 650 - f.cutRows * ROW_H + 100 + f.bot, name).toBeLessThanOrEqual(f.h + 0.01)
      expect(f.midSel + 690 + f.bot, name).toBeLessThanOrEqual(f.h + 0.01)
    }
  })
  it('iPhone SE: на ряд меньше, но тоже на всю ширину', () => {
    const f = fitStage(375, 667, 20, 0)
    expect(f.cutRows).toBe(1)
    expect(f.scale).toBeCloseTo(375 / 390)
  })
})
