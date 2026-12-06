import { describe, expect, it } from 'vitest'
import { exportLibrary, extractJson, ImportError, parseImport } from './importExport'
import type { Game } from './types'

describe('extractJson', () => {
  it('reads plain JSON, fenced JSON and JSON inside chatter', () => {
    expect(extractJson('{"a":1}')).toEqual({ a: 1 })
    expect(extractJson('Вот файл:\n```json\n{"a":2}\n```\nУдачи!')).toEqual({ a: 2 })
    expect(extractJson('Готово! {"a":3} Пиши, если что')).toEqual({ a: 3 })
  })
  it('explains when nothing is readable', () => {
    expect(() => extractJson('просто текст')).toThrow(ImportError)
  })
})

describe('parseImport', () => {
  const text = JSON.stringify({
    format: 'nastolki-library',
    version: 1,
    games: [
      { title: 'Каркассон', minPlayers: 5, maxPlayers: 2, minMinutes: '35', minAge: 7, complexity: '1,9', categories: ['семейные', 'Тайлы'], bggId: 822 },
      { title: '  ' },
      { name: 'Азул', complexity: 9, year: 30 },
      { title: 'каркассон' },
      'мусор',
    ],
  })

  it('cleans fields and marks duplicates', () => {
    const r = parseImport(text, [{ title: 'Азул' }])
    expect(r.skipped).toBe(2)
    expect(r.items.map((i) => [i.game.title, i.duplicate])).toEqual([
      ['Каркассон', false],
      ['Азул', true],
      ['каркассон', true],
    ])
    const c = r.items[0].game
    expect(c).toMatchObject({ minPlayers: 2, maxPlayers: 5, minMinutes: 35, minAge: 7, complexity: 1.9, bggId: 822, source: 'ai-import' })
    expect(c.categories).toEqual(['Семейные', 'Тайлы'])
    expect(r.items[1].game.complexity).toBeUndefined()
    expect(r.items[1].game.year).toBeUndefined()
  })

  it('accepts a bare array', () => {
    expect(parseImport('[{"title":"Диксит"}]', []).items).toHaveLength(1)
  })

  it('rejects input without games', () => {
    expect(() => parseImport('{"foo":1}', [])).toThrow(ImportError)
    expect(() => parseImport('{"games":[{}]}', [])).toThrow(ImportError)
  })
})

describe('exportLibrary', () => {
  it('round-trips through parseImport', () => {
    const g: Game = {
      id: '1', libraryId: 'l', title: 'Серп', minPlayers: 1, maxPlayers: 5, complexity: 3.4,
      categories: ['Стратегии'], barcodes: [], source: 'manual', createdAt: 1, updatedAt: 2, played: true,
    }
    const json = exportLibrary([g], 'Моя библиотека')
    expect(json).not.toContain('libraryId')
    const back = parseImport(json, []).items[0].game
    expect(back).toMatchObject({ title: 'Серп', minPlayers: 1, maxPlayers: 5, complexity: 3.4, categories: ['Стратегии'], played: true })
  })
})

describe('repeat import', () => {
  it('does not duplicate games already on the shelf and fills their empty fields', () => {
    const shelf = [
      { id: 'a', title: 'Каркассон', minPlayers: 2, categories: [] as string[] },
      { id: 'b', title: 'Азул', bggId: 230802, minPlayers: 2, maxPlayers: 4, minMinutes: 30, maxMinutes: 45, minAge: 8, complexity: 1.8, categories: ['Семейные'] },
    ]
    const text = JSON.stringify({ games: [
      { title: 'Каркасон', bggId: 822, minPlayers: 3, maxPlayers: 5, categories: ['Семейные'] },
      { title: 'Azul', bggId: 230802, minPlayers: 2 },
      { title: 'Диксит' },
      { title: 'Диксит' },
    ] })
    const r = parseImport(text, shelf)
    expect(r.items.map((i) => i.duplicate)).toEqual([true, true, false, true])
    expect(r.items[0].match).toEqual({ id: 'a', title: 'Каркассон', patch: { bggId: 822, maxPlayers: 5, categories: ['Семейные'] } })
    expect(r.items[1].match).toBeUndefined()
  })
})
