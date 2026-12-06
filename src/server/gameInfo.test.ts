import { describe, expect, it } from 'vitest'
import { handleGameInfo, parseInfo } from './gameInfo'
import { memoryDb } from './testDb'

const catan = '{"known":true,"ruTitle":"Колонизаторы","minPlayers":3,"maxPlayers":4,"minMinutes":60,"maxMinutes":120,"minAge":10,"complexity":2.31,"categories":["Стратегии","Семейные","Wargame"]}'

describe('game info from AI', () => {
  it('reads and checks the answer in any Workers AI shape', () => {
    const want = { ruTitle: 'Колонизаторы', minPlayers: 3, maxPlayers: 4, minMinutes: 60, maxMinutes: 120, minAge: 10, complexity: 2.3, categories: ['Стратегии', 'Семейные'] }
    expect(parseInfo({ response: catan })).toEqual(want)
    expect(parseInfo({ choices: [{ message: { content: catan } }] })).toEqual(want)
    expect(parseInfo({ response: '{"known":false}' })).toBeUndefined()
    expect(parseInfo({ response: '{"known":true,"minPlayers":9,"maxPlayers":2,"complexity":12,"ruTitle":"Catan"}' })).toMatchObject({ minPlayers: 2, maxPlayers: 9, complexity: undefined, ruTitle: undefined })
  })
  it('asks once per game, then answers from cache', async () => {
    let calls = 0
    const env = { DB: memoryDb(), AI: { run: async () => (calls++, { response: catan }) } }
    const get = () => handleGameInfo(new Request('https://x.test/api/gameinfo?title=Catan&year=1995&bggId=13'), env, '1.1.1.1')
    expect(((await (await get()).json()) as { info: { minPlayers: number } }).info.minPlayers).toBe(3)
    await get()
    expect(calls).toBe(1)
  })
})
