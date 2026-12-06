import { complexityLevel, type ComplexityLevel, type Game } from './types'

/**
 * Состояние фильтров на столе. undefined = фильтр не задан.
 * Игры, у которых нужное поле не заполнено, НЕ скрываются: лучше показать лишнее, чем потерять игру.
 */
export interface Filters {
  /** сколько человек будет играть; 5 означает «5 и больше» */
  players?: number
  /** сколько минут есть на партию */
  minutes?: number
  complexity?: ComplexityLevel
  /** возраст самого младшего игрока */
  age?: number
  /** любая из отмеченных категорий (ИЛИ); пусто = undefined */
  categories?: string[]
  played?: boolean
  /** чьи игры: ownerId телефона */
  owner?: string
}

/** Значения фильтров на столе. Подобраны по 2000 самых популярных игр BGG (см. DECISIONS.md). */
export const MANY_PLAYERS = 5
export const PLAYER_STEPS = [1, 2, 3, 4, MANY_PLAYERS]
export const MINUTE_STEPS = [20, 45, 90]
export const AGE_STEPS = [8, 10, 12]

export const isEmpty = (f: Filters) => Object.values(f).every((v) => v === undefined)

export function matches(g: Game, f: Filters): boolean {
  if (f.players !== undefined) {
    if (f.players >= MANY_PLAYERS) {
      // «5+»: большая компания, игра должна вмещать хотя бы пятерых.
      if (g.maxPlayers !== undefined && g.maxPlayers < MANY_PLAYERS) return false
    } else {
      if (g.minPlayers !== undefined && g.minPlayers > f.players) return false
      if (g.maxPlayers !== undefined && g.maxPlayers < f.players) return false
    }
  }
  if (f.minutes !== undefined) {
    const t = g.minMinutes ?? g.maxMinutes
    if (t !== undefined && t > f.minutes) return false
  }
  if (f.complexity !== undefined) {
    const lvl = complexityLevel(g.complexity)
    if (lvl !== undefined && lvl !== f.complexity) return false
  }
  if (f.age !== undefined && g.minAge !== undefined && g.minAge > f.age) return false
  if (f.categories?.length && !f.categories.some((c) => g.categories.includes(c))) return false
  if (f.played !== undefined && !!g.played !== f.played) return false
  if (f.owner !== undefined && g.ownerId !== f.owner) return false
  return true
}

export function applyFilters(games: Game[], f: Filters): Game[] {
  return isEmpty(f) ? games : games.filter((g) => matches(g, f))
}

/** Случайная игра среди подходящих. rnd можно подменить в тестах. */
export function pickRandom<T>(pool: T[], rnd: () => number = Math.random, avoid?: T): T | undefined {
  if (!pool.length) return undefined
  const options = pool.length > 1 && avoid !== undefined ? pool.filter((x) => x !== avoid) : pool
  return options[Math.floor(rnd() * options.length)]
}
