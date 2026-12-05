import { describe, expect, it } from 'vitest'
import { canonicalCode, validCheckDigit } from './scan'
import { addLater, dropLater, loadLater } from './data/scanLater'

describe('barcode checks', () => {
  it('checks EAN/UPC check digits', () => {
    expect(validCheckDigit('4006381333931')).toBe(true) // EAN-13
    expect(validCheckDigit('029877030712')).toBe(true) // UPC-A (Catan)
    expect(validCheckDigit('96385074')).toBe(true) // EAN-8
    expect(validCheckDigit('4006381333932')).toBe(false)
    expect(validCheckDigit('abc')).toBe(false)
  })
  it('stores UPC-A and EAN-13 the same way', () => {
    expect(canonicalCode('029877030712')).toBe('0029877030712')
    expect(canonicalCode('4006381333931')).toBe('4006381333931')
  })
})

describe('scan later', () => {
  it('keeps unresolved codes until they are bound', () => {
    const m = new Map<string, string>()
    const s = { getItem: (k: string) => m.get(k) ?? null, setItem: (k: string, v: string) => void m.set(k, v) }
    addLater({ code: '1', at: 1 }, s)
    addLater({ code: '2', name: 'Codenames', at: 2 }, s)
    addLater({ code: '1', at: 3 }, s)
    expect(loadLater(s).map((x) => x.code)).toEqual(['2', '1'])
    expect(dropLater(['1'], s).map((x) => x.code)).toEqual(['2'])
  })
})
