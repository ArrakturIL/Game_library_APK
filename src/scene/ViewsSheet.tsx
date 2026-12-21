import type { Library } from '../data/types'
import { plural } from '../plural'
import { ArtChoice } from './ArtChoice'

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
          <ArtChoice icon="library" title="Мои игры" hint={`${mineCount} ${plural(mineCount, ['игра', 'игры', 'игр'])}, только твои`} selected={view === 'mine'} onClick={() => onPick('mine')} />
          {circles.map((c) => (
            <ArtChoice key={c.id} icon="circle" title={c.name} hint={c.gone ? 'код больше не действует' : c.members?.length ? c.members.map((m) => m.name).join(', ') : 'общая библиотека'} selected={view === c.id} onClick={() => onPick(c.id)} />
          ))}
        </div>
        <p className="group">Общие библиотеки</p>
        <div className="choices">
          <ArtChoice
            icon="circle"
            title={circles.length ? 'Создать или войти по коду' : 'Семья, друзья, клуб'}
            hint={signedIn ? 'В профиле: новая общая библиотека или вход по коду' : 'Сначала войди в профиль — потом общая библиотека по коду'}
            onClick={onProfile}
          />
        </div>
      </div>
    </div>
  )
}
