import type { Game } from '../data/types'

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

export function boxColors(game: Pick<Game, 'id'>): [string, string] {
  return PALETTE[hash(game.id) % PALETTE.length]
}

export interface PlacedBox {
  game: Game
  /** размер в пикселях сцены */
  w: number
  h: number
}

export interface Cubby {
  kind: 'stack' | 'stand'
  boxes: PlacedBox[]
}

const CUBBY_W = 99
const CUBBY_H = 70

/**
 * Раскладывает игры по ячейкам шкафа: в ячейке либо стопка (коробки лежат), либо коробки стоят.
 * Тип ячейки зависит только от её номера, а размер коробки — только от игры,
 * поэтому новая игра сдвигает соседей, но не перекрашивает шкаф.
 */
export function layoutCubbies(games: Game[]): Cubby[] {
  const cubbies: Cubby[] = []
  let k = 0
  while (k < games.length) {
    const idx = cubbies.length
    const kind: Cubby['kind'] = rand(String(idx), 'cubby') < 0.62 ? 'stack' : 'stand'
    const boxes: PlacedBox[] = []
    if (kind === 'stack') {
      let used = 0
      while (k < games.length) {
        const g = games[k]
        const h = Math.round(12 + rand(g.id, 'h') * 5)
        if (used + h > CUBBY_H && boxes.length) break
        boxes.push({ game: g, h, w: Math.round(CUBBY_W * (0.86 + rand(g.id, 'w') * 0.12)) })
        used += h
        k++
      }
    } else {
      let used = 0
      const h = Math.round(62 + rand(String(idx), 'standh') * 7)
      while (k < games.length) {
        const g = games[k]
        const w = Math.round(17 + rand(g.id, 'w') * 6)
        if (used + w > CUBBY_W - 4 && boxes.length) break
        boxes.push({ game: g, w, h })
        used += w + 1
        k++
      }
    }
    cubbies.push({ kind, boxes })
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
