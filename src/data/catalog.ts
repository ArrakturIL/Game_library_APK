import type { Game } from './types'

/** Первая буква для разделов картотеки: цифры и знаки — под «#». */
export function letterOf(title: string): string {
  const ch = title.trim().charAt(0).toUpperCase().replace('Ё', 'Е')
  return /\p{L}/u.test(ch) ? ch : '#'
}

/** Разбить отсортированный список на карточки по первой букве. */
export function byLetter(games: Game[]): [string, Game[]][] {
  const out: [string, Game[]][] = []
  for (const g of games) {
    const l = letterOf(g.title)
    const last = out[out.length - 1]
    if (last && last[0] === l) last[1].push(g)
    else out.push([l, [g]])
  }
  return out
}
