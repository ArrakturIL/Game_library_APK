import { describe, expect, it } from 'vitest'
import { allowedImage, handleImg } from './img'

describe('/api/img', () => {
  it('пускает только обложки с известных сайтов по https', () => {
    expect(allowedImage('https://cf.geekdo-images.com/x/pic1.jpg')).toBe(true)
    expect(allowedImage('https://upload.wikimedia.org/wikipedia/ru/b/b5/x.jpg')).toBe(true)
    expect(allowedImage('http://cf.geekdo-images.com/x.jpg')).toBe(false)
    expect(allowedImage('https://evil.com/geekdo-images.com.jpg')).toBe(false)
    expect(allowedImage('https://geekdo-images.com.evil.com/x.jpg')).toBe(false)
    expect(allowedImage('nonsense')).toBe(false)
  })
  it('чужой адрес — 400 без запроса наружу', async () => {
    const r = await handleImg(new Request('https://x/api/img?u=' + encodeURIComponent('https://evil.com/a.jpg')))
    expect(r.status).toBe(400)
  })
})
