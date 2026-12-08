import { describe, expect, it } from 'vitest'
import { markNewsSeen, unseenNews, type NewsEntry } from './whatsNew'

const mem = () => {
  const m = new Map<string, string>()
  return { getItem: (k: string) => m.get(k) ?? null, setItem: (k: string, v: string) => void m.set(k, v) }
}
const news: NewsEntry[] = [
  { id: '2026-12-20', title: 'c', items: [] },
  { id: '2026-12-10', title: 'b', items: [] },
  { id: '2026-12-08', title: 'a', items: [] },
]

describe('whatsNew', () => {
  it('new user sees nothing, and nothing after marking', () => {
    const s = mem()
    expect(unseenNews(s, false, news)).toEqual([])
    markNewsSeen(s, news)
    expect(unseenNews(s, true, news)).toEqual([])
  })
  it('old user without a mark sees only the latest entry', () => {
    expect(unseenNews(mem(), true, news).map((n) => n.id)).toEqual(['2026-12-20'])
  })
  it('shows every entry newer than the mark, once', () => {
    const s = mem()
    markNewsSeen(s, news.slice(2))
    expect(unseenNews(s, true, news).map((n) => n.id)).toEqual(['2026-12-20', '2026-12-10'])
    markNewsSeen(s, news)
    expect(unseenNews(s, true, news)).toEqual([])
  })
})
