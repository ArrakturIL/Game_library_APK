/**
 * Боковые полки шкафа: слева «Любимые», справа «Частые».
 * Хранятся только на этом телефоне (у каждого в семье свои любимые), в localStorage.
 */

export const SIDE_SLOTS = 4
const KEY = 'nastolki:shelves'
const DAY = 86_400_000
/** Через сколько дней открытие «весит» вдвое меньше */
const HALF_LIFE_DAYS = 30

export interface ShelfState {
  /** id любимых игр, самые новые в конце */
  fav: string[]
  /** id → [сколько раз открывали, когда последний раз] */
  opens: Record<string, [number, number]>
}

export const emptyShelves = (): ShelfState => ({ fav: [], opens: {} })

export function loadShelves(storage: Pick<Storage, 'getItem'> = localStorage): ShelfState {
  try {
    const s = JSON.parse(storage.getItem(KEY) ?? 'null') as Partial<ShelfState> | null
    return { fav: Array.isArray(s?.fav) ? s.fav : [], opens: s?.opens && typeof s.opens === 'object' ? s.opens : {} }
  } catch {
    return emptyShelves()
  }
}

export function saveShelves(s: ShelfState, storage: Pick<Storage, 'setItem'> = localStorage) {
  try {
    storage.setItem(KEY, JSON.stringify(s))
  } catch {
    /* переполнено или запрещено — не страшно */
  }
}

/**
 * Отметить/снять любимую. Мест на полке 4: пятая вытесняет самую давнюю.
 * Возвращает новое состояние и вытесненный id, если был.
 */
export function toggleFav(s: ShelfState, id: string): { state: ShelfState; dropped?: string } {
  if (s.fav.includes(id)) return { state: { ...s, fav: s.fav.filter((x) => x !== id) } }
  const fav = [...s.fav, id]
  const dropped = fav.length > SIDE_SLOTS ? fav.shift() : undefined
  return { state: { ...s, fav }, dropped }
}

export function noteOpen(s: ShelfState, id: string, now = Date.now()): ShelfState {
  const [n] = s.opens[id] ?? [0, 0]
  return { ...s, opens: { ...s.opens, [id]: [n + 1, now] } }
}

/** Вес «частоты»: число открытий, старые постепенно забываются. */
export function score([n, t]: [number, number], now = Date.now()): number {
  const days = Math.max(0, (now - t) / DAY)
  return n * Math.pow(0.5, days / HALF_LIFE_DAYS)
}

/**
 * «Частые»: до 4 игр, которые открывали хотя бы дважды, без тех, что уже в «Любимых».
 * known — id игр, которые сейчас есть в библиотеке.
 */
export function frequent(s: ShelfState, known: Set<string>, now = Date.now()): string[] {
  const fav = new Set(s.fav)
  return Object.entries(s.opens)
    .filter(([id, [n]]) => n >= 2 && known.has(id) && !fav.has(id))
    .sort((a, b) => score(b[1], now) - score(a[1], now) || a[0].localeCompare(b[0]))
    .slice(0, SIDE_SLOTS)
    .map(([id]) => id)
}
