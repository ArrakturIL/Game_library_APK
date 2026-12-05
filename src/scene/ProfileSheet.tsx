import { useState } from 'react'
import { db } from '../data/db'
import { exportLibrary } from '../data/importExport'
import { joinLibrary, renameMe, shareLibrary } from '../data/sync'
import type { Game, Library } from '../data/types'
import { findCode, formatCode, joinLink } from '../server/api'
import { plural } from '../plural'
import { cloud, type SyncState } from '../useSync'

interface Props {
  library: Library
  games: Game[]
  sync: SyncState
  /** Код из ссылки-приглашения: форма входа открывается сразу и уже заполнена */
  invite?: string
  onClose: () => void
  onDone: (msg: string) => void
}

const time = (t: number) => new Date(t).toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' })

export function ProfileSheet({ library, games, sync, invite, onClose, onDone }: Props) {
  const [joining, setJoining] = useState(!!invite)
  const [code, setCode] = useState(invite ? formatCode(invite) : '')
  const [copied, setCopied] = useState(false)
  const [me, setMe] = useState(library.me ?? '')
  const [renaming, setRenaming] = useState(!!library.code && !library.me)
  const named = me.trim().length > 0
  const nameField = (
    <label className="fld me">
      <span>Как тебя подписать? Это имя будет на твоих играх.</span>
      <input value={me} onChange={(e) => setMe(e.target.value)} maxLength={30} placeholder="Например: Аня, Родители" />
    </label>
  )
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const n = games.length
  const gamesText = `${n} ${plural(n, ['игра', 'игры', 'игр'])}`

  const act = async (fn: () => Promise<string>) => {
    setBusy(true)
    setError('')
    try {
      onDone(await fn())
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
    }
  }

  const save = async () => {
    const name = `nastolki-${new Date().toISOString().slice(0, 10)}.json`
    const file = new File([exportLibrary(games, library.name)], name, { type: 'application/json' })
    // На телефоне удобнее «Поделиться» (сохранить в Файлы, отправить себе); иначе обычное скачивание.
    if (navigator.canShare?.({ files: [file] })) {
      try {
        await navigator.share({ files: [file], title: 'Копия библиотеки «Настолки»' })
        onDone('Копия сохранена')
        return
      } catch (e) {
        if ((e as Error).name === 'AbortError') return
      }
    }
    const url = URL.createObjectURL(file)
    const a = document.createElement('a')
    a.href = url
    a.download = name
    a.click()
    window.setTimeout(() => URL.revokeObjectURL(url), 1000)
    onDone('Файл скачан')
  }

  const copyCode = async (c: string) => {
    try {
      await navigator.clipboard.writeText(formatCode(c))
      setCopied(true)
      window.setTimeout(() => setCopied(false), 2000)
    } catch {
      setError('Не получилось скопировать. Нажми «Поделиться кодом».')
    }
  }

  const pasteCode = async () => {
    setError('')
    try {
      const found = findCode(await navigator.clipboard.readText())
      if (found) setCode(formatCode(found))
      else setError('В буфере обмена нет кода библиотеки')
    } catch {
      setError('Телефон не дал прочитать буфер. Нажми на поле и выбери «Вставить».')
    }
  }

  const typeCode = (v: string) => {
    const found = v.length > 11 ? findCode(v) : undefined
    setCode(found ? formatCode(found) : v)
    setError('')
  }

  const shareCode = async (c: string) => {
    const text = `Подключайся к нашей библиотеке в «Настолках».\nКод: ${formatCode(c)}\n${joinLink(location.origin, c)}`
    if (navigator.share) {
      try {
        await navigator.share({ text })
        return
      } catch (e) {
        if ((e as Error).name === 'AbortError') return
      }
    }
    await copyCode(c)
  }

  const status = sync.busy
    ? 'Синхронизирую…'
    : sync.error
      ? `Не получилось синхронизировать: ${sync.error}`
      : library.syncedAt
        ? `Синхронизировано в ${time(library.syncedAt)}`
        : 'Ещё не синхронизировано'

  return (
    <div className="sheet small" role="dialog" aria-label="Профиль">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>{library.name}</h2>
      {library.code && !joining ? (
        <>
          <p className="sum">
            В библиотеке <b>{n}</b> {plural(n, ['игра', 'игры', 'игр'])}. Она в облаке: на всех телефонах с этим кодом те же полки.
          </p>
          <button type="button" className="code" onClick={() => copyCode(library.code!)}>
            <span>{copied ? 'Скопировано ✓' : 'Код библиотеки · нажми, чтобы скопировать'}</span>
            <b>{formatCode(library.code)}</b>
          </button>
          {error && <p className="hint err">{error}</p>}
          <p className={sync.error ? 'hint err' : 'hint'}>{status}</p>
          {renaming ? (
            <form
              className="rename"
              onSubmit={(e) => {
                e.preventDefault()
                void act(async () => {
                  await renameMe(db, me)
                  setRenaming(false)
                  return 'Подпись изменена'
                })
              }}
            >
              {nameField}
              <div className="row2">
                <button type="button" className="btn ghost" onClick={() => { setMe(library.me ?? ''); setRenaming(false) }}>Отмена</button>
                <button type="submit" className="btn" disabled={busy || !named}>Сохранить</button>
              </div>
            </form>
          ) : (
            <p className="hint">
              Твои игры подписаны: <b>{library.me ?? '—'}</b>{' '}
              <button type="button" className="link" onClick={() => setRenaming(true)}>изменить</button>
            </p>
          )}
          <div className="choices">
            <button type="button" className="choice" onClick={() => shareCode(library.code!)}>
              <b>Поделиться кодом</b>
              <span>Отправь в мессенджер: там будет код и ссылка. Код — ключ: кто его знает, тот видит и меняет игры. Давай только своим.</span>
            </button>
            <button type="button" className="choice" onClick={save} disabled={!n}>
              <b>Сохранить копию библиотеки</b>
              <span>Файл со всеми играми, на всякий случай</span>
            </button>
            <button type="button" className="choice" onClick={() => setJoining(true)}>
              <b>Подключиться к другой библиотеке</b>
              <span>Если тебе дали другой код. Игры с этого телефона перейдут туда же.</span>
            </button>
          </div>
        </>
      ) : (
        <>
          <p className="sum">
            В библиотеке <b>{n}</b> {plural(n, ['игра', 'игры', 'игр'])}.{' '}
            {library.code ? 'Ты подключаешься к другой общей библиотеке.' : 'Пока они хранятся только на этом телефоне.'}
          </p>
          {joining ? (
            <form
              className="join"
              onSubmit={(e) => {
                e.preventDefault()
                void act(async () => {
                  const lib = await joinLibrary(db, cloud, code, me)
                  return `Подключено: «${lib.name}»`
                })
              }}
            >
              {nameField}
              <input
                value={code}
                onChange={(e) => typeCode(e.target.value)}
                placeholder="ABCDE-FGHJK"
                autoCapitalize="characters"
                autoComplete="off"
                spellCheck={false}
                aria-label="Код библиотеки"
                autoFocus
              />
              <button type="button" className="btn ghost" onClick={pasteCode}>Вставить из буфера</button>
              <p className="hint">Можно вставить всё сообщение с кодом целиком — код найдётся сам.</p>
              <p className="hint">{n ? `Игры с этого телефона (${gamesText}) добавятся в общую библиотеку.` : 'Полки заполнятся играми из общей библиотеки.'}</p>
              {error && <p className="hint err">{error}</p>}
              <div className="row2">
                <button type="button" className="btn ghost" onClick={() => setJoining(false)}>Назад</button>
                <button type="submit" className="btn" disabled={busy || !named || code.replace(/[^a-z0-9]/gi, '').length < 10}>
                  {busy ? 'Подключаю…' : 'Подключиться'}
                </button>
              </div>
            </form>
          ) : (
            <div className="choices">
              {nameField}
              <button
                type="button"
                className="choice"
                disabled={busy || !named}
                onClick={() => act(async () => `Готово! Код: ${formatCode(await shareLibrary(db, cloud, me))}`)}
              >
                <b>{busy ? 'Выкладываю в облако…' : 'Открыть на других телефонах'}</b>
                <span>Библиотека уйдёт в облако, ты получишь код. Вводишь его на другом телефоне — и там те же полки.</span>
              </button>
              <button type="button" className="choice" onClick={() => setJoining(true)}>
                <b>У меня есть код</b>
                <span>Подключить этот телефон к уже общей библиотеке</span>
              </button>
              <button type="button" className="choice" onClick={save} disabled={!n}>
                <b>Сохранить копию библиотеки</b>
                <span>Файл со всеми играми: на всякий случай или чтобы перенести на другой телефон через «Добавить» → «Из файла»</span>
              </button>
              {error && <p className="hint err">{error}</p>}
            </div>
          )}
        </>
      )}
    </div>
  )
}
