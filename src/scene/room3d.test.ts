import { describe, expect, it } from 'vitest'
import { Vector3 } from 'three'
import { bounds, lit, outline, pose as boxPose, turn, type Flight } from './boxFlight'
import { cuesBetween } from './case3d/caseSounds'
import { END, LATCH, LID, LEAN, LID_LANDS, TABLE_TOP, TABLE_X, above, lid, pose } from './case3d/timeline'
import { DICE_STYLES, body, facePoint } from './diceSkin'
import { CUBBY_W, GUTTER, ROW, RUN, cubbyLeft, railTop, runWidths, spineStart, windowHeight } from './home3d/cabinet'
import { wrap } from './home3d/chestLabel'
import { foldAt } from './pageFold'
import { opening } from './journalOpening'
import { projection } from './home3d/projection'

// Те же проверки, что в android/app/src/test/.../room: сайт и APK обязаны считать комнату одинаково.
describe('камера комнаты', () => {
  const p = projection(390, 866)
  it('прямо — предмет там, где его поставила вёрстка, на любой глубине', () => {
    for (const z of [-0.4, 0, 0.18, 0.8]) {
      const [x, y] = p.project(p.unproject(102, 168, z), { x: 0, y: 0 })
      expect(x).toBeCloseTo(102, 3)
      expect(y).toBeCloseTo(168, 3)
    }
  })
  it('при наклоне ближнее и дальнее расходятся в разные стороны', () => {
    const near = p.unproject(112, 155, 0.8), far = p.unproject(112, 155, -0.6)
    const gap = (x: number) => p.project(near, { x, y: 0 })[0] - p.project(far, { x, y: 0 })[0]
    expect(gap(-0.9) * gap(0.9)).toBeLessThan(0)
  })
})

describe('шкаф', () => {
  it('нижний ряд стоит на своей полке и влезает в окно', () => {
    for (const rows of [3, 4]) {
      const bottom = 41.65 + ROW * rows - 10.5
      expect(bottom).toBeCloseTo(railTop(rows - 1), 5)
      expect(bottom - 41.65).toBeLessThan(windowHeight(rows))
    }
  })
  it('обе средние ячейки с одинаковым отступом', () => {
    for (const c of [0, 1]) expect(79.7 + spineStart(c) - cubbyLeft(c + 1)).toBeCloseTo(GUTTER, 5)
    expect(390 - (cubbyLeft(1) + CUBBY_W)).toBe(cubbyLeft(2))
  })
  it('четыре коробки занимают ячейку целиком, меньше — не растягиваются', () => {
    expect(runWidths([21, 24, 21, 24]).reduce((a, b) => a + b, 3)).toBeCloseTo(RUN, 5)
    expect(runWidths([21, 24])).toEqual([21, 24])
  })
  it('подпись переносится по словам и не теряет букв', () => {
    const lines = wrap('Ужас Аркхэма: Карточная игра', 12, (s) => s.length)
    expect(lines.join(' ').replace(/\s+/g, ' ')).toBe('Ужас Аркхэма: Карточная игра')
    expect(lines.length).toBeGreaterThan(1)
  })
})

describe('полёт коробки', () => {
  const flight = (aspect = 1): Flight => ({ aspect, thick: 22 / 64, source: { left: 184, top: 320, width: 22, height: 64 }, target: { left: 125, top: 400, width: 140, height: 140 }, w: 390, h: 866 })
  it('на полке к нам только корешок', () => {
    expect(turn(boxPose(flight(), 0).q, [0, 1, 0])[2]).toBeGreaterThan(0.99)
  })
  it('на столе обложка сверху, под ней виден корешок, лежит ровно и своих цветов', () => {
    const { q } = boxPose(flight(), 1)
    expect(turn(q, [0, 0, 1])[2]).toBeGreaterThan(0.7)
    expect(turn(q, [0, 1, 0])[2]).toBeGreaterThan(0.5)
    expect(turn(q, [1, 0, 0])[1]).toBeCloseTo(0, 5)
    expect(lit(q, [0, 0, 1])).toBeCloseTo(1, 5)
  })
  it('любая коробка лежит по центру своего места', () => {
    for (const aspect of [0.7, 1, 1.4]) {
      const f = flight(aspect)
      const b = bounds(outline(f, boxPose(f, 1)))
      expect(b.cx).toBeCloseTo(195, 0)
      expect(b.cy).toBeCloseTo(470, 0)
    }
  })
  it('после касания подпрыгивает и замирает', () => {
    const f = flight()
    expect(boxPose(f, 1, 0.1).y).toBeLessThan(boxPose(f, 1).y)
  })
})

describe('путь к кейсу', () => {
  const aspect = 412 / 915, frame = { height: 0.5, x: 0.5, y: 0.5 }
  const look = (t: number) => new Vector3(0, 0, -1).applyQuaternion(pose(t, aspect, frame).q)
  it('начинает лицом к полкам, поворачивает вправо и кончает над кейсом, чуть под углом, как в APK', () => {
    expect(look(0).z).toBeCloseTo(-1, 5)
    expect(look(1.45).x).toBeGreaterThan(0.9)
    expect(look(END).y).toBeCloseTo(-Math.cos(LEAN), 4)
    expect(look(END).x).toBeCloseTo(Math.sin(LEAN), 4)
    // Камера отошла от стола ровно настолько, чтобы смотреть в его середину.
    const { eye } = pose(END, aspect, frame)
    expect(eye.distanceTo(above(aspect, frame))).toBeLessThan(0.01)
    expect(eye.x + ((eye.y - TABLE_TOP) / Math.cos(LEAN)) * Math.sin(LEAN)).toBeCloseTo(TABLE_X, 1)
  })
  it('крышка закрыта до защёлки, не проходит сквозь стол и отскакивает только при открытии', () => {
    const open = lid(LID + 3)
    expect(lid(LID - 0.01)).toBe(0)
    for (let t = LID; t < LID + 1.5; t += 0.01) expect(lid(t)).toBeLessThanOrEqual(open + 1e-6)
    expect(lid(LID_LANDS + 0.08)).toBeLessThan(open - 0.02)
    expect(lid(LID_LANDS + 0.08, true)).toBe(open)
  })
  it('каждый звук пути играет один раз в каждую сторону', () => {
    const all = (from: number, to: number, step: number) => {
      const out: string[] = []
      for (let t = from; step > 0 ? t < to : t > to; t += step) out.push(...cuesBetween(t, t + step).map((c) => c[1]))
      return out
    }
    expect(all(0, END, 1 / 60).length).toBe(cuesBetween(0, END + 1).length)
    expect(cuesBetween(LATCH - 0.05, LATCH + 0.05).length).toBeGreaterThan(0)
  })
})

describe('материал кубиков', () => {
  it('узор переходит через ребро: на стыке двух граней одна и та же точка объёма', () => {
    const edges = [0, 1, 2, 3, 4, 5].flatMap((f) => [[1, 0], [-1, 0], [0, 1], [0, -1]].map(([a, d]) => facePoint(f, a, d).map(Math.round).join()))
    for (const e of edges) expect(edges.filter((x) => x === e).length).toBe(2)
  })
  it('цвета в пределах 0…255', () => {
    for (const { id } of DICE_STYLES) for (let i = 0; i < 200; i++) {
      for (const v of body(id, Math.sin(i), Math.cos(i * 1.7), Math.sin(i * 2.3))) {
        expect(v).toBeGreaterThanOrEqual(0)
        expect(v).toBeLessThanOrEqual(255)
      }
    }
  })
})

describe('книга', () => {
  it('сгиб идёт от свободного края за корешок', () => {
    const sheet = { left: 0.1, right: 0.9, top: 0, bottom: 1 }
    let was = Infinity
    for (let t = 0; t <= 1.0001; t += 0.05) {
      const f = foldAt(Math.min(1, t), 300, 400, sheet).fold
      expect(f).toBeLessThan(was)
      was = f
    }
    expect(foldAt(0, 300, 400, sheet).fold).toBeCloseTo(240, 5)
    expect(was).toBeLessThan(0)
  })
  it('открывается по порядку: полёт, обложка, лист, надписи', () => {
    for (const f of [opening.flight, opening.cover, opening.leaf, opening.words]) {
      expect(f(0)).toBe(0)
      expect(f(1)).toBeCloseTo(1, 6)
    }
    expect(opening.cover(0.3)).toBe(0)
    expect(opening.leaf(0.5)).toBe(0)
  })
})
