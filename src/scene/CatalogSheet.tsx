import { useEffect, useLayoutEffect, useMemo, useRef, useState, type CSSProperties } from 'react'
import type { Game } from '../data/types'
import { plural } from '../plural'
import { useCardSway } from './cardSway'
import { BEHIND, drawerWalls, dye, TAB_ROOM, useCardDepth, useDrawerShape, type DrawerShape } from './cardDrawer'
import { LATIN } from '../data/catalog'
import { rangeText } from '../data/format'
import { catalogItems, commonTitle, itemsByLetter, type Entry, type Suggestion } from '../data/groups'

/** Что сделать с отмеченными играми. */
export type GroupAction =
  | { kind: 'series'; ids: string[]; name: string }
  | { kind: 'dlc'; ids: string[]; base: string }
  | { kind: 'ungroup'; ids: string[] }

interface Props {
  /** все игры по алфавиту */
  games: Game[]
  /** подходящие под поиск/фильтры; undefined = фильтров нет */
  matches?: Set<string>
  favs: Set<string>
  /** свои игры: только их можно собирать (чужие в общей библиотеке только смотрим) */
  mine: Set<string>
  /** подсказка по BGG: «похоже, это одна серия» / «это дополнение к…» */
  suggestion?: Suggestion
  onDismiss: (s: Suggestion) => void
  onGroup: (a: GroupAction) => void
  onPick: (g: Game) => void
  onResetFilters: () => void
  onClose: () => void
}

/** Сборка: отмечаем игры → «Серия» (название) или «Дополнения» (какая основная). */
type Mode = { step: 'pick'; sel: string[] } | { step: 'name'; sel: string[]; name: string } | { step: 'base'; sel: string[] }

/** Ужать шрифт названия, пока оно не влезет в свои две строки (не меньше 12px); совсем длинное встаёт в три. */
function fitTitles(root: HTMLElement | null) {
  // Сначала меряем всех, потом меняем всех: вперемешку браузер считал бы раскладку заново на каждой карточке.
  let left = [...(root?.querySelectorAll<HTMLElement>('.kc b') ?? [])].flatMap((el) => {
    const t = el.querySelector<HTMLElement>('.kt-t')
    if (t && el.style.fontSize) el.style.fontSize = ''
    return t ? [{ el, t }] : []
  })
  if (!left.length) return
  for (let fs = parseFloat(getComputedStyle(left[0].el).fontSize); fs > 12; ) {
    left = left.filter(({ el, t }) => t.scrollWidth > el.clientWidth + 1 || t.offsetHeight > fs * 2.16 + 8)
    if (!left.length) return
    fs -= 0.5
    for (const { el } of left) el.style.fontSize = `${fs}px`
  }
}

/** Значение в колонке: число с единицей; не знаем — строка пустая, как на незаполненной карточке. */
const Val = ({ v, unit }: { v: string; unit: string }) => <i>{v && <>{v}<small>{unit}</small></>}</i>

/** Бумага карточки и латунная вкладка с буквой: вкладка каждой следующей буквы на треть правее. */
const Paper = ({ id, letter, at = 0 }: { id: string; letter?: string; at?: number }) => (
  <span className="kfit">
    {letter && <span className={`tab at${at % 3}${letter === LATIN ? ' lat' : ''}`}>{letter}</span>}
    <span className={`kpaper ${dye(id)}`} />
  </span>
)

/** Деревянные стенки, свет лампы на их кромке и темнота между ними. */
function Walls({ shape }: { shape: DrawerShape }) {
  const { outer, inner } = drawerWalls(shape)
  const cut = (ps: [number, number][]) => ({ clipPath: `polygon(${ps.map(([x, y]) => `${x.toFixed(1)}px ${y.toFixed(1)}px`).join(',')})` })
  const line = (ps: [number, number][]) => ps.map((p) => p.join()).join(' ')
  return (
    <div className="kwalls" aria-hidden="true">
      <div className="kwood" style={cut(outer)} />
      <div className="khollow" style={cut(inner)} />
      <svg width={shape.w} height={shape.h}>
        <polygon points={line(outer)} stroke="rgba(255,194,122,.4)" />
        <polygon points={line(inner)} stroke="rgba(0,0,0,.7)" strokeWidth="3.5" />
        <polygon points={line(inner)} stroke="rgba(255,190,120,.25)" strokeWidth=".8" />
      </svg>
    </div>
  )
}

const games = (n: number) => `${n} ${plural(n, ['игра', 'игры', 'игр'])}`

function hintText(s: Suggestion): string {
  if (s.kind === 'dlc') {
    const names = s.dlc.map((g) => `«${g.title}»`).join(', ')
    return `${names} — ${s.dlc.length > 1 ? 'дополнения' : 'дополнение'} к «${s.base.title}». Убрать в её коробку?`
  }
  return `Похоже, это одна серия: ${s.games.map((g) => `«${g.title}»`).join(', ')}. Собрать в одну стопку?`
}

/** Картотека: быстрый список игр по алфавиту, разложенный по карточкам с буквой на вкладке. */
export function CatalogSheet({ games: all, matches, favs, mine, suggestion, onDismiss, onGroup, onPick, onResetFilters, onClose }: Props) {
  const [mode, setMode] = useState<Mode>()
  const [open, setOpen] = useState<Set<string>>(() => new Set())
  // При сборке видно всё: и фильтры не мешают, и дополнения лежат под своей игрой.
  const groups = useMemo(() => itemsByLetter(catalogItems(all, mode ? undefined : matches)), [all, matches, mode])
  const shownCount = useMemo(() => groups.reduce((n, [, items]) => n + items.reduce((k, it) => k + (it.kind === 'series' ? it.entries.length : 1), 0), 0), [groups])
  const byId = useMemo(() => new Map(all.map((g) => [g.id, g])), [all])
  const scroll = useRef<HTMLDivElement>(null)
  const root = useRef<HTMLDivElement>(null)
  const shape = useDrawerShape(root)
  const content = useMemo(() => [groups, open, mode], [groups, open, mode])
  useCardSway(scroll, useCardDepth(scroll, shape, content))
  useEffect(() => {
    // Стопки оседают в ящик один раз, при открытии.
    const t = window.setTimeout(() => scroll.current?.classList.remove('fresh'), 900)
    return () => window.clearTimeout(t)
  }, [])
  useLayoutEffect(() => {
    fitTitles(scroll.current)
    let alive = true
    if (document.fonts?.status !== 'loaded') void document.fonts?.ready.then(() => alive && fitTitles(scroll.current))
    return () => { alive = false }
  }, [groups, open, mode])

  const jump = (l: string) => {
    const el = scroll.current?.querySelector<HTMLElement>(`[data-letter="${l}"]`)
    const box = scroll.current
    if (el && box) box.scrollTo({ top: box.scrollTop + el.getBoundingClientRect().top - box.getBoundingClientRect().top - (TAB_ROOM + 5), behavior: 'smooth' })
  }
  const sel = new Set(mode?.sel ?? [])
  const toggle = (id: string) => {
    if (!mode || mode.step === 'name' || !mine.has(id)) return
    if (mode.step === 'base') {
      if (!sel.has(id)) return
      onGroup({ kind: 'dlc', ids: mode.sel, base: id })
      setMode(undefined)
      return
    }
    setMode({ step: 'pick', sel: sel.has(id) ? mode.sel.filter((x) => x !== id) : [...mode.sel, id] })
  }
  const startName = (ids: string[], name?: string) => {
    const picked = ids.map((id) => byId.get(id)).filter((g): g is Game => !!g)
    setMode({ step: 'name', sel: ids, name: name ?? picked.find((g) => g.series)?.series ?? commonTitle(picked.map((g) => g.title)) ?? '' })
  }

  /** Одна карточка игры. sub — внутри стопки (серия или дополнение под своей игрой). */
  const card = (g: Game, first: string | undefined, at: number, sub: boolean, dlc = 0) => (
    <button
      type="button"
      key={g.id}
      className={['kc', sub && 'ksub', mode && sel.has(g.id) && 'on', mode && !mine.has(g.id) && 'off'].filter(Boolean).join(' ')}
      data-letter={first}
      onClick={() => (mode ? toggle(g.id) : onPick(g))}
    >
      <Paper id={g.id} letter={first} at={at} />
      <b>
        <span className="kt-t">
          {mode && mine.has(g.id) && <i className="kchk" aria-hidden="true">{sel.has(g.id) ? '✓' : ''}</i>}
          {favs.has(g.id) && <i className="hrt" aria-label="любимая">♥</i>}
          {g.title}
          {!mode && dlc > 0 && <em className="kplus" aria-label={`дополнений: ${dlc}`}> +{dlc}</em>}
        </span>
      </b>
      <span className="km">
        <Val v={rangeText(g.minPlayers, g.maxPlayers)} unit=" игр." />
        <Val v={rangeText(g.minMinutes, g.maxMinutes)} unit=" мин" />
      </span>
    </button>
  )
  const entry = (e: Entry, first: string | undefined, at: number, sub: boolean) => [
    card(e.game, first, at, sub, e.dlc.length),
    ...(mode ? e.dlc.map((d) => card(d, undefined, at, true)) : []),
  ]

  return (
    <div className="sheet kt" role="dialog" aria-label="Картотека" ref={root}>
      <Walls shape={shape} />
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <div className="kin" style={{ left: shape.cardsLeft, width: shape.cards, height: shape.lip + BEHIND, '--in': `${shape.shift}px` } as CSSProperties}>
      <div className="kt-sub">
        {!mode && (matches ? (
          <>
            Подходит {shownCount} из {all.length} ·{' '}
            <button type="button" className="lnk" onClick={onResetFilters}>показать все</button>
          </>
        ) : (
          <>
            {games(all.length)} по алфавиту
            {mine.size > 1 && <> · <button type="button" className="lnk" onClick={() => setMode({ step: 'pick', sel: [] })}>сгруппировать</button></>}
          </>
        ))}
        {mode?.step === 'pick' && (mode.sel.length ? `Отмечено: ${games(mode.sel.length)}` : 'Отметь игры, которые собрать вместе')}
        {mode?.step === 'base' && 'Какая из отмеченных — основная игра?'}
        {mode?.step === 'name' && 'Как назвать серию?'}
      </div>
      {mode?.step === 'pick' && (
        <div className="knote kt-act">
          <button type="button" className="lnk" disabled={mode.sel.length < 2} onClick={() => startName(mode.sel)}>серия</button>
          <button type="button" className="lnk" disabled={mode.sel.length < 2} onClick={() => setMode({ step: 'base', sel: mode.sel })}>дополнения</button>
          <button type="button" className="lnk" disabled={!mode.sel.some((id) => byId.get(id)?.series || byId.get(id)?.expansionOf || all.some((g) => g.expansionOf === id))} onClick={() => {
            onGroup({ kind: 'ungroup', ids: mode.sel })
            setMode(undefined)
          }}>разгруппировать</button>
          <button type="button" className="lnk" onClick={() => setMode(undefined)}>готово</button>
        </div>
      )}
      {mode?.step === 'base' && (
        <div className="knote kt-act"><button type="button" className="lnk" onClick={() => setMode({ step: 'pick', sel: mode.sel })}>назад</button></div>
      )}
      {mode?.step === 'name' && (
        <form className="knote kt-act kt-name" onSubmit={(e) => {
          e.preventDefault()
          if (!mode.name.trim()) return
          onGroup({ kind: 'series', ids: mode.sel, name: mode.name })
          setMode(undefined)
        }}>
          <input value={mode.name} maxLength={60} autoFocus aria-label="Название серии" onChange={(e) => setMode({ ...mode, name: e.target.value })} />
          <button type="submit" className="lnk" disabled={!mode.name.trim()}>собрать</button>
          <button type="button" className="lnk" onClick={() => setMode(undefined)}>отмена</button>
        </form>
      )}
      {!mode && suggestion && (
        <div className="knote kt-hint">
          <p>{hintText(suggestion)}</p>
          <div>
            <button type="button" className="lnk" onClick={() => {
              if (suggestion.kind === 'dlc') onGroup({ kind: 'dlc', ids: suggestion.dlc.map((g) => g.id), base: suggestion.base.id })
              else startName(suggestion.games.map((g) => g.id), suggestion.name)
            }}>{suggestion.kind === 'dlc' ? 'убрать в коробку' : 'собрать'}</button>
            <button type="button" className="lnk" onClick={() => onDismiss(suggestion)}>не надо</button>
          </div>
        </div>
      )}
      <div className="kt-body">
        <div className="scroll fresh" ref={scroll}>
          {groups.length === 0 && (
            // Пустой ящик: одна чистая карточка с вкладкой — чтобы картотека и без игр выглядела ящиком, а не листом.
            <section className="kgroup kt-empty">
              <div className="kc">
                <Paper id="" letter="А" />
                <b>{all.length ? 'Под фильтры ничего не подходит' : 'Пока пусто'}</b>
              </div>
              <p>{all.length ? 'Сбрось фильтры, и карточки вернутся.' : 'Добавь игры — карточки встанут сюда по алфавиту.'}</p>
            </section>
          )}
          {/* Ящик картотеки: у каждой буквы своя стопка; первая карточка стопки сама с латунной вкладкой-буквой. */}
          {groups.map(([l, items], at) => (
            <section className="kgroup" key={l} style={{ '--i': Math.min(at, 6) } as CSSProperties}>
              {items.flatMap((it, i) => {
                const first = i === 0 ? l : undefined
                if (it.kind === 'game') return entry(it.entry, first, at, false)
                const expanded = !!mode || open.has(it.key)
                return [
                  <button
                    type="button"
                    key={`s:${it.key}`}
                    className={['kc', 'kser', expanded && 'open'].filter(Boolean).join(' ')}
                    data-letter={first}
                    aria-expanded={expanded}
                    onClick={() => !mode && setOpen((o) => {
                      const n = new Set(o)
                      if (n.has(it.key)) n.delete(it.key)
                      else n.add(it.key)
                      return n
                    })}
                  >
                    <Paper id={it.key} letter={first} at={at} />
                    <b><span className="kt-t">{it.title}</span></b>
                    <span className="km"><i>{games(it.entries.length)}</i><i className="kfold">{expanded ? 'свернуть' : 'открыть'}</i></span>
                  </button>,
                  ...(expanded ? it.entries.flatMap((e) => entry(e, undefined, at, true)) : []),
                ]
              })}
            </section>
          ))}
        </div>
      </div>
      </div>
      {groups.length > 6 && <Letters letters={groups.map(([l]) => l)} shape={shape} onPick={jump} />}
      <div className="kfront" style={{ height: shape.front }}><h2 style={{ fontSize: Math.min(27, shape.front * 0.166) }}>Картотека</h2></div>
    </div>
  )
}

/** Алфавит на боковой стенке: наклонён вместе с ней. */
function Letters({ letters, shape, onPick }: { letters: string[]; shape: DrawerShape; onPick: (l: string) => void }) {
  const top = 48 * shape.u
  const room = shape.lip - top - 8
  const line = Math.min(21.4, room / (letters.length + 0.3))
  return (
    <nav className="kt-az" aria-label="Буквы" style={{ left: shape.wallLeft, width: shape.wall, top: top + (room - line * letters.length) / 2 }}>
      {letters.map((l, i) => {
        const y = top + (room - line * letters.length) / 2 + line * i
        return (
          <button type="button" key={l} className={l === LATIN ? 'lat' : undefined} onClick={() => onPick(l)}
            style={{ height: line, fontSize: l === LATIN ? 11 : Math.min(16, line * 0.8), transform: `translateX(${(-shape.shift * (1 - y / shape.lip)).toFixed(1)}px)` }}>{l}</button>
        )
      })}
    </nav>
  )
}
