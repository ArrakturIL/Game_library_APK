import { expect, it } from 'vitest'
import { plural } from './plural'

it('picks the right Russian form', () => {
  const f: [string, string, string] = ['игра', 'игры', 'игр']
  expect([0, 1, 2, 5, 11, 21, 22, 112, 101].map((n) => plural(n, f))).toEqual([
    'игр', 'игра', 'игры', 'игр', 'игр', 'игра', 'игры', 'игр', 'игра',
  ])
})
