import { useState, type FormEvent } from 'react'
import {
  BASE_CATEGORIES,
  complexityLevel,
  complexityLabel,
  complexityValue,
  type ComplexityLevel,
  type Game,
  type NewGame,
} from '../data/types'

interface Props {
  game?: Game
  onSave: (data: NewGame) => void
  onDelete?: () => void
  /** почему убрать нельзя (чужая копия) */
  deleteLock?: string
  onClose: () => void
}

const num = (s: string): number | undefined => {
  const n = parseInt(s, 10)
  return Number.isFinite(n) && n > 0 ? n : undefined
}
const str = (n: number | undefined) => (n === undefined ? '' : String(n))

export function GameForm({ game, onSave, onDelete, deleteLock, onClose }: Props) {
  const [title, setTitle] = useState(game?.title ?? '')
  const [year, setYear] = useState(str(game?.year))
  const [minP, setMinP] = useState(str(game?.minPlayers))
  const [maxP, setMaxP] = useState(str(game?.maxPlayers))
  const [minM, setMinM] = useState(str(game?.minMinutes))
  const [maxM, setMaxM] = useState(str(game?.maxMinutes))
  const [age, setAge] = useState(str(game?.minAge))
  const [level, setLevel] = useState<ComplexityLevel | ''>(complexityLevel(game?.complexity) ?? '')
  const [cats, setCats] = useState<string[]>(game?.categories ?? [])
  const [note, setNote] = useState(game?.note ?? '')
  const [confirmDelete, setConfirmDelete] = useState(false)
  const [error, setError] = useState('')

  const toggleCat = (c: string) => setCats((cs) => (cs.includes(c) ? cs.filter((x) => x !== c) : [...cs, c]))

  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (!title.trim()) {
      setError('Напиши название игры')
      return
    }
    let minPlayers = num(minP)
    let maxPlayers = num(maxP)
    if (minPlayers && maxPlayers && minPlayers > maxPlayers) [minPlayers, maxPlayers] = [maxPlayers, minPlayers]
    let minMinutes = num(minM)
    let maxMinutes = num(maxM)
    if (minMinutes && maxMinutes && minMinutes > maxMinutes) [minMinutes, maxMinutes] = [maxMinutes, minMinutes]
    // Если человек не менял уровень, сохраняем исходное число сложности (например, точное из BGG).
    const keepComplexity = game && complexityLevel(game.complexity) === (level || undefined)
    onSave({
      title: title.trim(),
      year: num(year),
      minPlayers,
      maxPlayers,
      minMinutes,
      maxMinutes,
      minAge: num(age),
      complexity: keepComplexity ? game.complexity : level ? complexityValue[level] : undefined,
      categories: cats,
      note: note.trim() || undefined,
    })
  }

  return (
    <div className="sheet" role="dialog" aria-label={game ? 'Правка игры' : 'Новая игра'}>
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <form onSubmit={submit} noValidate>
        <h2>{game ? 'Правка игры' : 'Новая игра'}</h2>
        <div className="scroll">
          <label className="fld">
            <span>Название</span>
            <input value={title} onChange={(e) => { setTitle(e.target.value); setError('') }} autoFocus={!game} enterKeyHint="next" />
          </label>
          {error && <p className="err" role="alert">{error}</p>}
          <div className="pair">
            <label className="fld"><span>Игроков от</span><input inputMode="numeric" value={minP} onChange={(e) => setMinP(e.target.value)} /></label>
            <label className="fld"><span>до</span><input inputMode="numeric" value={maxP} onChange={(e) => setMaxP(e.target.value)} /></label>
          </div>
          <div className="pair">
            <label className="fld"><span>Минут от</span><input inputMode="numeric" value={minM} onChange={(e) => setMinM(e.target.value)} /></label>
            <label className="fld"><span>до</span><input inputMode="numeric" value={maxM} onChange={(e) => setMaxM(e.target.value)} /></label>
          </div>
          <div className="pair">
            <label className="fld"><span>Возраст от</span><input inputMode="numeric" value={age} onChange={(e) => setAge(e.target.value)} /></label>
            <label className="fld"><span>Год</span><input inputMode="numeric" value={year} onChange={(e) => setYear(e.target.value)} /></label>
          </div>
          <fieldset className="fld">
            <legend>Сложность</legend>
            <div className="chips">
              {(Object.keys(complexityLabel) as ComplexityLevel[]).map((l) => (
                <button type="button" key={l} className={`chip${level === l ? ' on' : ''}`} aria-pressed={level === l} onClick={() => setLevel(level === l ? '' : l)}>
                  {complexityLabel[l]}
                </button>
              ))}
            </div>
          </fieldset>
          <fieldset className="fld">
            <legend>Категории</legend>
            <div className="chips">
              {[...BASE_CATEGORIES, ...cats.filter((c) => !(BASE_CATEGORIES as readonly string[]).includes(c))].map((c) => (
                <button type="button" key={c} className={`chip${cats.includes(c) ? ' on' : ''}`} aria-pressed={cats.includes(c)} onClick={() => toggleCat(c)}>
                  {c}
                </button>
              ))}
            </div>
          </fieldset>
          <label className="fld">
            <span>Заметка</span>
            <textarea rows={2} value={note} onChange={(e) => setNote(e.target.value)} />
          </label>
          {deleteLock && <p className="lock">{deleteLock}</p>}
          {onDelete && (
            <button type="button" className={`del${confirmDelete ? ' sure' : ''}`} onClick={() => (confirmDelete ? onDelete() : setConfirmDelete(true))}>
              {confirmDelete ? 'Точно убрать? Нажми ещё раз' : 'Убрать из библиотеки'}
            </button>
          )}
        </div>
        <button type="submit" className="save">{game ? 'Сохранить' : 'Поставить на полку'}</button>
      </form>
    </div>
  )
}
