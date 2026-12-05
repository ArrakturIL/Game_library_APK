import { describe, expect, it } from 'vitest'
import { distance, findSimilar, isTypoOf } from './similar'

describe('similar titles', () => {
  it('counts edits', () => {
    expect(distance('каркасон', 'каркассон')).toBe(1)
    expect(distance('abc', 'abc')).toBe(0)
  })
  it('treats small typos as the same game, different games as different', () => {
    expect(isTypoOf('Каркасон', 'Каркассон')).toBe(true)
    expect(isTypoOf('Пандемя', 'Пандемия')).toBe(true)
    expect(isTypoOf('Spirit Isalnd', 'Spirit Island')).toBe(true)
    expect(isTypoOf('Терраформирование марса', 'Терраформирование Марса')).toBe(true)
    expect(isTypoOf('Азул', 'Агрикола')).toBe(false)
    expect(isTypoOf('Манчкин', 'Манчкин Квест')).toBe(false)
    expect(isTypoOf('Го', 'Ро')).toBe(false)
  })
  it('finds the closest game and skips ones that are another BGG game', () => {
    const games = [{ title: 'Каркасон' }, { title: 'Каркас', bggId: 5 }, { title: 'Азул' }]
    expect(findSimilar(games, ['Каркассон', 'Carcassonne'], 822)?.title).toBe('Каркасон')
    expect(findSimilar(games, ['Агрикола'])).toBeUndefined()
  })
})
