import { describe, expect, it } from 'vitest'
import { foilInk, spineTitles } from './fit'

describe('spineTitles', () => {
  it('отбрасывает подзаголовок только запасным вариантом', () => {
    expect(spineTitles('Метро 2033.  2-е издание')).toEqual(['Метро 2033. 2-е издание', 'Метро 2033'])
    expect(spineTitles('Шерлок Холмс, детектив-консультант')).toEqual(['Шерлок Холмс, детектив-консультант', 'Шерлок Холмс'])
    expect(spineTitles('Неустрашимые: Нормандия')).toEqual(['Неустрашимые: Нормандия', 'Неустрашимые'])
    expect(spineTitles('Тип-топ')).toEqual(['Тип-топ'])
    expect(spineTitles('Кольт Экспресс')).toEqual(['Кольт Экспресс'])
  })
})

describe('foilInk', () => {
  it('золото на тёмных коробках, оттиск на светлых', () => {
    expect(foilInk('#F7E8C8')).toBe(true)
    expect(foilInk('#EBC765')).toBe(true)
    expect(foilInk('#2A1A0A')).toBe(false)
    expect(foilInk('#1B2833')).toBe(false)
  })
})
