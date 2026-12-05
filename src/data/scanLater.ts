/** Коды из «скана подряд», которые не нашлись сами. Хранятся на телефоне, разбираются потом. */
export interface LaterItem {
  code: string
  /** название из базы штрихкодов, если было */
  name?: string
  at: number
}

const KEY = 'nastolki:scan-later'

export function loadLater(storage: Pick<Storage, 'getItem'> = localStorage): LaterItem[] {
  try {
    const v = JSON.parse(storage.getItem(KEY) ?? '[]') as LaterItem[]
    return Array.isArray(v) ? v.filter((x) => typeof x?.code === 'string') : []
  } catch {
    return []
  }
}

function save(items: LaterItem[], storage: Pick<Storage, 'setItem'>) {
  storage.setItem(KEY, JSON.stringify(items))
}

export function addLater(item: LaterItem, storage: Pick<Storage, 'getItem' | 'setItem'> = localStorage): LaterItem[] {
  const items = loadLater(storage).filter((x) => x.code !== item.code)
  items.push(item)
  save(items, storage)
  return items
}

/** Убрать коды, которые уже привязаны к играм. */
export function dropLater(codes: string[], storage: Pick<Storage, 'getItem' | 'setItem'> = localStorage): LaterItem[] {
  const items = loadLater(storage)
  const left = items.filter((x) => !codes.includes(x.code))
  if (left.length !== items.length) save(left, storage)
  return left
}
