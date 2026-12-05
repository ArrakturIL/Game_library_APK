import { describe, expect, it } from 'vitest'
import { CHECKS_PER_DAY, handleTitles, parseFixes } from './titles'
import { memoryDb } from './testDb'

const titles = ['Каркасон', 'Азул', 'Пандемя', 'Spirit Isalnd']

describe('title check', () => {
  it('keeps only typo-like fixes from the model', () => {
    const raw = { response: '{"fixes":[{"i":0,"to":"Каркассон"},{"i":1,"to":"Агрикола"},{"i":2,"to":"Пандемия"},{"i":9,"to":"x"},{"i":3,"to":"Spirit Island"}]}' }
    expect(parseFixes(raw, titles)).toEqual([{ i: 0, to: 'Каркассон' }, { i: 2, to: 'Пандемия' }, { i: 3, to: 'Spirit Island' }])
    expect(parseFixes({ response: 'не JSON' }, titles)).toEqual([])
    expect(parseFixes({ response: { fixes: [{ i: 0, to: 'Каркассон' }] } }, titles)).toEqual([{ i: 0, to: 'Каркассон' }])
  })

  it('asks the model and limits checks per day', async () => {
    const env = { DB: memoryDb(), AI: { run: async () => ({ response: '{"fixes":[{"i":0,"to":"Каркассон"}]}' }) } }
    const call = () => handleTitles(new Request('https://x.test/api/titles', { method: 'POST', body: JSON.stringify({ titles }) }), env, '1.1.1.1', 1_000_000)
    expect(await (await call()).json()).toEqual({ fixes: [{ i: 0, to: 'Каркассон' }] })
    for (let i = 1; i < CHECKS_PER_DAY; i++) await call()
    expect((await call()).status).toBe(429)
  })

  it('says when AI is not connected', async () => {
    const r = await handleTitles(new Request('https://x.test/api/titles', { method: 'POST', body: '{}' }), { DB: memoryDb() }, '1.1.1.1')
    expect(r.status).toBe(503)
  })
})
