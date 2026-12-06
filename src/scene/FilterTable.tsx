import { AGE_STEPS, MANY_PLAYERS, MINUTE_STEPS, PLAYER_STEPS, type Filters } from '../data/filters'
import { complexityLabel, type ComplexityLevel } from '../data/types'
import meeple from '../assets/scene/meeple.webp'
import hourglass from '../assets/scene/hourglass.webp'
import weight from '../assets/scene/weight.webp'
import tile from '../assets/scene/tile.webp'
import cards from '../assets/scene/cards.webp'
import die from '../assets/scene/die.webp'
import { useState } from 'react'
import type { Game } from '../data/types'

interface Props {
  filters: Filters
  categories: string[]
  /** хозяева копий в общей библиотеке; фильтр «чьи» появляется, когда их больше одного */
  owners: { id: string; name: string }[]
  meId?: string
  onChange: (f: Filters) => void
  onRoll: () => void
  rolling: boolean
  games?: Game[]
}

/** Следующее значение по кругу; undefined = «любое». */
function next<T>(values: T[], cur: T | undefined): T | undefined {
  const i = cur === undefined ? -1 : values.indexOf(cur)
  return i + 1 < values.length ? values[i + 1] : undefined
}

const LEVELS: ComplexityLevel[] = ['easy', 'medium', 'hard']

type Opt = { label: string; on: boolean; pick: () => void; n?: number }

export function FilterTable({ filters: f, categories, owners, meId, onChange, onRoll, rolling, games = [] }: Props) {
  // ПРОТОТИП: вариант выбора (a — поднос у предмета, b — ящик со всеми фильтрами)
  const fv = localStorage.getItem('nastolki:fv') ?? ''
  const [open, setOpen] = useState<string | null>(null)
  const [cats, setCats] = useState<string[]>(f.category ? [f.category] : [])
  const setCatList = (l: string[]) => { setCats(l); onChange({ ...f, category: l[0] }) }
  const opts = (key: string): Opt[] => {
    const one = <K extends keyof Filters>(k: K, vals: Filters[K][], lab: (v: Filters[K]) => string): Opt[] =>
      vals.map((v) => ({ label: lab(v), on: f[k] === v, pick: () => onChange({ ...f, [k]: f[k] === v ? undefined : v }) }))
    if (key === 'players') return one('players', PLAYER_STEPS, (v) => (v! >= MANY_PLAYERS ? `${MANY_PLAYERS}+` : String(v)))
    if (key === 'minutes') return one('minutes', MINUTE_STEPS, (v) => `до ${v} мин`)
    if (key === 'complexity') return one('complexity', LEVELS, (v) => ({ easy: 'лёгкие', medium: 'средние', hard: 'сложные' })[v!])
    if (key === 'age') return one('age', AGE_STEPS, (v) => `${v}+`)
    if (key === 'played') return one('played', [true, false], (v) => (v ? 'играли' : 'не играли'))
    if (key === 'category') return categories.map((c) => ({ label: c, n: games.filter((g) => g.categories.includes(c)).length, on: cats.includes(c), pick: () => setCatList(cats.includes(c) ? cats.filter((x) => x !== c) : [...cats, c]) }))
    return []
  }
  const full = (key: string): string | undefined => {
    if (key === 'players' && f.players !== undefined) return f.players >= MANY_PLAYERS ? `${MANY_PLAYERS}+ игроков` : `${f.players} ${f.players === 1 ? 'игрок' : 'игрока'}`
    if (key === 'minutes' && f.minutes !== undefined) return `до ${f.minutes} мин`
    if (key === 'complexity' && f.complexity) return ({ easy: 'лёгкие', medium: 'средние', hard: 'сложные' })[f.complexity]
    if (key === 'age' && f.age !== undefined) return `с ${f.age} лет`
    if (key === 'category' && cats.length) return cats.length > 1 ? `${cats.length} ${cats.length < 5 ? 'категории' : 'категорий'}` : cats[0]
    if (key === 'played' && f.played !== undefined) return f.played ? 'играли' : 'не играли'
    return undefined
  }
  const TITLES: Record<string, string> = { players: 'Сколько игроков', minutes: 'Сколько есть времени', complexity: 'Сложность', age: 'Младшему игроку', category: 'Категории', played: 'Играли?' }

  const ownerName = (id: string) => (id === meId ? 'мои' : owners.find((o) => o.id === id)?.name ?? '?')
  const items: { key: keyof Filters; img: string; cap: string; value: string | undefined; label: string; step: () => Filters }[] = [
    {
      key: 'players', img: meeple, cap: 'игроки', label: 'Сколько игроков',
      value: f.players === undefined ? undefined : f.players >= MANY_PLAYERS ? `${MANY_PLAYERS}+` : String(f.players),
      step: () => ({ ...f, players: next(PLAYER_STEPS, f.players) }),
    },
    {
      key: 'minutes', img: hourglass, cap: 'время', label: 'Сколько есть времени',
      value: f.minutes === undefined ? undefined : `≤${f.minutes}`,
      step: () => ({ ...f, minutes: next(MINUTE_STEPS, f.minutes) }),
    },
    {
      key: 'complexity', img: weight, cap: 'сложность', label: 'Сложность',
      value: f.complexity && complexityLabel[f.complexity].slice(0, 4).toLowerCase(),
      step: () => ({ ...f, complexity: next(LEVELS, f.complexity) }),
    },
    {
      key: 'age', img: tile, cap: 'возраст', label: 'Возраст самого младшего',
      value: f.age === undefined ? undefined : `${f.age}+`,
      step: () => ({ ...f, age: next(AGE_STEPS, f.age) }),
    },
    {
      key: 'category', img: cards, cap: f.category ?? 'категория', label: 'Категория',
      value: f.category?.slice(0, 4).toLowerCase(),
      step: () => ({ ...f, category: next(categories, f.category) }),
    },
    {
      key: 'played', img: '', cap: 'играли', label: 'Играли или нет',
      value: f.played === undefined ? undefined : f.played ? 'да' : 'нет',
      step: () => ({ ...f, played: next([false, true], f.played) }),
    },
  ]
  if (owners.length > 1) {
    const ids = [...owners].sort((a, b) => (a.id === meId ? -1 : b.id === meId ? 1 : a.name.localeCompare(b.name, 'ru'))).map((o) => o.id)
    items.push({
      key: 'owner', img: '', cap: f.owner ? ownerName(f.owner) : 'чьи', label: 'Чьи игры',
      value: f.owner && ownerName(f.owner).slice(0, 4).toLowerCase(),
      step: () => ({ ...f, owner: next(ids, f.owner) }),
    })
  }

  return (
    <>
    <div id="felt" className={[items.length > 6 ? 'many' : '', fv && items.some((i) => full(i.key)) ? 'dimrest' : ''].join(' ').trim() || undefined}>
      {items.map((it) => (
        <button
          key={it.key}
          type="button"
          className={`f${it.value !== undefined ? ' on' : ''}${fv && full(it.key) ? ' lit' : ''}`}
          aria-label={`${it.label}: ${it.value ?? 'любое'}`}
          onClick={() => (fv ? setOpen(fv === 'b' ? 'all' : it.key) : onChange(it.step()))}
        >
          {it.img ? <img src={it.img} alt="" /> : <span className="tok">{it.key === 'owner' ? '☺' : '✓'}</span>}
          <span className={`v${it.value === undefined ? ' any' : ''}`}>{it.value}</span>
          {fv && full(it.key) ? <span className="c lv">{full(it.key)}</span> : <span className="c">{fv ? ({ players: 'игроки', minutes: 'время', complexity: 'сложность', age: 'возраст', category: 'категории', played: 'играли' } as Record<string, string>)[it.key] ?? it.cap : it.cap}</span>}
        </button>
      ))}
      <button type="button" className={`f die${rolling ? ' roll' : ''}`} aria-label="Случайная игра" onClick={onRoll}>
        <img src={die} alt="" />
        <span className="c">случайно</span>
      </button>
    </div>
    {fv === 'a' && open && open !== 'all' && (
      <div id="ftray" className={open === 'category' ? 'cat' : undefined} onClick={(e) => e.stopPropagation()}>
        <h4>{TITLES[open]}</h4>
        <div className="opts">
          {opts(open).map((o) => (
            <button key={o.label} type="button" className={o.on ? 'on' : undefined} onClick={() => { o.pick(); if (open !== 'category') setOpen(null) }}>
              {open === 'category' && <i>{o.on ? '✓' : ''}</i>}<b>{o.label}</b>{o.n !== undefined && <small>{o.n}</small>}
            </button>
          ))}
        </div>
        <div className="fbtns">
          <button type="button" className="fany" onClick={() => { if (open === 'category') setCatList([]); else onChange({ ...f, [open]: undefined }); setOpen(null) }}>любые</button>
          <button type="button" className="fok" onClick={() => setOpen(null)}>готово</button>
        </div>
      </div>
    )}
    {fv === 'b' && open === 'all' && (
      <div id="fdrawer" onClick={(e) => e.stopPropagation()}>
        <div className="handle" />
        {['players', 'minutes', 'complexity', 'age', 'played', 'category'].map((k) => (
          <section key={k} className={k}>
            <h5>{TITLES[k]}</h5>
            <div className="opts">
              {opts(k).map((o) => (
                <button key={o.label} type="button" className={o.on ? 'on' : undefined} onClick={o.pick}>
                  <b>{o.label}</b>{o.n !== undefined && <small>{o.n}</small>}
                </button>
              ))}
            </div>
          </section>
        ))}
        <div className="fbtns">
          <button type="button" className="fany" onClick={() => { setCats([]); onChange({}) }}>сбросить всё</button>
          <button type="button" className="fok" onClick={() => setOpen(null)}>показать</button>
        </div>
      </div>
    )}
    </>
  )
}
