/**
 * Раз в сутки (при открытии приложения) отправляем названия игр без номера BGG на проверку опечаток.
 * Предложения хранятся на телефоне; исправляет только человек, по одному нажатию.
 */
import type { Game } from './types'
import type { GameInfo } from '../server/gameInfo'

/** Что ИИ может дописать в пустые поля. */
export type Fill = Omit<GameInfo, 'ruTitle'> & { year?: number; coverUrl?: string }
const FILL_KEYS = ['year', 'coverUrl', 'minPlayers', 'maxPlayers', 'minMinutes', 'maxMinutes', 'minAge', 'complexity'] as const

export interface TitleFixOffer {
  id: string
  from: string
  /** исправленное название, если ИИ видит опечатку */
  to?: string
  /** чем заполнить пустые поля */
  fill?: Fill
}

/** Оставить только то, чего у игры нет (вписанное человеком не трогаем). */
export function onlyEmpty(g: Pick<Game, 'categories' | (typeof FILL_KEYS)[number]>, info: Fill | null | undefined): Fill | undefined {
  if (!info) return undefined
  const out: Fill = {}
  for (const k of FILL_KEYS) if (g[k] === undefined && info[k] !== undefined) (out as Record<string, unknown>)[k] = info[k]
  if (!g.categories?.length && info.categories?.length) out.categories = info.categories
  return Object.keys(out).length ? out : undefined
}

/** Игре не хватает хотя бы двух параметров — стоит спросить ИИ. */
export const needsFill = (g: Game) =>
  [g.minPlayers, g.minMinutes, g.minAge, g.complexity, g.categories?.length ? 1 : undefined].filter((v) => v === undefined).length >= 2

/** Какие игры дозаполнить в этот раз (по одной просьбе к ИИ на игру, ответы кэшируются на сервере). */
export function fillCandidates(games: Game[], s: Store = localStorage, limit = 40): Game[] {
  const skip = new Set(read<string[]>(s, SKIP, []))
  const have = new Set(read<TitleFixOffer[]>(s, OFFERS, []).filter((o) => o.fill).map((o) => o.id))
  return games.filter((g) => needsFill(g) && !skip.has(`${g.id}|${g.title}`) && !have.has(g.id)).slice(0, limit)
}

/** Что записать в игру по «Применить». */
export function offerPatch(g: Game, o: TitleFixOffer): Partial<Game> {
  return { ...(o.to ? { title: o.to } : {}), ...(onlyEmpty(g, o.fill) ?? {}) }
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
export function saveOffers(
  games: Game[],
  titles: string[],
  fixes: { i: number; to: string }[],
  now: number,
  s: Store = localStorage,
  fills: Record<string, Fill> = {},
) {
  const byTitle = new Map(fixes.map((f) => [titles[f.i], f.to]))
  const offers: TitleFixOffer[] = games.flatMap((g) => {
    const to = byTitle.get(g.title)
    const fill = fills[g.id]
    return to || fill ? [{ id: g.id, from: g.title, ...(to ? { to } : {}), ...(fill ? { fill } : {}) }] : []
  })
  // Старые непросмотренные предложения не теряем.
  const old = read<TitleFixOffer[]>(s, OFFERS, []).filter((o) => !offers.some((n) => n.id === o.id))
  s.setItem(OFFERS, JSON.stringify([...old, ...offers]))
  s.setItem(AT, String(now))
}

/** Актуальные предложения: игра на месте и название с тех пор не меняли. */
export function currentOffers(games: Game[], s: Store = localStorage, list: TitleFixOffer[] = loadOffers(s)): TitleFixOffer[] {
  const byId = new Map(games.map((g) => [g.id, g]))
  return list.flatMap((o) => {
    const g = byId.get(o.id)
    if (!g || g.title !== o.from) return []
    const fill = onlyEmpty(g, o.fill) // человек мог уже заполнить сам
    return o.to || fill ? [{ ...o, fill }] : []
  })
}

/** Проверить ещё раз при ближайшем случае (например, сразу после импорта). */
export function resetCheck(s: Pick<Storage, 'removeItem'> = localStorage) {
  s.removeItem(AT)
}

/** Игры с номером BGG, у которых нет обложки или параметров: их дополнит BGG (когда подключён токен). */
export const bggFillCandidates = (games: Game[], s: Store = localStorage, limit = 100) => {
  const skip = new Set(read<string[]>(s, SKIP, []))
  return games.filter((g) => g.bggId && (!g.coverUrl || needsFill(g)) && !skip.has(`${g.id}|${g.title}`)).slice(0, limit)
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
