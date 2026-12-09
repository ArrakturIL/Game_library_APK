import 'fake-indexeddb/auto'
import { describe, expect, it } from 'vitest'
import { NastolkiDB } from './db'
import { addPlay, addPlayer, dayLabel, dustyIds, gameStats, listPlayers, listPlays, personStats, removePlay, summary, winnersByScore, type Play } from './plays'
import type { Game } from './types'

const DAY = 86_400_000
const NOW = new Date(2026, 11, 9, 12).getTime()
const game = (id: string, title: string, createdAt = NOW - 400 * DAY) => ({ id, title, createdAt }) as Game
const play = (p: Partial<Play>): Play => ({ id: Math.random().toString(), gameTitle: 'X', at: NOW, seats: [], createdAt: 0, updatedAt: 0, ...p })

describe('plays', () => {
  it('winners by score, ties and low', () => {
    expect([...winnersByScore([3, 7, 7])]).toEqual([1, 2])
    expect([...winnersByScore([3, 7, undefined], true)]).toEqual([0])
    expect(winnersByScore([undefined]).size).toBe(0)
  })
  it('no dust while journal is empty', () => {
    expect(dustyIds([game('a', 'A')], [], NOW).size).toBe(0)
  })
  it('dust after half a year, by id or by title', () => {
    const games = [game('a', 'Каркассон'), game('b', 'Диксит'), game('c', 'Новая', NOW - 10 * DAY), game('d', 'Ёлка')]
    const plays = [play({ gameId: 'a', gameTitle: 'Каркассон', at: NOW - 200 * DAY }), play({ gameTitle: 'диксит', at: NOW - 5 * DAY }), play({ gameTitle: 'елка', at: NOW - DAY })]
    expect([...dustyIds(games, plays, NOW)].sort()).toEqual(['a'])
  })
  it('person and game stats', () => {
    const plays = [
      play({ gameTitle: 'A', seats: [{ pid: 'm', name: 'Маша', color: '#f00', win: true }, { name: 'Гость', color: '#00f' }] }),
      play({ gameTitle: 'A', at: NOW - DAY, seats: [{ pid: 'm', name: 'Маша', color: '#f00' }, { name: 'гость', color: '#00f', win: true }] }),
      play({ gameTitle: 'B', seats: [{ pid: 'm', name: 'Маша', color: '#f00', win: true }] }),
    ]
    const ps = personStats(plays, [{ id: 'm', name: 'Маша', color: '#f00', createdAt: 0, updatedAt: 0 }])
    expect(ps.map((p) => [p.name, p.plays, p.wins])).toEqual([['Маша', 3, 2], ['Гость', 2, 1]])
    expect(gameStats(plays).map((g) => [g.title, g.plays])).toEqual([['A', 2], ['B', 1]])
    const s = summary(plays, [], NOW)
    expect(s.month).toBe(3)
    expect(s.champion?.name).toBe('Маша')
  })
  it('day labels', () => {
    expect(dayLabel(NOW, NOW)).toBe('сегодня')
    expect(dayLabel(NOW - DAY, NOW)).toBe('вчера')
    expect(dayLabel(new Date(2026, 2, 3).getTime(), NOW)).toBe('3 мар')
    expect(dayLabel(new Date(2025, 11, 3).getTime(), NOW)).toBe('3 дек 2025')
  })
  it('stores players and plays', async () => {
    const db = new NastolkiDB('plays-test')
    const a = await addPlayer(db, ' Маша ')
    const b = await addPlayer(db, 'маша')
    expect(b.id).toBe(a.id)
    const c = await addPlayer(db, 'Петя')
    expect(c.color).not.toBe(a.color)
    expect((await listPlayers(db)).length).toBe(2)
    const p = await addPlay(db, { gameTitle: 'A', at: NOW, seats: [] })
    await addPlay(db, { gameTitle: 'B', at: NOW + 1, seats: [] })
    expect((await listPlays(db)).map((x) => x.gameTitle)).toEqual(['B', 'A'])
    await removePlay(db, p.id)
    expect((await listPlays(db)).length).toBe(1)
  })
})
