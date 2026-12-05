/**
 * Проверка названий на опечатки встроенным ИИ (Workers AI, бесплатный дневной лимит аккаунта).
 * ИИ только предлагает; человек подтверждает каждое исправление. Незнакомые игры ИИ не трогает,
 * а всё, что не похоже на опечатку (другая игра, перевод), отсекаем здесь же.
 */
import type { Db } from './api'
import { isTypoOf } from '../data/similar'

export interface Ai {
  run(model: string, input: unknown): Promise<unknown>
}

export const TITLES_MODEL = '@cf/openai/gpt-oss-120b'
export const MAX_TITLES = 150
export const CHECKS_PER_DAY = 6

const SYSTEM = `Ты проверяешь названия настольных игр в каталоге пользователя на опечатки.
Для каждого названия реши: это известная изданная настольная игра, написанная с опечаткой? Если да — дай правильное написание (на том же языке и в той же форме, как на коробке издания).
Не трогай: правильно написанные названия, игры, которых ты не знаешь, самодельные и шуточные названия. Не переводи и не меняй на другое издание. Регистр букв исправляй, только если он явно неверен.
Ответ — только JSON: {"fixes":[{"i":<номер>,"to":"<правильное название>"}]}. Если исправлять нечего — {"fixes":[]}.`

export interface TitleFix {
  i: number
  to: string
}

/** Достаём JSON из ответа модели и оставляем только похожие на опечатку исправления. */
export function parseFixes(raw: unknown, titles: string[]): TitleFix[] {
  const r = raw as { response?: unknown; choices?: { message?: { content?: string } }[] }
  let text: unknown = r?.response ?? r?.choices?.[0]?.message?.content ?? raw
  if (typeof text === 'string') {
    const m = /\{[\s\S]*\}/.exec(text)
    try {
      text = m ? JSON.parse(m[0]) : undefined
    } catch {
      return []
    }
  }
  const fixes = (text as { fixes?: unknown })?.fixes
  if (!Array.isArray(fixes)) return []
  const out: TitleFix[] = []
  for (const f of fixes) {
    const i = Number((f as TitleFix)?.i)
    const to = typeof (f as TitleFix)?.to === 'string' ? (f as TitleFix).to.trim() : ''
    const from = titles[i]
    if (!Number.isInteger(i) || from === undefined || !to || to === from.trim() || to.length > 120) continue
    if (!isTypoOf(from, to)) continue
    if (!out.some((x) => x.i === i)) out.push({ i, to })
  }
  return out
}

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' } })

export async function handleTitles(request: Request, env: { DB: Db; AI?: Ai }, ip: string, now = Date.now()): Promise<Response> {
  if (request.method !== 'POST') return json({ error: 'Только POST' }, 405)
  if (!env.AI) return json({ error: 'Проверка названий не подключена', off: true }, 503)
  const body = (await request.json().catch(() => null)) as { titles?: unknown } | null
  const titles = Array.isArray(body?.titles) ? body.titles.filter((t): t is string => typeof t === 'string' && !!t.trim()).map((t) => t.slice(0, 100)) : []
  if (!titles.length) return json({ fixes: [] })
  if (titles.length > MAX_TITLES) return json({ error: `Не больше ${MAX_TITLES} названий за раз` }, 400)
  // Бесплатный лимит ИИ общий на всех — по несколько проверок в сутки с одного адреса.
  const day = Math.floor(now / 86_400_000)
  const key = `ai:${ip}`
  await env.DB.prepare('INSERT INTO attempts (key, hour, n) VALUES (?, ?, 1) ON CONFLICT(key, hour) DO UPDATE SET n = n + 1').bind(key, day).run()
  const row = await env.DB.prepare('SELECT n FROM attempts WHERE key = ? AND hour = ?').bind(key, day).first<{ n: number }>()
  if ((row?.n ?? 0) > CHECKS_PER_DAY) return json({ error: 'На сегодня проверок хватит' }, 429)
  let raw: unknown
  try {
    raw = await env.AI.run(TITLES_MODEL, {
      messages: [
        { role: 'system', content: SYSTEM },
        { role: 'user', content: titles.map((t, i) => `${i}: ${t}`).join('\n') },
      ],
      max_tokens: 4000,
      temperature: 0,
    })
  } catch (e) {
    console.error(e)
    return json({ error: 'ИИ сейчас не отвечает' }, 503)
  }
  return json({ fixes: parseFixes(raw, titles) })
}
