/** Название на коробке: хрустящая золотая фольга отдельным слоем (HomeChest.crispFoil, SpineLabel.kt). Рисуется на главном потоке. */
import { spineFont, spineTitles } from '../fit'

const GOLD = '#FFE09A'
const EDGE = 'rgba(26,13,5,.72)'
const LEAD = 1.05

/** Куски, которые нельзя рвать: слова и половинки слова с дефисом. */
export const pieces = (text: string) => text.split(/\s+/).flatMap((w) => (w.match(/[^-]*-+|[^-]+/g) ?? []).map((s, i) => ({ s, glue: i > 0 }))).filter((p) => p.s)

export function wrap(text: string, width: number, measure: (s: string) => number): string[] {
  const lines: string[] = []
  let cur = ''
  for (const { s, glue } of pieces(text)) {
    const next = cur ? cur + (glue ? '' : ' ') + s : s
    if (cur && measure(next) > width) {
      lines.push(cur)
      cur = s
    } else cur = next
  }
  return cur ? [...lines, cur] : lines
}

export interface Fitted { lines: string[]; font: number }

/** Подобрать кегль: целые слова, все строки внутри таблички. along — длина строки, across — высота стопки строк. */
export function fitLabel(title: string, along: number, across: number, side: boolean, measure: (s: string, font: number) => number): Fitted {
  const at = (text: string, font: number): Fitted | undefined => {
    if (pieces(text).some((p) => measure(p.s, font) >= along)) return undefined
    const lines = wrap(text, along, (s) => measure(s, font))
    const ink = side ? lines.length * LEAD * font : ((lines.length - 1) * LEAD + 0.92) * font
    return ink <= across ? { lines, font } : undefined
  }
  const down = (text: string, from: number, to: number, step: number) => {
    for (let f = from; f >= to - 1e-6; f -= step) {
      const r = at(text, f)
      if (r) return r
    }
    return undefined
  }
  if (side) return down(title, 9, 4.5, 0.25) ?? { lines: wrap(title, along, (s) => measure(s, 4.5)), font: 4.5 }
  const titles = spineTitles(title)
  for (const t of titles) {
    const r = down(t, spineFont(t), t === titles.at(-1) ? 5.5 : 6.5, 0.5)
    if (r) return r
  }
  const last = titles[titles.length - 1]
  return down(last, 5.5, 4.5, 0.5) ?? { lines: wrap(last, along, (s) => measure(s, 4.5)), font: 4.5 }
}

/** w×h — размер лица в единицах сцены, r — пикселей на единицу. side: коробка стоит лицом, надпись горизонтально. */
export function drawLabel(title: string, w: number, h: number, r: number, side: boolean): HTMLCanvasElement {
  const c = document.createElement('canvas')
  c.width = Math.round(w * r)
  c.height = Math.round(h * r)
  const g = c.getContext('2d')!
  const across = w - (side ? 10.5 : 7)
  const along = h * (side ? 0.5 : 0.62)
  const measure = (s: string, font: number) => {
    g.font = `${font * r}px Kurale`
    return g.measureText(s).width / r
  }
  const { lines, font } = side ? fitLabel(title, across, along, true, measure) : fitLabel(title, along, across, false, measure)
  g.translate(c.width / 2, h * (side ? 0.46 : 0.5) * r)
  if (!side) g.rotate(-Math.PI / 2)
  g.scale(r, r)
  g.font = `${font}px Kurale`
  g.textAlign = 'center'
  g.lineJoin = 'round'
  g.lineWidth = font * 0.05
  // По середине самих букв: от верха заглавных первой строки до основания последней.
  const first = -((lines.length - 1) * LEAD * font) / 2 + 0.3 * font
  const paint = (dx: number, dy: number, color: string) => {
    g.fillStyle = g.strokeStyle = color
    lines.forEach((s, i) => {
      g.fillText(s, dx, first + i * LEAD * font + dy)
      g.strokeText(s, dx, first + i * LEAD * font + dy)
    })
  }
  // Тёмная кромка вниз и вправо на экране; внутри поворота это (-d, d).
  const d = 0.26
  paint(side ? d : -d, d, EDGE)
  paint(0, 0, GOLD)
  return c
}
