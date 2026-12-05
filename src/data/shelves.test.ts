import { describe, expect, it } from 'vitest'
import { emptyShelves, frequent, loadShelves, noteOpen, saveShelves, toggleFav } from './shelves'

describe('боковые полки', () => {
  it('любимых не больше четырёх: пятая вытесняет самую давнюю', () => {
    let s = emptyShelves()
    for (const id of ['a', 'b', 'c', 'd']) s = toggleFav(s, id).state
    const r = toggleFav(s, 'e')
    expect(r.dropped).toBe('a')
    expect(r.state.fav).toEqual(['b', 'c', 'd', 'e'])
    expect(toggleFav(r.state, 'c').state.fav).toEqual(['b', 'd', 'e'])
  })

  it('частые: открывали хотя бы дважды, без любимых и удалённых, свежие важнее старых', () => {
    const now = 100 * 86_400_000
    let s = emptyShelves()
    s = noteOpen(noteOpen(s, 'once', now), 'x', now)
    for (let i = 0; i < 3; i++) s = noteOpen(s, 'old', now - 90 * 86_400_000)
    for (let i = 0; i < 2; i++) s = noteOpen(s, 'fresh', now)
    for (let i = 0; i < 5; i++) s = noteOpen(s, 'gone', now)
    for (let i = 0; i < 5; i++) s = noteOpen(s, 'fav', now)
    s = toggleFav(s, 'fav').state
    expect(frequent(s, new Set(['once', 'old', 'fresh', 'fav']), now)).toEqual(['fresh', 'old'])
  })

  it('битое хранилище не ломает приложение', () => {
    const mem: Record<string, string> = {}
    const st = { getItem: (k: string) => mem[k] ?? null, setItem: (k: string, v: string) => void (mem[k] = v) }
    expect(loadShelves(st)).toEqual(emptyShelves())
    mem['nastolki:shelves'] = '{oops'
    expect(loadShelves(st)).toEqual(emptyShelves())
    saveShelves(toggleFav(emptyShelves(), 'a').state, st)
    expect(loadShelves(st).fav).toEqual(['a'])
  })
})
