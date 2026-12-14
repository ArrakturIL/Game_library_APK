/**
 * Обложки без BGG-токена. Порядок: BGG (если токен есть и известен номер) → база штрихкодов GameUPC
 * (картинка игры, которой принадлежит код) → Викиданные/Википедия (только записи, у которых есть
 * номер BGG — значит, это точно настольная игра, — и название совпадает с нашим; только коробки, не фото партии).
 * Tesera не используем: её API закрыт для роботов (robots.txt) и стоит за защитой от ботов.
 * Ответ кэшируется в D1: нашли — на 30 дней, не нашли — на 7.
 */
import type { Db } from './api'
import type { BggThing } from './bggXml'
import { bggCoverPicture, knownOtherGameCover, preferredFlatCover, replacementFlatCover, reviewedCover, type CoverPresentation } from './coverEvidence'
import { lookupBarcode, normalizeBarcode, searchBgg, thingsBgg, type Fetch, type LookupEnv } from './lookup'
import { normName, wrongBggId } from '../data/similar'
import { isBoxImage } from '../data/covers'
export { normName, wrongBggId, isBoxImage }

const DAY = 86_400_000
const UA = 'Nastolki/1.0 (+https://nastolki-6kv.pages.dev; board game catalog)'
export const COVERS_PER_HOUR = 300
/** GameUPC считаем находкой только уверенную догадку (как и при сканировании). */
const MIN_CONFIDENCE = 50
const THUMB = 400

export interface CoverAnswer {
  url: string | null
  source?: 'bgg' | 'gameupc' | 'wikipedia'
  presentation?: CoverPresentation
}

const get = async <T,>(fetcher: Fetch, url: string): Promise<T | undefined> => {
  const r = await fetcher(url, { headers: { 'user-agent': UA, 'api-user-agent': UA, accept: 'application/json' } })
  return r.ok ? ((await r.json()) as T) : undefined
}

interface Entity {
  claims?: Record<string, { mainsnak?: { datavalue?: { value?: unknown } } }[]>
  sitelinks?: Record<string, { title: string }>
  labels?: Record<string, { value: string }>
  aliases?: Record<string, { value: string }[]>
}

const claim = (e: Entity, p: string): string | undefined => {
  const v = e.claims?.[p]?.[0]?.mainsnak?.datavalue?.value
  return typeof v === 'string' ? v : undefined
}

/** Все имена записи: подписи, синонимы, названия статей в Википедии. */
export function entityNames(e: Entity): string[] {
  return [
    ...Object.values(e.labels ?? {}).map((l) => l.value),
    ...Object.values(e.aliases ?? {}).flatMap((a) => a.map((x) => x.value)),
    ...['ruwiki', 'enwiki'].flatMap((w) => (e.sitelinks?.[w] ? [e.sitelinks[w].title] : [])),
  ]
}

const WD = 'https://www.wikidata.org/w/api.php?format=json&formatversion=2'

async function entities(fetcher: Fetch, ids: string[]): Promise<Record<string, Entity>> {
  if (!ids.length) return {}
  const j = await get<{ entities?: Record<string, Entity> }>(
    fetcher,
    `${WD}&action=wbgetentities&props=claims|sitelinks|labels|aliases&languages=ru|en&sitefilter=ruwiki|enwiki&ids=${ids.slice(0, 20).join('|')}`,
  )
  return j?.entities ?? {}
}

/** Какие записи Викиданных могут быть этой игрой. */
async function wikidataIds(fetcher: Fetch, title: string, bggId?: number): Promise<string[]> {
  if (bggId) {
    const j = await get<{ query?: { search?: { title: string }[] } }>(fetcher, `${WD}&action=query&list=search&srlimit=3&srsearch=${encodeURIComponent(`haswbstatement:P2339=${bggId}`)}`)
    const ids = (j?.query?.search ?? []).map((s) => s.title).filter((t) => /^Q\d+$/.test(t))
    if (ids.length) return ids
  }
  const out = new Set<string>()
  const s = await get<{ search?: { id: string }[] }>(fetcher, `${WD}&action=wbsearchentities&type=item&language=ru&uselang=ru&limit=7&search=${encodeURIComponent(title)}`)
  for (const x of s?.search ?? []) out.add(x.id)
  // Полнотекстовый поиск русской Википедии находит и по перенаправлениям («Колонизаторы» → «Catan»).
  const w = await get<{ query?: { pages?: { pageprops?: { wikibase_item?: string } }[] } }>(
    fetcher,
    `https://ru.wikipedia.org/w/api.php?format=json&formatversion=2&action=query&generator=search&gsrlimit=3&prop=pageprops&ppprop=wikibase_item&gsrsearch=${encodeURIComponent(`${title} настольная игра`)}`,
  )
  for (const p of w?.query?.pages ?? []) if (p.pageprops?.wikibase_item) out.add(p.pageprops.wikibase_item)
  return [...out]
}

/** Выбрать запись: настольная игра (есть номер BGG), совпадает номер или название. */
export function pickEntity(all: Record<string, Entity>, titles: string[], bggId?: number): Entity | undefined {
  const want = new Set(titles.map(normName).filter(Boolean))
  const games = Object.values(all).filter((e) => claim(e, 'P2339'))
  if (bggId) {
    const same = games.find((e) => Number(claim(e, 'P2339')) === bggId)
    if (same) return same
  }
  return games.find((e) => (!bggId || !claim(e, 'P2339') || Number(claim(e, 'P2339')) === bggId) && entityNames(e).some((n) => want.has(normName(n))))
}


async function pageImage(fetcher: Fetch, wiki: 'ru' | 'en', title: string): Promise<string | undefined> {
  const j = await get<{ query?: { pages?: { thumbnail?: { source?: string } }[] } }>(
    fetcher,
    `https://${wiki}.wikipedia.org/w/api.php?format=json&formatversion=2&action=query&prop=pageimages&piprop=thumbnail&pilicense=any&pithumbsize=${THUMB}&titles=${encodeURIComponent(title)}`,
  )
  return j?.query?.pages?.[0]?.thumbnail?.source
}

export async function coverFromWiki(fetcher: Fetch, titles: string[], bggId?: number): Promise<CoverAnswer> {
  const ids = await wikidataIds(fetcher, titles[0], bggId)
  const e = pickEntity(await entities(fetcher, ids), titles, bggId)
  if (!e) return { url: null }
  for (const wiki of ['ru', 'en'] as const) {
    const page = e.sitelinks?.[`${wiki}wiki`]?.title
    const img = page && (await pageImage(fetcher, wiki, page))
    if (img && isBoxImage(img)) return { url: img, source: 'wikipedia' }
  }
  return { url: null }
}

async function coverFromBarcode(env: LookupEnv, fetcher: Fetch, code: string, bggId: number | undefined, now: number): Promise<string | undefined> {
  const info = await lookupBarcode(env, fetcher, code, now)
  const c = info.candidates.find((x) => (info.verified || (x.confidence ?? 0) >= MIN_CONFIDENCE) && (!bggId || x.id === bggId) && (x.image || x.thumbnail))
  const img = c?.image ?? c?.thumbnail
  return img && c && !knownOtherGameCover(img, c.id) ? img : undefined
}

async function bggByTitle(env: LookupEnv, fetcher: Fetch, titles: string[], now: number): Promise<BggThing | undefined> {
  const want = new Set(titles.map(normName))
  const hits = (await searchBgg(env, fetcher, titles[0], now)).filter((h) => !h.isExpansion).slice(0, 5)
  if (!hits.length) return undefined
  const things = await thingsBgg(env, fetcher, hits.map((h) => h.id), now)
  return things.find((x) => [x.name, ...(x.altNames ?? [])].some((n) => want.has(normName(n))))
}

export async function findCover(
  env: LookupEnv,
  fetcher: Fetch,
  q: { titles: string[]; bggId?: number; code?: string; currentCover?: string },
  now: number,
): Promise<CoverAnswer> {
  let bggId = q.bggId
  let game: BggThing | undefined
  const names = new Set(q.titles.map(normName))
  const exact = (t: BggThing) => !names.size || [t.name, ...(t.altNames ?? [])].some((n) => names.has(normName(n)))
  if (env.BGG_TOKEN && bggId) {
    const [t] = await thingsBgg(env, fetcher, [bggId], now).catch(() => [])
    if (t?.id === bggId && q.titles[0] && wrongBggId(q.titles[0], [t.name, ...(t.altNames ?? [])])) bggId = undefined
    else if (t?.id === bggId) game = t
  }
  // An upgrade must match an exact title (or ID if no title was supplied).
  if ((!game || (q.currentCover && !exact(game))) && env.BGG_TOKEN && q.titles[0]) {
    game = await bggByTitle(env, fetcher, q.titles, now).catch(() => undefined)
  }
  if (q.currentCover) {
    const url = game && exact(game) ? replacementFlatCover(q.currentCover, game.id) : undefined
    return url && bggCoverPicture(url) !== bggCoverPicture(q.currentCover)
      ? { url, source: 'bgg', presentation: 'flat' }
      : { url: null }
  }
  if (game) {
    const flat = exact(game) ? preferredFlatCover(game.id) : undefined
    if (flat) return { url: flat, source: 'bgg', presentation: 'flat' }
    const url = game.image ?? game.thumbnail
    if (url && !knownOtherGameCover(url, game.id)) {
      const presentation = exact(game) ? reviewedCover(url, game.id)?.presentation : undefined
      return { url, source: 'bgg', ...(presentation && { presentation }) }
    }
  }
  if (q.code) {
    const img = await coverFromBarcode(env, fetcher, q.code, bggId, now).catch(() => undefined)
    if (img) return { url: img, source: 'gameupc' }
  }
  if (q.titles.length) return coverFromWiki(fetcher, q.titles, bggId)
  return { url: null }
}

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' } })

async function overLimit(db: Db, ip: string, now: number): Promise<boolean> {
  const hour = Math.floor(now / 3_600_000)
  await db.prepare('INSERT INTO attempts (key, hour, n) VALUES (?, ?, 1) ON CONFLICT(key, hour) DO UPDATE SET n = n + 1').bind(`cv:${ip}`, hour).run()
  const row = await db.prepare('SELECT n FROM attempts WHERE key = ? AND hour = ?').bind(`cv:${ip}`, hour).first<{ n: number }>()
  return (row?.n ?? 0) > COVERS_PER_HOUR
}

/** GET /api/cover?title=…&alt=…&bggId=…&code=… → { url, source } */
export async function handleCover(request: Request, env: LookupEnv, ip: string, fetcher: Fetch = fetch, now = Date.now()): Promise<Response> {
  if (request.method !== 'GET') return json({ error: 'Только GET' }, 405)
  const url = new URL(request.url)
  const titles = [url.searchParams.get('title'), ...url.searchParams.getAll('alt')]
    .map((t) => (t ?? '').trim().slice(0, 100))
    .filter(Boolean)
    .slice(0, 4)
  const id = Number(url.searchParams.get('bggId'))
  const bggId = Number.isInteger(id) && id > 0 ? id : undefined
  const code = normalizeBarcode(url.searchParams.get('code') ?? '')
  if (!titles.length && !bggId && !code) return json({ error: 'Нужно название, номер BGG или штрихкод' }, 400)
  const currentCover = url.searchParams.get('currentCover')?.trim() || undefined
  const currentPicture = bggCoverPicture(currentCover)
  if (currentCover && !currentPicture) return json({ url: null })
  const key = `cv4:${bggId ?? ''}|${code ?? ''}|${titles.map(normName).join('|')}${env.BGG_TOKEN ? '|t' : ''}${currentPicture ? `|from:${currentPicture}` : ''}`
  const row = await env.DB.prepare('SELECT value, at FROM lookup_cache WHERE key = ?').bind(key).first<{ value: string; at: number }>()
  if (row) {
    const v = JSON.parse(row.value) as CoverAnswer
    if (now - row.at < (v.url ? 30 : 7) * DAY) return json(v)
  }
  if (await overLimit(env.DB, ip, now)) return json({ error: 'Слишком много запросов, попробуй через час' }, 429)
  let ans: CoverAnswer
  try {
    ans = await findCover(env, fetcher, { titles, bggId, code, currentCover }, now)
  } catch (e) {
    console.error(e)
    return json({ error: 'Источники обложек сейчас не отвечают' }, 503)
  }
  await env.DB
    .prepare('INSERT INTO lookup_cache (key, value, at) VALUES (?, ?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value, at = excluded.at')
    .bind(key, JSON.stringify(ans), now)
    .run()
  return json(ans)
}
