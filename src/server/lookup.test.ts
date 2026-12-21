import { describe, expect, it } from 'vitest'
import { parseCollection, parseError, parseSearch, parseThings } from './bggXml'
import { LOOKUPS_PER_HOUR, handleLookup, normalizeBarcode, type Fetch } from './lookup'
import { memoryDb } from './testDb'

const THING = `<?xml version="1.0" encoding="utf-8"?><items termsofuse="https://boardgamegeek.com/xmlapi/termsofuse">
<item type="boardgame" id="13">
 <thumbnail>https://cf.geekdo-images.com/t.jpg</thumbnail><image>https://cf.geekdo-images.com/i.jpg</image>
 <name type="primary" sortindex="1" value="CATAN" />
 <name type="alternate" sortindex="1" value="Катан" />
 <name type="alternate" sortindex="1" value="Колонизаторы" />
 <description>Trade &amp; build</description>
 <yearpublished value="1995" /><minplayers value="3" /><maxplayers value="4" />
 <playingtime value="120" /><minplaytime value="60" /><maxplaytime value="120" /><minage value="10" />
 <link type="boardgamecategory" id="1026" value="Negotiation" />
 <link type="boardgamemechanic" id="2072" value="Dice Rolling" />
 <statistics page="1"><ratings><ranks>
   <rank type="subtype" id="1" name="boardgame" friendlyname="Board Game Rank" value="500" bayesaverage="7" />
   <rank type="family" id="5499" name="familygames" friendlyname="Family Game Rank" value="100" bayesaverage="7" />
 </ranks><averageweight value="2.2861" /></ratings></statistics>
</item>
<item type="boardgame" id="9209"><name type="primary" value="Ticket to Ride" /><yearpublished value="2004" /><minplayers value="2" /><maxplayers value="5" />
 <playingtime value="0" /><minage value="0" /><link type="boardgamemechanic" value="Cooperative Game" /></item>
</items>`

const SEARCH = `<items total="2"><item type="boardgame" id="13"><name type="primary" value="CATAN"/><yearpublished value="1995"/></item>
<item type="boardgameexpansion" id="325"><name type="primary" value="Catan: Seafarers"/></item></items>`

const COLLECTION = `<items totalitems="1"><item objecttype="thing" objectid="13" subtype="boardgame" collid="1">
<name sortindex="1">CATAN</name><yearpublished>1995</yearpublished><image>https://cf.geekdo-images.com/i.jpg</image><status own="1"/></item></items>`

describe('BGG XML', () => {
  it('reads a game with stats', () => {
    const [t, ttr] = parseThings(THING)
    expect(t).toMatchObject({ id: 13, name: 'CATAN', altNames: ['Катан', 'Колонизаторы'], year: 1995, minPlayers: 3, maxPlayers: 4, minMinutes: 60, maxMinutes: 120, minAge: 10, weight: 2.29, image: 'https://cf.geekdo-images.com/i.jpg', categories: ['Negotiation'], mechanics: ['Dice Rolling'], subdomains: ['familygames'], isExpansion: false })
    expect(ttr).toMatchObject({ id: 9209, minMinutes: undefined, minAge: undefined, mechanics: ['Cooperative Game'] })
  })
  it('reads BGG series and what an expansion expands', () => {
    const [base, dlc] = parseThings(`<items>
<item type="boardgame" id="296151"><name type="primary" value="Viscounts of the West Kingdom" />
 <link type="boardgamefamily" id="1" value="Series: West Kingdom Trilogy (Garphill Games)" />
 <link type="boardgamefamily" id="2" value="Theme: Medieval" />
 <link type="boardgameexpansion" id="400" value="Viscounts: Gold" /></item>
<item type="boardgameexpansion" id="400"><name type="primary" value="Viscounts: Gold" />
 <link type="boardgameexpansion" id="296151" value="Viscounts of the West Kingdom" inbound="true" /></item>
</items>`)
    expect(base).toMatchObject({ isExpansion: false, series: ['West Kingdom Trilogy (Garphill Games)'], expands: [] })
    expect(dlc).toMatchObject({ isExpansion: true, series: [], expands: [296151] })
  })
  it('reads search hits and collections', () => {
    expect(parseSearch(SEARCH)).toEqual([{ id: 13, name: 'CATAN', year: 1995, isExpansion: false }, { id: 325, name: 'Catan: Seafarers', year: undefined, isExpansion: true }])
    expect(parseCollection(COLLECTION)).toEqual([{ id: 13, name: 'CATAN', year: 1995, image: 'https://cf.geekdo-images.com/i.jpg', thumbnail: undefined }])
    expect(parseSearch('<items total="0"/>')).toEqual([])
  })
  it('reads BGG errors', () => {
    expect(parseError('<errors><error><message>Invalid username specified</message></error></errors>')).toBe('Invalid username specified')
    expect(parseError(SEARCH)).toBeUndefined()
  })
})

describe('barcodes', () => {
  it('keeps only real codes', () => {
    expect(normalizeBarcode(' 4 620011 810434 ')).toBe('4620011810434')
    expect(normalizeBarcode('123')).toBeUndefined()
  })
})

type Route = (url: string, init?: RequestInit) => Response | Promise<Response>
const fake = (route: Route) => {
  const calls: { url: string; init?: RequestInit }[] = []
  const f: Fetch = async (url, init) => {
    calls.push({ url, init })
    return route(url, init)
  }
  return { f, calls }
}
const xml = (body: string, status = 200) => new Response(body, { status })
const get = async (path: string, env: Parameters<typeof handleLookup>[1], f: Fetch, ip = '1.1.1.1', now = 1_000_000) => {
  const res = await handleLookup(new Request(`https://x.test${path}`), env, ip, f, now)
  return { status: res.status, body: (await res.json()) as Record<string, any> }
}

describe('lookup api', () => {
  it('says BGG is off until the token is set', async () => {
    const { f, calls } = fake(() => xml(SEARCH))
    const r = await get('/api/bgg/search?q=catan', { DB: memoryDb() }, f)
    expect(r.status).toBe(503)
    expect(r.body.off).toBe(true)
    expect(calls).toHaveLength(0)
  })

  it('searches BGG with the token and caches the answer', async () => {
    const env = { DB: memoryDb(), BGG_TOKEN: 'tok' }
    const { f, calls } = fake(() => xml(SEARCH))
    const r = await get('/api/bgg/search?q=Catan', env, f)
    expect(r.status).toBe(200)
    expect(r.body.hits).toHaveLength(2)
    expect(calls[0].url).toContain('/xmlapi2/search?type=boardgame,boardgameexpansion&query=Catan')
    expect(new Headers(calls[0].init?.headers).get('authorization')).toBe('Bearer tok')
    await get('/api/bgg/search?q=catan', env, f)
    expect(calls).toHaveLength(1)
  })

  it('loads games by id, from cache when it can', async () => {
    const env = { DB: memoryDb(), BGG_TOKEN: 'tok' }
    const { f, calls } = fake(() => xml(THING))
    const r = await get('/api/bgg/thing?ids=13,9209', env, f)
    expect(r.body.things.map((t: { id: number }) => t.id)).toEqual([13, 9209])
    expect(calls[0].url).toContain('thing?stats=1&id=13,9209')
    await get('/api/bgg/thing?ids=13', env, f)
    expect(calls).toHaveLength(1)
    expect((await get('/api/bgg/thing?ids=' + Array.from({ length: 21 }, (_, i) => i + 1).join(','), env, f)).status).toBe(400)
  })

  it('reloads cached games saved before series were known', async () => {
    const env = { DB: memoryDb(), BGG_TOKEN: 'tok' }
    const old = { id: 13, name: 'CATAN', altNames: [], categories: [], mechanics: [], subdomains: [], isExpansion: false }
    await env.DB.prepare('INSERT INTO lookup_cache (key, value, at) VALUES (?, ?, ?)').bind('bgg:t:13', JSON.stringify(old), 1_000_000).run()
    const { f, calls } = fake(() => xml(THING))
    const r = await get('/api/bgg/thing?ids=13', env, f)
    expect(calls).toHaveLength(1)
    expect(r.body.things[0].series).toEqual([])
  })

  it('passes "collection is being prepared" through and reports unknown nicks', async () => {
    const env = { DB: memoryDb(), BGG_TOKEN: 'tok' }
    let n = 0
    const { f } = fake(() => (n++ === 0 ? xml('<message>Your request has been accepted</message>', 202) : xml(COLLECTION)))
    expect((await get('/api/bgg/collection?user=someone', env, f)).status).toBe(202)
    const ok = await get('/api/bgg/collection?user=someone', env, f)
    expect(ok.body.games).toHaveLength(1)
    const bad = fake(() => xml('<errors><error><message>Invalid username specified</message></error></errors>', 400))
    const r = await get('/api/bgg/collection?user=nobody', env, bad.f)
    expect(r).toEqual({ status: 404, body: { error: 'Такого ника на BGG нет' } })
  })

  it('tells when BGG rejects the token', async () => {
    const { f } = fake(() => xml('Unauthorized', 401))
    const r = await get('/api/bgg/search?q=catan', { DB: memoryDb(), BGG_TOKEN: 'bad' }, f)
    expect(r.status).toBe(502)
  })

  it('finds a barcode via GameUPC, then caches it', async () => {
    const env = { DB: memoryDb() }
    const { f, calls } = fake((url) =>
      url.includes('gameupc')
        ? Response.json({ name: 'Catan', bgg_info_status: 'verified', bgg_info: [{ id: 5, name: 'Other', confidence: 10 }, { id: 13, name: 'Catan', published: '1995', confidence: 93 }] })
        : xml('', 500),
    )
    const r = await get('/api/barcode?code=029877030712', env, f)
    expect(r.body).toMatchObject({ code: '029877030712', verified: true, candidates: [{ id: 13, year: 1995 }, { id: 5 }] })
    await get('/api/barcode?code=029877030712', env, f)
    expect(calls).toHaveLength(1)
  })

  it('falls back to UPCitemdb for a name, and does not remember a miss when it is over its limit', async () => {
    const env = { DB: memoryDb() }
    let limited = true
    const { f, calls } = fake((url) => {
      if (url.includes('gameupc')) return Response.json({ name: '', bgg_info_status: 'choose_from_bgg_info_or_search', bgg_info: [] })
      return limited ? xml('', 429) : Response.json({ code: 'OK', items: [{ title: 'Codenames Board Game' }] })
    })
    expect((await get('/api/barcode?code=4620011810434', env, f)).body).toEqual({ code: '4620011810434', candidates: [], verified: false })
    limited = false
    expect((await get('/api/barcode?code=4620011810434', env, f)).body.name).toBe('Codenames Board Game')
    expect(calls).toHaveLength(4)
    await get('/api/barcode?code=4620011810434', env, f)
    expect(calls).toHaveLength(4)
  })

  it('limits lookups per address', async () => {
    const env = { DB: memoryDb() }
    const { f } = fake(() => Response.json({}))
    for (let i = 0; i < LOOKUPS_PER_HOUR; i++) await handleLookup(new Request('https://x.test/api/barcode?code=1'), env, '9.9.9.9', f, 1_000_000)
    expect((await get('/api/barcode?code=12345678', env, f, '9.9.9.9')).status).toBe(429)
    expect((await get('/api/barcode?code=12345678', env, f, '8.8.8.8')).status).toBe(200)
  })
})
