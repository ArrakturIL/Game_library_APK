import { useState, type ReactNode } from 'react'
import { db } from '../data/db'
import { exportLibrary } from '../data/importExport'
import { createCircle, deleteCircle, joinCircle, leaveCircle, logIn, logOut, register, rekeyCircle, renameMe } from '../data/sync'
import type { Game, Library } from '../data/types'
import { findCode, formatCode, joinLink } from '../server/api'
import { plural } from '../plural'
import { cloud, type SyncState } from '../useSync'

interface Props {
  /** «Мои игры» и профиль этого телефона */
  library: Library
  circles: Library[]
  /** мои игры (для копии в файл и счётчика) */
  games: Game[]
  sync: SyncState
  /** Код из ссылки-приглашения: форма входа по коду открывается сразу и уже заполнена */
  invite?: string
  onOpenCircle: (id: string) => void
  onClose: () => void
  onDone: (msg: string) => void
}

type Form = 'login' | 'register' | 'create' | 'join' | 'rename' | null

const time = (t: number) => new Date(t).toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' })
const gamesWord = (n: number) => plural(n, ['игра', 'игры', 'игр'])

/**
 * Профиль (как кабинет в «Избе»): своё отдельно от общего.
 * Не вошёл — вход или новый профиль. Вошёл — подпись, общие библиотеки, выход.
 * Внешний вид — временный, в стиле остальных панелей; окончательный рисуем после «ок» владельца.
 */
export function ProfileSheet({ library, circles, games, sync, invite, onOpenCircle, onClose, onDone }: Props) {
  const signed = !!library.token
  const [form, setForm] = useState<Form>(invite ? (signed ? 'join' : 'login') : null)
  const [login, setLogin] = useState('')
  const [password, setPassword] = useState('')
  const [me, setMe] = useState(library.me ?? '')
  const [circleName, setCircleName] = useState('Семья')
  const [code, setCode] = useState(invite ? formatCode(invite) : '')
  const [confirm, setConfirm] = useState('')
  const [copied, setCopied] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const n = games.length

  const act = async (fn: () => Promise<string | undefined>) => {
    setBusy(true)
    setError('')
    try {
      const msg = await fn()
      if (msg) onDone(msg)
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
      setConfirm('')
    }
  }

  /** После входа: если пришли по приглашению — сразу в эту библиотеку. */
  const afterAuth = async (hello: string) => {
    if (code.replace(/[^a-z0-9]/gi, '').length >= 10) {
      const c = await joinCircle(db, cloud, code)
      onOpenCircle(c.id)
      return `${hello} Ты в библиотеке «${c.name}»`
    }
    setForm(null)
    setPassword('')
    return hello
  }

  const save = async () => {
    const name = `nastolki-${new Date().toISOString().slice(0, 10)}.json`
    const file = new File([exportLibrary(games, library.name)], name, { type: 'application/json' })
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
      setCopied(c)
      window.setTimeout(() => setCopied(''), 2000)
    } catch {
      setError('Не получилось скопировать. Нажми «Поделиться кодом».')
    }
  }

  const shareCode = async (c: Library) => {
    const text = `Заходи в нашу библиотеку «${c.name}» в «Настолках».\nКод: ${formatCode(c.code!)}\n${joinLink(location.origin, c.code!)}`
    if (navigator.share) {
      try {
        await navigator.share({ text })
        return
      } catch (e) {
        if ((e as Error).name === 'AbortError') return
      }
    }
    await copyCode(c.code!)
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

  /** Опасное действие: первый тап спрашивает, второй выполняет. */
  const danger = (kind: string, label: string, ask: string, run: () => Promise<string>, red = false): ReactNode => (
    <button
      type="button"
      className={`pf-link${red ? ' red' : ''}${confirm === kind ? ' sure' : ''}`}
      disabled={busy}
      onClick={() => (confirm === kind ? void act(run) : setConfirm(kind))}
    >
      {confirm === kind ? ask : label}
    </button>
  )

  const field = (label: string, value: string, set: (v: string) => void, extra: Partial<React.InputHTMLAttributes<HTMLInputElement>> = {}) => (
    <label className="pf-field">
      <span>{label}</span>
      <input value={value} onChange={(e) => { set(e.target.value); setError('') }} {...extra} />
    </label>
  )

  const back = (
    <button type="button" className="btn ghost" onClick={() => { setForm(null); setError('') }}>Назад</button>
  )

  const codeForm = (
    <form
      className="pf-join"
      onSubmit={(e) => {
        e.preventDefault()
        void act(async () => {
          const c = await joinCircle(db, cloud, code)
          setForm(null)
          onOpenCircle(c.id)
          return `Ты в библиотеке «${c.name}»`
        })
      }}
    >
      <label className="pf-field">
        <span>Код общей библиотеки</span>
        <input className="pf-codein" value={code} onChange={(e) => typeCode(e.target.value)} placeholder="ABCDE-FGHJK" autoCapitalize="characters" autoComplete="off" spellCheck={false} aria-label="Код библиотеки" />
      </label>
      <button type="button" className="pf-link" onClick={pasteCode}>Вставить из буфера</button>
      <p className="pf-hint">Можно вставить всё сообщение с кодом — код найдётся сам. Твои игры появятся на её полках, чужие — у тебя.</p>
      <div className="row2">
        {back}
        <button type="submit" className="btn" disabled={busy || code.replace(/[^a-z0-9]/gi, '').length < 10}>{busy ? 'Вхожу…' : 'Войти'}</button>
      </div>
    </form>
  )

  const status = !signed
    ? null
    : sync.busy
      ? 'Синхронизирую…'
      : sync.error
        ? `Не получилось синхронизировать: ${sync.error}`
        : library.syncedAt
          ? `Всё в облаке · ${time(library.syncedAt)}`
          : 'Ещё не синхронизировано'

  return (
    <div className="sheet pf" role="dialog" aria-label="Профиль">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <h2>{signed ? library.me : 'Профиль'}</h2>
      <p className="pf-sum">
        {signed && <>{library.login} · </>}
        <b>{n}</b> {gamesWord(n)} · {signed ? 'в профиле' : 'только на этом телефоне'}
      </p>
      <div className="scroll">
        {!signed && (
          <>
            {!form && (
              <div className="pf-about">
                <b>Как это устроено</b>
                <span>Профиль хранит твои игры в облаке: войдёшь с любого телефона — они на месте.</span>
                <span>Общая библиотека (семья, друзья) — отдельно, по коду. На её полках игры всех, кто в ней, а твои остаются твоими.</span>
              </div>
            )}
            {invite && <p className="pf-hint">Чтобы войти в общую библиотеку по коду, сначала войди в профиль.</p>}

            {form === 'login' || form === 'register' ? (
              <form
                className="pf-join"
                onSubmit={(e) => {
                  e.preventDefault()
                  void act(async () => {
                    if (form === 'login') {
                      await logIn(db, cloud, login, password)
                      return afterAuth('С возвращением!')
                    }
                    await register(db, cloud, login, password, me || login)
                    return afterAuth('Профиль создан.')
                  })
                }}
              >
                {form === 'register' && field('Имя на твоих играх', me, setMe, { maxLength: 30, placeholder: 'Например: Аня, Родители' })}
                {field('Логин', login, setLogin, { autoCapitalize: 'none', autoComplete: 'username', spellCheck: false, maxLength: 30 })}
                {field('Пароль', password, setPassword, { type: 'password', autoComplete: form === 'login' ? 'current-password' : 'new-password' })}
                {form === 'register' && <p className="pf-hint">Почта не нужна. Пароль запомни или запиши: восстановить его нельзя.</p>}
                <div className="row2">
                  {back}
                  <button type="submit" className="btn" disabled={busy || login.trim().length < 3 || password.length < (form === 'register' ? 6 : 1)}>
                    {busy ? '…' : form === 'login' ? 'Войти' : 'Создать'}
                  </button>
                </div>
              </form>
            ) : (
              <div className="choices">
                <button type="button" className="choice" onClick={() => setForm('login')}>
                  <b>Войти</b>
                  <span>У меня уже есть профиль — игры подтянутся с других телефонов</span>
                </button>
                <button type="button" className="choice" onClick={() => setForm('register')}>
                  <b>Создать профиль</b>
                  <span>Логин и пароль. Твои игры будут в облаке, на любом твоём телефоне, и ими можно делиться</span>
                </button>
                <button type="button" className="choice" onClick={save} disabled={!n}>
                  <b>Сохранить копию в файл</b>
                  <span>Все игры одним файлом: на всякий случай или чтобы перенести через «Добавить» → «Из файла»</span>
                </button>
              </div>
            )}
          </>
        )}

        {signed && (
          <>
            {status && <p className={sync.error ? 'pf-hint err' : 'pf-hint'}>{status}</p>}
            {form === 'rename' ? (
              <form
                className="pf-rename"
                onSubmit={(e) => {
                  e.preventDefault()
                  void act(async () => {
                    await renameMe(db, cloud, me)
                    setForm(null)
                    return 'Подпись сохранена'
                  })
                }}
              >
                {field('Имя на твоих играх', me, setMe, { maxLength: 30 })}
                <div className="row2">
                  {back}
                  <button type="submit" className="btn" disabled={busy || !me.trim()}>Сохранить</button>
                </div>
              </form>
            ) : (
              <div className="pf-me">
                <span>Твои игры подписаны</span>
                <b>{library.me}</b>
                <button type="button" className="pf-link" onClick={() => setForm('rename')}>изменить</button>
              </div>
            )}

            <div className="pf-section">
              <h3>Общие библиотеки</h3>
              {circles.length === 0 && !form && <p className="pf-hint">Семья, друзья, клуб: у каждой библиотеки свой код. На её полках — игры всех, кто в ней.</p>}
              {circles.map((c) => (
                <div className="pf-circle" key={c.id}>
                  <button type="button" className="pf-circle-name" onClick={() => onOpenCircle(c.id)}>
                    <b>{c.name}</b>
                    <span>{c.members?.length ? c.members.map((m) => m.name).join(', ') : 'участники появятся после обмена'}</span>
                  </button>
                  {c.gone ? (
                    <p className="pf-hint err">Код больше не действует: библиотеку удалили или сменили код.</p>
                  ) : (
                    <button type="button" className="pf-code" onClick={() => copyCode(c.code!)}>
                      <span>{copied === c.code ? 'Скопировано ✓' : 'Код · нажми, чтобы скопировать'}</span>
                      <b>{formatCode(c.code!)}</b>
                    </button>
                  )}
                  <div className="pf-circle-acts">
                    {!c.gone && <button type="button" className="pf-link" onClick={() => shareCode(c)}>Поделиться кодом</button>}
                    {danger(`leave:${c.id}`, 'Выйти', 'Точно выйти? Нажми ещё раз', async () => (await leaveCircle(db, cloud, c), `Ты вышел из «${c.name}». Твои игры на месте`))}
                    {c.admin && !c.gone && danger(`rekey:${c.id}`, 'Сменить код', 'Старый перестанет работать. Ещё раз', async () => `Новый код: ${formatCode(await rekeyCircle(db, cloud, c))}`)}
                    {c.admin && danger(`delete:${c.id}`, 'Удалить для всех', 'Удалить для всех? Нажми ещё раз', async () => (await deleteCircle(db, cloud, c), `«${c.name}» удалена. Свои игры у всех на месте`), true)}
                  </div>
                  {confirm.endsWith(c.id) && (
                    <p className="pf-hint">
                      {confirm.startsWith('leave')
                        ? 'Твои игры пропадут с её полок у остальных, их игры — с этого телефона. Твои игры останутся у тебя.'
                        : confirm.startsWith('rekey')
                          ? 'Остальным нужно будет ввести новый код.'
                          : 'Библиотека и код исчезнут. Свои игры у каждого останутся.'}
                    </p>
                  )}
                </div>
              ))}

              {form === 'create' ? (
                <form
                  className="pf-join"
                  onSubmit={(e) => {
                    e.preventDefault()
                    void act(async () => {
                      const c = await createCircle(db, cloud, circleName)
                      setForm(null)
                      return `«${c.name}» готова. Код: ${formatCode(c.code!)}`
                    })
                  }}
                >
                  {field('Название', circleName, setCircleName, { maxLength: 40, placeholder: 'Семья, Друзья, Клуб…' })}
                  <div className="row2">
                    {back}
                    <button type="submit" className="btn" disabled={busy}>{busy ? 'Создаю…' : 'Создать'}</button>
                  </div>
                </form>
              ) : form === 'join' ? (
                codeForm
              ) : (
                <div className="row2">
                  <button type="button" className="btn ghost" onClick={() => setForm('create')}>Создать</button>
                  <button type="button" className="btn ghost" onClick={() => setForm('join')}>Войти по коду</button>
                </div>
              )}
            </div>

            <div className="pf-section">
              <button type="button" className="pf-link" onClick={save} disabled={!n}>Сохранить копию в файл</button>
              {danger('logout', 'Выйти из профиля на этом телефоне', 'Точно выйти? Нажми ещё раз', async () => (await logOut(db, cloud), 'Ты вышел. Игры ждут в профиле'))}
              {confirm === 'logout' && <p className="pf-hint">Игры профиля и общие библиотеки уберутся с этого телефона. В облаке всё останется — войдёшь, и они вернутся.</p>}
            </div>
          </>
        )}
        {error && <p className="pf-hint err">{error}</p>}
        <p className="pf-ver">Версия от {new Date(__BUILD__).toLocaleString('ru-RU', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })}</p>
      </div>
    </div>
  )
}
