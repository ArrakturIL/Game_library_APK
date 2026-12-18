/**
 * Подсказки «собрать серию / убрать дополнение в коробку»: что BGG знает об играх, хранится на телефоне,
 * чтобы не спрашивать сервер при каждом открытии картотеки. Отказы («Не надо») — тоже здесь.
 */
import { thingsBgg } from './bgg'
import type { BggLinks } from './groups'

const LINKS = 'nastolki:bggLinks'
const NO = 'nastolki:groupsNo'
const FRESH = 14 * 86_400_000

type Stored = Record<string, BggLinks & { at: number }>

function read<T>(key: string, fallback: T, storage: Pick<Storage, 'getItem'>): T {
  try {
    return (JSON.parse(storage.getItem(key) ?? 'null') as T | null) ?? fallback
  } catch {
    return fallback
  }
}
function write(key: string, value: unknown, storage: Pick<Storage, 'setItem'>) {
  try {
    storage.setItem(key, JSON.stringify(value))
  } catch {
    /* переполнено или запрещено — подсказки просто не запомнятся */
  }
}

export function loadLinks(storage: Pick<Storage, 'getItem'> = localStorage): Map<number, BggLinks> {
  return new Map(Object.entries(read<Stored>(LINKS, {}, storage)).map(([id, v]) => [Number(id), v]))
}

/** Какие номера BGG надо (до)узнать: новых нет в памяти или они старше двух недель. */
export function staleIds(ids: number[], now = Date.now(), storage: Pick<Storage, 'getItem'> = localStorage): number[] {
  const s = read<Stored>(LINKS, {}, storage)
  return [...new Set(ids)].filter((id) => !s[id] || now - s[id].at > FRESH)
}

/** Спросить сервер про игры и запомнить. Ошибки сети молча пропускаем: подсказки не главное. */
export async function refreshLinks(ids: number[], now = Date.now(), storage: Storage = localStorage): Promise<boolean> {
  const need = staleIds(ids, now, storage)
  if (!need.length) return false
  const things = await thingsBgg(need).catch(() => [])
  if (!things.length) return false
  const s = read<Stored>(LINKS, {}, storage)
  for (const t of things) s[t.id] = { series: t.series ?? [], expands: t.expands ?? [], isExpansion: t.isExpansion, at: now }
  write(LINKS, s, storage)
  return true
}

export const loadDismissed = (storage: Pick<Storage, 'getItem'> = localStorage) => new Set(read<string[]>(NO, [], storage))
export function dismiss(key: string, storage: Storage = localStorage): Set<string> {
  const s = loadDismissed(storage)
  s.add(key)
  write(NO, [...s], storage)
  return s
}
