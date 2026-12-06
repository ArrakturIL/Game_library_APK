import { useRef, useState } from 'react'
import { gameMeta } from '../data/format'
import { brokenCovers } from '../data/coverPhoto'
import { AI_PROMPT } from '../data/aiPrompt'
import { ImportError, parseImport, type ImportResult } from '../data/importExport'
import type { Game, NewGame } from '../data/types'
import { plural } from '../plural'

interface Props {
  /** true — начать с промпта; false — сразу загрузка файла */
  withPrompt: boolean
  existing: Game[]
  /** fills — чем дополнить игры, которые уже на полке (только пустые поля) */
  onImport: (games: NewGame[], fills: { id: string; patch: Partial<NewGame> }[]) => Promise<void>
  onClose: () => void
}

export function ImportSheet({ withPrompt, existing, onImport, onClose }: Props) {
  const [copied, setCopied] = useState(false)
  const [pasting, setPasting] = useState(false)
  const [text, setText] = useState('')
  const [error, setError] = useState('')
  const [result, setResult] = useState<ImportResult>()
  const [busy, setBusy] = useState(false)
  const [covers, setCovers] = useState<{ checking: boolean; ok: number; bad: number }>()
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
      const parsed = parseImport(t, existing)
      setResult(parsed)
      setError('')
      checkCovers(parsed)
    } catch (e) {
      setError(e instanceof ImportError ? e.message : 'Не получилось прочитать файл.')
    }
  }

  // Ссылки на обложки от ИИ проверяем сразу: неоткрывающиеся выкидываем, чтобы на столе не было пустых крышек.
  const checkCovers = async (parsed: ImportResult) => {
    const urls = parsed.items.flatMap((i) => (i.game.coverUrl ? [i.game.coverUrl] : []))
    if (!urls.length) return setCovers(undefined)
    setCovers({ checking: true, ok: 0, bad: 0 })
    const bad = await brokenCovers(urls)
    const items = parsed.items.map((i) => {
      const it = i.game.coverUrl && bad.has(i.game.coverUrl) ? { ...i, game: { ...i.game, coverUrl: undefined } } : i
      if (it.match?.patch.coverUrl && bad.has(it.match.patch.coverUrl)) {
        const { coverUrl: _c, ...patch } = it.match.patch
        return { ...it, match: Object.keys(patch).length ? { ...it.match, patch } : undefined }
      }
      return it
    })
    setResult((r) => (r === parsed ? { ...parsed, items } : r))
    setCovers({ checking: false, ok: items.filter((i) => i.game.coverUrl).length, bad: urls.length - items.filter((i) => i.game.coverUrl).length })
  }

  const fresh = result?.items.filter((i) => !i.duplicate) ?? []
  const fills = result?.items.flatMap((i) => (i.match ? [{ id: i.match.id, patch: i.match.patch }] : [])) ?? []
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
              {dupes > 0 && <>, из них {dupes} уже есть — дублировать не буду{fills.length > 0 && <>, у {fills.length} дополню пустые поля</>}</>}
              {result.skipped > 0 && <>. Пропущено записей без названия: {result.skipped}</>}.
            </p>
            {covers && (
              <p className="sum">
                {covers.checking
                  ? 'Проверяю обложки…'
                  : <>Обложки: <b>{covers.ok}</b>{covers.bad > 0 && <>, не открылось и убрано: {covers.bad}</>}.</>}
              </p>
            )}
            <ul className="preview">
              {result.items.map((it, i) => (
                <li key={i} className={it.duplicate ? 'dup' : ''}>
                  <span>{it.game.title}</span>
                  <small>
                    {it.match
                      ? `есть${it.match.title !== it.game.title ? ` («${it.match.title}»)` : ''} · дополню`
                      : it.duplicate
                        ? 'уже есть'
                        : gameMeta(it.game)}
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
          disabled={(!fresh.length && !fills.length) || busy || covers?.checking}
          onClick={async () => {
            setBusy(true)
            await onImport(fresh.map((i) => i.game), fills)
          }}
        >
          {fresh.length ? `Поставить ${fresh.length} на полки${fills.length ? `, дополнить ${fills.length}` : ""}` : fills.length ? `Дополнить ${fills.length}` : 'Новых игр нет'}
        </button>
      )}
    </div>
  )
}
