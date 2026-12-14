/** Игровой стол: игроки, журнал партий и статистика по нему. */
import type { NastolkiDB } from './db'
import type { Game } from './types'
import { MEEPLE_COLORS } from './firstPlayer'
import { normTitle } from './types'
import { currentScope, editJournal } from './journalStore'

export interface Player {
  id: string
  name: string
  color: string
  createdAt: number
  updatedAt: number
  deletedAt?: number
}

export interface PlaySeat {
  /** id игрока из списка; у гостя без записи — нет */
  pid?: string
  name: string
  color: string
  score?: number
  win?: boolean
}

export interface Play {
  id: string
  /** игра с полки (если выбрана с полки) */
  gameId?: string
  gameTitle: string
  /** когда сыграли */
  at: number
  minutes?: number
  seats: PlaySeat[]
  note?: string
  createdAt: number
  updatedAt: number
  deletedAt?: number
}

const DAY = 86_400_000
/** «Давно не доставали»: полгода без партий */
export const DUST_DAYS = 180

const uuid = () => crypto.randomUUID()

export function nextColor(players: { color: string }[]): string {
  const used = new Set(players.map((p) => p.color))
  return MEEPLE_COLORS.find((c) => !used.has(c)) ?? MEEPLE_COLORS[players.length % MEEPLE_COLORS.length]
}

export async function listPlayers(db: NastolkiDB): Promise<Player[]> {
  const all = await db.journalPlayers.where('scope').equals(await currentScope(db)).toArray()
  return all.filter((p) => !p.deletedAt).sort((a, b) => a.createdAt - b.createdAt)
}

export async function addPlayer(db: NastolkiDB, name: string, color?: string): Promise<Player> {
  const clean = name.trim().slice(0, 40)
  if (!clean) throw new Error('Пустое имя')
  const live = await listPlayers(db)
  const same = live.find((p) => p.name.toLowerCase() === clean.toLowerCase())
  if (same) return same
  const t = Date.now()
  const p: Player = { id: uuid(), name: clean, color: color ?? nextColor(live), createdAt: t, updatedAt: t }
  await editJournal(db, scope => db.journalPlayers.add({ ...p, scope, dirty: 1 }))
  return p
}

export async function updatePlayer(db: NastolkiDB, id: string, patch: Partial<Pick<Player, 'name' | 'color'>>) {
  await editJournal(db, async scope => {
    const row = await db.journalPlayers.get([scope, id])
    if (row && !row.deletedAt) await db.journalPlayers.update([scope, id], {
      ...patch, updatedAt: Math.max(Date.now(), row.updatedAt + 1), dirty: 1,
    })
  })
}

export async function removePlayer(db: NastolkiDB, id: string) {
  await editJournal(db, async scope => {
    const row = await db.journalPlayers.get([scope, id])
    if (!row || row.deletedAt) return
    const t = Math.max(Date.now(), row.updatedAt + 1)
    await db.journalPlayers.update([scope, id], { deletedAt: t, updatedAt: t, dirty: 1 })
  })
}

export async function listPlays(db: NastolkiDB): Promise<Play[]> {
  const all = await db.journalPlays.where('scope').equals(await currentScope(db)).toArray()
  return all.filter((p) => !p.deletedAt).sort((a,b) => b.at - a.at)
}

export async function addPlay(db: NastolkiDB, play: Omit<Play, 'id' | 'createdAt' | 'updatedAt'>): Promise<Play> {
  const t = Date.now()
  const gameId = play.gameId?.split("/").at(-1)?.slice(0, 64) || undefined
  const p: Play = { ...play, gameId, id: uuid(), createdAt: t, updatedAt: t }
  await editJournal(db, scope => db.journalPlays.add({ ...p, scope, dirty: 1 }))
  return p
}

export async function removePlay(db: NastolkiDB, id: string) {
  await editJournal(db, async scope => {
    const row = await db.journalPlays.get([scope, id])
    if (!row || row.deletedAt) return
    const t = Math.max(Date.now(), row.updatedAt + 1)
    await db.journalPlays.update([scope, id], { deletedAt: t, updatedAt: t, dirty: 1 })
  })
}

/** Победители по очкам: больше лучше (или меньше, если low). Без очков — никого. */
export function winnersByScore(scores: (number | undefined)[], low = false): Set<number> {
  const vals = scores.map((s, i) => [s, i] as const).filter(([s]) => s !== undefined) as [number, number][]
  if (!vals.length) return new Set()
  const best = low ? Math.min(...vals.map(([s]) => s)) : Math.max(...vals.map(([s]) => s))
  return new Set(vals.filter(([s]) => s === best).map(([, i]) => i))
}

/** Ключ игры в журнале: игра с полки по id, иначе по названию. */
const keyOf = (p: Pick<Play, 'gameId' | 'gameTitle'>) => p.gameId ?? `t:${normTitle(p.gameTitle)}`

/** Последняя партия в каждую игру: по id игры и по названию (партии, записанные до появления игры на полке). */
export function lastPlayed(plays: Play[]): Map<string, number> {
  const m = new Map<string, number>()
  const put = (k: string, at: number) => m.set(k, Math.max(m.get(k) ?? 0, at))
  for (const p of plays) {
    if (p.gameId) put(p.gameId, p.at)
    put(`t:${normTitle(p.gameTitle)}`, p.at)
  }
  return m
}

/**
 * Пыльные коробки: полгода без партий (или полгода на полке и ни одной партии).
 * Пока журнал пуст, пыли нет: иначе у новичка запылится вся полка.
 */
export function dustyIds(games: Game[], plays: Play[], now = Date.now(), days = DUST_DAYS): Set<string> {
  const res = new Set<string>()
  if (!plays.length) return res
  const last = lastPlayed(plays)
  const limit = now - days * DAY
  for (const g of games) {
    const at = Math.max(last.get(g.id) ?? 0, last.get(`t:${normTitle(g.title)}`) ?? 0)
    if ((at || g.createdAt) < limit) res.add(g.id)
  }
  return res
}

export interface PersonStat { name: string; color: string; plays: number; wins: number }

/** Игроки: партии и победы. Свои игроки по id, гости — по имени. */
export function personStats(plays: Play[], players: Player[]): PersonStat[] {
  const byId = new Map(players.map((p) => [p.id, p]))
  const m = new Map<string, PersonStat>()
  for (const play of plays)
    for (const s of play.seats) {
      const known = s.pid ? byId.get(s.pid) : undefined
      const k = known ? known.id : `n:${s.name.toLowerCase()}`
      const cur = m.get(k) ?? { name: known?.name ?? s.name, color: known?.color ?? s.color, plays: 0, wins: 0 }
      cur.plays++
      if (s.win) cur.wins++
      m.set(k, cur)
    }
  return [...m.values()].sort((a, b) => b.wins - a.wins || b.plays - a.plays || a.name.localeCompare(b.name, 'ru'))
}

export interface GameStat { key: string; title: string; gameId?: string; plays: number; last: number }

export function gameStats(plays: Play[]): GameStat[] {
  const m = new Map<string, GameStat>()
  for (const p of plays) {
    const k = keyOf(p)
    const cur = m.get(k) ?? { key: k, title: p.gameTitle, gameId: p.gameId, plays: 0, last: 0 }
    cur.plays++
    cur.last = Math.max(cur.last, p.at)
    m.set(k, cur)
  }
  return [...m.values()].sort((a, b) => b.plays - a.plays || b.last - a.last)
}

export interface Summary { last?: Play; month: number; champion?: PersonStat }

export function summary(plays: Play[], players: Player[], now = Date.now()): Summary {
  const month = plays.filter((p) => p.at > now - 30 * DAY).length
  const champ = personStats(plays, players).find((s) => s.wins > 0)
  return { last: plays[0], month, champion: champ }
}

/** Дата по-русски: «сегодня», «вчера», «3 дек», «3 дек 2025». */
export function dayLabel(at: number, now = Date.now()): string {
  const d = new Date(at)
  const n = new Date(now)
  const sameDay = (a: Date, b: Date) => a.toDateString() === b.toDateString()
  if (sameDay(d, n)) return 'сегодня'
  if (sameDay(d, new Date(now - DAY))) return 'вчера'
  const m = ['янв', 'фев', 'мар', 'апр', 'мая', 'июн', 'июл', 'авг', 'сен', 'окт', 'ноя', 'дек'][d.getMonth()]
  return d.getFullYear() === n.getFullYear() ? `${d.getDate()} ${m}` : `${d.getDate()} ${m} ${d.getFullYear()}`
}
