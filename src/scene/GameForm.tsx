import { useRef, useState, type FormEvent } from 'react'
import { photoToCover } from '../data/coverPhoto'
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
  /** новая игра с уже заполненными полями (из BGG или по штрихкоду) */
  draft?: Partial<NewGame>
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

export function GameForm({ game, draft, onSave, onDelete, deleteLock, onClose }: Props) {
  const src = game ?? draft
  const [title, setTitle] = useState(src?.title ?? '')
  const [year, setYear] = useState(str(src?.year))
  const [minP, setMinP] = useState(str(src?.minPlayers))
  const [maxP, setMaxP] = useState(str(src?.maxPlayers))
  const [minM, setMinM] = useState(str(src?.minMinutes))
  const [maxM, setMaxM] = useState(str(src?.maxMinutes))
  const [age, setAge] = useState(str(src?.minAge))
  const [level, setLevel] = useState<ComplexityLevel | ''>(complexityLevel(src?.complexity) ?? '')
  const [cats, setCats] = useState<string[]>(src?.categories ?? [])
  const [note, setNote] = useState(src?.note ?? '')
  const [cover, setCover] = useState(src?.coverUrl)
  const [coverBusy, setCoverBusy] = useState(false)
  const photo = useRef<HTMLInputElement>(null)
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
    const keepComplexity = src && complexityLevel(src.complexity) === (level || undefined)
    onSave({
      title: title.trim(),
      year: num(year),
      minPlayers,
      maxPlayers,
      minMinutes,
      maxMinutes,
      minAge: num(age),
      complexity: keepComplexity ? src.complexity : level ? complexityValue[level] : undefined,
      categories: cats,
      note: note.trim() || undefined,
      ...(!game || cover !== src?.coverUrl ? { coverUrl: cover } : {}),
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
            <input value={title} onChange={(e) => { setTitle(e.target.value); setError('') }} autoFocus={!src?.title} enterKeyHint="next" />
          </label>
          {!game && draft?.bggId && <p className="hint">Из BoardGameGeek: поправь, если что-то не так.</p>}
          {!game && draft?.barcodes?.length ? <p className="hint">Код {draft.barcodes.join(', ')} запомнится за этой игрой.</p> : null}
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
          <div className="fld cover">
            <span>Обложка</span>
            <div className="coverrow">
              <div className="coverpic" style={cover ? { backgroundImage: `url("${cover}")` } : undefined}>{!cover && '—'}</div>
              <div>
                <button type="button" className="btn" disabled={coverBusy} onClick={() => photo.current?.click()}>
                  {coverBusy ? 'Обрабатываю…' : cover ? 'Переснять' : 'Сфотографировать'}
                </button>
                {cover && <button type="button" className="btn ghost" onClick={() => setCover(undefined)}>Убрать</button>}
              </div>
            </div>
            <input
              ref={photo}
              type="file"
              accept="image/*"
              capture="environment"
              hidden
              onChange={async (e) => {
                const f = e.target.files?.[0]
                e.target.value = ''
                if (!f) return
                setCoverBusy(true)
                try {
                  setCover(await photoToCover(f))
                } catch (err) {
                  setError(err instanceof Error ? err.message : 'Не получилось обработать фото')
                } finally {
                  setCoverBusy(false)
                }
              }}
            />
            <small className="hint">Сними крышку коробки сверху: возьмётся квадрат из середины кадра.</small>
          </div>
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
