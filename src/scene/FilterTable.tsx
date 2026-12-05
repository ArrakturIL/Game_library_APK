import type { Filters } from '../data/filters'
import { complexityLabel, type ComplexityLevel } from '../data/types'
import meeple from '../assets/scene/meeple.webp'
import hourglass from '../assets/scene/hourglass.webp'
import weight from '../assets/scene/weight.webp'
import tile from '../assets/scene/tile.webp'
import cards from '../assets/scene/cards.webp'
import die from '../assets/scene/die.webp'

interface Props {
  filters: Filters
  categories: string[]
  onChange: (f: Filters) => void
  onRoll: () => void
  rolling: boolean
}

/** Следующее значение по кругу; undefined = «любое». */
function next<T>(values: T[], cur: T | undefined): T | undefined {
  const i = cur === undefined ? -1 : values.indexOf(cur)
  return i + 1 < values.length ? values[i + 1] : undefined
}

const LEVELS: ComplexityLevel[] = ['easy', 'medium', 'hard']

export function FilterTable({ filters: f, categories, onChange, onRoll, rolling }: Props) {
  const items: { key: keyof Filters; img: string; cap: string; value: string | undefined; label: string; step: () => Filters }[] = [
    {
      key: 'players', img: meeple, cap: 'игроки', label: 'Сколько игроков',
      value: f.players === undefined ? undefined : String(f.players),
      step: () => ({ ...f, players: next([1, 2, 3, 4, 5, 6], f.players) }),
    },
    {
      key: 'minutes', img: hourglass, cap: 'время', label: 'Сколько есть времени',
      value: f.minutes === undefined ? undefined : `≤${f.minutes}`,
      step: () => ({ ...f, minutes: next([30, 60, 90, 120], f.minutes) }),
    },
    {
      key: 'complexity', img: weight, cap: 'сложность', label: 'Сложность',
      value: f.complexity && complexityLabel[f.complexity].slice(0, 4).toLowerCase(),
      step: () => ({ ...f, complexity: next(LEVELS, f.complexity) }),
    },
    {
      key: 'age', img: tile, cap: 'возраст', label: 'Возраст самого младшего',
      value: f.age === undefined ? undefined : `${f.age}+`,
      step: () => ({ ...f, age: next([6, 8, 10, 12, 14], f.age) }),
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

  return (
    <div id="felt">
      {items.map((it) => (
        <button
          key={it.key}
          type="button"
          className={`f${it.value !== undefined ? ' on' : ''}`}
          aria-label={`${it.label}: ${it.value ?? 'любое'}`}
          onClick={() => onChange(it.step())}
        >
          {it.img ? <img src={it.img} alt="" /> : <span className="tok">✓</span>}
          <span className={`v${it.value === undefined ? ' any' : ''}`}>{it.value}</span>
          <span className="c">{it.cap}</span>
        </button>
      ))}
      <button type="button" className={`f die${rolling ? ' roll' : ''}`} aria-label="Случайная игра" onClick={onRoll}>
        <img src={die} alt="" />
        <span className="c">случайно</span>
      </button>
    </div>
  )
}
