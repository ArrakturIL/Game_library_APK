import 'fake-indexeddb/auto'
import { afterEach, expect, it, vi } from 'vitest'
import { handle } from '../server/api'
import { memoryDb } from '../server/testDb'
import { NastolkiDB } from './db'
import Dexie from 'dexie'
import { sharedPlays } from './journalStore'
import { addPlayer, addPlay, listPlayers, listPlays, removePlay } from './plays'
import { createCircle, httpApi, joinCircle, leaveCircle, listCircles, logIn, logOut, register, syncAll } from './sync'

const phones: NastolkiDB[] = []
const phone = () => {
  const db = new NastolkiDB(crypto.randomUUID())
  phones.push(db)
  return db
}
afterEach(async () => {
  vi.unstubAllGlobals()
  await Promise.all(phones.splice(0).map(db => db.delete()))
})

it('сохраняет офлайн, отправляет журнал одним запросом и переносит удаление на второй клиент', async () => {
  const server = memoryDb()
  let offline = false
  const calls: string[] = []
  vi.stubGlobal('fetch', async (url: string, init: RequestInit) => {
    calls.push(url)
    if (offline) throw new Error('offline')
    return handle(new Request('https://test.local' + url, init), server, '127.0.0.1')
  })
  const api = httpApi(), a = phone(), b = phone()
  await register(a, api, 'first', 'secret1', 'Первый')
  await logIn(b, api, 'first', 'secret1')
  offline = true
  const player = await addPlayer(a, 'Игрок')
  const record = await addPlay(a, { gameTitle: 'Азул', at: 1, seats: [{ pid: player.id, name: player.name, color: player.color }] })
  await expect(syncAll(a, api)).rejects.toThrow('Нет связи')
  expect(await listPlays(a)).toHaveLength(1)
  offline = false
  calls.length = 0
  await syncAll(a, api)
  expect(calls).toEqual(['/api/sync'])
  await syncAll(b, api)
  expect((await listPlayers(b)).map(p => p.id)).toEqual([player.id])
  expect((await listPlays(b)).map(p => p.id)).toEqual([record.id])
  await removePlay(b, record.id)
  await syncAll(b, api)
  await syncAll(a, api)
  expect(await listPlays(a)).toEqual([])
})

it('не показывает и не загружает журнал старого профиля после смены аккаунта', async () => {
  const server = memoryDb()
  vi.stubGlobal('fetch', (url: string, init: RequestInit) => handle(new Request('https://test.local' + url, init), server, '127.0.0.2'))
  const api = httpApi(), a = phone()
  await register(a, api, 'first', 'secret1', 'Первый')
  await addPlay(a, { gameTitle: 'Азул', at: 1, seats: [] })
  await logOut(a, api)
  await register(a, api, 'second', 'secret2', 'Второй')
  expect(await listPlays(a)).toEqual([])
  await logOut(a, api)
  await logIn(a, api, 'first', 'secret1')
  expect((await listPlays(a)).map(p => p.gameTitle)).toEqual(['Азул'])
})

it('отделяет запись участника от своего журнала и убирает её, когда участник вышел', async () => {
  const server = memoryDb()
  vi.stubGlobal('fetch', (url: string, init: RequestInit) => handle(new Request('https://test.local' + url, init), server, '127.0.0.3'))
  const api = httpApi(), a = phone(), b = phone()
  await register(a, api, 'first', 'secret1', 'Первый')
  await register(b, api, 'second', 'secret2', 'Второй')
  const circle = await createCircle(a, api, 'Семья')
  const otherCircle = await joinCircle(b, api, circle.code!)
  const play = await addPlay(b, { gameTitle: 'Каркассон', at: 2, seats: [] })
  await syncAll(b, api)
  await syncAll(a, api)
  const viewed = (await listCircles(a))[0]
  expect(await listPlays(a)).toEqual([])
  const [incoming] = await sharedPlays(a, viewed)
  expect(incoming).toMatchObject({ ownerName: 'Второй', gameTitle: 'Каркассон' })
  await removePlay(a, incoming.id)
  expect((await listPlays(b)).map(p => p.id)).toEqual([play.id])
  await leaveCircle(b, api, otherCircle)
  await syncAll(a, api)
  expect(await sharedPlays(a, (await listCircles(a))[0])).toEqual([])
  expect(await sharedPlays(a, viewed)).toEqual([])
})

it('переносит локальные записи из Dexie v3 без изменения id и даты', async () => {
  const a = phone(), old = new Dexie(a.name)
  old.version(3).stores({ players: 'id, updatedAt', plays: 'id, at, gameId, updatedAt' })
  await old.table('plays').put({ id: 'legacy', gameTitle: 'Азул', at: 1, seats: [], createdAt: 2, updatedAt: 3 })
  old.close()
  expect(await listPlays(a)).toMatchObject([{ id: 'legacy', at: 1, createdAt: 2, updatedAt: 3 }])
})
