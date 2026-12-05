import type { Library } from '../data/types'
import { plural } from '../plural'

interface Props {
  view: string
  mineCount: number
  circles: Library[]
  signedIn: boolean
  onPick: (view: string) => void
  onProfile: () => void
  onClose: () => void
}

/** Табличка «Библиотека»: какие полки показать — свои или общей библиотеки. */
export function ViewsSheet({ view, mineCount, circles, signedIn, onPick, onProfile, onClose }: Props) {
  return (
    <div className="sheet" role="dialog" aria-label="Какие полки показать">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>Полки</h2>
      <div className="scroll">
        <div className="choices">
          <button type="button" className={'choice' + (view === 'mine' ? ' on' : '')} aria-pressed={view === 'mine'} onClick={() => onPick('mine')}>
            <b>Мои игры</b>
            <span>{mineCount} {plural(mineCount, ['игра', 'игры', 'игр'])}, только твои</span>
          </button>
          {circles.map((c) => (
            <button type="button" key={c.id} className={'choice' + (view === c.id ? ' on' : '')} aria-pressed={view === c.id} onClick={() => onPick(c.id)}>
              <b>{c.name}</b>
              <span>{c.gone ? 'код больше не действует' : c.members?.length ? c.members.map((m) => m.name).join(', ') : 'общая библиотека'}</span>
            </button>
          ))}
        </div>
        <p className="group">Общие библиотеки</p>
        <div className="choices">
          <button type="button" className="choice" onClick={onProfile}>
            <b>{circles.length ? 'Создать или войти по коду' : 'Семья, друзья, клуб'}</b>
            <span>{signedIn ? 'В профиле: новая общая библиотека или вход по коду' : 'Сначала войди в профиль — потом общая библиотека по коду'}</span>
          </button>
        </div>
      </div>
    </div>
  )
}
