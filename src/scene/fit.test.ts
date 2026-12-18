import { describe, expect, it } from 'vitest'
import { spineTitles } from './fit'

describe('spineTitles', () => {
  it('отбрасывает подзаголовок только запасным вариантом', () => {
    expect(spineTitles('Метро 2033.  2-е издание')).toEqual(['Метро 2033. 2-е издание', 'Метро 2033'])
    expect(spineTitles('Шерлок Холмс, детектив-консультант')).toEqual(['Шерлок Холмс, детектив-консультант', 'Шерлок Холмс'])
    expect(spineTitles('Неустрашимые: Нормандия')).toEqual(['Неустрашимые: Нормандия', 'Неустрашимые'])
    expect(spineTitles('Тип-топ')).toEqual(['Тип-топ'])
    expect(spineTitles('Кольт Экспресс')).toEqual(['Кольт Экспресс'])
  })
})
