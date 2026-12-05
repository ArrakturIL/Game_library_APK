import { describe, expect, it } from 'vitest'
import { byLetter, letterOf } from './catalog'
import type { Game } from './types'

const g = (title: string) => ({ id: title, title }) as Game

describe('картотека', () => {
  it('буква раздела: Ё = Е, цифры и знаки — под #', () => {
    expect(letterOf('ёлка')).toBe('Е')
    expect(letterOf('7 чудес')).toBe('#')
    expect(letterOf(' carcassonne')).toBe('C')
  })
  it('соседние игры на одну букву — на одной карточке', () => {
    expect(byLetter([g('Ава'), g('Азул'), g('Бэнг'), g('Ёж'), g('Еда')]).map(([l, list]) => [l, list.length])).toEqual([['А', 2], ['Б', 1], ['Е', 2]])
  })
})
