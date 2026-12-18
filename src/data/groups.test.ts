import { describe, expect, it } from 'vitest'
import { catalogItems, commonTitle, dlcByBase, itemsByLetter, suggestGroups, withoutDlc, type BggLinks } from './groups'
import type { Game } from './types'

const g = (id: string, title: string, extra: Partial<Game> = {}): Game => ({
  id, title, libraryId: 'L', categories: [], barcodes: [], source: 'manual', createdAt: 0, updatedAt: 0, ...extra,
})

const architects = g('a', 'Архитекторы Западного королевства', { bggId: 1, series: 'Западное королевство' })
const viscounts = g('v', 'Виконты Западного королевства', { bggId: 2, series: 'Западное королевство' })
const andor = g('n', 'Андор', { bggId: 10 })
const hero = g('h', 'Андор: Тёмный герой', { bggId: 11, expansionOf: 'n' })
const orphan = g('o', 'Каракас: дополнение', { expansionOf: 'gone' })

describe('серии и дополнения', () => {
  it('дополнение без своей коробки, пока основная игра в списке', () => {
    const list = [architects, andor, hero, orphan]
    expect(withoutDlc(list).map((x) => x.id)).toEqual(['a', 'n', 'o'])
    expect(dlcByBase(list).get('n')?.map((x) => x.id)).toEqual(['h'])
  })

  it('серия — одна стопка под буквой серии, дополнения — внутри основной игры', () => {
    const items = catalogItems([architects, viscounts, andor, hero])
    expect(items.map((i) => i.title)).toEqual(['Андор', 'Западное королевство'])
    const [first, second] = items
    expect(first.kind === 'game' && first.entry.dlc.map((x) => x.id)).toEqual(['h'])
    expect(second.kind === 'series' && second.entries.map((e) => e.game.id)).toEqual(['a', 'v'])
    expect(itemsByLetter(items).map(([l]) => l)).toEqual(['А', 'З'])
  })

  it('серия из одной подходящей игры — обычная карточка', () => {
    const items = catalogItems([architects, viscounts], new Set(['v']))
    expect(items).toMatchObject([{ kind: 'game', title: 'Виконты Западного королевства' }])
  })

  it('общая часть названий', () => {
    expect(commonTitle(['Архитекторы Западного королевства', 'Виконты Западного королевства', 'Паладины Западного королевства'])).toBe('Западного королевства')
    expect(commonTitle(['Андор', 'Андор: Последняя надежда'])).toBe('Андор')
    expect(commonTitle(['Каркассон', 'Манчкин'])).toBeUndefined()
  })
})

describe('подсказки по BGG', () => {
  const links = new Map<number, BggLinks>([
    [1, { series: ['West Kingdom Trilogy (Garphill Games)'], expands: [], isExpansion: false }],
    [2, { series: ['West Kingdom Trilogy (Garphill Games)'], expands: [], isExpansion: false }],
    [3, { series: ['West Kingdom Trilogy (Garphill Games)'], expands: [], isExpansion: false }],
    [10, { series: [], expands: [], isExpansion: false }],
    [11, { series: [], expands: [10], isExpansion: true }],
  ])
  const a = g('a', 'Архитекторы Западного королевства', { bggId: 1 })
  const v = g('v', 'Виконты Западного королевства', { bggId: 2 })
  const p = g('p', 'Паладины Западного королевства', { bggId: 3 })
  const n = g('n', 'Андор', { bggId: 10 })
  const h = g('h', 'Андор: Тёмный герой', { bggId: 11 })

  it('предлагает серию и дополнение', () => {
    const s = suggestGroups([a, v, p, n, h], links, new Set())
    expect(s).toMatchObject([
      { kind: 'dlc', base: { id: 'n' }, dlc: [{ id: 'h' }] },
      { kind: 'series', name: 'Западного королевства', games: [{ id: 'a' }, { id: 'v' }, { id: 'p' }] },
    ])
  })

  it('не предлагает уже собранное и то, от чего отказались', () => {
    const done = [a, v, p].map((x) => ({ ...x, series: 'Западное королевство' }))
    expect(suggestGroups([...done, n, { ...h, expansionOf: 'n' }], links, new Set())).toEqual([])
    const [first] = suggestGroups([a, v, n, h], links, new Set())
    expect(suggestGroups([a, v, n, h], links, new Set([first.key]))).toHaveLength(1)
  })

  it('новую игру серии предлагает добавить к уже собранной, с тем же названием', () => {
    const done = [a, v].map((x) => ({ ...x, series: 'Западное королевство' }))
    expect(suggestGroups([...done, p], links, new Set())).toMatchObject([{ kind: 'series', name: 'Западное королевство' }])
  })
})
