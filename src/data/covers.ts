/**
 * Обложки для игр, у которых их нет: спрашиваем наш сервер (BGG → база штрихкодов → Википедия).
 * Пишем только в пустое поле: обложку, которую поставил человек (фото коробки, своя ссылка), не трогаем.
 * Кого уже искали — помним на телефоне неделю, чтобы не спрашивать каждый запуск.
 */
import type { Game } from './types'
import type { CoverAnswer } from '../server/covers'

type Store = Pick<Storage, 'getItem' | 'setItem'>
const TRIED = 'nastolki:cover-tried'
export const RETRY_AFTER = 7 * 86_400_000

const read = (s: Store): Record<string, number> => {
  try {
    return (JSON.parse(s.getItem(TRIED) ?? 'null') as Record<string, number>) ?? {}
  } catch {
    return {}
  }
}

const triedKey = (g: Pick<Game, 'id' | 'title'>) => `${g.id}|${g.title}`

/** Кому искать обложку в этот раз. */
export function coverCandidates(games: Game[], now: number, s: Store = localStorage, limit = 40): Game[] {
  const tried = read(s)
  return games.filter((g) => {
    const at = tried[triedKey(g)]
    return !g.coverUrl && (at === undefined || now - at >= RETRY_AFTER)
  }).slice(0, limit)
}

export function markTried(g: Pick<Game, 'id' | 'title'>, now: number, s: Store = localStorage) {
  const t = read(s)
  // Старые отметки чистим, чтобы список не рос бесконечно.
  for (const k of Object.keys(t)) if (now - t[k] >= RETRY_AFTER) delete t[k]
  t[triedKey(g)] = now
  s.setItem(TRIED, JSON.stringify(t))
}

export async function fetchCover(g: Pick<Game, 'title' | 'bggId' | 'barcodes'> & { altTitles?: string[] }, signal?: AbortSignal): Promise<CoverAnswer> {
  const p = new URLSearchParams({ title: g.title })
  for (const a of (g.altTitles ?? []).slice(0, 3)) p.append('alt', a)
  if (g.bggId) p.set('bggId', String(g.bggId))
  if (g.barcodes[0]) p.set('code', g.barcodes[0])
  const r = await fetch(`/api/cover?${p}`, { signal })
  if (!r.ok) throw new Error(`cover ${r.status}`)
  return (await r.json()) as CoverAnswer
}

/**
 * Пройтись по играм без обложки. find — запрос к серверу, loads — картинка реально открывается,
 * save — записать (вызывающий сам проверяет, что поле всё ещё пустое). Возвращает, сколько нашлось.
 */
export async function fillCovers(
  games: Game[],
  deps: {
    find: (g: Game) => Promise<CoverAnswer>
    loads: (url: string) => Promise<boolean>
    save: (g: Game, url: string) => Promise<boolean>
    now: () => number
    store?: Store
    stop?: () => boolean
  },
): Promise<number> {
  let found = 0
  for (const g of coverCandidates(games, deps.now(), deps.store)) {
    if (deps.stop?.()) break
    let ans: CoverAnswer
    try {
      ans = await deps.find(g)
    } catch {
      break // сервер не отвечает или лимит — попробуем в другой раз, не помечая игру
    }
    if (ans.url && (await deps.loads(ans.url)) && (await deps.save(g, ans.url))) found++
    markTried(g, deps.now(), deps.store)
  }
  return found
}
