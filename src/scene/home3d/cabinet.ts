/** Шкаф и раскладка 3D-комнаты: перенос HomeCabinet.kt, HomeArtBounds.kt и RoomLayout.kt. Единицы — пиксели сцены. */
import type { Rect } from './projection'

export const ROW = 91.93
const BOX_BOTTOM = 10.5
const WINDOW_TOP = 41.65
export const SPINE_H = 76
export const CUBBY_W = 112
export const GUTTER = 6
/** Ряд из четырёх коробок занимает ячейку целиком, более короткий стоит у левой стенки. */
export const RUN = CUBBY_W - 2 * GUTTER
export const SIDE_W = 54
export const SIDE_BOX: [number, number] = [47, 62]
/** Ниша достаточно глубокая, чтобы стойки затеняли коробки. */
const CUBBY_DEPTH = 0.5
/** От последней полки до линии, которую наверняка закрывает цоколь. */
const PLINTH_HIDES = 14

export const cubbyLeft = (column: number) => [18, 80, 198, 318][column] ?? 318
/** Где начинается ряд коробок, от левого края окна шкафа (окно стоит на 79,7). */
export const spineStart = (column: number) => cubbyLeft(column + 1) + GUTTER - 79.7
export const railTop = (row: number) => WINDOW_TOP + ROW * (row + 1) - BOX_BOTTOM

/** Высота окна со строками: последняя полка видна целиком. */
export const windowHeight = (rows: number) => ROW * rows - BOX_BOTTOM + 1

/** Ширины коробок одной ячейки. Четыре коробки растягиваем на всю ячейку, меньше — оставляем как есть. */
export function runWidths(natural: number[]): number[] {
  if (natural.length !== 4) return natural
  const free = RUN - (natural.length - 1)
  const total = natural.reduce((a, b) => a + b, 0)
  return natural.map((w) => (w / total) * free)
}

/** Где висит лампа ячейки относительно середины каждой коробки. */
export function lampOffsets(widths: number[]): number[] {
  let x = 0
  return widths.map((w) => {
    const dx = CUBBY_W / 2 - GUTTER - (x + w / 2)
    x += w + 1
    return dx
  })
}

export interface Draw {
  node: string
  rect: Rect
  z: number
  depth: number
  light?: number
  angle?: number
  lit?: boolean
  /** место, которое не описать прямоугольником: матрица по столбцам */
  model?: number[]
}

type Place = (x: number, y: number, w: number, h: number) => Rect

/** Фасад, стойки и боковые ячейки: всё, что в шкафу не двигается. */
export function cabinetFrame(rows: number, at: Place): Draw[] {
  const out: Draw[] = []
  const last = railTop(rows - 1) + 1
  for (let row = 0; row < rows; row++) {
    const ledge = railTop(row)
    for (let side = 0; side < 2; side++) {
      out.push({ node: `Cubby_${row * 2 + side}`, rect: at(cubbyLeft(side * 3), ledge - 89, SIDE_W, ROW), z: 0.12, depth: CUBBY_DEPTH, lit: true })
      out.push({ node: `Beam_${7 + row * 2 + side}`, rect: at(side === 0 ? 16 : 314, ledge, 60, 7), z: 0.15, depth: 0.072, lit: true })
    }
  }
  const uprights = [[8, 10], [72, 8], [192, 6], [310, 8], [372, 10]]
  uprights.forEach(([x, w], i) => out.push({ node: `Beam_${i}`, rect: at(x, 27, w, last - 23), z: 0.17, depth: 0.12, lit: true }))
  out.push({ node: 'Beam_5', rect: at(4, 14, 382, 22), z: 0.19, depth: 0.16, lit: true })
  // Латунные таблички «Любимые» и «Частые» прикручены под карнизом.
  for (let side = 0; side < 2; side++) out.push({ node: `Sign_${side}`, rect: at(cubbyLeft(side * 3) - 1.5, 18.2, 57, 17.5), z: 0.222, depth: 0.03, lit: true })
  out.push({ node: 'Beam_6', rect: at(6, last, 378, 17), z: 0.19, depth: 0.16, lit: true })
  return out
}

/** Между серединой карниза и серединой цоколя: всё, что едет, видно только здесь (в APK это делают маски). */
export const slideWindow = (rows: number): [top: number, bottom: number] => [25, railTop(rows - 1) + 10]

/** Средние полки, уехавшие на slide пикселей к следующему ряду: едут вместе с коробками. */
export function slidingShelves(rows: number, slide: number, at: Place): Draw[] {
  const out: Draw[] = []
  const count = slide > 0.01 ? rows + 1 : rows
  const foot = railTop(rows - 1) + PLINTH_HIDES
  for (let row = 0; row < count; row++) {
    const ledge = railTop(row) - slide
    for (let c = 0; c < 2; c++)
      out.push({ node: `Cubby_${8 + row * 2 + c}`, rect: at(cubbyLeft(c + 1), ledge - 89, CUBBY_W, Math.min(ROW, foot - ledge + 89)), z: 0.12, depth: CUBBY_DEPTH, lit: true })
    if (ledge + 7 <= foot) out.push({ node: `Beam_${15 + row}`, rect: at(72, ledge, 246, 7), z: 0.15, depth: 0.072, lit: true })
  }
  return out
}

const ART: Record<string, [number, number, number, number, number, number]> = {
  Plaque: [800, 258, 2, 1, 792, 236],
  Medal: [200, 191, 7, 1, 194, 189],
  Meeple: [400, 396, 67, 47, 331, 352],
  Hourglass: [400, 394, 111, 4, 292, 371],
  Weight: [400, 395, 86, 27, 315, 373],
  Age: [400, 363, 44, 1, 365, 311],
  Cards: [400, 403, 21, 34, 390, 358],
  Die: [400, 408, 73, 62, 332, 356],
  Drawer: [400, 307, 3, 10, 397, 296],
  RoundButton: [220, 221, 12, 9, 209, 210],
  Pin: [47, 53, 2, 2, 45, 52],
  Quill: [189, 300, 6, 2, 187, 293],
}
/** Эти двое растянуты на всё своё место, как их картинки. */
const STRETCHED: typeof ART = { Nameplate: [900, 146, 4, 4, 895, 143], Note: [600, 780, 2, 2, 598, 778] }

/** Модели обрезаны по рисунку: возвращаем место самого предмета внутри рамки картинки. */
export function artBounds(node: string, box: Rect, line = true): Rect {
  const whole = STRETCHED[node]
  if (whole) {
    const [w, h, l, t, r, b] = whole
    return { x: box.x + (box.w * l) / w, y: box.y + (box.h * t) / h, w: (box.w * (r - l)) / w, h: (box.h * (b - t)) / h }
  }
  const key = node === 'Played' || node === 'Owner' ? 'Medal' : node.replace(/_\d+$/, '')
  const s = ART[key]
  if (!s) return box
  const k = Math.min(box.w / s[0], box.h / s[1])
  const x = box.x + box.w / 2 - (s[0] * k) / 2
  const y = box.y + box.h / 2 - (s[1] * k) / 2
  // Плитка стоит на углу: опускаем, пока её середина не встанет вровень с остальными.
  const seat = line && key === 'Age' ? box.h * 0.165 : 0
  return { x: x + s[2] * k, y: y + s[3] * k + seat, w: (s[4] - s[2]) * k, h: (s[5] - s[3]) * k }
}

export interface Stage { h: number; top: number; mid: number; midSel: number; bot: number; cutRows: number }

/** Стол в покое и под открытой игрой. */
export const tableRect = (s: Stage): Rect => ({ x: -85, y: 512 + s.mid - s.cutRows * ROW, w: 560, h: 191.2 })
export const focusedTable = (s: Stage): Rect => ({ x: -365, y: 304 + s.midSel, w: 1120, h: 382.4 })
export const cabinetTop = (s: Stage) => 84 + s.mid
