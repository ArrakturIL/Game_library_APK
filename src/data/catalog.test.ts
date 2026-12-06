import { describe, expect, it } from 'vitest'
import { byLetter, letterOf, LATIN } from './catalog'
import type { Game } from './types'

const g = (title: string) => ({ id: title, title }) as Game

describe('картотека', () => {
  it('буква раздела: Ё = Е, цифры и знаки — под #', () => {
    expect(letterOf('ёлка')).toBe('Е')
    expect(letterOf('7 чудес')).toBe('#')
    expect(letterOf(' carcassonne')).toBe(LATIN)
  })
  it('соседние игры на одну букву — на одной карточке', () => {
    expect(byLetter([g('Ава'), g('Азул'), g('Бэнг'), g('Ёж'), g('Еда')]).map(([l, list]) => [l, list.length])).toEqual([['А', 2], ['Б', 1], ['Е', 2]])
  })
  it('латиница — одним разделом в конце, # — в начале, русская и латинская А не смешиваются', () => {
    const list = [g('7 чудес'), g('Андор'), g('Эпоха'), g('Alias'), g('Azul'), g('Codenames'), g('Ticket')]
    expect(byLetter(list).map(([l, l2]) => [l, l2.length])).toEqual([['#', 1], ['А', 1], ['Э', 1], [LATIN, 4]])
  })
})
