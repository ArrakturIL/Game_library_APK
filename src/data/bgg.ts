/**
 * BoardGameGeek и штрихкоды со стороны телефона: запросы к нашему /api и перевод игры BGG в карточку «Настолок».
 */
import type { BggHit, BggOwned, BggThing } from '../server/bggXml'
import type { BarcodeInfo } from '../server/lookup'
import type { GameInfo } from '../server/gameInfo'
import { normTitle, type Game, type NewGame } from './types'

export type { BggHit, BggOwned, BggThing, BarcodeInfo }

/** Ошибка поиска. off = поиск в BGG ещё не подключён (нет токена на сервере). */
export class LookupError extends Error {
  off: boolean
  constructor(message: string, off = false) {
    super(message)
    this.off = off
  }
}

async function get<T>(path: string, signal?: AbortSignal): Promise<{ status: number; body: T }> {
  let r: Response
  try {
    r = await fetch(path, { signal })
  } catch (e) {
    if (signal?.aborted) throw e
    throw new LookupError('Нет связи. Проверь интернет')
  }
  const body = (await r.json().catch(() => ({}))) as T & { error?: string; off?: boolean }
  if (!r.ok && r.status !== 202) throw new LookupError(body.error ?? 'Что-то пошло не так', !!body.off)
  return { status: r.status, body }
}

export async function searchBgg(q: string, signal?: AbortSignal): Promise<BggHit[]> {
  return (await get<{ hits: BggHit[] }>(`/api/bgg/search?q=${encodeURIComponent(q)}`, signal)).body.hits
}

/** Подробности игр. Сервер берёт до 20 номеров за раз — разбиваем сами. */
export async function thingsBgg(ids: number[], onProgress?: (done: number) => void, signal?: AbortSignal): Promise<BggThing[]> {
  const out: BggThing[] = []
  for (let i = 0; i < ids.length; i += 20) {
    out.push(...(await get<{ things: BggThing[] }>(`/api/bgg/thing?ids=${ids.slice(i, i + 20).join(',')}`, signal)).body.things)
    onProgress?.(Math.min(ids.length, i + 20))
  }
  return out
}

/** Коллекция по нику. BGG собирает большие коллекции не сразу (отвечает «202, подождите») — ждём до ~2 минут. */
export async function collectionBgg(user: string, onWait?: () => void, signal?: AbortSignal): Promise<BggOwned[]> {
  for (let i = 0; i < 25; i++) {
    const r = await get<{ games?: BggOwned[] }>(`/api/bgg/collection?user=${encodeURIComponent(user)}`, signal)
    if (r.status === 200) return r.body.games ?? []
    onWait?.()
    await new Promise((res) => setTimeout(res, i < 3 ? 2000 : 5000))
    if (signal?.aborted) throw new DOMException('aborted', 'AbortError')
  }
  throw new LookupError('BGG так и не собрал коллекцию. Попробуй ещё раз через пару минут')
}

/** Параметры игры от встроенного ИИ, когда BGG недоступен. */
export async function aiGameInfo(q: { title: string; year?: number; bggId?: number }, signal?: AbortSignal): Promise<GameInfo | null> {
  const p = new URLSearchParams({ title: q.title })
  if (q.year) p.set('year', String(q.year))
  if (q.bggId) p.set('bggId', String(q.bggId))
  return (await get<{ info: GameInfo | null }>(`/api/gameinfo?${p}`, signal)).body.info
}

export async function lookupBarcode(code: string, signal?: AbortSignal): Promise<BarcodeInfo> {
  return (await get<BarcodeInfo>(`/api/barcode?code=${encodeURIComponent(code)}`, signal)).body
}

const CYR = /[а-яё]/i
const NOT_RU = /[іїєґў]/i

/** Название для полки: русское, если у игры в BGG оно есть, иначе основное. */
export function pickTitle(t: Pick<BggThing, 'name' | 'altNames'>): string {
  if (CYR.test(t.name)) return t.name
  return t.altNames.find((n) => CYR.test(n) && !NOT_RU.test(n)) ?? t.name
}

const BY_SUBDOMAIN: Record<string, string> = {
  familygames: 'Семейные',
  partygames: 'Пати',
  strategygames: 'Стратегии',
  wargames: 'Стратегии',
  childrensgames: 'Детские',
  abstracts: 'Абстрактные',
  cgs: 'Карточные',
}
const BY_CATEGORY: Record<string, string> = {
  'Party Game': 'Пати',
  "Children's Game": 'Детские',
  'Card Game': 'Карточные',
  'Abstract Strategy': 'Абстрактные',
  Adventure: 'Приключения',
  Exploration: 'Приключения',
  Deduction: 'Детективы',
  'Murder/Mystery': 'Детективы',
  Wargame: 'Стратегии',
}

/** Жанры BGG → наши базовые категории. Чего нет в нашем списке — не тащим. */
export function mapCategories(t: Pick<BggThing, 'subdomains' | 'categories' | 'mechanics' | 'minPlayers' | 'maxPlayers'>): string[] {
  const out = new Set<string>()
  for (const s of t.subdomains) if (BY_SUBDOMAIN[s]) out.add(BY_SUBDOMAIN[s])
  for (const c of t.categories) if (BY_CATEGORY[c]) out.add(BY_CATEGORY[c])
  if (t.mechanics.includes('Cooperative Game')) out.add('Кооперативы')
  if (t.maxPlayers === 2) out.add('Дуэльные')
  return [...out]
}

/** Игра BGG → карточка «Настолок». */
export function toNewGame(t: BggThing, extra: { barcode?: string; source?: NewGame['source'] } = {}): NewGame {
  return {
    title: pickTitle(t),
    year: t.year,
    bggId: t.id,
    coverUrl: t.image ?? t.thumbnail,
    minPlayers: t.minPlayers,
    maxPlayers: t.maxPlayers,
    minMinutes: t.minMinutes,
    maxMinutes: t.maxMinutes,
    minAge: t.minAge,
    complexity: t.weight,
    categories: mapCategories(t),
    barcodes: extra.barcode ? [extra.barcode] : [],
    source: extra.source ?? 'bgg',
  }
}

/** Эта игра уже есть в библиотеке? По номеру BGG или по названию. */
export function findExisting(games: Game[], g: { bggId?: number; title: string; altTitles?: string[] }): Game | undefined {
  const titles = new Set([g.title, ...(g.altTitles ?? [])].map(normTitle))
  return games.find((x) => (g.bggId && x.bggId === g.bggId) || titles.has(normTitle(x.title)))
}

/** Игра с этим штрихкодом в библиотеке. */
export const findByBarcode = (games: Game[], code: string) => games.find((g) => g.barcodes.includes(code))

/**
 * Название из базы штрихкодов часто «грязное»: «Catan Board Game 5th Edition by Catan Studio».
 * Для поиска в BGG оставляем суть.
 */
export function cleanProductName(name: string): string {
  return name
    .replace(/\(.*?\)|\[.*?\]/g, ' ')
    .replace(/\b(board|card|dice|strategy|family|party)\s+games?\b/gi, ' ')
    .replace(/\b(\d+(st|nd|rd|th)\s+)?edition\b/gi, ' ')
    .replace(/\bby\s+.*$/i, ' ')
    .replace(/(настольная|карточная)\s+игра/gi, ' ')
    .replace(/[-–—:,]+\s*$/, '')
    .replace(/\s+/g, ' ')
    .trim()
}
