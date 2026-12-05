import type { Game } from './types'

/** «2–4», «30+», «до 60», «3» или '' — одинаково во всех списках и на столе. */
export const rangeText = (a?: number, b?: number) => (a && b ? (a === b ? `${a}` : `${a}–${b}`) : a ? `${a}+` : b ? `до ${b}` : '')

/** Короткая строка параметров для списков: «2–4 игр. · 30–45 мин». */
export function gameMeta(g: Pick<Game, 'minPlayers' | 'maxPlayers' | 'minMinutes' | 'maxMinutes'>): string {
  const p = rangeText(g.minPlayers, g.maxPlayers)
  const m = rangeText(g.minMinutes, g.maxMinutes)
  return [p && `${p} игр.`, m && `${m} мин`].filter(Boolean).join(' · ')
}
