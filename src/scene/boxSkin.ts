/** Картинки граней коробки, рисованные кодом (BoxSkin.kt): название на крышке без обложки, цвет коробки, корешок с тиснением. */
import { wrap, pieces } from './home3d/chestLabel'
import { foilInk, spineTitles } from './fit'
import lidUrl from '../assets/scene/box_lid.webp'
import frontUrl from '../assets/scene/box_front.webp'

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
function title(g: CanvasRenderingContext2D, text: string, color: string, { cx, cy, w, h, from, to, k }: Fit, foil = false) {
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
  if (foil) {
    const e = f * k * 0.035
    paint(e * 1.4, 'rgba(0,0,0,.7)', e)
    paint(0, color, e)
  } else paint(0, color, 0)
  g.restore()
}

/** Рисованная коробка без обложки (прежний box_blank.webp, развёрнутый в плоские грани): крышка и бок. */
export interface BlankArt { lid: HTMLImageElement; front: HTMLImageElement }
const load = async (src: string) => {
  const i = new Image()
  i.src = src
  await i.decode()
  return i
}
let art: Promise<BlankArt> | undefined
export const blankArt = () => (art ??= Promise.all([load(lidUrl), load(frontUrl)]).then(([lid, front]) => ({ lid, front })))

/** Рисунок, подкрашенный цветом игры, как было на прежней коробке. */
function drawn(w: number, h: number, img: HTMLImageElement | undefined, tint: string) {
  const [c, g] = canvas(w, h)
  g.fillStyle = '#EBD0A6'
  g.fillRect(0, 0, w, h)
  if (img) g.drawImage(img, 0, 0, w, h)
  g.globalCompositeOperation = 'multiply'
  g.globalAlpha = 0.4
  g.fillStyle = tint
  g.fillRect(0, 0, w, h)
  g.globalCompositeOperation = 'source-over'
  g.globalAlpha = 1
  return [c, g] as const
}

/** Крышка без обложки: золотая рамка, картуш с названием, тиснёные кубики и карты. */
export function blankLid(w: number, h: number, text: string, tint: string, img?: BlankArt) {
  const [c, g] = drawn(w, h, img?.lid, tint)
  g.shadowColor = 'rgba(255,245,220,.7)'
  g.shadowOffsetY = w / 165
  title(g, text, '#5A2C0C', { cx: w / 2, cy: h * 0.485, w: w * 0.6, h: h * 0.27, from: placeholder(text.length), to: 8, k: w / 165 })
  g.shadowColor = 'transparent'
  edge(g, 0.2)
  return c
}

/** Бок той же коробки, со швом крышки. */
export function blankSide(w: number, h: number, tint: string, img?: BlankArt) {
  // Картинка лежит швом вдоль длинной стороны; у боковых граней длинная сторона — вертикальная.
  if (h > w) {
    const flat = blankSide(h, w, tint, img)
    const [c, g] = canvas(w, h)
    g.translate(w, 0)
    g.rotate(Math.PI / 2)
    g.drawImage(flat, 0, 0)
    return c
  }
  const [c, g] = drawn(w, h, img?.front, tint)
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

/** Корешок: название золотом вдоль длинной стороны, шов крышки на четверти. */
export function spine(w: number, h: number, face: string, ink: string, text: string) {
  const [c, g] = canvas(w, h)
  const fill = g.createLinearGradient(0, 0, 0, h)
  fill.addColorStop(0, face)
  fill.addColorStop(0.5, face)
  fill.addColorStop(1, mix(face, 0.25))
  g.fillStyle = fill
  g.fillRect(0, 0, w, h)
  g.fillStyle = 'rgba(0,0,0,.43)'
  g.fillRect(w * 0.26 - w / 340, 0, w / 170, h)
  title(g, text, foilInk(ink) ? '#EBC97A' : '#7E5214', { cx: w * 0.48, cy: h / 2, w: w * 0.78, h: h * 0.8, from: 9.5, to: 5.5, k: h / 21 }, true)
  edge(g, 0.47)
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
