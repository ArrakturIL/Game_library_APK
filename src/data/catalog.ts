import type { Game } from './types'

/** Раздел для латиницы: одна вкладка, чтобы латинская A не путалась с русской А. */
export const LATIN = 'A–Z'

/** Первая буква для разделов картотеки: цифры и знаки — под «#», вся латиница — под «A–Z». */
export function letterOf(title: string): string {
  const ch = title.trim().charAt(0).toUpperCase().replace('Ё', 'Е')
  if (/\p{Script=Latin}/u.test(ch)) return LATIN
  return /\p{L}/u.test(ch) ? ch : '#'
}

const rank = (l: string) => (l === '#' ? 0 : l === LATIN ? 2 : 1)

/** Разбить отсортированный список на разделы по первой букве: «#», потом кириллица по порядку, латиница в конце. */
export function byLetter(games: Game[]): [string, Game[]][] {
  const map = new Map<string, Game[]>()
  for (const g of games) {
    const l = letterOf(g.title)
    const list = map.get(l)
    if (list) list.push(g)
    else map.set(l, [g])
  }
  return [...map.entries()].sort((a, b) => rank(a[0]) - rank(b[0]) || a[0].localeCompare(b[0], 'ru'))
}
