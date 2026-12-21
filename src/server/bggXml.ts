/**
 * Разбор ответов BGG XML API2 в простые объекты. Без зависимости от Cloudflare:
 * работает и в Pages Function, и в тестах.
 */
import { XMLParser } from 'fast-xml-parser'

/** Игра из BGG как есть (данные BGG не правим, только раскладываем по полям). */
export interface BggThing {
  id: number
  /** основное название (обычно английское) */
  name: string
  /** другие названия, в том числе русские */
  altNames: string[]
  year?: number
  minPlayers?: number
  maxPlayers?: number
  minMinutes?: number
  maxMinutes?: number
  minAge?: number
  /** «вес» BGG, 1–5 */
  weight?: number
  image?: string
  thumbnail?: string
  categories: string[]
  mechanics: string[]
  /** рейтинги по жанрам: familygames, strategygames, partygames… */
  subdomains: string[]
  isExpansion: boolean
  /** серии BGG («Series: …» без приставки): по ним подсказываем, какие игры собрать в одну стопку */
  series: string[]
  /** у дополнения — номера основных игр, к которым оно выходит */
  expands: number[]
}

export interface BggHit {
  id: number
  name: string
  year?: number
  isExpansion: boolean
}

export interface BggOwned {
  id: number
  name: string
  year?: number
  image?: string
  thumbnail?: string
}

const ARRAYS = new Set(['item', 'name', 'link', 'rank'])
const parser = new XMLParser({
  ignoreAttributes: false,
  attributeNamePrefix: '',
  textNodeName: '#text',
  parseAttributeValue: false,
  parseTagValue: false,
  isArray: (tag) => ARRAYS.has(tag),
  htmlEntities: true,
})

type Node = Record<string, unknown>
const arr = (v: unknown): Node[] => (Array.isArray(v) ? (v as Node[]) : v ? [v as Node] : [])
const attr = (n: unknown, key = 'value'): string | undefined => {
  if (n === undefined || n === null) return undefined
  if (typeof n === 'string') return n
  const v = (n as Node)[key]
  return v === undefined ? undefined : String(v)
}
const text = (n: unknown): string | undefined => {
  if (n === undefined || n === null) return undefined
  if (typeof n === 'string') return n.trim() || undefined
  const t = (n as Node)['#text']
  return t === undefined ? undefined : String(t).trim() || undefined
}
/** Целое > 0 или undefined (BGG пишет 0, когда не знает). */
const pos = (s: string | undefined): number | undefined => {
  if (!s) return undefined
  const n = Number(s)
  return Number.isFinite(n) && n > 0 ? n : undefined
}
const fixUrl = (u: string | undefined) => (u ? (u.startsWith('//') ? `https:${u}` : u) : undefined)

function items(xml: string): Node[] {
  const doc = parser.parse(xml) as Node
  return arr((doc.items as Node | undefined)?.item)
}

export function parseSearch(xml: string): BggHit[] {
  return items(xml).flatMap((it) => {
    const id = pos(attr(it, 'id'))
    const names = arr(it.name)
    const name = attr(names.find((n) => attr(n, 'type') === 'primary') ?? names[0])
    if (!id || !name) return []
    return [{ id, name, year: pos(attr(it.yearpublished)), isExpansion: attr(it, 'type') === 'boardgameexpansion' }]
  })
}

export function parseThings(xml: string): BggThing[] {
  return items(xml).flatMap((it) => {
    const id = pos(attr(it, 'id'))
    const names = arr(it.name)
    const name = attr(names.find((n) => attr(n, 'type') === 'primary') ?? names[0])
    if (!id || !name) return []
    const links = arr(it.link)
    const linkValues = (type: string) => links.filter((l) => attr(l, 'type') === type).map((l) => attr(l) ?? '').filter(Boolean)
    const ratings = ((it.statistics as Node | undefined)?.ratings ?? {}) as Node
    const ranks = arr((ratings.ranks as Node | undefined)?.rank)
    const minT = pos(attr(it.minplaytime)) ?? pos(attr(it.playingtime))
    const maxT = pos(attr(it.maxplaytime)) ?? pos(attr(it.playingtime))
    const weight = Number(attr(ratings.averageweight))
    return [
      {
        id,
        name,
        altNames: names.filter((n) => attr(n, 'type') === 'alternate').map((n) => attr(n) ?? '').filter(Boolean),
        year: pos(attr(it.yearpublished)),
        minPlayers: pos(attr(it.minplayers)),
        maxPlayers: pos(attr(it.maxplayers)),
        minMinutes: minT,
        maxMinutes: maxT,
        minAge: pos(attr(it.minage)),
        weight: Number.isFinite(weight) && weight > 0 ? Math.round(weight * 100) / 100 : undefined,
        image: fixUrl(text(it.image)),
        thumbnail: fixUrl(text(it.thumbnail)),
        categories: linkValues('boardgamecategory'),
        mechanics: linkValues('boardgamemechanic'),
        subdomains: ranks.filter((r) => attr(r, 'type') === 'family').map((r) => attr(r, 'name') ?? '').filter(Boolean),
        isExpansion: attr(it, 'type') === 'boardgameexpansion',
        series: linkValues('boardgamefamily').filter((v) => /^Series:/i.test(v)).map((v) => v.replace(/^Series:\s*/i, '').trim()).filter(Boolean),
        // У дополнения ссылка на основную игру помечена inbound="true"; без пометки — это его собственные дополнения.
        expands: attr(it, 'type') === 'boardgameexpansion'
          ? links.filter((l) => attr(l, 'type') === 'boardgameexpansion' && attr(l, 'inbound') === 'true').map((l) => pos(attr(l, 'id'))).filter((n): n is number => !!n)
          : [],
      },
    ]
  })
}

export function parseCollection(xml: string): BggOwned[] {
  return items(xml).flatMap((it) => {
    const id = pos(attr(it, 'objectid'))
    const name = text(arr(it.name)[0])
    if (!id || !name) return []
    return [{ id, name, year: pos(text(it.yearpublished)), image: fixUrl(text(it.image)), thumbnail: fixUrl(text(it.thumbnail)) }]
  })
}

/** Сообщение об ошибке от BGG (<errors><error><message>…). */
export function parseError(xml: string): string | undefined {
  const doc = parser.parse(xml) as Node
  const errs = doc.errors as Node | undefined
  const e = errs?.error as Node | Node[] | undefined
  const first = Array.isArray(e) ? e[0] : e
  return text(first?.message) ?? (doc.error ? attr(doc.error, 'message') ?? text(doc.error) : undefined)
}
