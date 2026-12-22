import { useEffect, useRef, useState, type ReactNode } from 'react'
import { db } from '../data/db'
import { exportLibrary } from '../data/importExport'
import { createCircle, deleteCircle, joinCircle, leaveCircle, logIn, logOut, register, rekeyCircle, renameMe, type Access } from '../data/sync'
import type { Game, Library } from '../data/types'
import { findCode, formatCode, joinLink } from '../server/api'
import { plural } from '../plural'
import { cloud, type SyncState } from '../useSync'
import { setSound, soundOn } from '../sound'
import { InkCheck } from './InkCheck'
import { AccessRows, CodePage, PasswordForm, RecoverForm, TrustForm } from './ProfileAccess'
import { setTilt, tiltNeedsAsk, tiltOn } from './tilt'

interface Props {
  /** «Мои игры» и профиль этого телефона */
  library: Library
  circles: Library[]
  /** мои игры (для копии в файл и счётчика) */
  games: Game[]
  sync: SyncState & { run?: (manual?: boolean) => void }
  /** Код из ссылки-приглашения: форма входа по коду открывается сразу и уже заполнена */
  invite?: string
  onOpenCircle: (id: string) => void
  onClose: () => void
  onDone: (msg: string) => void
}

type Form = 'login' | 'register' | 'create' | 'join' | 'rename' | 'trust' | 'code' | 'password' | 'deny' | 'recover' | null

const time = (t: number) => new Date(t).toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' })
/** Имя на табличке: длинное — мельче, чтобы влезло. */
const plateSize = (t: string) => (t.length <= 11 ? 17 : t.length <= 15 ? 14.5 : t.length <= 20 ? 12.5 : 11)
const gamesWord = (n: number) => plural(n, ['игра', 'игры', 'игр'])

/**
 * Профиль (как кабинет в «Избе»): своё отдельно от общего.
 * Не вошёл — вход или новый профиль. Вошёл — подпись, общие библиотеки, выход.
 * Внешний вид: кожаная папка (рисунок владельца): слева табличка с именем, справа карточки библиотек.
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
  const [sound, setSoundState] = useState(soundOn)
  const [tilt, setTiltState] = useState(tiltOn)
  const n = games.length
  const token = library.token
  const [access, setAccess] = useState<Access>()
  const [given, setGiven] = useState<{ code: string; expiresAt: number; name: string }>()
  const [trustHint, setTrustHint] = useState(false)
  useEffect(() => {
    if (!token) return
    let off = false
    // Без сети строк о доверенных просто нет, остальной профиль работает.
    cloud.access(token).then((a) => {
      if (off) return
      setAccess(a)
      // Напоминаем один раз и только тому, кому есть кого выбрать.
      if (!a.trusted.length && a.people.length && !localStorage.getItem('nastolki:trustHint')) {
        localStorage.setItem('nastolki:trustHint', '1')
        setTrustHint(true)
      }
    }, () => undefined)
    return () => { off = true }
  }, [token])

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
    <button type="button" className="pf-btn ghost" onClick={() => { setForm(null); setError('') }}>Назад</button>
  )

  const leaveForm = () => { setForm(null); setGiven(undefined); setError('') }
  const common = { busy, act, token: token ?? '', onBack: leaveForm }
  /** Единственному, кто мне доверяет, код выдаётся сразу, без списка. */
  const giveCode = () => {
    const only = !access?.owner && access?.trustedBy.length === 1 ? access.trustedBy[0] : undefined
    if (!only) return setForm('code')
    void act(async () => {
      setGiven(await cloud.helpCode(token!, { account: only.id }))
      setForm('code')
      return undefined
    })
  }

  const status = !signed
    ? null
    : sync.busy
      ? 'Синхронизирую…'
      : sync.error
        ? `Не получилось синхронизировать: ${sync.error}`
        : library.syncedAt
          ? `Всё в облаке · ${time(library.syncedAt)}`
          : 'Ещё не синхронизировано'

  // Папка: слева моя страница (табличка с именем), справа карточки общих библиотек.
  // На телефоне видна одна страница, вторая — свайпом или ярлыками внизу.
  const pager = useRef<HTMLDivElement>(null)
  const [page, setPage] = useState(0)
  const goPage = (n: number) => pager.current?.scrollTo({ left: n * pager.current.clientWidth, behavior: 'smooth' })
  // Первый раз папка сама чуть приоткрывает вторую страницу: видно, что её можно листать.
  const [peek] = useState(() => !invite && !localStorage.getItem('nastolki:folderHint'))
  useEffect(() => {
    if (peek) localStorage.setItem('nastolki:folderHint', '1')
  }, [peek])
  useEffect(() => {
    // По приглашению (уже вошёл) сразу открыта правая страница с кодом.
    if (invite && signed && pager.current) pager.current.scrollLeft = pager.current.clientWidth
  }, [invite, signed])

  const SLOTS = 3
  const shown = circles.slice(0, SLOTS)
  const extra = circles.slice(SLOTS)
  const freeSlot = shown.length < SLOTS

  const newCard = (
    <div className="fcard new">
      {form === 'create' ? (
        <form
          onSubmit={(e) => {
            e.preventDefault()
            void act(async () => {
              const c = await createCircle(db, cloud, circleName)
              setForm(null)
              return `«${c.name}» готова. Код: ${formatCode(c.code!)}`
            })
          }}
        >
          <input className="pf-in" value={circleName} onChange={(e) => { setCircleName(e.target.value); setError('') }} maxLength={40} placeholder="Семья, Друзья, Клуб…" aria-label="Название библиотеки" />
          <div className="row2">
            {back}
            <button type="submit" className="pf-btn" disabled={busy || !circleName.trim()}>{busy ? 'Создаю…' : 'Создать'}</button>
          </div>
        </form>
      ) : form === 'join' ? (
        <form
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
          <div className="pf-coderow">
            <input className="pf-in pf-codein" value={code} onChange={(e) => typeCode(e.target.value)} placeholder="ABCDE-FGHJK" autoCapitalize="characters" autoComplete="off" spellCheck={false} aria-label="Код библиотеки" />
            <button type="button" className="pf-link" onClick={pasteCode}>вставить</button>
          </div>
          <div className="row2">
            {back}
            <button type="submit" className="pf-btn" disabled={busy || code.replace(/[^a-z0-9]/gi, '').length < 10}>{busy ? 'Вхожу…' : 'Войти'}</button>
          </div>
        </form>
      ) : (
        <>
          <b>{circles.length ? 'Ещё библиотека' : 'Общая библиотека'}</b>
          <span>{signed ? 'Семья, друзья, клуб: у каждой свой код' : 'Сначала войди в профиль'}</span>
          {signed && (
            <div className="row2">
              <button type="button" className="pf-btn" onClick={() => setForm('create')}>Создать</button>
              <button type="button" className="pf-btn" onClick={() => setForm('join')}>По коду</button>
            </div>
          )}
        </>
      )}
    </div>
  )

  const confirmHint = confirm.startsWith('leave')
    ? 'Твои игры пропадут с её полок у остальных, их игры — с этого телефона.'
    : confirm.startsWith('rekey')
      ? 'Остальным нужно будет ввести новый код.'
      : confirm.startsWith('delete')
        ? 'Библиотека и код исчезнут. Свои игры у каждого останутся.'
        : confirm === 'logout'
          ? 'Игры профиля и общие библиотеки уберутся с этого телефона. В облаке всё останется.'
          : ''

  return (
    <div className="pfold" role="dialog" aria-label="Профиль">
      <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
      <div className="fpager" ref={pager} onScroll={(e) => setPage(Math.round(e.currentTarget.scrollLeft / e.currentTarget.clientWidth))}>
        <div className={peek ? 'fstrip peek' : 'fstrip'}>
          {/* Левая страница: я */}
          <section className="fpage l" aria-label="Мой профиль">
            <button type="button" className="fplate" disabled={!signed} onClick={() => setForm('rename')} aria-label={signed ? 'Изменить подпись' : undefined}>
              <span style={{ '--pl': `${plateSize(signed ? library.me ?? '' : 'Профиль')}px` } as React.CSSProperties}>{signed ? library.me : 'Профиль'}</span>
              {signed && <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="#5A2C0A" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M4 20h4L19 9l-4-4L4 16z" /></svg>}
            </button>
            <div className="fbody">
              {signed ? (
                form === 'rename' ? (
                  <form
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
                      <button type="submit" className="pf-btn" disabled={busy || !me.trim()}>Сохранить</button>
                    </div>
                  </form>
                ) : form === 'trust' && access ? (
                  <TrustForm {...common} access={access} onSaved={(a) => { setAccess(a); setTrustHint(false); leaveForm() }} />
                ) : form === 'code' && access ? (
                  <CodePage {...common} access={access} given={given} setGiven={setGiven} />
                ) : form === 'password' || form === 'deny' ? (
                  <PasswordForm key={form} {...common} deny={form === 'deny'} onSaved={leaveForm} />
                ) : (
                  <>
                    <div className="accrow">
                      <p>Логин: <b>{library.login}</b></p>
                      <button type="button" className="pf-link" onClick={() => setForm('password')}>Сменить пароль</button>
                    </div>
                    {!access?.reset && <p className="fline"><b>{n}</b> {gamesWord(n)} в профиле</p>}
                    {access && <AccessRows {...common} access={access} onChange={setAccess} onTrust={() => setForm('trust')} onCode={giveCode} onDeny={() => setForm('deny')} />}
                    {status && (
                      <div className="fsync">
                        <p className={sync.error ? 'pf-hint err' : 'pf-hint'}>{status}</p>
                        <button type="button" className="pf-link" disabled={sync.busy} onClick={() => sync.run?.(true)}>Обновить</button>
                      </div>
                    )}
                    <div className="facts">
                      <button type="button" className="pf-link" onClick={() => setForm('rename')}>Изменить подпись</button>
                      <button type="button" className="pf-link" onClick={save} disabled={!n}>Сохранить копию в файл</button>
                      {danger('logout', 'Выйти из профиля', 'Точно выйти? Нажми ещё раз', async () => (await logOut(db, cloud), 'Профиль на этом телефоне закрыт. Игры ждут в облаке'), true)}
                    </div>
                  </>
                )
              ) : form === 'recover' ? (
                <RecoverForm {...common} login={login} onBack={() => { setForm('login'); setError('') }} onEntered={() => afterAuth('Новый пароль сохранён.')} />
              ) : form === 'login' || form === 'register' ? (
                <form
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
                  {invite && <p className="pf-hint">Чтобы войти в общую библиотеку по коду, сначала войди в профиль.</p>}
                  {form === 'register' && field('Имя на твоих играх', me, setMe, { maxLength: 30, placeholder: 'Например: Аня, Родители' })}
                  {field('Логин', login, setLogin, { autoCapitalize: 'none', autoComplete: 'username', spellCheck: false, maxLength: 30 })}
                  {field('Пароль', password, setPassword, { type: 'password', autoComplete: form === 'login' ? 'current-password' : 'new-password' })}
                  {form === 'register' && <p className="pf-hint">Почта не нужна. Забудешь пароль, поможет человек, которого выберешь в профиле.</p>}
                  <div className="row2">
                    {back}
                    <button type="submit" className="pf-btn" disabled={busy || login.trim().length < 3 || password.length < (form === 'register' ? 6 : 1)}>
                      {busy ? '…' : form === 'login' ? 'Войти' : 'Создать'}
                    </button>
                  </div>
                  {form === 'login' && <button type="button" className="pf-link" onClick={() => { setForm('recover'); setError('') }}>Не могу войти</button>}
                </form>
              ) : (
                <>
                  <p className="fabout">Профиль хранит твои игры в облаке: войдёшь с любого телефона — они на месте.</p>
                  <p className="fabout">Общая библиотека (семья, друзья) — отдельно, по коду. На её полках игры всех, кто в ней, а твои остаются твоими.</p>
                  <div className="row2">
                    <button type="button" className="pf-btn" onClick={() => setForm('login')}>Войти</button>
                    <button type="button" className="pf-btn ghost" onClick={() => setForm('register')}>Создать профиль</button>
                  </div>
                  <button type="button" className="pf-link" onClick={save} disabled={!n}>Сохранить копию в файл</button>
                </>
              )}
              {!form && (
                <div className="ticks">
                  <InkCheck label="Звук" on={sound} onToggle={() => { setSound(!sound); setSoundState(!sound) }} />
                  {tiltNeedsAsk() && <InkCheck label="Наклон" on={tilt} onToggle={() => void setTilt(!tilt).then(setTiltState)} />}
                </div>
              )}
            </div>
          </section>

          {/* Правая страница: карточки общих библиотек */}
          <section className="fpage r" aria-label="Общие библиотеки">
            {Array.from({ length: SLOTS }, (_, i) => {
              const c = shown[i]
              if (!c) return i === shown.length ? <div className="fslot" key="new">{newCard}</div> : <div className="fslot" key={i} />
              return (
                <div className="fslot" key={c.id}>
                  <div className="fcard">
                    <div className="fhead">
                      <button type="button" className="fname" onClick={() => onOpenCircle(c.id)}>
                        <b>{c.name}</b>
                        <span>{c.members?.length ? c.members.map((m) => m.name).join(', ') : 'участники появятся после обмена'}</span>
                      </button>
                      <button type="button" className="pf-link fopen" onClick={() => onOpenCircle(c.id)}>Полки ›</button>
                    </div>
                    <div className="facts inline">
                      {c.gone ? (
                        <p className="pf-hint err">Код больше не действует</p>
                      ) : (
                        <>
                          <button type="button" className="fcode" onClick={() => copyCode(c.code!)} aria-label="Скопировать код">
                            {copied === c.code ? 'Скопировано ✓' : formatCode(c.code!)}
                          </button>
                          <button type="button" className="pf-link" onClick={() => shareCode(c)}>Поделиться</button>
                        </>
                      )}
                    </div>
                    <div className="facts inline">
                      {danger(`leave:${c.id}`, 'Выйти', 'Точно выйти?', async () => (await leaveCircle(db, cloud, c), `Ты больше не в «${c.name}». Твои игры на месте`))}
                      {c.admin && !c.gone && danger(`rekey:${c.id}`, 'Новый код', 'Точно?', async () => `Новый код: ${formatCode(await rekeyCircle(db, cloud, c))}`)}
                      {c.admin && danger(`delete:${c.id}`, 'Удалить', 'Удалить для всех?', async () => (await deleteCircle(db, cloud, c), `«${c.name}» удалена. Свои игры у всех на месте`), true)}
                    </div>
                  </div>
                </div>
              )
            })}
          </section>
        </div>
      </div>

      <button
        type="button"
        className={'fturn ' + (page === 0 ? 'next' : 'prev')}
        aria-label={page === 0 ? 'Перелистнуть: общие библиотеки' : 'Перелистнуть: мой профиль'}
        onClick={() => goPage(page === 0 ? 1 : 0)}
      >
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="#F6D58E" strokeWidth="2.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={page === 0 ? 'M9 5l7 7-7 7' : 'M15 5l-7 7 7 7'} /></svg>
      </button>
      <nav className="ftabs" aria-label="Страницы папки">
        <button type="button" aria-pressed={page === 0} onClick={() => goPage(0)}>Я</button>
        <button type="button" aria-pressed={page === 1} onClick={() => goPage(1)}>Общие библиотеки{circles.length ? ` · ${circles.length}` : ''}</button>
      </nav>
      {(error || confirmHint || (trustHint && !form)) && <p className={error ? 'fmsg err' : 'fmsg'}>{error || confirmHint || 'Забудешь пароль, поможет тот, кого ты выберешь'}</p>}
      {(extra.length > 0 || !freeSlot) && (
        <div className="fmore">
          {extra.map((c) => (
            <button type="button" key={c.id} className="pf-link" onClick={() => onOpenCircle(c.id)}>{c.name}</button>
          ))}
          {!freeSlot && signed && form !== 'create' && form !== 'join' && (
            <>
              <button type="button" className="pf-link" onClick={() => setForm('create')}>Создать ещё</button>
              <button type="button" className="pf-link" onClick={() => setForm('join')}>Войти по коду</button>
            </>
          )}
          {!freeSlot && (form === 'create' || form === 'join') && newCard}
        </div>
      )}
      <p className="pf-ver">Версия от {new Date(__BUILD__).toLocaleString('ru-RU', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })}</p>
    </div>
  )
}
