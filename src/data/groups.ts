/**
 * Серии и дополнения.
 * - Серия: самостоятельные игры одной линейки (Архитекторы, Виконты, Паладины Западного королевства).
 *   На полке каждая своей коробкой, в картотеке — одной стопкой под буквой серии.
 * - Дополнение без самостоятельной игры: своей коробки нет, в фильтры и «во что сыграть» не попадает,
 *   видно в основной игре. Если основной игры в списке нет, дополнение показывается как обычная игра.
 */
import { letterOf } from './catalog'
import type { Game } from './types'

const byTitle = (a: { title: string }, b: { title: string }) => a.title.localeCompare(b.title, 'ru', { numeric: true, sensitivity: 'base' })
export const seriesKey = (name: string) => name.trim().toLowerCase().replace(/ё/g, 'е').replace(/\s+/g, ' ')

/** Дополнения по id основной игры (только те, у кого основная игра есть в списке). */
export function dlcByBase(list: Game[]): Map<string, Game[]> {
  const ids = new Set(list.map((g) => g.id))
  const m = new Map<string, Game[]>()
  for (const g of list) {
    if (!g.expansionOf || g.expansionOf === g.id || !ids.has(g.expansionOf)) continue
    const arr = m.get(g.expansionOf)
    if (arr) arr.push(g)
    else m.set(g.expansionOf, [g])
  }
  for (const arr of m.values()) arr.sort(byTitle)
  return m
}

/** Игры со своей коробкой: всё, кроме дополнений, чья основная игра есть в списке. */
export function withoutDlc(list: Game[]): Game[] {
  const ids = new Set(list.map((g) => g.id))
  return list.filter((g) => !g.expansionOf || g.expansionOf === g.id || !ids.has(g.expansionOf))
}

export interface Entry {
  game: Game
  dlc: Game[]
}
export type CatalogItem =
  | { kind: 'game'; title: string; entry: Entry }
  | { kind: 'series'; key: string; title: string; entries: Entry[] }

/**
 * Карточки картотеки: игра (с её дополнениями) или стопка серии.
 * shown — какие игры показать (поиск/фильтры), undefined = все; серия из одной видимой игры — обычная карточка.
 */
export function catalogItems(list: Game[], shown?: Set<string>): CatalogItem[] {
  const dlc = dlcByBase(list)
  const series = new Map<string, { title: string; entries: Entry[] }>()
  const items: CatalogItem[] = []
  for (const g of withoutDlc(list)) {
    if (shown && !shown.has(g.id)) continue
    const entry = { game: g, dlc: dlc.get(g.id) ?? [] }
    const name = g.series?.trim()
    if (!name) {
      items.push({ kind: 'game', title: g.title, entry })
      continue
    }
    const k = seriesKey(name)
    const s = series.get(k)
    if (s) s.entries.push(entry)
    else series.set(k, { title: name, entries: [entry] })
  }
  for (const [key, s] of series) {
    if (s.entries.length === 1) items.push({ kind: 'game', title: s.entries[0].game.title, entry: s.entries[0] })
    else items.push({ kind: 'series', key, title: s.title, entries: s.entries.sort((a, b) => byTitle(a.game, b.game)) })
  }
  return items.sort(byTitle)
}

const rank = (l: string) => (l === '#' ? 0 : l === 'A–Z' ? 2 : 1)

/** Разложить карточки по буквам, как byLetter для игр: серия — под буквой своего названия. */
export function itemsByLetter(items: CatalogItem[]): [string, CatalogItem[]][] {
  const map = new Map<string, CatalogItem[]>()
  for (const it of items) {
    const l = letterOf(it.title)
    const arr = map.get(l)
    if (arr) arr.push(it)
    else map.set(l, [it])
  }
  return [...map.entries()].sort((a, b) => rank(a[0]) - rank(b[0]) || a[0].localeCompare(b[0], 'ru'))
}

/* ---------- Подсказки по BGG ---------- */

/** Что BGG знает об игре: серии, дополнение ли это и к каким играм. */
export interface BggLinks {
  series: string[]
  expands: number[]
  isExpansion: boolean
}

export type Suggestion =
  | { kind: 'series'; key: string; name: string; games: Game[] }
  | { kind: 'dlc'; key: string; base: Game; dlc: Game[] }

const TRIM = /^[\s:.,;—–-]+|[\s:.,;—–-]+$/g

/** Общая часть названий (по словам, с начала или с конца): «Западного королевства», «Андор». */
export function commonTitle(titles: string[]): string | undefined {
  if (titles.length < 2) return undefined
  const words = titles.map((t) => t.split(/\s+/).filter(Boolean))
  const same = (a: string, b: string) => a.replace(TRIM, '').toLowerCase() === b.replace(TRIM, '').toLowerCase()
  const run = (fromEnd: boolean) => {
    const out: string[] = []
    for (let i = 0; ; i++) {
      const w = words.map((ws) => ws[fromEnd ? ws.length - 1 - i : i])
      if (w.some((x) => x === undefined) || !w.every((x) => same(x!, w[0]!))) break
      out.push(w[0]!)
    }
    return (fromEnd ? out.reverse() : out).join(' ').replace(TRIM, '')
  }
  const best = [run(false), run(true)].sort((a, b) => b.length - a.length)[0]
  if (best.length < 3) return undefined
  return best.charAt(0).toUpperCase() + best.slice(1)
}

/** Название серии BGG без издателя в скобках: «West Kingdom Trilogy (Garphill Games)» → «West Kingdom Trilogy». */
const bggSeriesName = (s: string) => s.replace(/\s*\([^)]*\)\s*$/, '').trim()

/**
 * Что предложить собрать. Только свои игры (чужие в общей библиотеке не правим).
 * dismissed — ключи подсказок, от которых отказались («Не надо»).
 */
export function suggestGroups(mine: Game[], links: Map<number, BggLinks>, dismissed: Set<string>): Suggestion[] {
  const out: Suggestion[] = []
  const byBgg = new Map<number, Game>()
  for (const g of mine) if (g.bggId && !links.get(g.bggId)?.isExpansion && !byBgg.has(g.bggId)) byBgg.set(g.bggId, g)

  // Дополнения к играм, которые есть на полках.
  const dlc = new Map<string, { base: Game; dlc: Game[] }>()
  for (const g of mine) {
    const l = g.bggId ? links.get(g.bggId) : undefined
    if (!l?.isExpansion || g.expansionOf) continue
    const base = l.expands.map((id) => byBgg.get(id)).find((b): b is Game => !!b && b.id !== g.id)
    if (!base) continue
    const d = dlc.get(base.id)
    if (d) d.dlc.push(g)
    else dlc.set(base.id, { base, dlc: [g] })
  }
  for (const { base, dlc: list } of dlc.values()) {
    list.sort(byTitle)
    out.push({ kind: 'dlc', key: `dlc:${base.id}:${list.map((g) => g.id).sort().join(',')}`, base, dlc: list })
  }

  // Серии: две и больше самостоятельных игры одной серии BGG, ещё не собранные в одну стопку.
  const series = new Map<string, Game[]>()
  for (const g of byBgg.values()) {
    if (g.expansionOf) continue
    for (const s of links.get(g.bggId!)?.series ?? []) {
      const arr = series.get(s)
      if (arr) arr.push(g)
      else series.set(s, [g])
    }
  }
  for (const [bggName, games] of series) {
    if (games.length < 2) continue
    const names = new Set(games.map((g) => (g.series ? seriesKey(g.series) : '')))
    if (names.size === 1 && !names.has('')) continue
    games.sort(byTitle)
    const name = games.find((g) => g.series)?.series ?? commonTitle(games.map((g) => g.title)) ?? bggSeriesName(bggName)
    out.push({ kind: 'series', key: `series:${bggName}:${games.map((g) => g.id).sort().join(',')}`, name, games })
  }
  return out.filter((s) => !dismissed.has(s.key))
}
