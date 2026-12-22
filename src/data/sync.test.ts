import 'fake-indexeddb/auto'
import { afterEach, describe, expect, it } from 'vitest'
import { handle } from '../server/api'
import { memoryDb } from '../server/testDb'
import { NastolkiDB } from './db'
import { addGame, deleteGame, ensureLibrary, listGames, updateGame } from './library'
import { type CloudApi, CloudError, createCircle, deleteCircle, joinCircle, leaveCircle, listCircles, logIn, logOut, recoverAccess, register, rekeyCircle, renameMe, syncAll } from './sync'
import { isMine } from './types'

let ipN = 0
/** Клиент, который ходит прямо в обработчик сервера поверх SQLite: настоящий протокол без сети. */
function localApi(server = memoryDb()): CloudApi {
  const ip = `10.0.0.${++ipN}`
  const post = async (path: string, body: unknown) => {
    const res = await handle(new Request(`https://x.test${path}`, { method: 'POST', body: JSON.stringify(body) }), server, ip)
    const data = await res.json()
    if (!res.ok) throw new CloudError(data.error, res.status)
    return data
  }
  return {
    register: (login, password, name) => post('/api/register', { login, password, name }),
    login: (login, password) => post('/api/login', { login, password }),
    logout: (token) => post('/api/logout', { token }),
    access: (token) => post('/api/access', { token }),
    trust: (token, helpers) => post('/api/access/trust', { token, helpers }),
    helpCode: (token, who) => post('/api/access/code', { token, ...who }),
    recover: (login, code, password) => post('/api/access/recover', { login, code, password }),
    changePassword: (token, old, password) => post('/api/access/password', { token, old, password }),
    accessSeen: (token) => post('/api/access/seen', { token }),
    denyReset: (token, password) => post('/api/access/deny', { token, password }),
    rename: (token, name) => post('/api/profile', { token, name }),
    profileSync: (token, since, changes) => post('/api/profile/sync', { token, since, changes }),
    sync: (token, since, changes, circles, journal, discoverLibraries) => post('/api/sync', { token, since, changes, circles, journal, discoverLibraries }),
    createLibrary: (token, name) => post('/api/libraries', { token, name }),
    join: (token, code) => post('/api/join', { token, code }),
    leave: (token, code) => post('/api/leave', { token, code }),
    circle: (token, code, cursors) => post('/api/circle', { token, code, cursors }),
    rekey: (code, admin) => post('/api/rekey', { code, admin }),
    remove: (code, admin) => post('/api/delete', { code, admin }),
  }
}

const phones: NastolkiDB[] = []
const phone = () => {
  const db = new NastolkiDB(`phone-${crypto.randomUUID()}`)
  phones.push(db)
  return db
}
afterEach(async () => {
  await Promise.all(phones.splice(0).map((p) => p.delete()))
})
const mine = async (db: NastolkiDB) => (await listGames(db, (await ensureLibrary(db)).id)).map((g) => g.title)
const shelf = async (db: NastolkiDB, circleId: string) => (await listGames(db, circleId)).map((g) => `${g.ownerName}:${g.title}`)
const add = async (db: NastolkiDB, title: string) => addGame(db, (await ensureLibrary(db)).id, { title })
const tick = () => new Promise((r) => setTimeout(r, 2))

describe('забытый пароль', () => {
  it('код доверенного возвращает профиль с играми на чистом телефоне', async () => {
    const server = memoryDb()
    const [mom, son, fresh] = [phone(), phone(), phone()]
    const [momApi, sonApi, freshApi] = [localApi(server), localApi(server), localApi(server)]
    await register(mom, momApi, 'mama', 'secret1', 'Мама')
    await addGame(mom, (await ensureLibrary(mom)).id, { title: 'Каркассон' })
    const lib = await createCircle(mom, momApi, 'Семейство')
    await register(son, sonApi, 'arthur', 'secret1', 'Артур')
    await joinCircle(son, sonApi, lib.code!)
    const momLib = await ensureLibrary(mom)
    const sonLib = await ensureLibrary(son)
    await momApi.trust(momLib.token!, [sonLib.accountId!])
    const { code } = await sonApi.helpCode(sonLib.token!, { account: momLib.accountId! })

    await expect(recoverAccess(fresh, freshApi, 'mama', 'AAAAA-BBBBB', 'новый12')).rejects.toThrow('Код не подошёл')
    await recoverAccess(fresh, freshApi, ' Mama ', code, 'новый12')
    expect(await mine(fresh)).toEqual(['Каркассон'])
    expect((await listCircles(fresh)).map((c) => c.name)).toEqual(['Семейство'])
  })
})

describe('профиль', () => {
  it('регистрация на одном телефоне, вход на другом: те же «Мои игры», правки ходят в обе стороны', async () => {
    const server = memoryDb()
    const iphone = phone()
    const android = phone()
    await add(iphone, 'Азул')
    await register(iphone, localApi(server), 'master', 'secret1', 'Мастер')
    expect((await ensureLibrary(iphone)).login).toBe('master')

    await add(android, 'Каркассон') // было на телефоне до входа — войдёт в профиль
    await logIn(android, localApi(server), 'Master', 'secret1')
    expect(await mine(android)).toEqual(['Азул', 'Каркассон'])
    await syncAll(iphone, localApi(server))
    expect(await mine(iphone)).toEqual(['Азул', 'Каркассон'])

    await tick()
    const g = (await listGames(android, (await ensureLibrary(android)).id)).find((x) => x.title === 'Азул')!
    await updateGame(android, g.id, { title: 'Азул: Витражи' })
    await deleteGame(android, (await listGames(android, (await ensureLibrary(android)).id)).find((x) => x.title === 'Каркассон')!.id)
    await syncAll(android, localApi(server))
    await syncAll(iphone, localApi(server))
    expect(await mine(iphone)).toEqual(['Азул: Витражи'])
  })

  it('неверный пароль и занятый логин объясняются по-человечески', async () => {
    const server = memoryDb()
    await register(phone(), localApi(server), 'master', 'secret1', 'Мастер')
    await expect(register(phone(), localApi(server), 'MASTER', 'secret2', 'Ещё')).rejects.toThrow('занят')
    await expect(logIn(phone(), localApi(server), 'master', 'нет')).rejects.toThrow('Неверный логин или пароль')
  })

  it('выход из профиля: всё отправлено, игры убраны с телефона, в облаке остались', async () => {
    const server = memoryDb()
    const p = phone()
    await register(p, localApi(server), 'master', 'secret1', 'Мастер')
    await add(p, 'Азул')
    await logOut(p, localApi(server))
    expect(await mine(p)).toEqual([])
    expect((await ensureLibrary(p)).token).toBeUndefined()
    const again = phone()
    await logIn(again, localApi(server), 'master', 'secret1')
    expect(await mine(again)).toEqual(['Азул'])
  })
})

describe('общие библиотеки', () => {
  it('вход с чистого устройства восстанавливает чужие полки без кода', async () => {
    const server = memoryDb()
    const creator = phone()
    const original = phone()
    await register(creator, localApi(server), 'master', 'secret1', 'Мастер')
    await register(original, localApi(server), 'reader', 'secret1', 'Читатель')
    await add(creator, 'Азул')
    const circle = await createCircle(creator, localApi(server), 'Семья')
    await joinCircle(original, localApi(server), circle.code!)
    const clean = phone()
    const api = localApi(server)
    api.join = async () => { throw new Error('повторного входа по коду быть не должно') }
    await logIn(clean, api, 'reader', 'secret1')
    expect((await listCircles(clean)).map(c => [c.id, c.name, c.joined, c.admin])).toEqual([[circle.id, 'Семья', true, undefined]])
    expect(await shelf(clean, circle.id)).toEqual(['Мастер:Азул'])
  })

  it('«Семья»: видно игры всех участников с подписью, свои не дублируются, чужие только смотреть', async () => {
    const server = memoryDb()
    const me = phone()
    const mom = phone()
    await register(me, localApi(server), 'master', 'secret1', 'Я')
    await register(mom, localApi(server), 'mama', 'secret1', 'Мама')
    await add(me, 'Азул')
    await add(mom, 'Каркассон')
    await add(mom, 'Азул')

    const family = await createCircle(me, localApi(server), 'Семья')
    expect(family.code).toHaveLength(10)
    const famMom = await joinCircle(mom, localApi(server), family.code!.toLowerCase())
    expect(famMom.name).toBe('Семья')
    // У мамы на полках «Семьи» — мои игры; её собственные лежат в «Моих играх».
    expect(await shelf(mom, famMom.id)).toEqual(['Я:Азул'])
    await syncAll(me, localApi(server))
    expect(await shelf(me, family.id)).toEqual(['Мама:Азул', 'Мама:Каркассон'])
    const theirs = (await listGames(me, family.id))[0]
    expect(isMine(theirs, await ensureLibrary(me))).toBe(false)

    // Новая игра мамы и смена имени доходят.
    await add(mom, 'Брасс')
    await renameMe(mom, localApi(server), 'Мамуля')
    await syncAll(mom, localApi(server))
    await syncAll(me, localApi(server))
    expect(await shelf(me, family.id)).toEqual(['Мамуля:Азул', 'Мамуля:Брасс', 'Мамуля:Каркассон'])

    // Мама вышла: её игры пропали у меня, мои — у неё; свои игры у каждого на месте.
    await leaveCircle(mom, localApi(server), famMom)
    expect(await listCircles(mom)).toEqual([])
    expect(await mine(mom)).toEqual(['Азул', 'Брасс', 'Каркассон'])
    await syncAll(me, localApi(server))
    expect(await shelf(me, family.id)).toEqual([])
  })

  it('смена кода и удаление — только у создателя', async () => {
    const server = memoryDb()
    const me = phone()
    const mom = phone()
    await register(me, localApi(server), 'master', 'secret1', 'Я')
    await register(mom, localApi(server), 'mama', 'secret1', 'Мама')
    const fam = await createCircle(me, localApi(server), 'Семья')
    const famMom = await joinCircle(mom, localApi(server), fam.code!)
    await expect(rekeyCircle(mom, localApi(server), famMom)).rejects.toThrow('только тот')
    await rekeyCircle(me, localApi(server), fam)
    await expect(syncAll(mom, localApi(server))).rejects.toThrow('больше не действует')
    expect((await listCircles(mom))[0].gone).toBe(true)
    await deleteCircle(me, localApi(server), (await listCircles(me))[0])
    expect(await listCircles(me)).toEqual([])
  })
})

describe('экономия запросов', () => {
  it('фоновая синхронизация — один запрос на все библиотеки, пока ничего не поменялось', async () => {
    const server = memoryDb()
    const me = phone()
    const mom = phone()
    await register(me, localApi(server), 'master', 'secret1', 'Я')
    await register(mom, localApi(server), 'mama', 'secret1', 'Мама')
    await createCircle(me, localApi(server), 'Семья')
    const friends = await createCircle(me, localApi(server), 'Друзья')
    await joinCircle(mom, localApi(server), friends.code!)
    await add(mom, 'Брасс')
    await syncAll(mom, localApi(server))

    const calls: string[] = []
    const base = localApi(server)
    const counted = new Proxy(base, { get: (t, k: keyof CloudApi) => (...a: unknown[]) => (calls.push(k), (t[k] as (...x: unknown[]) => unknown)(...a)) })
    await syncAll(me, counted)
    expect(calls).toEqual(['sync'])
    expect(await shelf(me, friends.id)).toEqual(['Мама:Брасс'])

    // Правка на телефоне уходит тем же одним запросом.
    calls.length = 0
    await add(me, 'Азул')
    await syncAll(me, counted)
    expect(calls).toEqual(['sync'])
    await syncAll(mom, localApi(server))
    expect(await shelf(mom, (await listCircles(mom))[0].id)).toEqual(['Я:Азул'])
  })
})

describe('переход со старой схемы', () => {
  it('библиотека с кодом становится общей, свои игры — «Моими», чужие уходят до возвращения хозяев', async () => {
    const server = memoryDb()
    // Общая библиотека, выложенная старой версией.
    await server.prepare('INSERT INTO libraries (id, code, name, created_at, admin) VALUES (?, ?, ?, ?, NULL)').bind('old-lib', 'ABCDEFGHJK', 'Моя библиотека', 1).run()
    const p = phone()
    const t = Date.now()
    await p.libraries.put({ id: 'old-lib', name: 'Моя библиотека', code: 'ABCDEFGHJK', deviceId: 'dev-1', me: 'Я', syncSeq: 5, createdAt: t, updatedAt: t })
    const base = { categories: [], barcodes: [], source: 'manual' as const, createdAt: t, updatedAt: t, libraryId: 'old-lib' }
    await p.games.bulkPut([
      { ...base, id: 'g1', title: 'Азул', ownerId: 'dev-1', ownerName: 'Я' },
      { ...base, id: 'g2', title: 'Без хозяина' },
      { ...base, id: 'g3', title: 'Мамина', ownerId: 'dev-mom', ownerName: 'Мама' },
    ])

    const me = await ensureLibrary(p)
    expect(me.code).toBeUndefined()
    expect(await mine(p)).toEqual(['Азул', 'Без хозяина'])
    const [circle] = await listCircles(p)
    expect(circle).toMatchObject({ id: 'old-lib', name: 'Общая библиотека', code: 'ABCDEFGHJK', joined: false })
    expect(await p.games.get('g3')).toBeUndefined()
    expect((await ensureLibrary(p)).id).toBe(me.id) // повторно ничего не переносится

    // После входа телефон сам заходит в эту библиотеку, игры уходят в профиль.
    await register(p, localApi(server), 'master', 'secret1', 'Я')
    expect((await listCircles(p))[0].joined).toBe(true)
    const momPhone = phone()
    await register(momPhone, localApi(server), 'mama', 'secret1', 'Мама')
    const c = await joinCircle(momPhone, localApi(server), 'ABCDE-FGHJK')
    expect(await shelf(momPhone, c.id)).toEqual(['Я:Азул', 'Я:Без хозяина'])
  })
})

describe('bySize', () => {
  it('режет партию по размеру, но хотя бы одну игру отправляет', async () => {
    const { bySize } = await import('./sync')
    const big = { d: 'x'.repeat(600_000) }
    expect(bySize([big, big, big]).length).toBe(2)
    expect(bySize([{ d: 'x'.repeat(3_000_000) }, big]).length).toBe(1)
    expect(bySize([{ a: 1 }, { a: 2 }]).length).toBe(2)
  })
})
