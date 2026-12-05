import { useRef, useState } from 'react'
import { AI_PROMPT } from '../data/aiPrompt'
import { ImportError, parseImport, type ImportResult } from '../data/importExport'
import type { Game, NewGame } from '../data/types'
import { plural } from '../plural'

interface Props {
  /** true — начать с промпта; false — сразу загрузка файла */
  withPrompt: boolean
  existing: Game[]
  onImport: (games: NewGame[]) => Promise<void>
  onClose: () => void
}

export function ImportSheet({ withPrompt, existing, onImport, onClose }: Props) {
  const [copied, setCopied] = useState(false)
  const [pasting, setPasting] = useState(false)
  const [text, setText] = useState('')
  const [error, setError] = useState('')
  const [result, setResult] = useState<ImportResult>()
  const [busy, setBusy] = useState(false)
  const file = useRef<HTMLInputElement>(null)
  const promptBox = useRef<HTMLTextAreaElement>(null)

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(AI_PROMPT)
      setCopied(true)
    } catch {
      // Без доступа к буферу: выделяем текст, чтобы человек скопировал сам.
      promptBox.current?.select()
    }
  }

  const read = (t: string) => {
    try {
      setResult(parseImport(t, existing))
      setError('')
    } catch (e) {
      setError(e instanceof ImportError ? e.message : 'Не получилось прочитать файл.')
    }
  }

  const fresh = result?.items.filter((i) => !i.duplicate) ?? []
  const dupes = result ? result.items.length - fresh.length : 0

  return (
    <div className="sheet" role="dialog" aria-label="Импорт игр">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>{withPrompt ? 'Импорт через ИИ' : 'Импорт из файла'}</h2>
      <div className="scroll">
        {!result && (
          <>
            {withPrompt && (
              <ol className="steps">
                <li>
                  Скопируй промпт и вставь в чат своего ИИ-помощника: Claude, ChatGPT, Gemini или другого.
                  <button type="button" className="btn" onClick={copy}>{copied ? 'Скопировано ✓' : 'Скопировать промпт'}</button>
                  <textarea ref={promptBox} className="prompt" readOnly value={AI_PROMPT} rows={4} aria-label="Текст промпта" />
                </li>
                <li>Дальше он сам объяснит, что сфотографировать, и соберёт файл со всеми играми.</li>
                <li>Загрузи этот файл сюда или вставь ответ текстом.</li>
              </ol>
            )}
            <div className="row2">
              <button type="button" className="btn" onClick={() => file.current?.click()}>Загрузить файл</button>
              <button type="button" className="btn" onClick={() => setPasting(true)}>Вставить текст</button>
            </div>
            <input
              ref={file}
              type="file"
              accept=".json,application/json,text/plain"
              hidden
              onChange={async (e) => {
                const f = e.target.files?.[0]
                if (f) read(await f.text())
                e.target.value = ''
              }}
            />
            {pasting && (
              <div className="fld">
                <textarea rows={5} value={text} onChange={(e) => setText(e.target.value)} placeholder="Вставь сюда ответ ИИ целиком" aria-label="Ответ ИИ" autoFocus />
                <button type="button" className="btn" onClick={() => read(text)} disabled={!text.trim()}>Разобрать</button>
              </div>
            )}
            {error && <p className="err" role="alert">{error}</p>}
          </>
        )}
        {result && (
          <>
            <p className="sum">
              Найдено <b>{result.items.length}</b> {plural(result.items.length, ['игра', 'игры', 'игр'])}
              {dupes > 0 && <>, из них {dupes} уже {dupes === 1 ? 'есть' : 'есть'} в библиотеке</>}
              {result.skipped > 0 && <>. Пропущено записей без названия: {result.skipped}</>}.
            </p>
            <ul className="preview">
              {result.items.map((it, i) => (
                <li key={i} className={it.duplicate ? 'dup' : ''}>
                  <span>{it.game.title}</span>
                  <small>
                    {it.duplicate
                      ? 'уже есть'
                      : [
                          it.game.minPlayers && `${it.game.minPlayers}${it.game.maxPlayers && it.game.maxPlayers !== it.game.minPlayers ? `–${it.game.maxPlayers}` : ''} игр.`,
                          it.game.minMinutes && `${it.game.minMinutes} мин`,
                        ].filter(Boolean).join(' · ')}
                  </small>
                </li>
              ))}
            </ul>
            <button type="button" className="btn ghost" onClick={() => setResult(undefined)}>Другой файл</button>
          </>
        )}
      </div>
      {result && (
        <button
          type="button"
          className="save"
          disabled={!fresh.length || busy}
          onClick={async () => {
            setBusy(true)
            await onImport(fresh.map((i) => i.game))
          }}
        >
          {fresh.length ? `Поставить ${fresh.length} на полки` : 'Новых игр нет'}
        </button>
      )}
    </div>
  )
}
