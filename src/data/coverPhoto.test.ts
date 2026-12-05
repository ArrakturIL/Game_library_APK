import { describe, expect, it } from 'vitest'
import { brokenCovers, centerSquare, isCoverUrl, MAX_COVER_CHARS } from './coverPhoto'

describe('cover photos', () => {
  it('finds covers that do not open', async () => {
    const bad = await brokenCovers(['https://a', 'https://b', 'https://a', 'https://c'], async (u) => u !== 'https://b')
    expect([...bad]).toEqual(['https://b'])
  })
  it('crops the middle square', () => {
    expect(centerSquare(4000, 3000)).toEqual({ sx: 500, sy: 0, side: 3000 })
    expect(centerSquare(1080, 1920)).toEqual({ sx: 0, sy: 420, side: 1080 })
  })
  it('accepts https links and our own small photos only', () => {
    expect(isCoverUrl('https://cf.geekdo-images.com/x.jpg')).toBe(true)
    expect(isCoverUrl('data:image/jpeg;base64,/9j/4AAQ==')).toBe(true)
    expect(isCoverUrl('http://x/y.jpg')).toBe(false)
    expect(isCoverUrl('javascript:alert(1)')).toBe(false)
    expect(isCoverUrl('data:text/html;base64,PGI+')).toBe(false)
    expect(isCoverUrl('data:image/jpeg;base64,' + 'A'.repeat(MAX_COVER_CHARS))).toBe(false)
  })
})
