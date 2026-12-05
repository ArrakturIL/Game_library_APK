import { expect, it } from 'vitest'
import { gameMeta, rangeText } from './format'

it('диапазоны и строка параметров', () => {
  expect(rangeText(2, 4)).toBe('2–4')
  expect(rangeText(3, 3)).toBe('3')
  expect(rangeText(30)).toBe('30+')
  expect(rangeText(undefined, 60)).toBe('до 60')
  expect(gameMeta({ minPlayers: 2, maxPlayers: 4, minMinutes: 30, maxMinutes: 45 })).toBe('2–4 игр. · 30–45 мин')
  expect(gameMeta({})).toBe('')
})
