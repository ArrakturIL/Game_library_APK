/**
 * Цепочка «что это за коробка» по штрихкоду:
 * своя библиотека → база кодов (GameUPC знает номер игры в BGG, UPCitemdb — хотя бы название) → BGG → человек.
 */
import { findByBarcode, findExisting, lookupBarcode, thingsBgg, toNewGame, type BarcodeInfo, type BggThing } from './bgg'
import type { Game, NewGame } from './types'

/** Ниже этой уверенности GameUPC вариант считаем догадкой и предлагаем выбрать из поиска. */
export const MIN_CONFIDENCE = 50

export type Resolved =
  /** cover — обложка из базы кодов, если у игры на полке её ещё нет */
  | { kind: 'have'; code: string; game: Game; cover?: string }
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
  if (have) {
    if (have.coverUrl) return { kind: 'have', code, game: have }
    const info = await deps.lookupBarcode(code).catch(() => undefined)
    const best = info?.candidates[0]
    const sure = best && (info.verified || (best.confidence ?? 0) >= MIN_CONFIDENCE)
    return { kind: 'have', code, game: have, cover: sure ? best.image ?? best.thumbnail : undefined }
  }
  const info = await deps.lookupBarcode(code)
  // GameUPC на незнакомый код отвечает догадками по похожему названию (уверенность 2–40%) — это не находка.
  const best = info.candidates[0]
  if (best && (info.verified || (best.confidence ?? 0) >= MIN_CONFIDENCE)) {
    // Уверены, если код подтверждён или вариант один и с высокой уверенностью.
    const sure = info.verified || (info.candidates.length === 1 && (best.confidence ?? 0) >= 80)
    let draft: NewGame
    let alt: string[] = [best.name]
    try {
      const [t] = await deps.thingsBgg([best.id])
      if (!t) throw new Error('no thing')
      draft = toNewGame(t, { barcode: code, source: 'barcode' })
      alt = [best.name, t.name, ...t.altNames]
    } catch {
      // BGG недоступен (или ещё не подключён) — карточка из того, что знает база кодов.
      draft = { title: best.name, year: best.year, bggId: best.id, coverUrl: best.image ?? best.thumbnail, barcodes: [code], source: 'barcode', categories: [] }
    }
    // Игра уже стоит на полке, только без этого кода (добавили вручную или через ИИ) — не дублируем,
    // а привязываем код к ней. Совпадение — по номеру BGG или по одному из её названий.
    const same = findExisting(games, { bggId: draft.bggId, title: draft.title, altTitles: alt })
    if (same) return { kind: 'have', code, game: same, cover: same.coverUrl ? undefined : draft.coverUrl }
    return { kind: 'found', code, draft, sure }
  }
  const name = info.name ?? best?.name
  if (name) return { kind: 'name', code, name }
  return { kind: 'none', code }
}
