import { useEffect, useLayoutEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react'
import { coverColorVersion, fillCoverColors, subscribeCoverColors } from '../data/coverColor'
import { coverSrc, ensureThumbs, subscribeThumbs, thumbVersion } from '../data/coverThumb'
import { fitFont, foilInk, overflows, spineTitles } from './fit'
import { type Game, normTitle } from '../data/types'
import { boxColors, layoutCubbies, rowsOf } from './layout'
import { ROW_H } from '../useStageScale'

interface Props {
  games: Game[]
  /** сколько нижних рядов шкафа не помещается на экран (0–2) */
  cutRows?: number
  /** id подходящих игр (поиск и фильтры); undefined = всё подходит */
  matches?: Set<string>
  /** подсвечивать подходящие рамкой (при поиске) */
  highlight?: boolean
  /** доехать до этой игры и подсветить её (кубик) */
  focusId?: string
  hiddenId?: string
  /** сколько копий у игры с таким названием (общая библиотека); показываем «×2» на корешке */
  copies?: Map<string, number>
  onOpen: (game: Game, el: HTMLElement) => void
  /** боковые полки: слева «Любимые», справа «Частые» (до 4 коробок лицом к нам) */
  favs?: Game[]
  /** текст пустых полок (у общей библиотеки свой) */
  emptyText?: string[]
  freq?: Game[]
  /** давно не игранные (по журналу): на коробке лёгкая пыль */
  dusty?: Set<string>
}

/** Низ ячеек боковых колонок (пол полки) в пикселях сцены */
const SIDE_FLOORS = [121, 213, 304, 395]

function FaceBox({ game, dim, hidden, onOpen }: { game: Game; dim: boolean; hidden: boolean; onOpen: (g: Game, el: HTMLElement) => void }) {
  const [c, t] = boxColors(game)
  useSyncExternalStore(subscribeThumbs, thumbVersion)
  const src = coverSrc(game.coverUrl)
  return (
    <button
      type="button"
      data-id={game.id}
      className={`face${dim ? ' dim' : ''}${game.coverUrl ? ' cv' : ''}`}
      aria-label={game.title}
      style={{ ['--c' as string]: c, ['--t' as string]: t, backgroundImage: src ? `url("${src}")` : undefined, visibility: hidden ? 'hidden' : undefined }}
      onClick={(e) => onOpen(game, e.currentTarget)}
    >
      {!game.coverUrl && <span>{game.title}</span>}
    </button>
  )
}

function SideColumn({ side, label, games, empty, matches, hiddenId, onOpen, floors }: { side: 'l' | 'r'; label: string; floors: number[]; games: Game[]; empty: string; matches?: Set<string>; hiddenId?: string; onOpen: (g: Game, el: HTMLElement) => void }) {
  return (
    <div className={`side ${side}`} aria-label={label}>
      <div className="lbl">{label}</div>
      {floors.map((floor, i) => {
        const g = games[i]
        return (
          <div className="slot" key={i} style={{ top: floor - 60 }}>
            {g ? (
              <FaceBox game={g} dim={matches !== undefined && !matches.has(g.id)} hidden={g.id === hiddenId} onOpen={onOpen} />
            ) : i === 0 && games.length === 0 ? (
              <em className="hint">{empty}</em>
            ) : null}
          </div>
        )
      })}
    </div>
  )
}

/** Кегль надписи на корешке: самое длинное слово должно влезть в высоту корешка целиком, без переноса посреди слова. */
function spineFont(title: string): number {
  const longest = Math.max(...title.split(/\s+/).map((w) => w.length))
  return Math.max(6, Math.min(9.5, 40 / (longest * 0.64)))
}

export function Cabinet({ cutRows = 0, games, matches, highlight, focusId, hiddenId, copies, onOpen, favs = [], freq = [], emptyText, dusty }: Props) {
  const rows = useMemo(() => rowsOf(layoutCubbies(games)), [games])
  const win = useRef<HTMLDivElement>(null)
  // на «коротком» экране у боковых полок на одну ячейку меньше (как и у шкафа)
  const floors = SIDE_FLOORS.slice(0, SIDE_FLOORS.length - cutRows)
  const [rail, setRail] = useState(0)
  // Цвета корешков по обложкам: считаются в фоне, шкаф перерисовывается, когда готов очередной.
  useSyncExternalStore(subscribeCoverColors, coverColorVersion)
  useEffect(() => {
    void fillCoverColors(games.map((g) => g.coverUrl))
  }, [games])
  // Обложки на боковых полках — маленькими копиями с телефона, а не оригиналами BGG по несколько мегабайт.
  useEffect(() => {
    void ensureThumbs([...favs, ...freq].map((g) => g.coverUrl))
  }, [favs, freq])

  // Надпись на корешке целиком: начинаем с одного кегля для всех и ужимаем только то, что не влезает.
  // Не влезло и самым мелким — на корешке остаётся название без подзаголовка (короткое влезает почти всегда).
  const [short, setShort] = useState<ReadonlySet<string>>(() => new Set())
  useLayoutEffect(() => {
    const run = () => {
      const more = new Set(short)
      win.current?.querySelectorAll<HTMLElement>('.box .sp').forEach((el) => {
        const text = el.textContent ?? ''
        fitFont(el, 5.5, el, spineFont(text))
        if (!overflows(el)) return
        const id = el.parentElement?.dataset.id
        if (id && !short.has(id) && spineTitles(text).length > 1) more.add(id)
        // одно длинное слово на узкой коробке («Имаджинариум»): буквы мельче, но слово целиком
        else fitFont(el, 4.5, el, 5.5)
      })
      if (more.size > short.size) setShort(more)
    }
    run()
    let alive = true
    void document.fonts?.ready.then(() => alive && run())
    return () => { alive = false }
  }, [rows, short])

  // Поиск и фильтры: шкаф сам доезжает до первой подходящей игры, кубик — до выпавшей.
  useEffect(() => {
    if (!win.current) return
    const target = focusId ?? (matches && games.find((g) => matches.has(g.id))?.id)
    if (!target) return
    const el = win.current.querySelector<HTMLElement>(`[data-id="${target}"]`)
    const row = el?.closest<HTMLElement>('.row')
    if (row) win.current.scrollTo({ top: row.offsetTop, behavior: 'smooth' })
  }, [matches, games, focusId])

  const onScroll = () => {
    const w = win.current
    if (!w) return
    setRail(w.scrollTop / Math.max(1, w.scrollHeight - w.clientHeight))
  }

  return (
    <section id="cab" aria-label="Шкаф с играми">
      <div id="win" ref={win} onScroll={onScroll}>
        {rows.map((row, ri) => (
          <div className="row" key={ri}>
            {row.map((cubby, ci) => (
              <div className={`cub ${ci === 0 ? 'l' : 'r'}`} key={ci}>
                <div className="stand">
                  {cubby.boxes.map(({ game, w, h }) => {
                    const [c, t] = boxColors(game)
                    const dim = matches !== undefined && !matches.has(game.id)
                    const hit = game.id === focusId || (!!highlight && matches !== undefined && matches.has(game.id))
                    return (
                      <button
                        key={game.id}
                        type="button"
                        data-id={game.id}
                        aria-label={game.title}
                        className={`box${dim ? ' dim' : ''}${hit ? ' hit' : ''}${dusty?.has(game.id) ? ' dusty' : ''}`}
                        style={{ width: w, height: h, ['--c' as string]: c, ['--t' as string]: t, visibility: game.id === hiddenId ? 'hidden' : undefined }}
                        onClick={(e) => onOpen(game, e.currentTarget)}
                      >
                        <span className={foilInk(t) ? 'sp foil' : 'sp'} style={{ fontSize: spineFont(game.title) }}>{short.has(game.id) ? spineTitles(game.title).slice(-1)[0] : game.title}</span>
                        {dusty?.has(game.id) && <i className="dust" aria-hidden="true" />}
                        {(copies?.get(normTitle(game.title)) ?? 1) > 1 && <i className="dup">×{copies!.get(normTitle(game.title))}</i>}
                      </button>
                    )
                  })}
                </div>
              </div>
            ))}
          </div>
        ))}
      </div>
      <div id="shade" />
      {games.length > 0 && (
        <>
          <SideColumn floors={floors} side="l" label="Любимые" games={favs} empty="отметь ♥ на столе" matches={matches} hiddenId={hiddenId} onOpen={onOpen} />
          <SideColumn floors={floors} side="r" label="Частые" games={freq} empty="встанут сами" matches={matches} hiddenId={hiddenId} onOpen={onOpen} />
        </>
      )}
      {games.length > 0 && <div id="rail" style={{ top: 52 + rail * (268 - cutRows * ROW_H) }} />}
      {games.length === 0 && (
        <div id="empty">
          <div className="eplate">
            {(emptyText ?? ['Полки пока пусты.', 'Нажми «Добавить», чтобы поставить первую игру.']).map((t) => (
              <p key={t}>{t}</p>
            ))}
          </div>
        </div>
      )}
    </section>
  )
}
