import { useLayoutEffect, useRef, useState } from 'react'
import { fitFont } from './fit'
import type { Game } from '../data/types'
import { rangeText } from '../data/format'
import { complexityLabel, complexityLevel } from '../data/types'
import meeple from '../assets/scene/meeple.webp'
import hourglass from '../assets/scene/hourglass.webp'
import weight from '../assets/scene/weight.webp'
import tile from '../assets/scene/tile.webp'
import cards from '../assets/scene/cards.webp'
import die from '../assets/scene/die.webp'
import quill from '../assets/scene/quill.webp'

const range = (a?: number, b?: number) => rangeText(a, b) || '—'

interface Props {
  game: Game
  open: boolean
  onBack: () => void
  /** Нет у чужих игр (из общей библиотеки): их только смотрим */
  onTogglePlayed?: () => void
  onEdit?: () => void
  onAgain: () => void
  /** «чья» копия и у кого ещё есть такая же (только в общей библиотеке) */
  owner?: string
  fav?: boolean
  onToggleFav?: () => void
  /** «Играем»: игру — на игровой стол, в блокнот счёта */
  onPlay?: () => void
  /** дополнения этой игры (своих коробок у них нет) */
  dlc?: Game[]
  /** если это дополнение — его основная игра */
  base?: Game
  /** переложить на стол другую игру: дополнение или основную */
  onSwitch?: (g: Game) => void
}

/** Время на медали: до двух часов в минутах, дольше — в часах («2–4»), чтобы число влезало в медаль. */
function timeStat(a?: number, b?: number): [string, string] {
  const hrs = (b ?? a ?? 0) >= 120 && [a, b].every((x) => x === undefined || x % 30 === 0)
  if (!hrs) return [range(a, b), 'минут']
  const h = (x?: number) => (x === undefined ? undefined : x / 60)
  const txt = rangeText(h(a), h(b)).replace(/\./g, ',')
  return [txt, 'часа']
}

/** Кегль числа на медали: чем длиннее, тем мельче, но внутри круга. */
function medalFont(v: string): number {
  const n = v.length
  return n <= 3 ? 16 : n === 4 ? 14 : n === 5 ? 12.5 : 11
}

export function GameOnTable({ game, open, onBack, onTogglePlayed, onEdit, onAgain, owner, fav, onToggleFav, onPlay, dlc, base, onSwitch }: Props) {
  const [noteOpen, setNoteOpen] = useState(false)
  // Название целиком: на табличке шрифт ужимается под рамку, а не обрезается многоточием.
  const plate = useRef<HTMLSpanElement>(null)
  const sel = useRef<HTMLDivElement>(null)
  useLayoutEffect(() => {
    const run = () => {
      fitFont(plate.current, 14, plate.current, undefined, { height: false })
      // число на медали — внутри золотого круга (≈31px из 46); длинные — чуть сжаты по ширине, чтобы не мельчить, а не по краю
      sel.current?.querySelectorAll<HTMLElement>('#stats .m b').forEach((b) =>
        fitFont(b, 8, b, medalFont(b.textContent ?? ''), { maxW: b.classList.contains('narrow') ? 34 : 31, height: false }))
    }
    run()
    let alive = true
    void document.fonts?.ready.then(() => alive && run())
    return () => { alive = false }
  }, [game])
  const lvl = complexityLevel(game.complexity)
  const time = timeStat(game.minMinutes, game.maxMinutes)
  // [картинка, значение на медали, подпись, слева?, верх]
  const stats: [string, string, string, boolean, number][] = [
    [meeple, range(game.minPlayers, game.maxPlayers), 'игроков', true, 365],
    [hourglass, time[0], time[1], true, 460],
    [weight, game.complexity ? game.complexity.toFixed(1).replace('.', ',') : '—', lvl ? `${complexityLabel[lvl].toLowerCase()}\nсложность` : 'сложность', false, 365],
    [tile, game.minAge ? `${game.minAge}+` : '—', 'возраст', false, 460],
  ]
  return (
    <div
      id="sel"
      ref={sel}
      onClick={(e) => {
        if (open && !(e.target as HTMLElement).closest('button')) onBack()
      }}
    >
      <div id="ttl" data-h3d="Nameplate">
        <span ref={plate} data-z=".3">{game.title}</span>
        {(game.year || owner) && <small data-z=".3">{[game.year && `${game.year} г.`, owner].filter(Boolean).join(' · ')}</small>}
      </div>
      {onEdit && <button type="button" id="edit" data-h3d="RoundButton_1" aria-label="Править игру" onClick={onEdit}>
        <svg data-z=".3" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#F6D58E" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M4 20h4L19 9l-4-4L4 16z" /><path d="M13.5 6.5l4 4" /></svg>
      </button>}
      {onToggleFav && (
        <button type="button" id="favb" data-h3d="RoundButton_0" aria-pressed={!!fav} aria-label={fav ? 'Убрать из любимых' : 'В любимые'} onClick={onToggleFav}>
          <svg data-z=".3" width="22" height="22" viewBox="0 0 24 24" fill={fav ? '#D8402C' : 'none'} stroke={fav ? '#FFD9A0' : '#F6D58E'} strokeWidth="2" strokeLinejoin="round" aria-hidden="true"><path d="M12 20s-7.5-4.6-7.5-10A4.3 4.3 0 0112 7.6 4.3 4.3 0 0119.5 10c0 5.4-7.5 10-7.5 10z" /></svg>
        </button>
      )}
      {/* Записка лежит на месте пера, поэтому с ней пера нет (как в APK) */}
      {onPlay && !game.note && (
        <button type="button" id="playb" aria-label="Играем: блокнот счёта" onClick={onPlay}>
          <img src={quill} alt="" data-h3d="Quill" />
          <em data-z=".3">играем</em>
        </button>
      )}
      <div id="stats">
        {stats.map(([img, v, lb, left, y], i) => (
          <div
            key={i}
            className={left ? 'st l' : 'st r'}
            style={{ top: y }}
          >
            <img src={img} alt="" />
            <span className="mc">
              <span className="m"><b data-z=".48" data-on={`Stat_${i}`} className={v.length >= 5 ? 'narrow' : undefined} style={{ fontSize: medalFont(v) }}>{v}</b></span>
              <span className="lb" data-z=".48" data-on={`Stat_${i}`}>{lb}</span>
            </span>
          </div>
        ))}
        {game.categories.length > 0 && (
          <div className="st cats" data-h3d="Slab_0">
            <img src={cards} alt="" data-h3d="Cards" />
            <span data-z=".56">{game.categories.join(' · ')}</span>
          </div>
        )}
        {(base || !!dlc?.length) && (
          <div className="st dlcs" data-h3d="Slab_1">
            {base ? (
              <>
                <span data-z=".56">дополнение к</span>
                <button type="button" data-z=".56" onClick={() => onSwitch?.(base)}>{base.title}</button>
              </>
            ) : (
              <>
                <span data-z=".56">{dlc!.length > 1 ? 'дополнения:' : 'дополнение:'}</span>
                {dlc!.map((d) => <button type="button" key={d.id} data-z=".56" onClick={() => onSwitch?.(d)}>{d.title}</button>)}
              </>
            )}
          </div>
        )}
      </div>
      {game.note && (
        <button type="button" id="note" data-h3d="Note" aria-label="Открыть заметку" onClick={() => setNoteOpen(true)}>
          <i className="pin" data-h3d="Pin" />
          <span data-z=".3">{game.note}</span>
          <em data-z=".3">читать</em>
        </button>
      )}
      {game.note && noteOpen && (
        <div
          id="notebig"
          role="dialog"
          aria-label="Заметка"
          onClick={(e) => {
            e.stopPropagation()
            setNoteOpen(false)
          }}
        >
          <div className="paper" onClick={(e) => e.stopPropagation()}>
            <h3>Заметка</h3>
            <div className="txt">{game.note}</div>
            <button type="button" className="btn ghost" onClick={() => setNoteOpen(false)}>Закрыть</button>
          </div>
        </div>
      )}
      <div id="sbar">
        <button type="button" className="rb" onClick={onBack}>
          <span className="i" data-h3d="RoundButton_3">
            <svg data-z=".39" data-on="RoundButton_3" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="#F6D58E" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M9 14L4 9l5-5" /><path d="M4 9h10a6 6 0 010 12h-3" /></svg>
          </span>
          <em data-z=".39" data-on="RoundButton_3">На полку</em>
        </button>
        {onTogglePlayed && <button type="button" id="pl2" data-h3d="FindButton" aria-pressed={!!game.played} onClick={onTogglePlayed}>
          <i data-z=".4" data-on="FindButton">{game.played ? '✓' : ''}</i>
          <span data-z=".4" data-on="FindButton">Уже играли</span>
        </button>}
        <button type="button" className="rb" onClick={onAgain}>
          <span className="i" data-h3d="RoundButton_4"><img src={die} alt="" data-h3d="Die" style={{ width: 30, height: 30 }} /></span>
          <em data-z=".39" data-on="RoundButton_4">Ещё раз</em>
        </button>
      </div>
    </div>
  )
}
