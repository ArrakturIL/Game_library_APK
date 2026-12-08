import { describe, expect, it } from 'vitest'
import { fitStage, ROW_H, STAGE_H } from './useStageScale'

describe('fitStage', () => {
  it('iPhone 15 Pro с экрана «Домой»: на всю ширину, шкаф на ряд ниже, шапка под Dynamic Island', () => {
    const f = fitStage(393, 852, 59, 34)
    expect(f.scale).toBeCloseTo(393 / 390)
    expect(f.cutRows).toBe(1)
    expect(f.top * f.scale).toBeGreaterThanOrEqual(55)
    expect(f.h).toBeCloseTo(852 / f.scale)
  })
  it('S24: кадр как есть, без обрезки', () => {
    const f = fitStage(412, 891, 0, 0)
    expect(f.cutRows).toBe(0)
    expect(f.scale).toBeCloseTo(412 / 390, 2)
  })
  it('всё влезает: шапка + шкаф + кнопки не больше высоты сцены', () => {
    for (const [w, h, t, b] of [[393, 852, 59, 34], [430, 932, 59, 34], [375, 812, 50, 34], [375, 667, 20, 0], [393, 659, 0, 0], [412, 891, 0, 0]]) {
      const f = fitStage(w, h, t, b)
      expect(f.mid + STAGE_H - f.cutRows * ROW_H + f.bot).toBeLessThanOrEqual(f.h + 0.01)
      expect(f.midSel + 690 + f.bot).toBeLessThanOrEqual(f.h + 0.01)
    }
  })
})
