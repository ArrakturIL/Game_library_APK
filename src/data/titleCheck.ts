/**
 * Раз в сутки (при открытии приложения) отправляем названия игр без номера BGG на проверку опечаток.
 * Предложения хранятся на телефоне; исправляет только человек, по одному нажатию.
 */
import type { Game } from './types'

export interface TitleFixOffer {
  id: string
  from: string
  to: string
}

type Store = Pick<Storage, 'getItem' | 'setItem'>
const AT = 'nastolki:titles-at'
const OFFERS = 'nastolki:title-fixes'
const SKIP = 'nastolki:title-skip'
export const CHECK_EVERY = 86_400_000

const read = <T,>(s: Store, k: string, def: T): T => {
  try {
    return (JSON.parse(s.getItem(k) ?? 'null') as T) ?? def
  } catch {
    return def
  }
}

export function checkDue(now: number, s: Store = localStorage): boolean {
  const at = s.getItem(AT)
  return !at || now - Number(at) >= CHECK_EVERY
}

/** Какие названия отправить: игры без номера BGG, кроме тех, где человек уже сказал «нет». */
export function titlesToCheck(games: Game[], s: Store = localStorage, limit = 150): string[] {
  const skip = new Set(read<string[]>(s, SKIP, []))
  const pick = games.filter((g) => !g.bggId && !skip.has(`${g.id}|${g.title}`)).sort((a, b) => b.updatedAt - a.updatedAt)
  return [...new Set(pick.map((g) => g.title))].slice(0, limit)
}

/** Ответ сервера → предложения для конкретных игр (одно название может быть у нескольких копий). */
export function saveOffers(games: Game[], titles: string[], fixes: { i: number; to: string }[], now: number, s: Store = localStorage) {
  const byTitle = new Map(fixes.map((f) => [titles[f.i], f.to]))
  const offers: TitleFixOffer[] = games.flatMap((g) => (byTitle.has(g.title) ? [{ id: g.id, from: g.title, to: byTitle.get(g.title)! }] : []))
  // Старые непросмотренные предложения не теряем.
  const old = read<TitleFixOffer[]>(s, OFFERS, []).filter((o) => !offers.some((n) => n.id === o.id))
  s.setItem(OFFERS, JSON.stringify([...old, ...offers]))
  s.setItem(AT, String(now))
}

/** Актуальные предложения: игра на месте и название с тех пор не меняли. */
export function currentOffers(games: Game[], s: Store = localStorage, list: TitleFixOffer[] = loadOffers(s)): TitleFixOffer[] {
  const byId = new Map(games.map((g) => [g.id, g]))
  return list.filter((o) => byId.get(o.id)?.title === o.from)
}

export const loadOffers = (s: Store = localStorage) => read<TitleFixOffer[]>(s, OFFERS, [])

/** «Нет, так и задумано» — больше это название этой игры не предлагать. */
export function skipOffer(o: TitleFixOffer, s: Store = localStorage) {
  s.setItem(SKIP, JSON.stringify([...read<string[]>(s, SKIP, []), `${o.id}|${o.from}`]))
  s.setItem(OFFERS, JSON.stringify(read<TitleFixOffer[]>(s, OFFERS, []).filter((x) => x.id !== o.id)))
}

export function dropOffer(id: string, s: Store = localStorage) {
  s.setItem(OFFERS, JSON.stringify(read<TitleFixOffer[]>(s, OFFERS, []).filter((x) => x.id !== id)))
}

export async function fetchFixes(titles: string[]): Promise<{ i: number; to: string }[]> {
  const r = await fetch('/api/titles', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ titles }) })
  if (!r.ok) throw new Error(`titles ${r.status}`)
  return ((await r.json()) as { fixes?: { i: number; to: string }[] }).fixes ?? []
}
