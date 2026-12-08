import { describe, expect, it } from 'vitest'
import { coverSrc, needsThumb, thumbSize } from './coverThumb'

describe('маленькие копии обложек', () => {
  it('короткая сторона 480, пропорции сохраняются, маленькие не растягиваем', () => {
    expect(thumbSize(3000, 2000)).toEqual([720, 480])
    expect(thumbSize(1200, 1800)).toEqual([480, 720])
    expect(thumbSize(300, 200)).toEqual([300, 200])
  })
  it('свои фото (data:) показываем как есть, копию делаем только для ссылок', () => {
    expect(needsThumb('data:image/jpeg;base64,AAA')).toBe(false)
    expect(needsThumb(undefined)).toBe(false)
    expect(needsThumb('https://cf.geekdo-images.com/x__original/pic1.png')).toBe(true)
    expect(coverSrc('data:image/jpeg;base64,AAA')).toBe('data:image/jpeg;base64,AAA')
  })
  it('без Cache Storage (старый браузер) — оригинал, ничего не ломается', () => {
    const u = 'https://cf.geekdo-images.com/x__original/pic1.png'
    expect(coverSrc(u)).toBe(u)
  })
})
