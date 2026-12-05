/** Похожие названия: ловим опечатки («Каркасон» ↔ «Каркассон»), но не разные игры. */
import { normTitle } from './types'

export function distance(a: string, b: string): number {
  if (a === b) return 0
  const prev = Array.from({ length: b.length + 1 }, (_, j) => j)
  for (let i = 1; i <= a.length; i++) {
    let diag = prev[0]
    prev[0] = i
    for (let j = 1; j <= b.length; j++) {
      const up = prev[j]
      prev[j] = Math.min(prev[j] + 1, prev[j - 1] + 1, diag + (a[i - 1] === b[j - 1] ? 0 : 1))
      diag = up
    }
  }
  return prev[b.length]
}

/** Сколько правок считаем опечаткой: 1–2 буквы, у длинных названий до четверти длины (но не больше 4). */
export const typoLimit = (title: string) => Math.min(4, Math.max(2, Math.floor(normTitle(title).length / 4)))

/** Похожи ли названия как «одно и то же с опечаткой». Одинаковые (без учёта регистра и ё) — тоже похожи. */
export function isTypoOf(a: string, b: string): boolean {
  const x = normTitle(a)
  const y = normTitle(b)
  if (x === y) return true
  if (Math.min(x.length, y.length) < 4) return false
  return distance(x, y) <= typoLimit(x.length > y.length ? x : y)
}

/** Ближайшая игра с похожим названием (не точным — точные ищутся раньше). */
export function findSimilar<G extends { title: string; bggId?: number }>(games: G[], names: string[], bggId?: number): G | undefined {
  let best: { g: G; d: number } | undefined
  for (const g of games) {
    if (bggId && g.bggId && g.bggId !== bggId) continue
    for (const n of names) {
      if (!isTypoOf(g.title, n)) continue
      const d = distance(normTitle(g.title), normTitle(n))
      if (!best || d < best.d) best = { g, d }
    }
  }
  return best?.g
}
