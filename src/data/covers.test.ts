import { describe, expect, it } from 'vitest'
import { RETRY_AFTER, coverCandidates, fillCovers } from './covers'
import type { Game } from './types'

const mem = () => {
  const m = new Map<string, string>()
  return { getItem: (k: string) => m.get(k) ?? null, setItem: (k: string, v: string) => void m.set(k, v) }
}
const game = (id: string, extra: Partial<Game> = {}) => ({ id, title: `Игра ${id}`, barcodes: [], categories: [], ...extra }) as unknown as Game

describe('cover search', () => {
  it('looks only for games without a cover, once a week', async () => {
    const s = mem()
    const games = [game('a'), game('b', { coverUrl: 'data:image/jpeg;base64,x' }), game('c')]
    expect(coverCandidates(games, 0, s).map((g) => g.id)).toEqual(['a', 'c'])
    const saved: string[] = []
    const n = await fillCovers(games, {
      find: async (g) => (g.id === 'a' ? { url: 'https://img/a.jpg', source: 'wikipedia' } : { url: null }),
      loads: async () => true,
      save: async (g, url) => (saved.push(`${g.id}:${url}`), true),
      now: () => 1000,
      store: s,
    })
    expect(n).toBe(1)
    expect(saved).toEqual(['a:https://img/a.jpg'])
    expect(coverCandidates(games, 2000, s)).toEqual([])
    expect(coverCandidates(games, 1000 + RETRY_AFTER, s).map((g) => g.id)).toEqual(['a', 'c'])
  })

  it('skips broken pictures and stops when the server is unavailable', async () => {
    const s = mem()
    const games = [game('a'), game('b')]
    const n = await fillCovers(games, { find: async () => ({ url: 'https://dead' }), loads: async () => false, save: async () => true, now: () => 0, store: s })
    expect(n).toBe(0)
    const s2 = mem()
    let asked = 0
    await fillCovers(games, { find: async () => (asked++, Promise.reject(new Error('429'))), loads: async () => true, save: async () => true, now: () => 0, store: s2 })
    expect(asked).toBe(1)
    expect(coverCandidates(games, 0, s2)).toHaveLength(2) // не помечены — попробуем ещё
  })
})

describe('covers of other people’s games', () => {
  it('shows a found cover only where the game has none', async () => {
    const { withSeenCovers } = await import('./covers')
    const g = [game('a'), game('b', { coverUrl: 'https://own' })]
    expect(withSeenCovers(g, { a: 'https://found', b: 'https://found' }).map((x) => x.coverUrl)).toEqual(['https://found', 'https://own'])
  })
})

describe('automatic cover provenance', () => {
  const photo = 'https://cf.geekdo-images.com/sample/pic5590299.jpg'
  const flat = 'https://example.test/front.jpg'

  it('looks again only for a photo explicitly assigned by automatic search', async () => {
    const legacy = 'https://commons.wikimedia.org/image.jpg'
    const rows = [
      game('manual', { coverUrl: legacy }),
      game('stale', { coverUrl: legacy, autoCover: { url: photo, presentation: 'box-photo' } }),
      game('auto', { coverUrl: photo, autoCover: { url: photo, presentation: 'box-photo' } }),
    ]
    expect(coverCandidates(rows, 0, mem()).map((g) => g.id)).toEqual(['auto'])
    for (const presentation of [undefined, 'box-photo', 'flat'] as const) {
      const save = async () => true
      expect(await fillCovers(rows, {
        find: async () => ({ url: flat, source: 'bgg', presentation }),
        loads: async () => true, save, now: () => 0, store: mem(),
      })).toBe(presentation === 'flat' ? 1 : 0)
    }
  })

  it('does not hide a manually chosen Wikimedia URL', async () => {
    const { withSeenCovers } = await import('./covers')
    const legacy = 'https://upload.wikimedia.org/wikipedia/commons/abc.jpg'
    expect(withSeenCovers([game('a', { coverUrl: legacy })], { a: flat })[0].coverUrl).toBe(legacy)
  })
})
