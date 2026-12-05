/**
 * Цепочка «что это за коробка» по штрихкоду:
 * своя библиотека → база кодов (GameUPC знает номер игры в BGG, UPCitemdb — хотя бы название) → BGG → человек.
 */
import { findByBarcode, lookupBarcode, thingsBgg, toNewGame, type BarcodeInfo, type BggThing } from './bgg'
import type { Game, NewGame } from './types'

export type Resolved =
  | { kind: 'have'; code: string; game: Game }
  | { kind: 'found'; code: string; draft: NewGame; sure: boolean }
  /** точной игры нет, но есть название — искать по нему */
  | { kind: 'name'; code: string; name: string }
  | { kind: 'none'; code: string }

export interface ResolveDeps {
  lookupBarcode: (code: string) => Promise<BarcodeInfo>
  thingsBgg: (ids: number[]) => Promise<BggThing[]>
}

const live: ResolveDeps = { lookupBarcode: (c) => lookupBarcode(c), thingsBgg: (ids) => thingsBgg(ids) }

export async function resolveCode(code: string, games: Game[], deps: ResolveDeps = live): Promise<Resolved> {
  const have = findByBarcode(games, code)
  if (have) return { kind: 'have', code, game: have }
  const info = await deps.lookupBarcode(code)
  const best = info.candidates[0]
  if (best) {
    // Уверены, если код подтверждён или вариант один и с высокой уверенностью.
    const sure = info.verified || (info.candidates.length === 1 && (best.confidence ?? 0) >= 80)
    let draft: NewGame
    try {
      const [t] = await deps.thingsBgg([best.id])
      if (!t) throw new Error('no thing')
      draft = toNewGame(t, { barcode: code, source: 'barcode' })
    } catch {
      // BGG недоступен (или ещё не подключён) — карточка из того, что знает база кодов.
      draft = { title: best.name, year: best.year, bggId: best.id, coverUrl: best.image ?? best.thumbnail, barcodes: [code], source: 'barcode', categories: [] }
    }
    return { kind: 'found', code, draft, sure }
  }
  if (info.name) return { kind: 'name', code, name: info.name }
  return { kind: 'none', code }
}
