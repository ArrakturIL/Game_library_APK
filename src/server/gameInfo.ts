/**
 * Параметры игры от встроенного ИИ (Workers AI) — когда BGG недоступен (нет токена).
 * Штрихкод даёт название, год и номер BGG; остальное (игроки, время, возраст, сложность, категории)
 * ИИ знает для известных игр. Человек всё равно видит форму и может поправить.
 */
import type { Db } from './api'
import type { Ai } from './titles'
import { TITLES_MODEL } from './titles'
import { BASE_CATEGORIES } from '../data/types'

export interface GameInfo {
  ruTitle?: string
  minPlayers?: number
  maxPlayers?: number
  minMinutes?: number
  maxMinutes?: number
  minAge?: number
  complexity?: number
  categories?: string[]
}

export const INFO_PER_DAY = 150

const SYSTEM = `Ты справочник по настольным играм (как BoardGameGeek). По игре дай её параметры из своих знаний.
Ответ — только JSON:
{"known":true|false,"ruTitle":"официальное название русского издания или null","minPlayers":n,"maxPlayers":n,"minMinutes":n,"maxMinutes":n,"minAge":n,"complexity":1.0-5.0,"categories":[...]}
categories — 1–3 ТОЛЬКО из списка: ${BASE_CATEGORIES.join(', ')}.
complexity — «вес» BGG. Если игру не знаешь — {"known":false}. Не выдумывай: поле, в котором не уверен, не пиши. ruTitle — только если точно знаешь русское издание.`

const int = (v: unknown, max: number) => {
  const n = Math.round(Number(v))
  return Number.isFinite(n) && n > 0 && n <= max ? n : undefined
}

/** Достаём ответ модели (любой из форматов Workers AI) и проверяем каждое поле. */
export function parseInfo(raw: unknown): GameInfo | undefined {
  const r = raw as { response?: unknown; choices?: { message?: { content?: string } }[] }
  let v: unknown = r?.response ?? r?.choices?.[0]?.message?.content ?? raw
  if (typeof v === 'string') {
    const m = /\{[\s\S]*\}/.exec(v)
    try {
      v = m ? JSON.parse(m[0]) : undefined
    } catch {
      return undefined
    }
  }
  const j = v as Record<string, unknown> | undefined
  if (!j || j.known !== true) return undefined
  let minPlayers = int(j.minPlayers, 100)
  let maxPlayers = int(j.maxPlayers, 100)
  if (minPlayers && maxPlayers && minPlayers > maxPlayers) [minPlayers, maxPlayers] = [maxPlayers, minPlayers]
  let minMinutes = int(j.minMinutes, 6000)
  let maxMinutes = int(j.maxMinutes, 6000)
  if (minMinutes && maxMinutes && minMinutes > maxMinutes) [minMinutes, maxMinutes] = [maxMinutes, minMinutes]
  const w = Number(j.complexity)
  const cats = Array.isArray(j.categories) ? j.categories.filter((c): c is string => (BASE_CATEGORIES as readonly string[]).includes(c as string)) : []
  const ru = typeof j.ruTitle === 'string' && /[а-яё]/i.test(j.ruTitle) && j.ruTitle.length <= 100 ? j.ruTitle.trim() : undefined
  return {
    ruTitle: ru,
    minPlayers,
    maxPlayers,
    minMinutes,
    maxMinutes,
    minAge: int(j.minAge, 99),
    complexity: Number.isFinite(w) && w >= 1 && w <= 5 ? Math.round(w * 10) / 10 : undefined,
    categories: [...new Set(cats)].slice(0, 3),
  }
}

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' } })

/** GET /api/gameinfo?title=…&year=…&bggId=… */
export async function handleGameInfo(request: Request, env: { DB: Db; AI?: Ai }, ip: string, now = Date.now()): Promise<Response> {
  if (!env.AI) return json({ error: 'ИИ не подключён', off: true }, 503)
  const url = new URL(request.url)
  const title = (url.searchParams.get('title') ?? '').trim().slice(0, 100)
  if (!title) return json({ error: 'Нужно название' }, 400)
  const year = int(url.searchParams.get('year'), 2100)
  const bggId = int(url.searchParams.get('bggId'), 10_000_000)
  const key = `ai:g:${bggId ?? title.toLowerCase()}`
  const row = await env.DB.prepare('SELECT value FROM lookup_cache WHERE key = ?').bind(key).first<{ value: string }>()
  if (row) return json({ info: JSON.parse(row.value) as GameInfo | null })
  const day = Math.floor(now / 86_400_000)
  await env.DB.prepare('INSERT INTO attempts (key, hour, n) VALUES (?, ?, 1) ON CONFLICT(key, hour) DO UPDATE SET n = n + 1').bind(`aig:${ip}`, day).run()
  const used = await env.DB.prepare('SELECT n FROM attempts WHERE key = ? AND hour = ?').bind(`aig:${ip}`, day).first<{ n: number }>()
  if ((used?.n ?? 0) > INFO_PER_DAY) return json({ error: 'На сегодня хватит' }, 429)
  let info: GameInfo | undefined
  try {
    const raw = await env.AI.run(TITLES_MODEL, {
      messages: [
        { role: 'system', content: SYSTEM },
        { role: 'user', content: `${title}${year ? ` (${year})` : ''}${bggId ? `, BGG id ${bggId}` : ''}` },
      ],
      max_tokens: 1500,
      temperature: 0,
    })
    info = parseInfo(raw)
  } catch (e) {
    console.error(e)
    return json({ error: 'ИИ сейчас не отвечает' }, 503)
  }
  await env.DB
    .prepare('INSERT INTO lookup_cache (key, value, at) VALUES (?, ?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value, at = excluded.at')
    .bind(key, JSON.stringify(info ?? null), now)
    .run()
  return json({ info: info ?? null })
}
