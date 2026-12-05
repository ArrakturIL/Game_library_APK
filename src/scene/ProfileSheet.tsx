import { useState, type ReactNode } from 'react'
import { db } from '../data/db'
import { exportLibrary } from '../data/importExport'
import { deleteCloudLibrary, disconnectLibrary, joinLibrary, rekeyLibrary, renameMe, shareLibrary } from '../data/sync'
import { canRemove, type Game, type Library } from '../data/types'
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

type Confirm = 'rekey' | 'delete' | null

const time = (t: number) => new Date(t).toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' })
const gamesWord = (n: number) => plural(n, ['игра', 'игры', 'игр'])

export function ProfileSheet({ library, games, sync, invite, onClose, onDone }: Props) {
  const [joining, setJoining] = useState(!!invite)
  const [code, setCode] = useState(invite ? formatCode(invite) : '')
  const [me, setMe] = useState(library.me ?? '')
  const [renaming, setRenaming] = useState(!!library.code && !library.me)
  const [confirm, setConfirm] = useState<Confirm>(null)
  const [copied, setCopied] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const n = games.length
  const mine = games.filter((g) => canRemove(g, library)).length
  const theirs = n - mine
  const [leaving, setLeaving] = useState(false)
  const named = me.trim().length > 0
  const shared = !!library.code && !joining

  const act = async (fn: () => Promise<string>) => {
    setBusy(true)
    setError('')
    try {
      onDone(await fn())
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
      setConfirm(null)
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

  const nameField = (
    <label className="pf-field">
      <span>Как тебя подписать? Это имя будет на твоих играх</span>
      <input value={me} onChange={(e) => setMe(e.target.value)} maxLength={30} placeholder="Например: Аня, Родители" />
    </label>
  )

  /** Опасное действие: первый тап спрашивает, второй выполняет. */
  const danger = (kind: Exclude<Confirm, null>, label: string, ask: string, run: () => Promise<string>, red = false): ReactNode => (
    <button
      type="button"
      className={`pf-link${red ? ' red' : ''}${confirm === kind ? ' sure' : ''}`}
      disabled={busy}
      onClick={() => (confirm === kind ? void act(run) : setConfirm(kind))}
    >
      {confirm === kind ? ask : label}
    </button>
  )

  const leave = (keep: 'all' | 'mine') =>
    act(async () => {
      await disconnectLibrary(db, keep)
      return keep === 'mine' ? `Телефон отключён. Остались твои игры: ${mine}` : 'Телефон отключён, все игры остались на нём'
    })

  /** Отключение: если на телефоне есть чужие копии — спросить, оставить их или убрать. */
  const leaveBlock = (
    <div className="pf-leave">
      <b>Отключить этот телефон от общей библиотеки?</b>
      {theirs > 0 ? (
        <>
          <span>На телефоне {theirs} {gamesWord(theirs)} других людей. В облаке и у них ничего не пропадёт.</span>
          <button type="button" className="btn" disabled={busy} onClick={() => leave('mine')}>Оставить только мои ({mine})</button>
          <button type="button" className="btn ghost" disabled={busy} onClick={() => leave('all')}>Оставить все ({n})</button>
        </>
      ) : (
        <>
          <span>Твои игры останутся на телефоне, обмен прекратится. У остальных ничего не изменится.</span>
          <button type="button" className="btn" disabled={busy} onClick={() => leave('all')}>Отключить</button>
        </>
      )}
      <button type="button" className="pf-link" onClick={() => setLeaving(false)}>Отмена</button>
    </div>
  )

  const status = library.gone
    ? null
    : sync.busy
      ? 'Синхронизирую…'
      : sync.error
        ? `Не получилось синхронизировать: ${sync.error}`
        : library.syncedAt
          ? `Синхронизировано в ${time(library.syncedAt)}`
          : 'Ещё не синхронизировано'

  return (
    <div className="sheet pf" role="dialog" aria-label="Профиль">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>{library.name}</h2>
      <p className="pf-sum">
        <b>{n}</b> {gamesWord(n)} · {library.code ? 'общая библиотека' : 'только на этом телефоне'}
      </p>
      <div className="scroll">
        {shared && library.code && (
          <>
            {library.gone ? (
              <div className="pf-gone">
                <b>Код больше не действует</b>
                <span>Библиотеку удалили из облака или сменили код. Игры на этом телефоне на месте.</span>
                {leaving ? leaveBlock : (
                <div className="row2">
                  <button type="button" className="btn ghost" onClick={() => setJoining(true)}>Ввести новый код</button>
                  <button type="button" className="btn" disabled={busy} onClick={() => setLeaving(true)}>
                    Отключиться
                  </button>
                </div>
                )}
              </div>
            ) : (
              <button type="button" className="pf-code" onClick={() => copyCode(library.code!)}>
                <span>{copied ? 'Скопировано ✓' : 'Код библиотеки · нажми, чтобы скопировать'}</span>
                <b>{formatCode(library.code)}</b>
              </button>
            )}
            {status && <p className={sync.error ? 'pf-hint err' : 'pf-hint'}>{status}</p>}

            {renaming ? (
              <form
                className="pf-rename"
                onSubmit={(e) => {
                  e.preventDefault()
                  void act(async () => {
                    await renameMe(db, me)
                    setRenaming(false)
                    return 'Подпись сохранена'
                  })
                }}
              >
                {nameField}
                <div className="row2">
                  {library.me && <button type="button" className="btn ghost" onClick={() => { setMe(library.me ?? ''); setRenaming(false) }}>Отмена</button>}
                  <button type="submit" className="btn" disabled={busy || !named}>Сохранить</button>
                </div>
              </form>
            ) : (
              <div className="pf-me">
                <span>Твои игры подписаны</span>
                <b>{library.me}</b>
                <button type="button" className="pf-link" onClick={() => setRenaming(true)}>изменить</button>
              </div>
            )}

            {!library.gone && (
              <button type="button" className="btn pf-main" onClick={() => shareCode(library.code!)}>Поделиться кодом</button>
            )}
            <p className="pf-hint">Код — ключ: кто его знает, тот видит и меняет игры. Давай только своим.</p>
            <button type="button" className="btn ghost pf-main" onClick={save} disabled={!n}>Сохранить копию в файл</button>

            <div className="pf-section">
              <h3>Облако</h3>
              <button type="button" className="pf-link" onClick={() => setJoining(true)}>Подключиться к другой библиотеке</button>
              {leaving && !library.gone ? leaveBlock : (
                <button type="button" className="pf-link" onClick={() => { setConfirm(null); setLeaving(true) }}>Отключить этот телефон</button>
              )}
              {/* Сервер сам проверит, что это телефон-создатель; у библиотек, выложенных до ключей, — любой с кодом. */}
              {(
                <>
                  {danger('rekey', 'Сменить код', 'Старый код перестанет работать. Нажми ещё раз', async () => `Новый код: ${formatCode(await rekeyLibrary(db, cloud))}`)}
                  {danger('delete', 'Удалить из облака для всех', 'Удалить для всех? Нажми ещё раз', async () => (await deleteCloudLibrary(db, cloud), 'Библиотека удалена из облака, игры на телефоне остались'), true)}
                </>
              )}
              {confirm && <p className="pf-hint">{confirmHint[confirm]}</p>}
            </div>
          </>
        )}

        {joining && (
          <form
            className="pf-join"
            onSubmit={(e) => {
              e.preventDefault()
              void act(async () => {
                const lib = await joinLibrary(db, cloud, code, me)
                setJoining(false)
                return `Подключено: «${lib.name}»`
              })
            }}
          >
            {nameField}
            <label className="pf-field">
              <span>Код библиотеки</span>
              <input
                className="pf-codein"
                value={code}
                onChange={(e) => typeCode(e.target.value)}
                placeholder="ABCDE-FGHJK"
                autoCapitalize="characters"
                autoComplete="off"
                spellCheck={false}
                aria-label="Код библиотеки"
              />
            </label>
            <button type="button" className="pf-link" onClick={pasteCode}>Вставить из буфера</button>
            <p className="pf-hint">
              Можно вставить всё сообщение с кодом — код найдётся сам.{' '}
              {n ? `Игры с этого телефона (${n}) добавятся в общую библиотеку.` : 'Полки заполнятся играми из общей библиотеки.'}
            </p>
            <div className="row2">
              <button type="button" className="btn ghost" onClick={() => setJoining(false)}>Назад</button>
              <button type="submit" className="btn" disabled={busy || !named || code.replace(/[^a-z0-9]/gi, '').length < 10}>
                {busy ? 'Подключаю…' : 'Подключиться'}
              </button>
            </div>
          </form>
        )}

        {!library.code && !joining && (
          <div className="choices">
            {nameField}
            <button
              type="button"
              className="choice"
              disabled={busy || !named}
              onClick={() => act(async () => `Готово! Код: ${formatCode(await shareLibrary(db, cloud, me))}`)}
            >
              <b>{busy ? 'Выкладываю в облако…' : 'Открыть на других телефонах'}</b>
              <span>Библиотека уйдёт в облако, ты получишь код. На другом телефоне вводишь код — и там те же полки.</span>
            </button>
            <button type="button" className="choice" onClick={() => setJoining(true)}>
              <b>У меня есть код</b>
              <span>Подключить этот телефон к уже общей библиотеке</span>
            </button>
            <button type="button" className="choice" onClick={save} disabled={!n}>
              <b>Сохранить копию в файл</b>
              <span>Все игры одним файлом: на всякий случай или чтобы перенести через «Добавить» → «Из файла»</span>
            </button>
          </div>
        )}
        {error && <p className="pf-hint err">{error}</p>}
        <p className="pf-ver">Версия от {new Date(__BUILD__).toLocaleString('ru-RU', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })}</p>
      </div>
    </div>
  )
}

const confirmHint: Record<Exclude<Confirm, null>, string> = {
  rekey: 'Остальным телефонам нужно будет ввести новый код.',
  delete: 'Библиотека и код исчезнут из облака. На каждом телефоне игры останутся, но обмен прекратится.',
}
