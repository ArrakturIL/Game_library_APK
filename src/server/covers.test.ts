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
    if (url.includes('prop=pageimages')) return ok({ query: { pages: [opts.pageImage === false ? {} : { thumbnail: { source: 'https://upload.wikimedia.org/wikipedia/ru/c/catan.jpg' } }] } })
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
    expect(r.body).toEqual({ url: 'https://upload.wikimedia.org/wikipedia/ru/c/catan.jpg', source: 'wikipedia' })
    expect(calls.some((u) => u.includes('ru.wikipedia.org') && u.includes('pageimages') && u.includes(encodeURIComponent('Колонизаторы (игра)')))).toBe(true)
    const n = calls.length
    expect((await ask('title=Колонизаторы', f, db)).body.url).toBe('https://upload.wikimedia.org/wikipedia/ru/c/catan.jpg')
    expect(calls.length).toBe(n)
  })

  it('gives nothing rather than a gameplay photo', async () => {
    const r = await ask('title=Катан', wiki({ pageImage: false }).f)
    expect(r.body).toEqual({ url: null })
  })

  it('takes the BGG box first, but not from a wrong BGG number', async () => {
    const thing = (id: number, name: string) => `<items><item type="boardgame" id="${id}"><image>https://cf.geekdo-images.com/${id}.jpg</image><name type="primary" value="${name}"/></item></items>`
    const f: Fetch = async (url) => {
      if (url.includes('thing?')) return new Response(url.includes('id=13') ? thing(13, 'CATAN') : thing(2223, 'UNO'))
      return wiki().f(url)
    }
    expect((await ask('title=Catan&bggId=13', f, memoryDb(), { BGG_TOKEN: 't' })).body).toEqual({ url: 'https://cf.geekdo-images.com/13.jpg', source: 'bgg' })
    const alias = await ask('title=Alias&bggId=2223', f, memoryDb(), { BGG_TOKEN: 't' })
    expect(alias.body.url).not.toBe('https://cf.geekdo-images.com/2223.jpg')
  })

  it('finds the BGG box by exact title when the number is missing', async () => {
    const f: Fetch = async (url) => {
      if (url.includes('search?')) return new Response('<items><item type="boardgame" id="1"><name type="primary" value="Alias Party"/></item><item type="boardgame" id="21"><name type="primary" value="Alias"/></item></items>')
      if (url.includes('thing?')) return new Response('<items><item type="boardgame" id="1"><image>https://cf.geekdo-images.com/1.jpg</image><name type="primary" value="Alias Party"/></item><item type="boardgame" id="21"><image>https://cf.geekdo-images.com/21.jpg</image><name type="primary" value="Alias"/><name type="alternate" value="Элиас"/></item></items>')
      return ok({})
    }
    expect((await ask('title=Элиас', f, memoryDb(), { BGG_TOKEN: 't' })).body).toEqual({ url: 'https://cf.geekdo-images.com/21.jpg', source: 'bgg' })
  })

  it('uses the BGG number on Wikidata when known', async () => {
    const { f, calls } = wiki()
    const r = await ask('title=Совсем другое&bggId=13', f)
    expect(r.body.url).toBe('https://upload.wikimedia.org/wikipedia/ru/c/catan.jpg')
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

describe('box art only', () => {
  it('keeps box covers and drops gameplay photos', async () => {
    const { isBoxImage } = await import('./covers')
    expect(isBoxImage('https://upload.wikimedia.org/wikipedia/ru/b/b5/Carcassone_game_cover_ru.jpg')).toBe(true)
    expect(isBoxImage('https://upload.wikimedia.org/wikipedia/en/2/23/Picture_of_Azul_game_box.jpg')).toBe(true)
    expect(isBoxImage('https://thumb.wikimedia.org/wikipedia/commons/thumb/b/b6/Deskohran%C3%AD_2012_-_6818.JPG/500px-Deskohran%C3%AD_2012_-_6818.JPG')).toBe(false)
    expect(isBoxImage('https://thumb.wikimedia.org/wikipedia/commons/thumb/4/45/Uno.jpg/500px-Uno.jpg')).toBe(false)
    expect(isBoxImage('https://thumb.wikimedia.org/wikipedia/commons/thumb/x/Catan_box.jpg/500px-Catan_box.jpg')).toBe(true)
  })
  it('spots a BGG number from another game', async () => {
    const { wrongBggId } = await import('./covers')
    expect(wrongBggId('Alias', ['UNO', 'Уно'])).toBe(true)
    expect(wrongBggId('Azul', ['Azul', 'Азул'])).toBe(false)
    expect(wrongBggId('Codenames', ['Codenames: Duet'])).toBe(false)
    expect(wrongBggId('Корова 006', ['6 nimmt!'])).toBe(false) // русские названия не проверяем
  })
})
