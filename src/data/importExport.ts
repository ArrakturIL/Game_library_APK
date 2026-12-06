import { isCoverUrl } from './coverPhoto'
import { isTypoOf } from './similar'
import { BASE_CATEGORIES, type Game, type NewGame, normTitle } from './types'

/** Формат файла «Настолок». Его же пишет ИИ по нашему промпту и его же выдаёт экспорт. */
export const FORMAT = 'nastolki-library'
export const VERSION = 1

export interface ImportItem {
  game: NewGame
  /** такая игра уже есть (в библиотеке или выше в этом же файле) — новую не ставим */
  duplicate: boolean
  /** совпала с игрой на полке: её id, название и чем дополнить её пустые поля */
  match?: { id: string; title: string; patch: Partial<NewGame> }
}

type Existing = Pick<Game, 'title'> & Partial<Pick<Game, 'id' | 'bggId' | 'year' | 'coverUrl' | 'minPlayers' | 'maxPlayers' | 'minMinutes' | 'maxMinutes' | 'minAge' | 'complexity' | 'categories'>>
const FILLABLE = ['year', 'bggId', 'coverUrl', 'minPlayers', 'maxPlayers', 'minMinutes', 'maxMinutes', 'minAge', 'complexity'] as const

/** Чем дополнить игру на полке из импорта: только пустые поля, вписанное не трогаем. */
export function emptyPatch(have: Existing, incoming: NewGame): Partial<NewGame> {
  const patch: Partial<NewGame> = {}
  for (const k of FILLABLE) if (have[k] === undefined && incoming[k] !== undefined) (patch as Record<string, unknown>)[k] = incoming[k]
  if (!have.categories?.length && incoming.categories?.length) patch.categories = incoming.categories
  return patch
}

/** Та же игра на полке: по номеру BGG, по названию или по названию с опечаткой (если номера BGG не спорят). */
export function findSame<T extends Existing>(games: T[], g: NewGame): T | undefined {
  if (g.bggId) {
    const byId = games.find((x) => x.bggId === g.bggId)
    if (byId) return byId
  }
  const t = norm(g.title)
  return (
    games.find((x) => norm(x.title) === t) ??
    games.find((x) => !(g.bggId && x.bggId && x.bggId !== g.bggId) && isTypoOf(x.title, g.title))
  )
}

export interface ImportResult {
  items: ImportItem[]
  /** сколько записей пропущено как негодные (нет названия и т.п.) */
  skipped: number
}

export class ImportError extends Error {}

const norm = normTitle

const posInt = (v: unknown, max: number): number | undefined => {
  const n = typeof v === 'string' ? parseFloat(v) : v
  if (typeof n !== 'number' || !Number.isFinite(n) || n <= 0 || n > max) return undefined
  return Math.round(n)
}

const weight = (v: unknown): number | undefined => {
  const n = typeof v === 'string' ? parseFloat(v.replace(',', '.')) : v
  if (typeof n !== 'number' || !Number.isFinite(n) || n < 1 || n > 5) return undefined
  return Math.round(n * 10) / 10
}

/** Достаёт JSON из ответа ИИ: целиком, из блока ```json ... ``` или между первой { / [ и последней } / ]. */
export function extractJson(text: string): unknown {
  const t = text.trim().replace(/^﻿/, '')
  const attempts: string[] = [t]
  const fence = t.match(/```(?:json)?\s*([\s\S]*?)```/i)
  if (fence) attempts.push(fence[1])
  const start = t.search(/[[{]/)
  const end = Math.max(t.lastIndexOf('}'), t.lastIndexOf(']'))
  if (start >= 0 && end > start) attempts.push(t.slice(start, end + 1))
  for (const a of attempts) {
    try {
      return JSON.parse(a)
    } catch {
      // пробуем следующий вариант
    }
  }
  throw new ImportError('Не получилось прочитать ответ. Скопируй его целиком, вместе со скобками { }.')
}

function toGame(raw: unknown): NewGame | undefined {
  if (!raw || typeof raw !== 'object') return undefined
  const r = raw as Record<string, unknown>
  const title = typeof r.title === 'string' ? r.title.trim() : typeof r.name === 'string' ? r.name.trim() : ''
  if (!title) return undefined
  let minPlayers = posInt(r.minPlayers, 100)
  let maxPlayers = posInt(r.maxPlayers, 100)
  if (minPlayers && maxPlayers && minPlayers > maxPlayers) [minPlayers, maxPlayers] = [maxPlayers, minPlayers]
  let minMinutes = posInt(r.minMinutes, 6000)
  let maxMinutes = posInt(r.maxMinutes, 6000)
  if (minMinutes && maxMinutes && minMinutes > maxMinutes) [minMinutes, maxMinutes] = [maxMinutes, minMinutes]
  const cats = Array.isArray(r.categories) ? r.categories.filter((c): c is string => typeof c === 'string' && !!c.trim()) : []
  // Приводим к базовому списку, если ИИ написал категорию в другом регистре.
  const categories = [...new Set(cats.map((c) => BASE_CATEGORIES.find((b) => norm(b) === norm(c)) ?? c.trim()))]
  const year = posInt(r.year, 2100)
  const coverUrl = isCoverUrl(r.coverUrl) ? r.coverUrl : undefined
  return {
    title,
    year: year && year >= 1800 ? year : undefined,
    bggId: posInt(r.bggId, 10_000_000),
    coverUrl,
    minPlayers,
    maxPlayers,
    minMinutes,
    maxMinutes,
    minAge: posInt(r.minAge, 99),
    complexity: weight(r.complexity),
    categories,
    played: typeof r.played === 'boolean' ? r.played : undefined,
    note: typeof r.note === 'string' && r.note.trim() ? r.note.trim() : undefined,
    barcodes: Array.isArray(r.barcodes) ? r.barcodes.filter((b): b is string => typeof b === 'string' && /^\d{8,14}$/.test(b)) : [],
  }
}

/** Разбирает файл или вставленный текст. Дубликаты (и внутри файла, и с библиотекой) помечаются. */
export function parseImport(text: string, existing: Existing[]): ImportResult {
  const data = extractJson(text)
  const list = Array.isArray(data) ? data : data && typeof data === 'object' ? (data as Record<string, unknown>).games : undefined
  if (!Array.isArray(list)) throw new ImportError('В ответе нет списка игр («games»).')
  const seen = new Set<string>()
  const items: ImportItem[] = []
  let skipped = 0
  for (const raw of list) {
    const game = toGame(raw)
    if (!game) {
      skipped++
      continue
    }
    const key = norm(game.title)
    const same = findSame(existing, game)
    if (same) {
      const patch = emptyPatch(same, game)
      items.push({ game: { ...game, source: 'ai-import' }, duplicate: true, match: same.id && Object.keys(patch).length ? { id: same.id, title: same.title, patch } : undefined })
    } else items.push({ game: { ...game, source: 'ai-import' }, duplicate: seen.has(key) })
    seen.add(key)
  }
  if (!items.length) throw new ImportError('Не нашёл ни одной игры с названием.')
  return { items, skipped }
}

/** Экспорт библиотеки в тот же формат (резервная копия, перенос на другой телефон). */
export function exportLibrary(games: Game[], libraryName: string): string {
  const pick = (g: Game) => {
    const { id: _id, libraryId: _l, createdAt: _c, updatedAt: _u, deletedAt: _d, source: _s, dirty: _x, ownerId: _o, ownerName: _n, ...rest } = g
    return Object.fromEntries(Object.entries(rest).filter(([, v]) => v !== undefined && !(Array.isArray(v) && !v.length)))
  }
  return JSON.stringify({ format: FORMAT, version: VERSION, library: libraryName, exportedAt: new Date().toISOString(), games: games.map(pick) }, null, 2)
}
