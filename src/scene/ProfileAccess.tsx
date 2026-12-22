import { useState, type ReactNode } from 'react'
import { db } from '../data/db'
import { recoverAccess, type Access } from '../data/sync'
import { formatCode } from '../server/api'
import { cloud } from '../useSync'
import { InkCheck } from './InkCheck'

/** Вход и пароль в профиле (владелец, 22.12): доверенные, код на час, новый пароль. Экраны одни и те же на сайте и в APK. */

const MIN = 6
const hm = (t: number) => new Date(t).toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' })
const names = (list: { name: string }[]) => list.map((p) => p.name).join(', ')
const day = (t: number) =>
  new Date(t).toDateString() === new Date().toDateString() ? 'сегодня' : new Date(t).toLocaleDateString('ru-RU', { day: 'numeric', month: 'long' })

type Act = (fn: () => Promise<string | undefined>) => Promise<void>
interface Common {
  busy: boolean
  act: Act
  token: string
  onBack: () => void
}

const Field = ({ label, value, set, code, ...extra }: { label: string; value: string; set: (v: string) => void; code?: boolean } & Omit<React.InputHTMLAttributes<HTMLInputElement>, 'value' | 'onChange'>) => (
  <label className="pf-field">
    <span>{label}</span>
    <input className={code ? 'pf-codein' : undefined} value={value} onChange={(e) => set(e.target.value)} {...extra} />
  </label>
)

/** Лист с формой: слева «Назад», справа главное действие. */
const Form = ({ title, busy, ready, submit, onBack, onSubmit, children }: { title: string; busy: boolean; ready: boolean; submit: string; onBack: () => void; onSubmit: () => void; children: ReactNode }) => (
  <form
    className="acc"
    onSubmit={(e) => {
      e.preventDefault()
      onSubmit()
    }}
  >
    <h3>{title}</h3>
    {children}
    <div className="row2">
      <button type="button" className="pf-btn ghost" onClick={onBack}>Назад</button>
      <button type="submit" className="pf-btn" disabled={busy || !ready}>{busy ? '…' : submit}</button>
    </div>
  </form>
)

/** Строки на странице «Я»: отметка о сбросе, кто поможет мне, кому помогаю я. */
export function AccessRows({ access, busy, act, token, onChange, onTrust, onCode, onDeny }: Pick<Common, 'busy' | 'act' | 'token'> & {
  access: Access
  onChange: (a: Access) => void
  onTrust: () => void
  onCode: () => void
  onDeny: () => void
}) {
  const { reset, trusted, trustedBy, owner } = access
  return (
    <>
      {reset && (
        <div className="accnote">
          <p>
            <b>Пароль сброшен</b> {day(reset.at)} в {hm(reset.at)}.
            {reset.by && <><br />Чей код: {reset.by}.</>}
          </p>
          <div className="row2">
            {reset.canDeny && <button type="button" className="pf-link red" disabled={busy} onClick={onDeny}>Это не я</button>}
            <button
              type="button"
              className="pf-link"
              disabled={busy}
              onClick={() => void act(async () => {
                await cloud.accessSeen(token)
                onChange({ ...access, reset: undefined })
                return undefined
              })}
            >
              Понятно
            </button>
          </div>
        </div>
      )}
      <div className="accrow">
        <p>Кто поможет войти: <b>{trusted.length ? names(trusted) : 'никто'}</b></p>
        <button type="button" className="pf-link" onClick={onTrust}>{trusted.length ? 'Изменить' : 'Выбрать'}</button>
      </div>
      {(trustedBy.length > 0 || owner) && (
        <div className="accrow">
          <p>
            {trustedBy.length === 0 ? 'Помочь войти по логину' : trustedBy.length === 1 ? <><b>{trustedBy[0].name}</b> доверяет тебе вход</> : <>Тебе доверяют вход: <b>{names(trustedBy)}</b></>}
          </p>
          <button type="button" className="pf-link" onClick={onCode}>Дать код</button>
        </div>
      )}
    </>
  )
}

export function TrustForm({ access, busy, act, token, onBack, onSaved }: Common & { access: Access; onSaved: (a: Access) => void }) {
  const [picked, setPicked] = useState(() => access.trusted.map((p) => p.id))
  if (!access.people.length)
    return (
      <div className="acc">
        <h3>Кто поможет войти</h3>
        <p className="fabout">Выбрать можно людей из твоих общих библиотек. Пока там никого нет: создай библиотеку или войди по коду на соседней странице.</p>
        <div className="row2"><button type="button" className="pf-btn ghost" onClick={onBack}>Назад</button></div>
      </div>
    )
  const toggle = (id: string) => setPicked((l) => (l.includes(id) ? l.filter((x) => x !== id) : l.length < 2 ? [...l, id] : l))
  return (
    <Form title="Кто поможет войти" busy={busy} ready submit="Сохранить" onBack={onBack} onSubmit={() => void act(async () => void onSaved(await cloud.trust(token, picked)))}>
      <p className="fabout">Если забудешь пароль, этот человек даст тебе код. С кодом можно открыть твой профиль, поэтому выбирай, кому доверяешь.</p>
      <div className="acclist">
        {access.people.map((p) => (
          <div key={p.id}>
            <InkCheck label={p.name} on={picked.includes(p.id)} onToggle={() => toggle(p.id)} />
            <small>{p.libraries.join(', ') || 'уже не в твоих библиотеках'}</small>
          </div>
        ))}
      </div>
      <p className="pf-hint">Одного или двух. Передумать можно в любой день.</p>
    </Form>
  )
}

interface Given {
  code: string
  expiresAt: number
  name: string
}

/** «Дать код»: единственному доверившемуся — сразу, иначе сначала выбор; у хозяина приложения ещё и по логину. */
export function CodePage({ access, busy, act, token, given, setGiven, onBack }: Common & { access: Access; given?: Given; setGiven: (g: Given) => void }) {
  const [login, setLogin] = useState('')
  const [copied, setCopied] = useState(false)
  const give = (who: { account: string } | { login: string }) => void act(async () => void setGiven(await cloud.helpCode(token, who)))
  if (given) {
    const share = async () => {
      const text = `Код для входа в «Настолки»: ${formatCode(given.code)}\nДействует до ${hm(given.expiresAt)}, один раз. На экране входа нажми «Не могу войти».`
      if (navigator.share) {
        try {
          return await navigator.share({ text })
        } catch (e) {
          if ((e as Error).name === 'AbortError') return
        }
      }
      await navigator.clipboard?.writeText(text).then(() => setCopied(true), () => undefined)
    }
    return (
      <div className="acc">
        <h3>Код для входа</h3>
        <p className="fline">Кому: <b>{given.name}</b></p>
        <div className="acccode">{formatCode(given.code)}</div>
        <p className="fabout">Лучше продиктовать голосом: так точно знаешь, что просит {given.name}.</p>
        <p className="pf-hint">Действует до {hm(given.expiresAt)} и только один раз. Новый код отменит этот.</p>
        <div className="row2">
          <button type="button" className="pf-btn ghost" onClick={() => void share()}>{copied ? 'Скопировано ✓' : 'Поделиться'}</button>
          <button type="button" className="pf-btn" onClick={onBack}>Готово</button>
        </div>
      </div>
    )
  }
  const rows = access.trustedBy.map((p) => (
    <div className="accrow" key={p.id}>
      <p><b>{p.name}</b> доверяет тебе вход</p>
      <button type="button" className="pf-link" disabled={busy} onClick={() => give({ account: p.id })}>Дать код</button>
    </div>
  ))
  if (!access.owner)
    return (
      <div className="acc">
        <h3>Дать код</h3>
        {rows}
        <div className="row2"><button type="button" className="pf-btn ghost" onClick={onBack}>Назад</button></div>
      </div>
    )
  return (
    <Form title="Дать код" busy={busy} ready={login.trim().length >= 3} submit="Дать код" onBack={onBack} onSubmit={() => give({ login })}>
      {rows}
      {rows.length > 0 && <hr />}
      <p className="fabout">Человек никого не выбрал? Дай код по его логину. Если доверенный у него есть, приложение отправит к нему.</p>
      <Field label="Логин" value={login} set={setLogin} autoCapitalize="none" autoComplete="off" spellCheck={false} maxLength={30} />
    </Form>
  )
}

export function PasswordForm({ deny, busy, act, token, onBack, onSaved }: Common & { deny: boolean; onSaved: () => void }) {
  const [old, setOld] = useState('')
  const [next, setNext] = useState('')
  const save = () => void act(async () => {
    if (deny) await cloud.denyReset(token, next)
    else await cloud.changePassword(token, old, next)
    onSaved()
    return 'Новый пароль сохранён'
  })
  return (
    <Form title={deny ? 'Это не я' : 'Сменить пароль'} busy={busy} ready={next.length >= MIN && (deny || !!old)} submit="Сохранить" onBack={onBack} onSubmit={save}>
      {deny
        ? <p className="fabout">Задай новый пароль. Профиль закроется на всех остальных телефонах, а тот, кто дал код, больше не сможет его дать.</p>
        : <Field label="Старый пароль" value={old} set={setOld} type="password" autoComplete="current-password" />}
      <Field label="Новый пароль" value={next} set={setNext} type="password" autoComplete="new-password" />
      {!deny && <p className="pf-hint">Другие телефоны выйдут из профиля.</p>}
    </Form>
  )
}

export function RecoverForm({ login: typed, busy, act, onBack, onEntered }: Omit<Common, 'token'> & { login: string; onEntered: () => Promise<string> }) {
  const [login, setLogin] = useState(typed)
  const [code, setCode] = useState('')
  const [next, setNext] = useState('')
  const ready = login.trim().length >= 3 && code.replace(/[^a-z0-9]/gi, '').length === 10 && next.length >= MIN
  return (
    <Form
      title="Не могу войти"
      busy={busy}
      ready={ready}
      submit="Войти"
      onBack={onBack}
      onSubmit={() => void act(async () => {
        await recoverAccess(db, cloud, login, code, next)
        return onEntered()
      })}
    >
      <p className="fabout">Код даст человек, которому ты доверяешь вход. Если такого нет, спроси того, кто дал тебе «Настолки».</p>
      <Field label="Логин" value={login} set={setLogin} autoCapitalize="none" autoComplete="username" spellCheck={false} maxLength={30} />
      <Field label="Код" value={code} set={setCode} code placeholder="ABCDE-FGHJK" autoCapitalize="characters" autoComplete="off" spellCheck={false} />
      <Field label="Новый пароль" value={next} set={setNext} type="password" autoComplete="new-password" />
    </Form>
  )
}
