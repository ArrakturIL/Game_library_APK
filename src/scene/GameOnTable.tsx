import boxBlank from '../assets/scene/box_blank.webp'
import { useLayoutEffect, useRef, useState, useSyncExternalStore, type CSSProperties } from 'react'
import { coverColorVersion, subscribeCoverColors } from '../data/coverColor'
import { coverSrc, ensureThumbs, subscribeThumbs, thumbVersion } from '../data/coverThumb'
import { fitFont } from './fit'
import type { Game } from '../data/types'
import { rangeText } from '../data/format'
import { complexityLabel, complexityLevel } from '../data/types'
import { boxColors } from './layout'
import meeple from '../assets/scene/meeple.webp'
import hourglass from '../assets/scene/hourglass.webp'
import weight from '../assets/scene/weight.webp'
import tile from '../assets/scene/tile.webp'
import cards from '../assets/scene/cards.webp'
import die from '../assets/scene/die.webp'
import quill from '../assets/scene/quill.webp'

const range = (a?: number, b?: number) => rangeText(a, b) || '—'

function shade(c: string, k: number) {
  const n = parseInt(c.slice(1), 16)
  const f = (x: number) => Math.max(0, Math.min(255, Math.round(x * k)))
  return `rgb(${f(n >> 16)},${f((n >> 8) & 255)},${f(n & 255)})`
}

interface Props {
  game: Game
  open: boolean
  leaving: boolean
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

/** Кегль названия в картуше коробки-заглушки: длинные названия мельче, в две строки. */
function placeholderFont(title: string): number {
  const n = title.length
  return n <= 10 ? 17 : n <= 18 ? 15 : n <= 26 ? 13 : 11.5
}

export function GameOnTable({ game, open, leaving, onBack, onTogglePlayed, onEdit, onAgain, owner, fav, onToggleFav, onPlay, dlc, base, onSwitch }: Props) {
  useSyncExternalStore(subscribeCoverColors, coverColorVersion)
  useSyncExternalStore(subscribeThumbs, thumbVersion)
  const [c, t] = boxColors(game)
  // На столе обложка — маленькой копией, если она уже есть на телефоне; иначе оригинал, как раньше (не ждём).
  const cover = coverSrc(game.coverUrl, false)
  useLayoutEffect(() => {
    void ensureThumbs([game.coverUrl], false)
  }, [game.coverUrl])
  const [noteOpen, setNoteOpen] = useState(false)
  // Название целиком: на табличке и на коробке шрифт ужимается под рамку, а не обрезается многоточием.
  const plate = useRef<HTMLSpanElement>(null)
  const boxTtl = useRef<HTMLSpanElement>(null)
  const sel = useRef<HTMLDivElement>(null)
  useLayoutEffect(() => {
    const run = () => {
      fitFont(plate.current, 14, plate.current, undefined, { height: false })
      // число на медали — внутри золотого круга (≈31px из 46); длинные — чуть сжаты по ширине, чтобы не мельчить, а не по краю
      sel.current?.querySelectorAll<HTMLElement>('#stats .m b').forEach((b) =>
        fitFont(b, 8, b, medalFont(b.textContent ?? ''), { maxW: b.classList.contains('narrow') ? 34 : 31, height: false }))
      fitFont(boxTtl.current, 9, boxTtl.current?.parentElement ?? null, placeholderFont(game.title))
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
  const top: CSSProperties = cover
    ? { backgroundImage: `url("${cover}")` }
    : { backgroundImage: `radial-gradient(circle at 35% 30%,${shade(c, 1.35)},${c} 55%,${shade(c, 0.6)})` }

  return (
    <div
      id="sel"
      ref={sel}
      onClick={(e) => {
        if (open && !(e.target as HTMLElement).closest('button')) onBack()
      }}
    >
      <div id="ttl">
        <span ref={plate}>{game.title}</span>
        {(game.year || owner) && <small>{[game.year && `${game.year} г.`, owner].filter(Boolean).join(' · ')}</small>}
      </div>
      {onEdit && <button type="button" id="edit" aria-label="Править игру" onClick={onEdit}>
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#F6D58E" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M4 20h4L19 9l-4-4L4 16z" /><path d="M13.5 6.5l4 4" /></svg>
      </button>}
      {onToggleFav && (
        <button type="button" id="favb" aria-pressed={!!fav} aria-label={fav ? 'Убрать из любимых' : 'В любимые'} onClick={onToggleFav}>
          <svg width="22" height="22" viewBox="0 0 24 24" fill={fav ? '#D8402C' : 'none'} stroke={fav ? '#FFD9A0' : '#F6D58E'} strokeWidth="2" strokeLinejoin="round" aria-hidden="true"><path d="M12 20s-7.5-4.6-7.5-10A4.3 4.3 0 0112 7.6 4.3 4.3 0 0119.5 10c0 5.4-7.5 10-7.5 10z" /></svg>
        </button>
      )}
      {onPlay && (
        <button type="button" id="playb" aria-label="Играем: блокнот счёта" onClick={onPlay}>
          <img src={quill} alt="" />
          <em>играем</em>
        </button>
      )}
      <div id="lay">
        {!game.coverUrl ? (
          <div id="pbox" className={leaving ? 'out' : 'in'}>
            <img src={boxBlank} alt="" />
            <div className="tint" style={{ background: c }} />
            <div className="ttl">
              <span ref={boxTtl} style={{ fontSize: placeholderFont(game.title) }}>{game.title}</span>
            </div>
          </div>
        ) : (
        <div id="cube" className={leaving ? 'out' : 'in'}>
          <div className="sh" />
          <div className="fr" style={{ background: c, color: t }}>{game.title}</div>
          <div className="sd" style={{ background: c }} />
          <div className="tp" style={top}>
            {/* поверх настоящей обложки ничего не пишем: название уже на табличке */}
            {!game.coverUrl && <div className="gen" style={{ color: t }}>{game.title}</div>}
          </div>
        </div>
        )}
      </div>
      <div id="stats">
        {stats.map(([img, v, lb, left, y], i) => (
          <div
            key={i}
            className={left ? 'st l' : 'st r'}
            style={{ top: y, transitionDelay: `${0.05 * i}s`, ['--fx' as string]: left ? '140px' : '-140px', ['--fy' as string]: `${415 - y}px` }}
          >
            <img src={img} alt="" />
            <span className="mc">
              <span className="m"><b className={v.length >= 5 ? 'narrow' : undefined} style={{ fontSize: medalFont(v) }}>{v}</b></span>
              <span className="lb">{lb}</span>
            </span>
          </div>
        ))}
        {game.categories.length > 0 && (
          <div className="st cats" style={{ ['--fx' as string]: '0px', ['--fy' as string]: '-100px', transitionDelay: '.25s' }}>
            <img src={cards} alt="" />
            <span>{game.categories.join(' · ')}</span>
          </div>
        )}
        {(base || !!dlc?.length) && (
          <div className="st dlcs" style={{ ['--fx' as string]: '0px', ['--fy' as string]: '-150px', transitionDelay: '.3s' }}>
            {base ? (
              <>
                <span>дополнение к</span>
                <button type="button" onClick={() => onSwitch?.(base)}>{base.title}</button>
              </>
            ) : (
              <>
                <span>{dlc!.length > 1 ? 'дополнения:' : 'дополнение:'}</span>
                {dlc!.map((d) => <button type="button" key={d.id} onClick={() => onSwitch?.(d)}>{d.title}</button>)}
              </>
            )}
          </div>
        )}
      </div>
      {game.note && (
        <button type="button" id="note" aria-label="Открыть заметку" onClick={() => setNoteOpen(true)}>
          <span>{game.note}</span>
          <em>читать</em>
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
          <span className="i">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="#F6D58E" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M9 14L4 9l5-5" /><path d="M4 9h10a6 6 0 010 12h-3" /></svg>
          </span>
          <em>На полку</em>
        </button>
        {onTogglePlayed && <button type="button" id="pl2" aria-pressed={!!game.played} onClick={onTogglePlayed}>
          <i>{game.played ? '✓' : ''}</i>
          <span>Уже играли</span>
        </button>}
        <button type="button" className="rb" onClick={onAgain}>
          <span className="i"><img src={die} alt="" style={{ width: 30 }} /></span>
          <em>Ещё раз</em>
        </button>
      </div>
    </div>
  )
}
