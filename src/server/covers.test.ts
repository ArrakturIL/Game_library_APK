import { describe, expect, it } from 'vitest'
import { entityNames, handleCover, normName, pickEntity } from './covers'
import type { Fetch } from './lookup'
import { memoryDb } from './testDb'

const ok = (body: unknown) => new Response(JSON.stringify(body), { status: 200 })

const CATAN = {
  claims: { P2339: [{ mainsnak: { datavalue: { value: '13' } } }], P18: [{ mainsnak: { datavalue: { value: 'Catan box.jpg' } } }] },
  labels: { en: { value: 'Catan' }, ru: { value: 'Колонизаторы' } },
  aliases: { ru: [{ value: 'Катан' }] },
  sitelinks: { ruwiki: { title: 'Колонизаторы (игра)' }, enwiki: { title: 'Catan' } },
}
const ISLAND = { claims: {}, labels: { ru: { value: 'Колонизаторы' } } } // одноимённое, но не настольная игра

const wiki = (opts: { pageImage?: boolean } = {}) => {
  const calls: string[] = []
  const f: Fetch = async (url) => {
    calls.push(url)
    if (url.includes('wbsearchentities')) return ok({ search: [{ id: 'Q2' }, { id: 'Q1' }] })
    if (url.includes('haswbstatement')) return ok({ query: { search: [{ title: 'Q1' }] } })
    if (url.includes('generator=search')) return ok({ query: { pages: [{ pageprops: { wikibase_item: 'Q1' } }] } })
    if (url.includes('wbgetentities')) return ok({ entities: { Q1: CATAN, Q2: ISLAND } })
    if (url.includes('prop=pageimages')) return ok({ query: { pages: [opts.pageImage === false ? {} : { thumbnail: { source: 'https://upload.wikimedia.org/catan.jpg' } }] } })
    if (url.includes('gameupc')) return ok({ bgg_info_status: 'verified', bgg_info: [{ id: 13, name: 'Catan', image_url: 'https://cf.geekdo-images.com/c.jpg', confidence: 90 }] })
    return new Response('nope', { status: 404 })
  }
  return { f, calls }
}

const ask = async (q: string, f: Fetch, db = memoryDb(), extra: Record<string, string> = {}) => {
  const r = await handleCover(new Request(`https://x.test/api/cover?${q}`), { DB: db, ...extra }, '1.1.1.1', f, 1_000_000)
  return { status: r.status, body: (await r.json()) as { url: string | null; source?: string } }
}

describe('covers', () => {
  it('normalizes names', () => {
    expect(normName('Колонизаторы (игра)')).toBe('колонизаторы')
    expect(normName('«Ёлки»: Палки!')).toBe('елки палки')
    expect(entityNames(CATAN)).toContain('Колонизаторы (игра)')
  })

  it('takes only board games whose name or BGG number matches', () => {
    const all = { Q1: CATAN, Q2: ISLAND }
    expect(pickEntity(all, ['колонизаторы'])).toBe(CATAN)
    expect(pickEntity(all, ['Катан'])).toBe(CATAN)
    expect(pickEntity(all, ['Каркассон'])).toBeUndefined()
    expect(pickEntity({ Q2: ISLAND }, ['Колонизаторы'])).toBeUndefined()
    expect(pickEntity(all, ['Колонизаторы'], 999)).toBeUndefined() // другой номер BGG — не она
    expect(pickEntity(all, ['что угодно'], 13)).toBe(CATAN)
  })

  it('finds a Wikipedia picture by title and caches it', async () => {
    const db = memoryDb()
    const { f, calls } = wiki()
    const r = await ask('title=Колонизаторы', f, db)
    expect(r.body).toEqual({ url: 'https://upload.wikimedia.org/catan.jpg', source: 'wikipedia' })
    expect(calls.some((u) => u.includes('ru.wikipedia.org') && u.includes('pageimages') && u.includes(encodeURIComponent('Колонизаторы (игра)')))).toBe(true)
    const n = calls.length
    expect((await ask('title=Колонизаторы', f, db)).body.url).toBe('https://upload.wikimedia.org/catan.jpg')
    expect(calls.length).toBe(n)
  })

  it('falls back to the Commons image when articles have none', async () => {
    const r = await ask('title=Катан', wiki({ pageImage: false }).f)
    expect(r.body).toEqual({ url: 'https://commons.wikimedia.org/wiki/Special:FilePath/Catan_box.jpg?width=400', source: 'wikidata' })
  })

  it('uses the BGG number on Wikidata when known', async () => {
    const { f, calls } = wiki()
    const r = await ask('title=Совсем другое&bggId=13', f)
    expect(r.body.url).toBe('https://upload.wikimedia.org/catan.jpg')
    expect(calls.some((u) => u.includes('wbsearchentities'))).toBe(false)
  })

  it('prefers the barcode database picture', async () => {
    const { f, calls } = wiki()
    const r = await ask('title=Колонизаторы&code=4620011810434', f, memoryDb(), { GAMEUPC_URL: 'https://gameupc.test' })
    expect(r.body).toEqual({ url: 'https://cf.geekdo-images.com/c.jpg', source: 'gameupc' })
    expect(calls.some((u) => u.includes('wikidata'))).toBe(false)
  })

  it('answers «none» for unknown games and needs something to search by', async () => {
    const f: Fetch = async (url) => (url.includes('wbgetentities') ? ok({ entities: {} }) : ok({}))
    expect((await ask('title=Соображарий: Москва', f)).body).toEqual({ url: null })
    expect((await ask('', f)).status).toBe(400)
  })
})
