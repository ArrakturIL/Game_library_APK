import { describe, expect, it } from 'vitest'
import { inkFor, pickColor } from './coverColor'

const px = (...cols: [number, number, number][]) => new Uint8ClampedArray(cols.flatMap(([r, g, b]) => [r, g, b, 255]))

describe('цвет корешка по обложке', () => {
  it('яркий цвет обложки перевешивает белый фон и серое', () => {
    const c = pickColor(px([250, 250, 250], [250, 250, 250], [128, 128, 128], [200, 30, 30], [190, 25, 35]))!
    const n = parseInt(c.slice(1), 16)
    expect(n >> 16).toBeGreaterThan(150)
    expect((n >> 8) & 255).toBeLessThan(80)
  })
  it('пустая или белая картинка — цвета нет (останется палитра)', () => {
    expect(pickColor(px([255, 255, 255], [0, 0, 0]))).toBeUndefined()
  })
  it('надпись читается: на светлом тёмная, на тёмном светлая', () => {
    expect(inkFor('#F0C232')).toBe('#2A1A0A')
    expect(inkFor('#173A5E')).toBe('#F7E8C8')
  })
})
