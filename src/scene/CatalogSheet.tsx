import { useMemo, useRef } from 'react'
import type { Game } from '../data/types'
import { plural } from '../plural'
import { byLetter } from '../data/catalog'

interface Props {
  /** все игры по алфавиту */
  games: Game[]
  /** подходящие под поиск/фильтры; undefined = фильтров нет */
  matches?: Set<string>
  favs: Set<string>
  onPick: (g: Game) => void
  onResetFilters: () => void
  onClose: () => void
}

const range = (a?: number, b?: number) => (a && b ? (a === b ? `${a}` : `${a}–${b}`) : a ? `${a}+` : b ? `до ${b}` : '')

/** Картотека: быстрый список игр по алфавиту, разложенный по карточкам с буквой на вкладке. */
export function CatalogSheet({ games, matches, favs, onPick, onResetFilters, onClose }: Props) {
  const shown = useMemo(() => (matches ? games.filter((g) => matches.has(g.id)) : games), [games, matches])
  const groups = useMemo(() => byLetter(shown), [shown])
  const scroll = useRef<HTMLDivElement>(null)

  const jump = (l: string) => {
    const el = scroll.current?.querySelector<HTMLElement>(`[data-letter="${l}"]`)
    if (el && scroll.current) scroll.current.scrollTo({ top: el.offsetTop - 4, behavior: 'smooth' })
  }

  return (
    <div className="sheet kt" role="dialog" aria-label="Картотека">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>Картотека</h2>
      <div className="kt-sub">
        {matches ? (
          <>
            Подходит {shown.length} из {games.length} ·{' '}
            <button type="button" className="lnk" onClick={onResetFilters}>показать все</button>
          </>
        ) : (
          <>{games.length} {plural(games.length, ['игра', 'игры', 'игр'])} по алфавиту</>
        )}
      </div>
      <div className="kt-body">
        <div className="scroll" ref={scroll}>
          {groups.length === 0 && <p className="kt-empty">{games.length ? 'Под фильтры ничего не подходит.' : 'Картотека пуста. Добавь игры — карточки появятся здесь.'}</p>}
          {groups.map(([l, list]) => (
            <section className="kcard" key={l} data-letter={l}>
              <div className="tab">{l}</div>
              {list.map((g) => {
                const meta = [range(g.minPlayers, g.maxPlayers) && `${range(g.minPlayers, g.maxPlayers)} игр.`, range(g.minMinutes, g.maxMinutes) && `${range(g.minMinutes, g.maxMinutes)} мин`]
                  .filter(Boolean)
                  .join(' · ')
                return (
                  <button type="button" key={g.id} className="krow" onClick={() => onPick(g)}>
                    <b>
                      {favs.has(g.id) && <i className="hrt" aria-label="любимая">♥</i>}
                      {g.title}
                    </b>
                    <span>{meta}</span>
                  </button>
                )
              })}
            </section>
          ))}
        </div>
        {groups.length > 6 && (
          <nav className="kt-az" aria-label="Буквы">
            {groups.map(([l]) => (
              <button type="button" key={l} onClick={() => jump(l)}>{l}</button>
            ))}
          </nav>
        )}
      </div>
    </div>
  )
}
