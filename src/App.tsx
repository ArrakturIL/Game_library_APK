import { liftLaunch } from './launch'
import { lazy, Suspense, useCallback, useEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react'
import { useLiveQuery } from 'dexie-react-hooks'
import { db } from './data/db'
import { addGame, addGames, deleteGame, ensureLibrary, listGames, saveAutoCover, setExpansionOf, setSeries, updateGame } from './data/library'
import { dlcByBase, suggestGroups, withoutDlc, type Suggestion } from './data/groups'
import { dismiss, loadDismissed, loadLinks, refreshLinks } from './data/groupHints'
import { isMine, normTitle, type Game, type NewGame } from './data/types'
import { listCircles } from './data/sync'
import { ViewsSheet } from './scene/ViewsSheet'
import { applyFilters, isEmpty, pickRandom, type Filters } from './data/filters'
import { plural } from './plural'
import { ROW_H, useStageScale } from './useStageScale'
import { Cabinet } from './scene/Cabinet'
import { boxColors, layoutCubbies, rowsOf } from './scene/layout'
import { lampOffsets, runWidths } from './scene/home3d/cabinet'
import type { ShelfBox, SideBox } from './scene/home3d/room'
import { type Rect, shelfRect } from './scene/boxFlight'
import { closeMove, openMove, openP, pullDrawer, shutDrawer, spinDie } from './scene/openMove'
import { supports3d } from './scene/webgl'
import { AnimatePresence, motion } from 'motion/react'
import { startTilt } from './scene/tilt'
import { Laid } from './scene/Laid'
import { SHEET_IN, SHEET_OUT, SOFT, SOFT_BACK } from './scene/passage'
import { coverColorVersion, subscribeCoverColors } from './data/coverColor'
import { coverSrc, subscribeThumbs, thumbVersion } from './data/coverThumb'
import { GameForm } from './scene/GameForm'
import { FlyingBox } from './scene/FlyingBox'
import { GameOnTable } from './scene/GameOnTable'
import { PlayRoom, type Tool } from './scene/PlayRoom'
import { caseMode, horizontalDrag, peek, playX, slideTo } from './scene/playDrag'
import { dustyIds, listPlays } from './data/plays'
import { FilterTable } from './scene/FilterTable'
import { AddChooser } from './scene/AddChooser'
import { ImportSheet } from './scene/ImportSheet'
import { ProfileSheet } from './scene/ProfileSheet'
import { ScanSheet } from './scene/ScanSheet'
import { BggSearchSheet } from './scene/BggSearchSheet'
import { CollectionSheet } from './scene/CollectionSheet'
import { cleanProductName } from './data/bgg'
import { dropLater } from './data/scanLater'
import { mergeFound, resolveCode, type Resolved } from './data/resolveCode'
import { checkDue, currentOffers, loadOffers, dropOffer, fetchFixes, bggFillCandidates, fillCandidates, offerPatch, onlyEmpty, resetCheck, saveOffers, skipOffer, titlesToCheck, type Fill } from './data/titleCheck'
import { aiGameInfo, thingsBgg, toNewGame } from './data/bgg'
import { fetchCover, fillCovers, loadSeenCovers, saveSeenCover, shouldLookForCover, withSeenCovers } from './data/covers'
import { wrongBggId } from './data/similar'
import { imageLoads } from './data/coverPhoto'
import { SimilarSheet } from './scene/SimilarSheet'
import { TypoSheet } from './scene/TypoSheet'
import { useSync } from './useSync'
import { findCode } from './server/api'
import { CatalogSheet, type GroupAction } from './scene/CatalogSheet'
import { WhatsNew } from './scene/WhatsNew'
import { markNewsSeen, unseenNews, type NewsEntry } from './data/whatsNew'
import { frequent, loadShelves, noteOpen, saveShelves, toggleFav, type ShelfState } from './data/shelves'

const Home3D = lazy(() => import('./scene/home3d/Home3D'))

type Form =
  | { mode: 'new'; draft?: Partial<NewGame> }
  | { mode: 'scan' }
  | { mode: 'search'; query?: string; barcode?: string; note?: string }
  | { mode: 'collection' }
  | { mode: 'similar'; r: Extract<Resolved, { kind: 'similar' }> }
  | { mode: 'typos' }
  | { mode: 'edit'; id: string }
  | { mode: 'choose' }
  | { mode: 'import'; withPrompt: boolean }
  | { mode: 'profile'; invite?: string }
  | { mode: 'catalog' }
  | { mode: 'views' }
  | { mode: 'news'; news: NewsEntry[] }
  | null

/** Название на табличке: длинное — мельче и в две строки, чтобы влезало целиком. */
const plaqueSize = (t: string) => (t.length <= 11 ? 23 : t.length <= 15 ? 19 : t.length <= 22 ? 16 : t.length <= 30 ? 14 : 12)

export default function App() {
  const fit = useStageScale()
  const [selId, setSelId] = useState<string>()
  const [phase, setPhase] = useState<'idle' | 'sel' | 'open' | 'leaving'>('idle')
  const [form, setForm] = useState<Form>(null)
  const [searching, setSearching] = useState(false)
  /** Игровой стол (второй экран справа, свайп влево) */
  const [play, setPlay] = useState(false)
  // Под открытым листом комната стоит: иначе она целиком рисуется заново на каждую дрожь телефона.
  const [covered, setCovered] = useState(false)
  const [playStart, setPlayStart] = useState<{ tool: Tool; game?: { id?: string; title: string } }>()
  // Инструментарий выезжает справа за пальцем (тянем влево); отпустили — доезжает или прячется обратно.
  const toPlay = useMemo(
    () =>
      horizontalDrag({
        dir: -1,
        onMove: (dx) => !caseMode.ready && playX.set(Math.min(1, Math.max(0, 1 + dx / window.innerWidth))),
        onEnd: (dx, v) => {
          if (dx < -window.innerWidth * 0.25 || v < -0.45) setPlay(true)
          else void slideTo(1, v * 1000 / window.innerWidth)
        },
      }),
    [],
  )
  const closePlay = useCallback(() => {
    setPlay(false)
    setPlayStart(undefined)
  }, [])
  const [query, setQuery] = useState('')
  const [toast, setToast] = useState('')
  const [filters, setFilters] = useState<Filters>({})
  const [focusId, setFocusId] = useState<string>()
  const [rolling, setRolling] = useState(false)
  const toastTimer = useRef<number>(undefined)
  const [shelves, setShelvesState] = useState<ShelfState>(() => loadShelves())
  const setShelves = (s: ShelfState) => {
    setShelvesState(s)
    saveShelves(s)
  }

  useEffect(() => {
    ensureLibrary(db).catch(console.error)
  }, [])

  // Ссылка-приглашение …/#join=ABCDE-FGHJK: сразу открываем вход по коду, код уже подставлен.
  // Ловим и при запуске, и если ссылку открыли, когда приложение уже открыто.
  useEffect(() => {
    const check = () => {
      const invite = findCode(location.hash)
      if (!invite) return
      history.replaceState(history.state, '', location.pathname + location.search)
      setForm({ mode: 'profile', invite })
    }
    const t = window.setTimeout(check, 0)
    window.addEventListener('hashchange', check)
    return () => {
      window.clearTimeout(t)
      window.removeEventListener('hashchange', check)
    }
  }, [])
  // Живой запрос: после входа по коду библиотека на телефоне меняется.
  // «Мои игры» (без кода) и общие библиотеки (с кодом).
  const library = useLiveQuery(() => db.libraries.filter((l) => !l.code).first())
  const circles = useLiveQuery(() => listCircles(db)) ?? []
  const sync = useSync(library)
  const meName = library?.token ? library.me?.trim() || library.login : undefined

  // Какие полки на экране: свои или общей библиотеки (там мои игры + игры участников).
  const [viewPref, setViewPref] = useState(() => localStorage.getItem('nastolki:view') ?? 'mine')
  const circle = circles.find((c) => c.id === viewPref)
  const view = circle ? circle.id : 'mine'
  const pickView = (v: string) => {
    setViewPref(v)
    localStorage.setItem('nastolki:view', v)
  }

  const games = useLiveQuery(() => (library ? listGames(db, library.id) : []), [library?.id])
  const theirs = useLiveQuery(() => (circle ? listGames(db, circle.id) : []), [circle?.id])
  // Обложки, найденные этим телефоном для чужих игр (записать в чужую игру нельзя).
  const [seenCovers, setSeenCovers] = useState(() => loadSeenCovers())
  const others = useLiveQuery(() => (library ? db.games.filter((g) => g.libraryId !== library.id && g.deletedAt === undefined).toArray() : []), [library?.id])
  const list = useMemo(() => {
    const mine = games ?? []
    if (!circle) return mine
    return [...mine, ...withSeenCovers(theirs ?? [], seenCovers)].sort((a, b) => a.title.localeCompare(b.title, 'ru', { numeric: true, sensitivity: 'base' }))
  }, [games, theirs, circle, seenCovers])
  const mineList = games ?? []
  // Дополнения своей коробки не имеют: на полках, в фильтрах и в «во что сыграть» — только игры со своей коробкой.
  const shelf = useMemo(() => withoutDlc(list), [list])
  const win = useRef<HTMLDivElement>(null)
  const rows = useMemo(() => rowsOf(layoutCubbies(shelf)), [shelf])
  // Объёмная комната: off — телефон не тянет, wait — грузится (видна рисованная), on — на экране.
  const [room3d, setRoom3d] = useState<'off' | 'wait' | 'on'>(() => (supports3d() ? 'wait' : 'off'))
  useEffect(startTilt, [])
  const whole = room3d !== 'wait' && !!games
  useEffect(() => { if (whole) liftLaunch() }, [whole])
  const dlcMap = useMemo(() => dlcByBase(list), [list])
  const plays = useLiveQuery(() => listPlays(db), [])
  const dusty = useMemo(() => dustyIds(list, plays ?? []), [list, plays])
  const count = list.length
  useEffect(() => {
    // подсказка один раз на телефоне: кейс выглядывает, когда на полках уже что-то есть
    if (!count || room3d !== 'off' || localStorage.getItem('nastolki:peek')) return
    const t = window.setTimeout(() => {
      localStorage.setItem('nastolki:peek', '1')
      void peek()
    }, 1800)
    return () => window.clearTimeout(t)
  }, [count, room3d])
  const selected = list.find((g) => g.id === selId)

  const q = query.trim().toLowerCase()
  const filtered = useMemo(() => {
    const byFilters = applyFilters(shelf, filters)
    // Поиск по названию дополнения находит его основную игру.
    const hit = (g: Game) => g.title.toLowerCase().includes(q) || !!dlcMap.get(g.id)?.some((d) => d.title.toLowerCase().includes(q))
    return q ? byFilters.filter(hit) : byFilters
  }, [shelf, dlcMap, filters, q])
  const active = !!q || !isEmpty(filters)
  const matches = useMemo(() => (active ? new Set(filtered.map((g) => g.id)) : undefined), [active, filtered])
  // Общая библиотека: чьи копии и сколько одинаковых игр.
  const owners = useMemo(() => {
    if (!circle) return []
    const m = new Map<string, string>()
    for (const g of list) if (g.ownerId) m.set(g.ownerId, g.ownerName ?? '?')
    return [...m].map(([id, name]) => ({ id, name }))
  }, [list, circle])
  const copies = useMemo(() => {
    const m = new Map<string, number>()
    if (circle) for (const g of list) m.set(normTitle(g.title), (m.get(normTitle(g.title)) ?? 0) + 1)
    return m
  }, [list, circle])
  const ownerLabel = (g: Game) => {
    // В общей библиотеке хозяин виден всегда; на своих полках подпись не нужна.
    if (!circle) return undefined
    if (isMine(g, library)) return 'моя копия'
    return `владелец: ${g.ownerName ?? '?'}`
  }
  // Боковые полки: любимые (сердце на столе) и частые (что открывают чаще) — свои на каждом телефоне.
  const byId = useMemo(() => new Map(shelf.map((g) => [g.id, g])), [shelf])
  const favGames = useMemo(() => shelves.fav.map((id) => byId.get(id)).filter((g): g is Game => !!g), [shelves.fav, byId])
  const freqGames = useMemo(() => frequent(shelves, new Set(byId.keys())).map((id) => byId.get(id)!), [shelves, byId])
  const colorTick = useSyncExternalStore(subscribeCoverColors, coverColorVersion)
  const thumbTick = useSyncExternalStore(subscribeThumbs, thumbVersion)
  const boxes3d = useMemo<ShelfBox[][][]>(() => {
    void colorTick
    return rows.map((row) => row.map(({ boxes }) => {
      const widths = runWidths(boxes.map((b) => b.w))
      const lamps = lampOffsets(widths)
      return boxes.map(({ game }, i) => ({ id: game.id, title: game.title, color: boxColors(game)[0], w: widths[i], lampDx: lamps[i] }))
    }))
  }, [rows, colorTick])
  const sides3d = useMemo<[SideBox[], SideBox[]]>(() => {
    void colorTick
    void thumbTick
    const side = (games: Game[]) => games.map((g) => ({ id: g.id, title: g.title, color: boxColors(g)[0], cover: coverSrc(g.coverUrl) }))
    return [side(favGames), side(freqGames)]
  }, [favGames, freqGames, colorTick, thumbTick])
  const favSet = useMemo(() => new Set(shelves.fav), [shelves.fav])
  const flipFav = (g: Game) => {
    const r = toggleFav(shelves, g.id)
    setShelves(r.state)
    const dropped = r.dropped && byId.get(r.dropped)
    say(r.state.fav.includes(g.id) ? (dropped ? `В любимых. «${dropped.title}» уступила место` : 'В любимых — слева на полке') : 'Убрана из любимых')
  }
  // Серии и дополнения: подсказки по BGG («похоже, одна серия»), когда открыта картотека.
  const [links, setLinks] = useState(() => loadLinks())
  const [groupNo, setGroupNo] = useState(() => loadDismissed())
  const catalogOpen = form?.mode === 'catalog'
  const anyForm = !!form
  useEffect(() => {
    if (!anyForm) return
    const t = window.setTimeout(() => setCovered(true), 350)
    return () => { window.clearTimeout(t); setCovered(false) }
  }, [anyForm])
  useEffect(() => {
    if (!catalogOpen || !games?.length) return
    let alive = true
    void refreshLinks(games.flatMap((g) => (g.bggId ? [g.bggId] : []))).then((changed) => alive && changed && setLinks(loadLinks()))
    return () => { alive = false }
  }, [catalogOpen, games])
  const suggestion = useMemo<Suggestion | undefined>(() => suggestGroups(games ?? [], links, groupNo)[0], [games, links, groupNo])
  const mineIds = useMemo(() => new Set(list.filter((g) => isMine(g, library)).map((g) => g.id)), [list, library])
  const group = async (a: GroupAction) => {
    const ids = a.ids.filter((id) => mineIds.has(id))
    if (a.kind === 'series') {
      await setSeries(db, ids, a.name)
      say(`Серия «${a.name.trim()}» собрана в одну стопку`)
    } else if (a.kind === 'dlc') {
      await setExpansionOf(db, ids, a.base)
      const n = ids.filter((id) => id !== a.base).length
      say(`${n} ${plural(n, ['дополнение', 'дополнения', 'дополнений'])} — в коробке «${list.find((g) => g.id === a.base)?.title ?? ''}»`)
    } else {
      // Разгруппировать основную игру — значит вернуть коробки и её дополнениям.
      const all = [...ids, ...list.filter((g) => g.expansionOf && ids.includes(g.expansionOf) && mineIds.has(g.id)).map((g) => g.id)]
      await setSeries(db, all, undefined)
      await setExpansionOf(db, all, undefined)
      say("Каждая игра снова сама по себе")
    }
  }
  // Проверка опечаток в названиях: раз в сутки, в фоне, только предложения.
  const [storedOffers, setStoredOffers] = useState(() => loadOffers())
  const offers = useMemo(() => (games ? currentOffers(games, localStorage, storedOffers) : []), [games, storedOffers])
  const titleCheckTried = useRef(false)
  useEffect(() => {
    if (!games?.length || titleCheckTried.current) return
    const t = window.setTimeout(() => {
      if (titleCheckTried.current || !navigator.onLine || !checkDue(Date.now())) return
      titleCheckTried.current = true
      const titles = titlesToCheck(games)
      ;(async () => {
        const fixes = titles.length ? await fetchFixes(titles) : []
        // Заодно — пустые поля: игроки, время, возраст, сложность, категории (по правильному названию).
        const fixed = new Map(fixes.map((f) => [titles[f.i], f.to]))
        const fills: Record<string, Fill> = {}
        // Игры с номером BGG: обложка и параметры из BGG (работает, когда подключён токен; иначе тихо пропускаем).
        const viaBgg = bggFillCandidates(games)
        const things = viaBgg.length ? await thingsBgg(viaBgg.map((g) => g.bggId!)).catch(() => []) : []
        for (const t of things) {
          const n = toNewGame(t)
          for (const g of viaBgg.filter((x) => x.bggId === t.id && !wrongBggId(x.title, [t.name, ...t.altNames]))) {
            const fill = onlyEmpty(g, { ...n, categories: n.categories })
            if (fill) fills[g.id] = fill
          }
        }
        for (const g of fillCandidates(games).filter((x) => !fills[x.id])) {
          const info = await aiGameInfo({ title: fixed.get(g.title) ?? g.title, year: g.year, bggId: g.bggId }).catch(() => null)
          const fill = onlyEmpty(g, info)
          if (fill) fills[g.id] = fill
        }
        saveOffers(games, titles, fixes, Date.now(), localStorage, fills)
        setStoredOffers(loadOffers())
      })().catch(() => undefined) // не вышло — попробуем при следующем запуске
    }, 5000)
    return () => window.clearTimeout(t)
  }, [games])

  // «Что нового»: после крупного обновления — один раз на этом телефоне, когда ничего не открыто.
  // Новичку не показываем (у него и так всё новое), только ставим отметку.
  const newsDone = useRef(false)
  useEffect(() => {
    if (newsDone.current || !library || !games || form || phase !== 'idle') return
    // Чуть погодя, когда сцена уже на экране и база дочитана. Отметку ставит сама записка, когда её показали:
    // если в эту секунду открылось что-то другое (ссылка-приглашение), покажем при следующем запуске.
    const hadApp = games.length > 0 || !!library.token
    const t = window.setTimeout(() => {
      newsDone.current = true
      const news = unseenNews(localStorage, hadApp)
      if (news.length) setForm((f) => f ?? { mode: 'news', news })
      else markNewsSeen(localStorage)
    }, 700)
    return () => window.clearTimeout(t)
  }, [library, games, form, phase])

  const categories = useMemo(() => [...new Set(list.flatMap((g) => g.categories))].sort((a, b) => a.localeCompare(b, 'ru')), [list])

  // Кубик: доехать до случайной подходящей игры, подсветить её и положить на стол.
  const roll = (avoid?: Game) => {
    const g = pickRandom(filtered, Math.random, avoid)
    if (!g) {
      say(list.length ? 'Под фильтры ничего не подходит' : 'Сначала добавь игры')
      return
    }
    setRolling(true)
    void spinDie()
    window.setTimeout(() => {
      setRolling(false)
      setFocusId(g.id)
      window.setTimeout(() => {
        setFocusId(undefined)
        openGame(g)
      }, 800)
    }, 600)
  }

  const say = (t: string) => {
    setToast(t)
    window.clearTimeout(toastTimer.current)
    toastTimer.current = window.setTimeout(() => setToast(''), 1800)
  }
  // В фоне: пустые поля и достоверно отмеченные фото коробок из автопоиска.
  const coversTried = useRef(false)
  useEffect(() => {
    if (!library || !games || !others || coversTried.current) return
    const seen = loadSeenCovers()
    const all = [...games, ...others.filter((g) => !g.coverUrl && !seen[g.id])]
    if (!all.some(shouldLookForCover)) return
    const t = window.setTimeout(() => {
      if (coversTried.current || !navigator.onLine) return
      coversTried.current = true
      fillCovers(all, {
        find: (g) => fetchCover(g),
        loads: (u) => imageLoads(u),
        save: async (g, url, _source, presentation) => {
          if (g.libraryId === library.id) return saveAutoCover(db, g, library, { url, presentation })
          const cur = await db.games.get(g.id)
          if (!cur || cur.deletedAt !== undefined || cur.coverUrl) return false
          setSeenCovers(saveSeenCover(g.id, url))
          return true
        },
        now: () => Date.now(),
      })
        .then((n) => n && say(`Нашлись обложки: ${n}`))
        .catch(() => undefined)
    }, 4000)
    return () => window.clearTimeout(t)
  }, [library, games, others])

  const [source, setSource] = useState<Rect>()
  const openGame = (g: Game) => {
    setSource(shelfRect(g.id, fit))
    setShelves(noteOpen(loadShelves(), g.id))
    setSelId(g.id)
    setPhase('sel')
    history.pushState({ table: 1 }, '')
    void openMove()
  }
  // Коробка почти легла на сукно — появляются табличка и медали.
  useEffect(() => openP.on('change', (v) => { if (v >= 0.93) setPhase((p) => (p === 'sel' ? 'open' : p)) }), [])

  const putBack = useCallback((fromHistory = false) => {
    if (!fromHistory && history.state?.table) history.back()
    setPhase('leaving')
    void closeMove().then(() => {
      setPhase('idle')
      setSelId(undefined)
    })
  }, [])

  // Системная кнопка «назад»: сначала закрывает открытую панель, потом возвращает коробку на полку.
  // Каждая панель кладёт в историю свою запись; закрытие панели кнопкой эту запись убирает.
  const ignorePops = useRef(0)
  const skipFormBack = useRef(false)
  const formOpen = !!form
  useEffect(() => { if (!formOpen) shutDrawer() }, [formOpen])
  useEffect(() => {
    if (formOpen) {
      if (!history.state?.sheet) history.pushState({ sheet: 1 }, '')
      return
    }
    if (skipFormBack.current) {
      skipFormBack.current = false
      return
    }
    if (history.state?.sheet) {
      ignorePops.current++
      history.back()
    }
  }, [formOpen])

  useEffect(() => {
    const onPop = () => {
      if (ignorePops.current > 0) {
        ignorePops.current--
        return
      }
      if (form) {
        skipFormBack.current = true
        setForm(null)
      } else if (selId) putBack(true)
    }
    window.addEventListener('popstate', onPop)
    return () => window.removeEventListener('popstate', onPop)
  }, [form, selId, putBack])

  const save = async (data: NewGame) => {
    if (!library) return
    if (form?.mode === 'edit') {
      await updateGame(db, form.id, data)
      say('Сохранено')
    } else {
      const draft = form?.mode === 'new' ? form.draft : undefined
      await addGame(db, library.id, { ...draft, ...data })
      if (draft?.barcodes?.length) dropLater(draft.barcodes)
      say(`«${data.title}» на полке`)
    }
    setForm(null)
  }

  /** Отсканировали коробку, которая уже на полке: запомнить код и подставить обложку, если её не было. */
  const bindScan = (g: Game, code: string, cover?: string) => {
    const patch: Partial<Game> = {}
    if (!g.barcodes.includes(code)) patch.barcodes = [...g.barcodes, code]
    if (cover && !g.coverUrl) patch.coverUrl = cover
    if (Object.keys(patch).length) updateGame(db, g.id, patch).catch(console.error)
  }

  const onScanResolved = (r: Resolved) => {
    if (r.kind === 'have') {
      bindScan(r.game, r.code, r.cover)
      setForm(null)
      say(`«${r.game.title}» уже на полке`)
      window.setTimeout(() => openGame(r.game), 80)
    } else if (r.kind === 'similar') setForm({ mode: 'similar', r })
    else if (r.kind === 'found') setForm({ mode: 'new', draft: r.draft })
    else if (r.kind === 'name') setForm({ mode: 'search', query: cleanProductName(r.name), barcode: r.code, note: 'По коду нашлось только название. Выбери игру из списка.' })
    else setForm({ mode: 'search', barcode: r.code, note: 'Этого кода нет в базах. Найди игру по названию — код запомнится за ней.' })
  }

  /** Код с коробки привязать к игре, которая уже стоит на полке. */
  const attachCode = async (g: Game, code: string) => {
    if (!g.barcodes.includes(code)) await updateGame(db, g.id, { barcodes: [...g.barcodes, code] })
    dropLater([code])
    setForm(null)
    say(`Код запомнен за «${g.title}»`)
  }

  const remove = async (id: string) => {
    await deleteGame(db, id)
    // Убираем из истории сразу две записи: панель правки и открытую игру.
    skipFormBack.current = true
    setForm(null)
    if (history.state?.sheet) {
      ignorePops.current++
      history.go(-2)
      putBack(true)
    } else putBack()
    say('Игра убрана')
  }

  const stageClass = [phase !== 'idle' && phase !== 'leaving' && 'sel', phase !== 'idle' && 'busy', phase === 'open' && 'open', room3d === 'on' && 'room3d'].filter(Boolean).join(' ')
  const editing = form?.mode === 'edit' ? list.find((g) => g.id === form.id) : undefined

  return (
    <div
      id="stage"
      className={stageClass}
      style={{
        height: fit.h,
        transform: `translate(-50%, -50%) scale(${fit.scale})`,
        ['--h' as string]: `${fit.h}px`,
        ['--s' as string]: fit.scale,
        ['--top' as string]: `${fit.top}px`,
        ['--mid' as string]: `${fit.mid}px`,
        ['--mids' as string]: `${fit.midSel}px`,
        ['--bot' as string]: `${fit.bot}px`,
        ['--cut' as string]: `${fit.cutRows * ROW_H}px`,
      }}
      onPointerDown={(e) => {
        if (!form && !selId && !searching && !play) toPlay.down(e)
      }}
      onPointerMove={(e) => toPlay.move(e)}
      onPointerUp={(e) => toPlay.up(e)}
      onPointerCancel={(e) => toPlay.up(e)}
    >
      {room3d !== 'off' && library && games && (
        <Suspense fallback={null}>
          <Home3D
            stage={fit}
            scale={fit.scale}
            rows={boxes3d}
            sides={sides3d}
            matches={matches}
            focusId={focusId}
            hiddenId={phase !== 'idle' ? selId : undefined}
            busy={phase === 'sel' || phase === 'open'}
            win={win}
            paused={play || (covered && !!form)}
            onShown={(on) => setRoom3d((s) => (s === 'off' ? s : on ? 'on' : 'wait'))}
            onFail={() => setRoom3d('off')}
          />
        </Suspense>
      )}
      <header>
        <button type="button" id="plaque" data-h3d="Plaque" style={{ opacity: searching ? 0 : undefined }} aria-label={`Полки: ${circle ? circle.name : 'Мои игры'}. Нажми, чтобы сменить`} onClick={() => {
            setForm({ mode: 'views' })
            if (library?.token) sync.run()
          }}>
          <span className="pq-name" data-z=".27" style={{ '--pq': `${plaqueSize(circle ? circle.name : 'Мои игры')}px` } as React.CSSProperties}>{circle ? circle.name : 'Мои игры'}</span>
          <span className="pq-knob" data-h3d="RoundButton_0" aria-hidden="true">
            <svg data-z=".316" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#F6D58E" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round"><path d="M6 9l6 6 6-6" /></svg>
          </span>
        </button>
        <button
          type="button"
          id="medal"
          data-h3d="Medal_0"
          className={sync.busy ? 'busy' : undefined}
          aria-label={`Игр в библиотеке: ${count}. Нажми, чтобы обновить`}
          onClick={() => {
            if (!library?.token) return say('Обновлять нечего: войди в профиль, и игры будут в облаке')
            sync.run(true)
            say('Обновляю полки…')
          }}
        >
          <span data-z=".3">{count}</span>
        </button>
        <div id="medalcap" data-z=".3">{plural(count, ['игра', 'игры', 'игр'])}</div>
        <div id="search" className={searching ? 'on' : ''}>
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Название игры…"
            autoComplete="off"
            aria-label="Поиск по названию"
            ref={(el) => {
              if (el && searching) el.focus()
            }}
          />
          <button type="button" className="x" aria-label="Закрыть поиск" onClick={() => { setQuery(''); setSearching(false) }}>×</button>
        </div>
      </header>

      <div id="world">
        <Cabinet cutRows={fit.cutRows} games={shelf} rows={rows} win={win} dusty={dusty} emptyText={circle ? [`В «${circle.name}» пока пусто.`, 'Здесь встанут игры всех участников. Свои добавляй через «Добавить» — они появятся и тут.'] : undefined} matches={matches} focusId={focusId} hiddenId={phase !== 'idle' ? selId : undefined} copies={copies} favs={favGames} freq={freqGames} onOpen={(g) => openGame(g)} />
        <section id="table" aria-label="Стол" />
        <FilterTable filters={filters} categories={categories} owners={owners} meId={library?.accountId} onChange={setFilters} onRoll={() => roll()} rolling={rolling} games={shelf} />
        {/* «На полках N» не пишем: число игр и так на монете. Строка — только при поиске/фильтрах и для подсказок. */}
        <div id="hits">
          {matches ? (
            <>
              Подходит <b>{matches.size}</b> {plural(matches.size, ['игра', 'игры', 'игр'])}
              {!isEmpty(filters) && <button type="button" className="reset" onClick={() => setFilters({})}>сбросить</button>}
            </>
          ) : offers.length > 0 ? (
            <button type="button" className="typo" onClick={() => setForm({ mode: 'typos' })}>✦ ИИ предлагает {offers.length} {plural(offers.length, ['правку', 'правки', 'правок'])}</button>
          ) : null}
        </div>
      </div>

      <div id="roomlight" />
      {selected && source && phase !== 'idle' && <FlyingBox game={selected} source={source} h={fit.h} mid={fit.midSel} resting={phase === 'open'} solid={room3d === 'on'} onFlick={() => putBack()} />}
      {selected && phase !== 'idle' && (
        <GameOnTable
          owner={ownerLabel(selected)}
          fav={favSet.has(selected.id)}
          onToggleFav={() => flipFav(selected)}
          game={selected}
          dlc={dlcMap.get(selected.id)}
          base={selected.expansionOf ? list.find((g) => g.id === selected.expansionOf) : undefined}
          onSwitch={(g) => setSelId(g.id)}
          open={phase === 'open'}
          onBack={() => putBack()}
          onTogglePlayed={isMine(selected, library) ? () => updateGame(db, selected.id, { played: !selected.played }) : undefined}
          onEdit={isMine(selected, library) ? () => setForm({ mode: 'edit', id: selected.id }) : undefined}
          onPlay={() => {
            // коробку — на полку, а игру — на игровой стол, сразу в блокнот счёта
            const g = { id: selected.id, title: selected.title }
            putBack()
            window.setTimeout(() => {
              setPlayStart({ tool: 'score', game: g })
              setPlay(true)
            }, 1240)
          }}
          onAgain={() => {
            putBack()
            window.setTimeout(() => roll(selected), 1260)
          }}
        />
      )}

      <button type="button" id="casedge" data-h3d="CaseEdge" aria-label="Инструментарий" onClick={() => setPlay(true)}>
        <i data-h3d="CaseRivet_0" />
        <i data-h3d="CaseRivet_1" />
        {/* гравировка: двойная стрелка влево */}
        <svg data-z=".35" width="12" height="16" viewBox="0 0 12 16" aria-hidden="true">
          <path d="M6.5 2.5 1.8 8l4.7 5.5M10.6 2.5 5.9 8l4.7 5.5" fill="none" stroke="rgba(255,236,180,.75)" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" transform="translate(.5 1)" />
          <path d="M6.5 2.5 1.8 8l4.7 5.5M10.6 2.5 5.9 8l4.7 5.5" fill="none" stroke="#4A2C0A" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      </button>
      <PlayRoom open={play} onClose={closePlay} games={shelf} circle={circle} start={playStart} room3d={room3d === 'on'} />

      <nav id="bar">
        <button className="rb" type="button" data-tap="catalog" onClick={() => (room3d === 'on' ? pullDrawer(() => setForm({ mode: 'catalog' })) : setForm({ mode: 'catalog' }))}>
          <span className="dr" data-h3d="Drawer" />
          <em data-z=".39" data-on="Drawer">Картотека</em>
        </button>
        <button className="rb" type="button" onClick={() => setForm({ mode: 'choose' })}>
          <span className="i" data-h3d="RoundButton_1">
            <svg data-z=".39" data-on="RoundButton_1" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="#F6D58E" strokeWidth="2.4" strokeLinecap="round" aria-hidden="true"><path d="M12 5v14M5 12h14" /></svg>
          </span>
          <em data-z=".39" data-on="RoundButton_1">Добавить</em>
        </button>
        <button id="find" data-h3d="FindButton" type="button" onClick={() => setSearching(true)}>
          <svg data-z=".4" data-on="FindButton" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#FFF1CF" strokeWidth="2.6" strokeLinecap="round" aria-hidden="true"><circle cx="11" cy="11" r="6.5" /><path d="M20 20l-4-4" /></svg>
          <span data-z=".4" data-on="FindButton">Найти</span>
        </button>
        <button className="rb" type="button" data-tap="profile" aria-label={meName ? `Профиль: ${meName}` : 'Профиль'} onClick={() => setForm({ mode: 'profile' })}>
          <span className="i" data-h3d="RoundButton_2">
            <svg data-z=".39" data-on="RoundButton_2" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="#F6D58E" strokeWidth="2.2" strokeLinecap="round" aria-hidden="true"><circle cx="12" cy="8" r="4" /><path d="M4.5 20c1.5-4 4.5-5 7.5-5s6 1 7.5 5" /></svg>
          </span>
          {/* Вошёл — вместо «Профиль» имя (длинное — мельче и с «…») */}
          <em className="me" data-z=".39" data-on="RoundButton_2" style={meName && meName.length > 11 ? { fontSize: 13 } : undefined}>{meName ?? 'Профиль'}</em>
        </button>
      </nav>

      <AnimatePresence>
        {form && <motion.div key="veil" id="veil" className="on" onClick={() => setForm(null)} initial={{ opacity: 0 }} animate={{ opacity: 1, transition: { duration: SHEET_IN, ease: SOFT } }} exit={{ opacity: 0, transition: { duration: SHEET_OUT, ease: SOFT_BACK } }} />}
      </AnimatePresence>
      <AnimatePresence>
      {form && (
        <Laid key={form.mode === 'edit' ? form.id : form.mode === 'similar' ? form.r.code : form.mode}>
          {(form.mode === 'new' || form.mode === 'edit') && (
            <GameForm
              key={form.mode === 'edit' ? form.id : 'new'}
              game={editing}
              draft={form.mode === 'new' ? form.draft : undefined}
              onSave={save}
              onClose={() => setForm(null)}
              onDelete={editing && isMine(editing, library) ? () => remove(editing.id) : undefined}
            />
          )}
          {form.mode === 'choose' && (
            <AddChooser
              onManual={() => setForm({ mode: 'new' })}
              onAi={() => setForm({ mode: 'import', withPrompt: true })}
              onFile={() => setForm({ mode: 'import', withPrompt: false })}
              onScan={() => setForm({ mode: 'scan' })}
              onSearch={() => setForm({ mode: 'search' })}
              onCollection={() => setForm({ mode: 'collection' })}
              onClose={() => setForm(null)}
            />
          )}
          {form.mode === 'scan' && (
            <ScanSheet
              existing={list}
              onResolved={onScanResolved}
              onAdd={async (draft) => {
                if (!library) return
                await addGame(db, library.id, draft)
                if (draft.barcodes?.length) dropLater(draft.barcodes)
              }}
              onHave={bindScan}
              onLater={(item) => {
                const search = () => setForm({ mode: 'search', query: item.name ? cleanProductName(item.name) : '', barcode: item.code })
                // Ещё раз по цепочке: вдруг теперь нашлось, или на полке есть похожая — спросим.
                resolveCode(item.code, list)
                  .then((r) => (r.kind === 'name' || r.kind === 'none' ? search() : onScanResolved(r)))
                  .catch(search)
              }}
              onClose={() => setForm(null)}
            />
          )}
          {form.mode === 'search' && (
            <BggSearchSheet
              key={form.barcode ?? 'search'}
              initialQuery={form.query}
              barcode={form.barcode}
              note={form.note}
              existing={list}
              onPick={(draft) => setForm({ mode: 'new', draft })}
              onAttach={attachCode}
              onManual={(draft) => setForm({ mode: 'new', draft })}
              onClose={() => setForm(null)}
            />
          )}
          {form.mode === 'similar' && (
            <SimilarSheet
              game={form.r.game}
              draft={form.r.draft}
              onYes={async () => {
                const { game, draft, code } = form.r
                await updateGame(db, game.id, mergeFound(game, draft, code))
                dropLater([code])
                dropOffer(game.id)
                setForm(null)
                say(`Запомнено: это «${draft.title}»`)
              }}
              onNo={() => setForm({ mode: 'new', draft: form.r.draft })}
              onClose={() => setForm(null)}
            />
          )}
          {form.mode === 'typos' && (
            <TypoSheet
              offers={offers}
              onFix={(o) => {
                const g = list.find((x) => x.id === o.id)
                if (g) updateGame(db, o.id, offerPatch(g, o)).catch(console.error)
                dropOffer(o.id)
                setStoredOffers(loadOffers())
              }}
              onSkip={(o) => {
                skipOffer(o)
                setStoredOffers(loadOffers())
              }}
              onClose={() => setForm(null)}
            />
          )}
          {form.mode === 'collection' && (
            <CollectionSheet
              existing={list}
              onImport={async (items) => {
                if (!library) return
                const n = await addGames(db, library.id, items)
                setForm(null)
                say(`На полки встало ${n} ${plural(n, ['игра', 'игры', 'игр'])}`)
              }}
              onClose={() => setForm(null)}
            />
          )}
          {form.mode === 'import' && (
            <ImportSheet
              withPrompt={form.withPrompt}
              existing={list}
              onImport={async (items, fills) => {
                if (!library) return
                const n = items.length ? await addGames(db, library.id, items) : 0
                for (const f of fills) await updateGame(db, f.id, f.patch)
                // Новые игры сразу проверить: опечатки, пустые поля, обложки.
                resetCheck()
                titleCheckTried.current = false
                coversTried.current = false
                setForm(null)
                say([n && `На полки встало ${n} ${plural(n, ['игра', 'игры', 'игр'])}`, fills.length && `дополнено ${fills.length}`].filter(Boolean).join(', ') || 'Готово')
              }}
              onClose={() => setForm(null)}
            />
          )}
          {form.mode === 'catalog' && (
            <CatalogSheet
              games={list}
              matches={matches}
              favs={favSet}
              mine={mineIds}
              suggestion={suggestion}
              onDismiss={(s) => setGroupNo(dismiss(s.key))}
              onGroup={(a) => void group(a)}
              onResetFilters={() => {
                setFilters({})
                setQuery('')
                setSearching(false)
              }}
              onPick={(g) => {
                // Сначала закрыть картотеку (её запись в истории уходит), потом шкаф доезжает до игры и она ложится на стол.
                setForm(null)
                setFocusId(g.id)
                window.setTimeout(() => {
                  setFocusId(undefined)
                  openGame(g)
                }, 650)
              }}
              onClose={() => setForm(null)}
            />
          )}
          {form.mode === 'profile' && library && (
            <ProfileSheet
              library={library}
              circles={circles}
              games={mineList}
              sync={sync}
              invite={circles.some((c) => c.code === form.invite) ? undefined : form.invite}
              onOpenCircle={(id) => {
                pickView(id)
                setForm(null)
              }}
              onClose={() => setForm(null)}
              onDone={(m) => {
                setForm(null)
                say(m)
              }}
            />
          )}
          {form.mode === 'news' && <WhatsNew news={form.news} onClose={() => setForm(null)} />}
          {form.mode === 'views' && (
            <ViewsSheet
              view={view}
              mineCount={mineList.length}
              circles={circles}
              signedIn={!!library?.token}
              onPick={(v) => {
                pickView(v)
                setForm(null)
              }}
              onProfile={() => setForm({ mode: 'profile' })}
              onClose={() => setForm(null)}
            />
          )}
        </Laid>
      )}
      </AnimatePresence>

      <div id="toast" style={{ opacity: toast ? 1 : 0 }} role="status">{toast}</div>
    </div>
  )
}
