/** Картинки граней коробки, рисованные кодом (BoxSkin.kt): название на крышке без обложки, цвет коробки, корешок с тиснением. */
import { wrap, pieces } from './home3d/chestLabel'
import { spineTitles } from './fit'
import lidUrl from '../assets/scene/box_lid.webp'
import { bakeChest } from './home3d/chestMaps'
import { drawLabel } from './home3d/chestLabel'
import { hash } from './layout'

const placeholder = (n: number) => (n <= 10 ? 17 : n <= 18 ? 15 : n <= 26 ? 13 : 11.5)

function canvas(w: number, h: number): [HTMLCanvasElement, CanvasRenderingContext2D] {
  const c = document.createElement('canvas')
  c.width = Math.max(1, Math.round(w))
  c.height = Math.max(1, Math.round(h))
  return [c, c.getContext('2d')!]
}
const mix = (c: string, k: number) => {
  const n = parseInt(c.slice(1), 16)
  return `rgb(${[n >> 16, (n >> 8) & 255, n & 255].map((v) => Math.round(v * (1 - k))).join(',')})`
}
/** Тёмный обжатый край по кругу: у коробки видны углы. */
function edge(g: CanvasRenderingContext2D, alpha: number) {
  const { width: w, height: h } = g.canvas
  const l = (w > h ? w : h) / 170
  g.lineWidth = l
  g.strokeStyle = `rgba(21,13,7,${alpha})`
  g.strokeRect(l / 2, l / 2, w - l, h - l)
}

interface Fit { cx: number; cy: number; w: number; h: number; from: number; to: number; k: number }

/** Название целыми словами, не больше трёх строк; длинное — мельче, а совсем длинное — без подзаголовка. */
function title(g: CanvasRenderingContext2D, text: string, color: string, { cx, cy, w, h, from, to, k }: Fit) {
  const measure = (f: number) => {
    g.font = `${f * k}px Kurale`
    return (s: string) => g.measureText(s).width
  }
  const at = (t: string, f: number) => {
    const m = measure(f)
    const lines = wrap(t, w, m)
    return lines.length <= 3 && lines.length * 1.05 * f * k <= h && pieces(t).every((p) => m(p.s) < w) ? lines : undefined
  }
  const titles = spineTitles(text)
  let pick: { lines: string[]; f: number } | undefined
  for (const t of titles) {
    for (let f = from; f >= to && !pick; f -= 0.5) {
      const lines = at(t, f)
      if (lines) pick = { lines, f }
    }
    if (pick) break
  }
  const last = titles[titles.length - 1]
  pick ??= { lines: wrap(last, w, measure(to)).slice(0, 3), f: to }
  const { lines, f } = pick
  g.save()
  g.beginPath()
  g.rect(cx - w / 2, cy - h / 2, w, h)
  g.clip()
  g.font = `${f * k}px Kurale`
  g.textAlign = 'center'
  g.lineJoin = 'round'
  const step = 1.05 * f * k
  const first = cy - ((lines.length - 1) * step) / 2 + 0.3 * f * k
  const paint = (d: number, c: string, line: number) => {
    g.fillStyle = g.strokeStyle = c
    g.lineWidth = line
    lines.forEach((s, i) => {
      g.fillText(s, cx + d, first + i * step + d)
      if (line) g.strokeText(s, cx + d, first + i * step + d)
    })
  }
  paint(0, color, 0)
  g.restore()
}

/** Прежний рисунок коробки без обложки (box_blank.webp), крышка развёрнута в плоскость. */
let art: Promise<HTMLImageElement> | undefined
export const blankArt = () => (art ??= (async () => {
  const i = new Image()
  i.src = lidUrl
  await i.decode()
  return i
})())

/** Крышка без обложки: золотая рамка, картуш с названием, тиснёные кубики и карты. */
export function blankLid(w: number, h: number, text: string, tint: string, img?: HTMLImageElement) {
  const [c, g] = canvas(w, h)
  g.fillStyle = '#EBD0A6'
  g.fillRect(0, 0, w, h)
  g.imageSmoothingQuality = 'high'
  if (img) g.drawImage(img, 0, 0, w, h)
  // Цвет игры, как на прежней коробке
  g.globalCompositeOperation = 'multiply'
  g.globalAlpha = 0.4
  g.fillStyle = tint
  g.fillRect(0, 0, w, h)
  g.globalCompositeOperation = 'source-over'
  g.globalAlpha = 1
  g.shadowColor = 'rgba(255,245,220,.7)'
  g.shadowOffsetY = w / 165
  title(g, text, '#5A2C0C', { cx: w / 2, cy: h * 0.485, w: w * 0.6, h: h * 0.27, from: placeholder(text.length), to: 8, k: w / 165 })
  g.shadowColor = 'transparent'
  edge(g, 0.2)
  return c
}

/** Обложка ещё грузится: цвет коробки и название в тонкой рамке. */
export function printed(w: number, h: number, face: string, ink: string, text: string) {
  const [c, g] = canvas(w, h)
  g.fillStyle = face
  g.fillRect(0, 0, w, h)
  g.globalAlpha = 0.7
  g.strokeStyle = ink
  g.lineWidth = w / 205
  g.strokeRect(w * 0.06, h * 0.06, w * 0.88, h * 0.88)
  g.globalAlpha = 1
  title(g, text, ink, { cx: w / 2, cy: h / 2, w: w * 0.76, h: h * 0.5, from: placeholder(text.length), to: 9, k: w / 210 })
  edge(g, 0.47)
  return c
}

/** Высота корешка на полке: от неё считаются размеры уголков и букв. */
const SHELF_H = 76

/** Готовые доски: печь дорого, а шрифт и обложка догружаются уже после первого показа. */
const boards = new Map<string, HTMLCanvasElement>()
function board(w: number, h: number, r: number, face: string, text: string, bare: boolean) {
  const key = `${w}|${h}|${face}|${bare}|${text}`
  let c = boards.get(key)
  if (!c) {
    let g: CanvasRenderingContext2D
    ;[c, g] = canvas(w, h)
    g.putImageData(new ImageData(bakeChest({ seed: hash(text), color: parseInt(face.slice(1, 7), 16), w, h, r, lampDx: 0, bare }), w, h), 0, 0)
    if (boards.size >= 6) boards.delete(boards.keys().next().value!)
    boards.set(key, c)
  }
  return c
}

/** Бок окованного сундука, тот же, что стоит на полке; с названием — корешок. Длинная сторона лежит вдоль w. */
export function chestSide(w: number, h: number, face: string, text: string, label: boolean) {
  // Голые бока видны вскользь и только в полёте: им хватает половины точек.
  const k = label ? 1 : 0.5
  const cw = Math.max(1, Math.round(h * k)), ch = Math.max(1, Math.round(w * k))
  const r = ch / SHELF_H
  const up = board(cw, ch, r, face, text, !label)
  // На полке корешок стоит, на столе лежит: верх уходит вправо, название читается слева направо.
  const [c, g] = canvas(ch, cw)
  g.translate(ch, 0)
  g.rotate(Math.PI / 2)
  g.drawImage(up, 0, 0)
  if (label) g.drawImage(drawLabel(text, cw / r, SHELF_H, r, false), 0, 0, cw, ch)
  return c
}

export function plain(w: number, h: number, face: string) {
  const [c, g] = canvas(w, h)
  const fill = g.createLinearGradient(0, 0, w, 0)
  fill.addColorStop(0, face)
  fill.addColorStop(1, mix(face, 0.18))
  g.fillStyle = fill
  g.fillRect(0, 0, w, h)
  edge(g, 0.47)
  return c
}
