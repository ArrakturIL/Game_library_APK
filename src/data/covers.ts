/**
 * Обложки для игр, у которых их нет: спрашиваем наш сервер (BGG → база штрихкодов → Википедия).
 * Пишем только в пустое поле: обложку, которую поставил человек (фото коробки, своя ссылка), не трогаем.
 * Кого уже искали — помним на телефоне неделю, чтобы не спрашивать каждый запуск.
 */
import type { Game } from './types'
import type { CoverAnswer } from '../server/covers'

type Store = Pick<Storage, 'getItem' | 'setItem'>
const TRIED = 'nastolki:cover-tried4' // новая версия поиска — ищем ненайденные заново
export const RETRY_AFTER = 7 * 86_400_000

const read = (s: Store): Record<string, number> => {
  try {
    return (JSON.parse(s.getItem(TRIED) ?? 'null') as Record<string, number>) ?? {}
  } catch {
    return {}
  }
}

const triedKey = (g: Pick<Game, 'id' | 'title' | 'coverUrl'>) => `${g.id}|${g.title}|${g.coverUrl ?? ''}`

type CoverState = Pick<Game, 'coverUrl' | 'autoCover'>
type CoverResult = CoverAnswer & { presentation?: 'flat' | 'box-photo' }

export const shouldLookForCover = (g: CoverState): boolean =>
  !g.coverUrl || (g.autoCover?.url === g.coverUrl && g.autoCover.presentation === 'box-photo')

export const canApplyCover = (g: CoverState, expectedUrl: string | undefined, cover: NonNullable<Game['autoCover']>): boolean =>
  g.coverUrl === expectedUrl && g.coverUrl !== cover.url &&
  (!g.coverUrl || (shouldLookForCover(g) && cover.presentation === 'flat'))

/** Кому искать обложку в этот раз. */
export function coverCandidates(games: Game[], now: number, s: Store = localStorage, limit = 40): Game[] {
  const tried = read(s)
  return games.filter((g) => {
    const at = tried[triedKey(g)]
    return shouldLookForCover(g) && (at === undefined || now - at >= RETRY_AFTER)
  }).slice(0, limit)
}

export function markTried(g: Pick<Game, 'id' | 'title' | 'coverUrl'>, now: number, s: Store = localStorage) {
  const t = read(s)
  // Старые отметки чистим, чтобы список не рос бесконечно.
  for (const k of Object.keys(t)) if (now - t[k] >= RETRY_AFTER) delete t[k]
  t[triedKey(g)] = now
  s.setItem(TRIED, JSON.stringify(t))
}

export async function fetchCover(g: Pick<Game, 'title' | 'bggId' | 'barcodes' | 'coverUrl' | 'autoCover'> & { altTitles?: string[] }, signal?: AbortSignal): Promise<CoverResult> {
  const p = new URLSearchParams({ title: g.title })
  for (const a of (g.altTitles ?? []).slice(0, 3)) p.append('alt', a)
  if (g.bggId) p.set('bggId', String(g.bggId))
  if (g.barcodes[0]) p.set('code', g.barcodes[0])
  if (g.coverUrl && shouldLookForCover(g)) p.set('currentCover', g.coverUrl)
  const r = await fetch(`/api/cover?${p}`, { signal })
  if (!r.ok) throw new Error(`cover ${r.status}`)
  return (await r.json()) as CoverResult
}

/**
 * Пройтись по играм без обложки. find — запрос к серверу, loads — картинка реально открывается,
 * save — записать (вызывающий сам проверяет, что поле всё ещё пустое). Возвращает, сколько нашлось.
 */
export async function fillCovers(
  games: Game[],
  deps: {
    find: (g: Game) => Promise<CoverResult>
    loads: (url: string) => Promise<boolean>
    save: (g: Game, url: string, source?: CoverAnswer['source'], presentation?: CoverResult['presentation']) => Promise<boolean>
    now: () => number
    store?: Store
    stop?: () => boolean
  },
): Promise<number> {
  let found = 0
  for (const g of coverCandidates(games, deps.now(), deps.store)) {
    if (deps.stop?.()) break
    let ans: CoverResult
    try {
      ans = await deps.find(g)
    } catch {
      break // сервер не отвечает или лимит — попробуем в другой раз, не помечая игру
    }
    if (ans.url && canApplyCover(g, g.coverUrl, { url: ans.url, presentation: ans.presentation }) &&
        (await deps.loads(ans.url)) && (await deps.save(g, ans.url, ans.source, ans.presentation))) found++
    markTried(g, deps.now(), deps.store)
  }
  return found
}

/**
 * Обложки чужих игр (общая библиотека): записать в чужую игру нельзя, поэтому найденное держим на этом телефоне
 * и показываем, пока хозяин игры не получит свою (его телефон найдёт ту же и разошлёт всем).
 */
const SEEN = 'nastolki:cover-seen'
export function loadSeenCovers(s: Pick<Storage, 'getItem'> = localStorage): Record<string, string> {
  try {
    return (JSON.parse(s.getItem(SEEN) ?? 'null') as Record<string, string>) ?? {}
  } catch {
    return {}
  }
}
export function saveSeenCover(id: string, url: string, s: Store = localStorage): Record<string, string> {
  const m = { ...loadSeenCovers(s), [id]: url }
  s.setItem(SEEN, JSON.stringify(m))
  return m
}
/** Подставить найденные обложки туда, где своей нет. */
export const withSeenCovers = <G extends Pick<Game, 'id' | 'coverUrl'>>(games: G[], seen: Record<string, string>): G[] =>
  games.map((g) => {
    return !g.coverUrl && seen[g.id] ? { ...g, coverUrl: seen[g.id] } : g
  })

/**
 * Только коробка, не фото партии. Обложки коробок в Википедии — несвободные файлы, лежат в самой Википедии
 * (/wikipedia/ru/…, /wikipedia/en/…). Свободные фото с Commons почти всегда снимки партии — их берём,
 * только если имя файла прямо говорит «коробка/обложка».
 */
export function isBoxImage(url: string): boolean {
  if (/\/wikipedia\/(ru|en)\//.test(url)) return true
  const file = decodeURIComponent(url.split('?')[0].split('/').pop() ?? '')
  return /box|cover|обложк|коробк/i.test(file)
}
