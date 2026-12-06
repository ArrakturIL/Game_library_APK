/**
 * Цепочка «что это за коробка» по штрихкоду:
 * своя библиотека → база кодов (GameUPC знает номер игры в BGG, UPCitemdb — хотя бы название) → BGG → человек.
 */
import { aiGameInfo, cleanProductName, findByBarcode, findExisting, lookupBarcode, thingsBgg, toNewGame, type BarcodeInfo, type BggThing } from './bgg'
import type { Game, NewGame } from './types'
import type { GameInfo } from '../server/gameInfo'
import { findSimilar } from './similar'

/** Ниже этой уверенности GameUPC вариант считаем догадкой и предлагаем выбрать из поиска. */
export const MIN_CONFIDENCE = 50

export type Resolved =
  /** cover — обложка из базы кодов, если у игры на полке её ещё нет */
  | { kind: 'have'; code: string; game: Game; cover?: string }
  | { kind: 'found'; code: string; draft: NewGame; sure: boolean }
  /** на полке есть игра с похожим названием (возможно, опечатка) — спросить «это она?» */
  | { kind: 'similar'; code: string; game: Game; draft: NewGame }
  /** точной игры нет, но есть название — искать по нему */
  | { kind: 'name'; code: string; name: string }
  | { kind: 'none'; code: string }

export interface ResolveDeps {
  lookupBarcode: (code: string) => Promise<BarcodeInfo>
  thingsBgg: (ids: number[]) => Promise<BggThing[]>
  gameInfo?: (q: { title: string; year?: number; bggId?: number }) => Promise<GameInfo | null>
}

const live: ResolveDeps = { lookupBarcode: (c) => lookupBarcode(c), thingsBgg: (ids) => thingsBgg(ids), gameInfo: (q) => aiGameInfo(q) }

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
      // Остальные поля (игроки, время, возраст, сложность, категории) — от встроенного ИИ, если он знает игру.
      const info = await deps.gameInfo?.({ title: best.name, year: best.year, bggId: best.id }).catch(() => null)
      if (info) {
        const { ruTitle, ...fields } = info
        if (ruTitle) alt.push(ruTitle)
        draft = { ...draft, ...fields, title: ruTitle ?? draft.title, categories: fields.categories ?? [] }
      }
    }
    // Игра уже стоит на полке, только без этого кода (добавили вручную или через ИИ) — не дублируем,
    // а привязываем код к ней. Совпадение — по номеру BGG или по одному из её названий.
    const same = findExisting(games, { bggId: draft.bggId, title: draft.title, altTitles: alt })
    if (same) return { kind: 'have', code, game: same, cover: same.coverUrl ? undefined : draft.coverUrl }
    const near = findSimilar(games, [draft.title, ...alt], draft.bggId)
    if (near) return { kind: 'similar', code, game: near, draft }
    return { kind: 'found', code, draft, sure }
  }
  const name = info.name ?? best?.name
  if (name) {
    // Есть только название (например, «Соображарий: Москва» из UPCitemdb) — остальное просим у встроенного ИИ.
    const clean = cleanProductName(name) || name
    const ai = await deps.gameInfo?.({ title: clean }).catch(() => null)
    if (ai) {
      const { ruTitle, ...fields } = ai
      const draft: NewGame = { ...fields, title: ruTitle ?? clean, barcodes: [code], source: 'barcode', categories: fields.categories ?? [] }
      const same = findExisting(games, { title: draft.title, altTitles: [clean] })
      if (same) return { kind: 'have', code, game: same }
      const near = findSimilar(games, [draft.title, clean])
      if (near) return { kind: 'similar', code, game: near, draft }
      return { kind: 'found', code, draft, sure: false }
    }
    return { kind: 'name', code, name }
  }
  return { kind: 'none', code }
}

const FILL = ['year', 'bggId', 'coverUrl', 'minPlayers', 'maxPlayers', 'minMinutes', 'maxMinutes', 'minAge', 'complexity'] as const

/**
 * «Да, это она»: игра на полке получает код, правильное название и то, чего у неё не было.
 * Что человек уже заполнил сам — не трогаем.
 */
export function mergeFound(game: Game, draft: NewGame, code: string): Partial<Game> {
  const patch: Partial<Game> = {}
  if (draft.title && draft.title !== game.title) patch.title = draft.title
  if (!game.barcodes.includes(code)) patch.barcodes = [...game.barcodes, code]
  for (const k of FILL) if (game[k] === undefined && draft[k] !== undefined) (patch as Record<string, unknown>)[k] = draft[k]
  if (!game.categories.length && draft.categories?.length) patch.categories = draft.categories
  return patch
}
