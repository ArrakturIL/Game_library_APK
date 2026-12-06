import type { Game } from '../data/types'
import { cachedCoverColor, inkFor } from '../data/coverColor'

/** Стабильный хеш строки (FNV-1a), чтобы вид коробки не менялся между запусками. */
export function hash(s: string): number {
  let h = 0x811c9dc5
  for (let i = 0; i < s.length; i++) {
    h ^= s.charCodeAt(i)
    h = Math.imul(h, 0x01000193)
  }
  return h >>> 0
}

/** Псевдослучайное число 0..1 из строки и «соли». */
export function rand(key: string, salt: string): number {
  return hash(`${salt}:${key}`) / 0xffffffff
}

/** [цвет коробки, цвет надписи] — палитра из прототипа. */
const PALETTE: [string, string][] = [
  ['#9B1D20', '#F7E6C4'], ['#173A5E', '#F2D27A'], ['#EDE4CF', '#2B2118'], ['#1F5A40', '#F3E6C4'],
  ['#E0922A', '#2A1608'], ['#26262B', '#EBC765'], ['#5E2D73', '#F6E7C8'], ['#B8461C', '#FFF1D6'],
  ['#0F5F68', '#F8E7B8'], ['#F0C232', '#3A1D0A'], ['#6E1A33', '#F3D9A4'], ['#C8D2D9', '#1B2833'],
]

export function boxColors(game: Pick<Game, 'id'> & { coverUrl?: string }): [string, string] {
  // Есть обложка — корешок в её цвет (владелец: «цвета корешков подстраивать под игры»), иначе палитра.
  const c = cachedCoverColor(game.coverUrl)
  if (c) return [c, inkFor(c)]
  return PALETTE[hash(game.id) % PALETTE.length]
}

export interface PlacedBox {
  game: Game
  /** размер в пикселях сцены */
  w: number
  h: number
}

export interface Cubby {
  boxes: PlacedBox[]
}

const CUBBY_W = 99
/** Все коробки одной высоты и стоят ровно: порядок важнее реализма (владелец, 05.12). */
export const BOX_H = 64

/**
 * Раскладывает игры по ячейкам шкафа слева направо, сверху вниз, в том порядке, в каком они пришли (по алфавиту).
 * Каждая коробка стоит вертикально, корешком к нам. Толщина коробки зависит только от самой игры,
 * поэтому новая игра сдвигает соседей, но не меняет их вид.
 */
export function layoutCubbies(games: Game[]): Cubby[] {
  const cubbies: Cubby[] = []
  let k = 0
  while (k < games.length) {
    const boxes: PlacedBox[] = []
    let used = 0
    while (k < games.length) {
      const g = games[k]
      const w = Math.round(21 + rand(g.id, 'w') * 6)
      if (used + w > CUBBY_W - 4 && boxes.length) break
      boxes.push({ game: g, w, h: BOX_H })
      used += w + 1
      k++
    }
    cubbies.push({ boxes })
  }
  return cubbies
}

/** Пары ячеек = ряды шкафа. Пустой шкаф всё равно показывает 4 пустых ряда. */
export function rowsOf(cubbies: Cubby[], minRows = 4): Cubby[][] {
  const rows: Cubby[][] = []
  for (let i = 0; i < cubbies.length; i += 2) rows.push(cubbies.slice(i, i + 2))
  while (rows.length < minRows) rows.push([])
  return rows
}
