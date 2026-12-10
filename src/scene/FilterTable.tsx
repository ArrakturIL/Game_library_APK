import { useEffect, useState } from 'react'
import { AGE_STEPS, MANY_PLAYERS, MINUTE_STEPS, PLAYER_STEPS, type Filters } from '../data/filters'
import type { ComplexityLevel, Game } from '../data/types'
import meeple from '../assets/scene/meeple.webp'
import hourglass from '../assets/scene/hourglass.webp'
import weight from '../assets/scene/weight.webp'
import ageToken from '../assets/scene/age_token.webp'
import cards from '../assets/scene/cards.webp'
import die from '../assets/scene/die.webp'

interface Props {
  filters: Filters
  categories: string[]
  /** хозяева копий в общей библиотеке; фильтр «чьи» появляется, когда их больше одного */
  owners: { id: string; name: string }[]
  meId?: string
  onChange: (f: Filters) => void
  onRoll: () => void
  rolling: boolean
  /** игры полки — для счётчиков у категорий */
  games: Game[]
}

type Key = 'players' | 'minutes' | 'complexity' | 'age' | 'categories' | 'played' | 'owner'
type Opt = { label: string; on: boolean; pick: () => void; n?: number }

const LEVELS: ComplexityLevel[] = ['easy', 'medium', 'hard']
const LEVEL_WORD: Record<ComplexityLevel, string> = { easy: 'лёгкие', medium: 'средние', hard: 'сложные' }
const TITLE: Record<Key, string> = {
  players: 'Сколько игроков', minutes: 'Сколько есть времени', complexity: 'Сложность',
  age: 'Младшему игроку', categories: 'Категории', played: 'Играли?', owner: 'Чьи игры',
}
const CAP: Record<Key, string> = {
  players: 'игроки', minutes: 'время', complexity: 'сложность', age: 'возраст', categories: 'категории', played: 'играли', owner: 'чьи',
}

const plural = (n: number, one: string, few: string, many: string) => {
  const d = n % 10, h = n % 100
  return d === 1 && h !== 11 ? one : d >= 2 && d <= 4 && (h < 12 || h > 14) ? few : many
}

/**
 * Фильтры на столе. Тап по предмету — над ним «поднос» со всеми вариантами этого фильтра
 * (категорий можно несколько: остаются игры, где есть все отмеченные). Выбранный предмет подсвечен, под ним золотая плашка со значением.
 */
export function FilterTable({ filters: f, categories, owners, meId, onChange, onRoll, rolling, games }: Props) {
  const [open, setOpen] = useState<{ key: Key; x: number } | null>(null)
  const ownerName = (id: string) => (id === meId ? 'мои' : owners.find((o) => o.id === id)?.name ?? '?')
  const cats = f.categories ?? []
  const setCats = (l: string[]) => onChange({ ...f, categories: l.length ? l : undefined })

  const one = <K extends Key & keyof Filters>(k: K, vals: Filters[K][], lab: (v: NonNullable<Filters[K]>) => string): Opt[] =>
    vals.map((v) => ({ label: lab(v as NonNullable<Filters[K]>), on: f[k] === v, pick: () => onChange({ ...f, [k]: f[k] === v ? undefined : v }) }))

  const opts = (key: Key): Opt[] => {
    switch (key) {
      case 'players': return one('players', PLAYER_STEPS, (v) => (v >= MANY_PLAYERS ? `${MANY_PLAYERS}+` : String(v)))
      case 'minutes': return one('minutes', MINUTE_STEPS, (v) => `до ${v} мин`)
      case 'complexity': return one('complexity', LEVELS, (v) => LEVEL_WORD[v])
      case 'age': return one('age', AGE_STEPS, (v) => `${v}+`)
      case 'played': return one('played', [true, false], (v) => (v ? 'играли' : 'не играли'))
      case 'owner': {
        const ids = [...owners].sort((a, b) => (a.id === meId ? -1 : b.id === meId ? 1 : a.name.localeCompare(b.name, 'ru'))).map((o) => o.id)
        return one('owner', ids, ownerName)
      }
      case 'categories':
        return categories.map((c) => ({
          label: c,
          // сколько игр останется, если отметить и эту (категории складываются по «И»)
          n: games.filter((g) => [...cats, c].every((x) => g.categories.includes(x))).length,
          on: cats.includes(c),
          pick: () => setCats(cats.includes(c) ? cats.filter((x) => x !== c) : [...cats, c]),
        }))
    }
  }

  /** Значение целиком для золотой плашки; undefined — фильтр не задан. */
  const value = (key: Key): string | undefined => {
    switch (key) {
      case 'players': return f.players === undefined ? undefined : f.players >= MANY_PLAYERS ? `${MANY_PLAYERS}+ игроков` : `${f.players} ${plural(f.players, 'игрок', 'игрока', 'игроков')}`
      case 'minutes': return f.minutes === undefined ? undefined : `до ${f.minutes} мин`
      case 'complexity': return f.complexity && LEVEL_WORD[f.complexity]
      case 'age': return f.age === undefined ? undefined : `с ${f.age} лет`
      case 'categories': return !cats.length ? undefined : cats.length === 1 ? cats[0] : `${cats.length} ${plural(cats.length, 'категория', 'категории', 'категорий')}`
      case 'played': return f.played === undefined ? undefined : f.played ? 'играли' : 'не играли'
      case 'owner': return f.owner && ownerName(f.owner)
    }
  }

  const items: { key: Key; img: string }[] = [
    { key: 'players', img: meeple },
    { key: 'minutes', img: hourglass },
    { key: 'complexity', img: weight },
    { key: 'age', img: ageToken },
    { key: 'categories', img: cards },
    { key: 'played', img: '' },
  ]
  if (owners.length > 1) items.push({ key: 'owner', img: '' })
  const anyOn = items.some((it) => value(it.key) !== undefined)
  const close = () => setOpen(null)
  // Системное «назад» закрывает поднос (как и остальные панели).
  const isOpen = !!open
  useEffect(() => {
    if (!isOpen) return
    history.pushState({ tray: 1 }, '')
    let popped = false
    const onPop = () => {
      popped = true
      setOpen(null)
    }
    window.addEventListener('popstate', onPop)
    return () => {
      window.removeEventListener('popstate', onPop)
      if (!popped && history.state?.tray) history.back()
    }
  }, [isOpen])

  return (
    <>
      <div id="felt" className={[items.length > 6 ? 'many' : '', anyOn ? 'dimrest' : ''].join(' ').trim() || undefined}>
        {items.map((it) => {
          const v = value(it.key)
          return (
            <button
              key={it.key}
              type="button"
              className={`f${v !== undefined ? ' on lit' : ''}`}
              aria-label={`${TITLE[it.key]}: ${v ?? 'любые'}`}
              aria-expanded={open?.key === it.key}
              onClick={(e) => {
                const b = e.currentTarget
                setOpen(open?.key === it.key ? null : { key: it.key, x: b.offsetLeft + b.offsetWidth / 2 + (b.offsetParent as HTMLElement | null ?? b).offsetLeft })
              }}
            >
              {it.key === 'age' ? (
                <span className="age-token" aria-hidden="true">
                  <img src={it.img} alt="" />
                  <span className="age-mark">{f.age === undefined ? '+' : `${f.age}+`}</span>
                </span>
              ) : it.img ? <img src={it.img} alt="" /> : <span className="tok">{it.key === 'owner' ? '☺' : '✓'}</span>}
              {v !== undefined && it.key !== 'age' ? <span className="c lv">{v}</span> : <span className="c">{CAP[it.key]}</span>}
            </button>
          )
        })}
        <button type="button" className={`f die${rolling ? ' roll' : ''}`} aria-label="Случайная игра" onClick={onRoll}>
          <img src={die} alt="" />
          <span className="c">случайно</span>
        </button>
      </div>
      {open && (
        <>
          <div id="ftray-veil" onClick={close} />
          <div
            id="ftray"
            role="dialog"
            aria-label={TITLE[open.key]}
            style={{ ['--ax' as string]: `${Math.max(30, Math.min(330, open.x - 14))}px` }}
          >
            <h4>{TITLE[open.key]}</h4>
            <div className="opts">
              {opts(open.key).map((o) => (
                <button
                  key={o.label}
                  type="button"
                  className={o.on ? 'on' : o.n === 0 ? 'zero' : undefined}
                  aria-pressed={o.on}
                  onClick={() => {
                    o.pick()
                    if (open.key !== 'categories') close()
                  }}
                >
                  <b>{o.label}</b>
                  {o.n !== undefined && <small>{o.n}</small>}
                </button>
              ))}
            </div>
            <div className="fbtns">
              <button
                type="button"
                className="fany"
                onClick={() => {
                  onChange({ ...f, [open.key]: undefined })
                  close()
                }}
              >
                любые
              </button>
              <button type="button" className="fok" onClick={close}>готово</button>
            </div>
          </div>
        </>
      )}
    </>
  )
}
