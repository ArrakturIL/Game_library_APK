import { useEffect, useState } from 'react'
import { useLiveQuery } from 'dexie-react-hooks'
import { db } from './data/db'
import { ensureLibrary, listGames } from './data/library'
import type { Library } from './data/types'
import { plural } from './plural'
import { useStageScale } from './useStageScale'

export default function App() {
  const scale = useStageScale()
  const [library, setLibrary] = useState<Library>()

  useEffect(() => {
    ensureLibrary(db).then(setLibrary).catch(console.error)
  }, [])

  const games = useLiveQuery(() => (library ? listGames(db, library.id) : []), [library])
  const count = games?.length ?? 0

  return (
    <div id="stage" style={{ transform: `translate(-50%, -50%) scale(${scale})` }}>
      <header>
        <div id="plaque">Библиотека</div>
        <div id="medal" aria-label={`Игр в библиотеке: ${count}`}>{count}</div>
        <div id="medalcap">{plural(count, ['игра', 'игры', 'игр'])}</div>
      </header>

      <section id="cab" aria-label="Шкаф с играми">
        {games && count === 0 && (
          <div id="empty">
            <p>Полки пока пусты.</p>
            <p>Нажми «Добавить», чтобы поставить первую игру.</p>
          </div>
        )}
      </section>

      <section id="table" aria-label="Стол с фильтрами" />

      <nav id="bar">
        <button className="rb" type="button" disabled>
          <span className="dr" />
          <em>Картотека</em>
        </button>
        <button className="rb" type="button" disabled>
          <span className="i">＋</span>
          <em>Добавить</em>
        </button>
        <button id="find" type="button" disabled>Найти</button>
        <button className="rb" type="button" disabled>
          <span className="i">☰</span>
          <em>Профиль</em>
        </button>
      </nav>
    </div>
  )
}
