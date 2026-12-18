/**
 * Поиск игр снаружи: BoardGameGeek (по названию, по номеру, коллекция по нику) и штрихкоды.
 * Ключи (токен BGG) живут только здесь, на сервере, телефон их не видит.
 * Ответы кэшируются в D1, чтобы не дёргать чужие сервисы лишний раз и укладываться в их лимиты.
 */
import type { Db } from './api'
import { parseCollection, parseError, parseSearch, parseThings, type BggHit, type BggOwned, type BggThing } from './bggXml'

export interface LookupEnv {
  DB: Db
  BGG_TOKEN?: string
  /** Адрес и ключ GameUPC (штрихкод → игра BGG). По умолчанию — их открытый тестовый вход. */
  GAMEUPC_URL?: string
  GAMEUPC_KEY?: string
}

export type Fetch = (url: string, init?: RequestInit) => Promise<Response>

export const BGG_BASE = 'https://boardgamegeek.com/xmlapi2'
export const MAX_IDS = 20
export const LOOKUPS_PER_HOUR = 600
const DAY = 86_400_000
const UA = 'Nastolki/1.0 (+https://nastolki-6kv.pages.dev)'

export interface BarcodeCandidate {
  id: number
  name: string
  year?: number
  thumbnail?: string
  image?: string
  confidence?: number
}
export interface BarcodeInfo {
  code: string
  /** название с коробки по данным базы штрихкодов (может быть «грязным») */
  name?: string
  /** игры BGG, которым принадлежит код; первая — самая вероятная */
  candidates: BarcodeCandidate[]
  /** код точно подтверждён (GameUPC verified) */
  verified: boolean
}

const json = (body: unknown, status = 200, cache = 'no-store') =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': cache },
  })
const fail = (status: number, error: string, extra: Record<string, unknown> = {}) => json({ error, ...extra }, status)

class Upstream extends Error {
  status: number
  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

async function cached<T>(db: Db, key: string, ttl: number, now: number, load: () => Promise<{ value: T; ttl?: number } | undefined>): Promise<T | undefined> {
  const row = await db.prepare('SELECT value, at FROM lookup_cache WHERE key = ?').bind(key).first<{ value: string; at: number }>()
  if (row && now - row.at < ttl) return JSON.parse(row.value) as T
  const fresh = await load()
  if (!fresh) return row ? (JSON.parse(row.value) as T) : undefined
  // Своё время жизни (например, «не нашли» помним недолго) кодируем сдвигом метки.
  const at = now - (ttl - (fresh.ttl ?? ttl))
  await db
    .prepare('INSERT INTO lookup_cache (key, value, at) VALUES (?, ?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value, at = excluded.at')
    .bind(key, JSON.stringify(fresh.value), at)
    .run()
  return fresh.value
}

async function overLimit(db: Db, ip: string, now: number): Promise<boolean> {
  const hour = Math.floor(now / 3_600_000)
  const key = `lk:${ip}`
  await db
    .prepare('INSERT INTO attempts (key, hour, n) VALUES (?, ?, 1) ON CONFLICT(key, hour) DO UPDATE SET n = n + 1')
    .bind(key, hour)
    .run()
  const row = await db.prepare('SELECT n FROM attempts WHERE key = ? AND hour = ?').bind(key, hour).first<{ n: number }>()
  return (row?.n ?? 0) > LOOKUPS_PER_HOUR
}

const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms))

/** Запрос к BGG с токеном. 429/5xx — одна повторная попытка. 202 (коллекция собирается) отдаём как есть. */
async function bgg(fetcher: Fetch, token: string, path: string, retryDelay = 1500): Promise<{ status: number; body: string }> {
  for (let attempt = 0; ; attempt++) {
    const r = await fetcher(`${BGG_BASE}/${path}`, {
      headers: { authorization: `Bearer ${token}`, 'user-agent': UA, accept: 'application/xml' },
    })
    const body = await r.text()
    if (r.status === 200 || r.status === 202) return { status: r.status, body }
    if ((r.status === 429 || r.status >= 500) && attempt === 0) {
      await sleep(retryDelay)
      continue
    }
    if (r.status === 401 || r.status === 403) throw new Upstream(502, 'BGG не принял токен')
    if (r.status === 429) throw new Upstream(503, 'BGG просит подождать, попробуй через минуту')
    const msg = parseError(body)
    if (msg && /invalid username/i.test(msg)) throw new Upstream(404, 'Такого ника на BGG нет')
    throw new Upstream(r.status === 400 || r.status === 404 ? 404 : 502, msg ?? `BGG ответил ${r.status}`)
  }
}

export async function searchBgg(env: LookupEnv, fetcher: Fetch, q: string, now: number): Promise<BggHit[]> {
  const query = q.trim().replace(/\s+/g, ' ').slice(0, 100)
  const key = `bgg:s:${query.toLowerCase()}`
  const hits = await cached(env.DB, key, 7 * DAY, now, async () => {
    const r = await bgg(fetcher, env.BGG_TOKEN!, `search?type=boardgame,boardgameexpansion&query=${encodeURIComponent(query)}`)
    return { value: parseSearch(r.body) }
  })
  return hits ?? []
}

export async function thingsBgg(env: LookupEnv, fetcher: Fetch, ids: number[], now: number): Promise<BggThing[]> {
  const out = new Map<number, BggThing>()
  const missing: number[] = []
  for (const id of ids) {
    const row = await env.DB.prepare('SELECT value, at FROM lookup_cache WHERE key = ?').bind(`bgg:t:${id}`).first<{ value: string; at: number }>()
    const hit = row && now - row.at < 30 * DAY ? (JSON.parse(row.value) as BggThing) : undefined
    // Записи из кэша до серий и дополнений (без series) запрашиваем заново.
    if (hit && Array.isArray(hit.series)) out.set(id, hit)
    else missing.push(id)
  }
  if (missing.length) {
    const r = await bgg(fetcher, env.BGG_TOKEN!, `thing?stats=1&id=${missing.join(',')}`)
    for (const t of parseThings(r.body)) {
      out.set(t.id, t)
      await env.DB
        .prepare('INSERT INTO lookup_cache (key, value, at) VALUES (?, ?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value, at = excluded.at')
        .bind(`bgg:t:${t.id}`, JSON.stringify(t), now)
        .run()
    }
  }
  return ids.flatMap((id) => (out.has(id) ? [out.get(id)!] : []))
}

export async function collectionBgg(env: LookupEnv, fetcher: Fetch, user: string): Promise<{ pending: true } | { games: BggOwned[] }> {
  const r = await bgg(fetcher, env.BGG_TOKEN!, `collection?username=${encodeURIComponent(user)}&own=1&excludesubtype=boardgameexpansion`)
  if (r.status === 202) return { pending: true }
  const err = parseError(r.body)
  if (err) throw new Upstream(404, /invalid username/i.test(err) ? 'Такого ника на BGG нет' : err)
  // У частных коллекций BGG отвечает пустым списком — отличить это от «игр нет» нельзя.
  return { games: parseCollection(r.body) }
}

/** Код с коробки: только цифры, 8–14 знаков (EAN-8, UPC-A, EAN-13, GTIN-14). */
export function normalizeBarcode(raw: string): string | undefined {
  const d = raw.replace(/\D/g, '')
  return d.length >= 8 && d.length <= 14 ? d : undefined
}

interface GameUpcAnswer {
  name?: string
  bgg_info_status?: string
  bgg_info?: { id: number; name: string; published?: string; thumbnail_url?: string; image_url?: string; confidence?: number }[]
}

async function fromGameUpc(env: LookupEnv, fetcher: Fetch, code: string): Promise<Omit<BarcodeInfo, 'code'> | undefined> {
  const base = env.GAMEUPC_URL ?? 'https://api.gameupc.com/test'
  const r = await fetcher(`${base}/upc/${code}`, { headers: { 'x-api-key': env.GAMEUPC_KEY ?? 'test_test_test_test_test', 'user-agent': UA } })
  if (!r.ok) return undefined
  const j = (await r.json()) as GameUpcAnswer
  const candidates = (j.bgg_info ?? [])
    .filter((b) => b.id > 0 && b.name)
    .map((b) => ({
      id: b.id,
      name: b.name,
      year: Number(b.published) > 0 ? Number(b.published) : undefined,
      thumbnail: b.thumbnail_url,
      image: b.image_url,
      confidence: b.confidence,
    }))
    .sort((a, b) => (b.confidence ?? 0) - (a.confidence ?? 0))
    .slice(0, 5)
  if (!candidates.length && !j.name) return undefined
  return { name: j.name || undefined, candidates, verified: j.bgg_info_status === 'verified' }
}

async function fromUpcItemDb(fetcher: Fetch, code: string): Promise<{ name?: string; limited: boolean }> {
  const r = await fetcher(`https://api.upcitemdb.com/prod/trial/lookup?upc=${code}`, { headers: { accept: 'application/json', 'user-agent': UA } })
  if (r.status === 429) return { limited: true }
  if (!r.ok) return { limited: false }
  const j = (await r.json()) as { items?: { title?: string }[] }
  return { name: j.items?.[0]?.title || undefined, limited: false }
}

export async function lookupBarcode(env: LookupEnv, fetcher: Fetch, code: string, now: number): Promise<BarcodeInfo> {
  // Базы UPC знают американские коды в 12 цифрах, а у нас они хранятся как EAN-13 с нулём впереди.
  const ask = code.length === 13 && code.startsWith('0') ? code.slice(1) : code
  const info = await cached<BarcodeInfo>(env.DB, `bc:${code}`, 90 * DAY, now, async () => {
    const g = await fromGameUpc(env, fetcher, ask).catch(() => undefined)
    if (g?.candidates.length) return { value: { code, ...g } }
    const u = await fromUpcItemDb(fetcher, ask).catch(() => ({ name: undefined, limited: true }))
    const value: BarcodeInfo = { code, name: g?.name ?? u.name, candidates: [], verified: false }
    if (u.limited && !value.name) return { value, ttl: 0 } // упёрлись в лимит — не запоминаем «не нашли»
    return { value, ttl: value.name ? 90 * DAY : 3 * DAY }
  })
  return info ?? { code, candidates: [], verified: false }
}

/** Обработчик /api/bgg/* и /api/barcode. */
export async function handleLookup(request: Request, env: LookupEnv, ip: string, fetcher: Fetch = fetch, now = Date.now()): Promise<Response> {
  const url = new URL(request.url)
  const path = url.pathname.replace(/^\/api\//, '')
  if (request.method !== 'GET') return fail(405, 'Только GET')
  if (await overLimit(env.DB, ip, now)) return fail(429, 'Слишком много запросов, попробуй через час')
  try {
    if (path === 'barcode') {
      const code = normalizeBarcode(url.searchParams.get('code') ?? '')
      if (!code) return fail(400, 'Это не штрихкод')
      return json(await lookupBarcode(env, fetcher, code, now))
    }
    if (!path.startsWith('bgg/')) return fail(404, 'Нет такого адреса')
    if (!env.BGG_TOKEN) return fail(503, 'Поиск в BoardGameGeek ещё не подключён', { off: true })
    if (path === 'bgg/search') {
      const q = url.searchParams.get('q') ?? ''
      if (q.trim().length < 2) return fail(400, 'Напиши хотя бы две буквы')
      return json({ hits: await searchBgg(env, fetcher, q, now) })
    }
    if (path === 'bgg/thing') {
      const ids = [...new Set((url.searchParams.get('ids') ?? '').split(',').map(Number).filter((n) => Number.isInteger(n) && n > 0))]
      if (!ids.length || ids.length > MAX_IDS) return fail(400, `Нужно от 1 до ${MAX_IDS} номеров игр`)
      return json({ things: await thingsBgg(env, fetcher, ids, now) })
    }
    if (path === 'bgg/collection') {
      const user = (url.searchParams.get('user') ?? '').trim()
      if (!user || user.length > 64) return fail(400, 'Напиши ник на BGG')
      const res = await collectionBgg(env, fetcher, user)
      return json(res, 'pending' in res ? 202 : 200)
    }
    return fail(404, 'Нет такого адреса')
  } catch (e) {
    if (e instanceof Upstream) return fail(e.status, e.message)
    throw e
  }
}
