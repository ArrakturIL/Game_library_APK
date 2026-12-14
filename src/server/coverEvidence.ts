export type CoverPresentation = 'flat' | 'box-photo'

interface ReviewedCover {
  picture: number
  game: number
  presentation: CoverPresentation
  /** Only the observed front of that edition may be a replacement for this photograph. */
  replacement?: number
  url?: string
}

// Only artwork verified visually is marked flat. File extension, white borders and the BGG host
// alone cannot tell a front cover from a box photo, rules scan or a picture of a different game.
const reviewed: ReviewedCover[] = [
  // Russian Magellan edition 152060: both the BGG gallery and publisher archive have this angled box.
  { picture: 5590299, game: 119729, presentation: 'box-photo' },
  // Standard English boxes, verified from the actual BGG images, not from a matching URL substring.
  { picture: 4852372, game: 266524, presentation: 'flat',
    url: 'https://cf.geekdo-images.com/mF2cSNRk2O6HtE45Sl9TcA__original/img/_KNgPoC_4l7iN0ntbFILexOJpfc=/0x0/filters:format(jpeg)/pic4852372.jpg' },
  { picture: 1638795, game: 18602, presentation: 'flat',
    url: 'https://cf.geekdo-images.com/yC7nOSc1x5PT-oNnh6TEcQ__original/img/ugJgRdFpYSsb5Pj1NDk76q6LKTo=/0x0/filters:format(jpeg)/pic1638795.jpg' },
]

export function bggCoverPicture(url?: string): number | undefined {
  if (!url || url.length > 2_048) return undefined
  try {
    const p = new URL(url)
    if (p.protocol !== 'https:' || p.username || p.password || p.port ||
        !(p.hostname === 'geekdo-images.com' || p.hostname.endsWith('.geekdo-images.com'))) return undefined
    const match = p.pathname.match(/\/pic([1-9]\d*)(?:_[a-z0-9-]+)?\.(?:jpe?g|png|webp)$/i)
    const id = match ? Number(match[1]) : 0
    return id && Number.isSafeInteger(id) ? id : undefined
  } catch {
    return undefined
  }
}

export function knownOtherGameCover(url: string, game: number): boolean {
  const id = bggCoverPicture(url)
  return reviewed.some((v) => v.picture === id && v.game !== game)
}

export function reviewedCover(url: string, game: number): ReviewedCover | undefined {
  const id = bggCoverPicture(url)
  return reviewed.find((v) => v.picture === id && v.game === game)
}

export function preferredFlatCover(game: number): string | undefined {
  return reviewed.find((v) => v.game === game && v.presentation === 'flat')?.url
}

/** A game ID alone does not guarantee the same edition. An upgrade needs a verified pair. */
export function replacementFlatCover(current: string, game: number, evidence: readonly ReviewedCover[] = reviewed): string | undefined {
  const pic = bggCoverPicture(current)
  const photo = evidence.find((v) => v.game === game && v.picture === pic)
  if (photo?.presentation !== 'box-photo' || !photo.replacement) return undefined
  return evidence.find((v) => v.game === game && v.picture === photo.replacement && v.presentation === 'flat')?.url
}
