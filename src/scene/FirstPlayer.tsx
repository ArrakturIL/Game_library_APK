import { play } from '../sound'
import { useCallback, useEffect, useRef, useState, type CSSProperties } from 'react'
import { createPortal } from 'react-dom'
import { animate, motion, useMotionValue } from 'motion/react'
import { useGrow } from './toolGrow'
import { MEEPLE_COLORS, TEAM_COLORS, clockwise, cryptoRnd, pickOrder, pickTeams, spinPath, type PickMode } from '../data/firstPlayer'
import token from '../assets/scene/first_token.webp'

interface Pt { id: number; x: number; y: number; color: string }
type Phase = 'wait' | 'spin' | 'done'

/** Пауза, потом видимый отсчёт 3-2-1, потом лампа (как в APK). */
const ARM_MS = 350
const COUNT_MS = 600
const isIOS = typeof navigator !== 'undefined' && /iP(hone|ad|od)/.test(navigator.userAgent)
/** Лампа щёлкает от мипла к миплу, чем ближе к концу, тем выше. */
const step = (i: number, of: number) => play('CLICK', 0.2, 0.85 + (0.45 * i) / Math.max(1, of))
const buzz = (ms: number) => {
  try { navigator.vibrate?.(ms) } catch { /* iPhone не умеет */ }
}

const MODES: [PickMode, string][] = [['first', 'Первый'], ['order', 'Порядок'], ['teams', 'Команды']]
const TITLES: Record<PickMode, string> = { first: 'Кто ходит первым?', order: 'Порядок хода', teams: 'Делимся на команды' }

/**
 * «Кто первый»: все кладут палец на сукно, под каждым пальцем встаёт мипл своего цвета.
 * После отсчёта 3-2-1 без изменений свет лампы обегает миплы и останавливается на одном.
 * Тот же жест раздаёт порядок хода и делит на команды.
 */
export function FirstPlayer({ onClose }: { onClose: () => void }) {
  const [mode, setMode] = useState<PickMode>('first')
  const [teams, setTeams] = useState(2)
  const [pts, setPts] = useState<Pt[]>([])
  const [phase, setPhase] = useState<Phase>('wait')
  const [lit, setLit] = useState<number | null>(null)
  const [winner, setWinner] = useState<number | null>(null)
  const [order, setOrder] = useState<number[]>([])
  const [shown, setShown] = useState(0)
  const [team, setTeam] = useState<number[]>([])
  const [count, setCount] = useState(0)
  const live = useRef(new Set<number>())
  const timers = useRef<number[]>([])
  const arm = useRef<number | undefined>(undefined)
  const root = useRef<HTMLDivElement>(null)
  const st = useRef({ phase, pts, mode, teams })
  useEffect(() => {
    st.current = { phase, pts, mode, teams }
  }, [phase, pts, mode, teams])

  const clearTimers = () => {
    timers.current.forEach((t) => window.clearTimeout(t))
    timers.current = []
    window.clearTimeout(arm.current)
  }
  const later = (fn: () => void, ms: number) => timers.current.push(window.setTimeout(fn, ms))

  const reset = useCallback(() => {
    clearTimers()
    setCount(0)
    setPhase('wait')
    setLit(null)
    setWinner(null)
    setOrder([])
    setShown(0)
    setTeam([])
    setPts((p) => p.filter((x) => live.current.has(x.id)))
  }, [])

  useEffect(() => clearTimers, [])

  const decide = useCallback(() => {
    const { pts: ps, mode: m, teams: k } = st.current
    if (ps.length < 2) return
    setPhase('spin')
    buzz(15)
    const cx = ps.reduce((s, p) => s + p.x, 0) / ps.length
    const cy = ps.reduce((s, p) => s + p.y, 0) / ps.length
    const ring = clockwise(ps, cx, cy)
    if (m === 'teams') {
      // цвета мелькают, потом встают командами
      let t = 0
      for (let i = 0; i < 9; i++) {
        t += 60 + i * 25
        later(() => { setTeam(pickTeams(ps.length, k)); step(i, 9); buzz(8) }, t)
      }
      const final = pickTeams(ps.length, k)
      later(() => { setTeam(final); setPhase('done'); play('COINS', 0.42); buzz(70) }, t + 300)
      return
    }
    const ord = pickOrder(ps.length)
    const w = ord[0]
    const path = spinPath(ps.length, ring.indexOf(w), 10 + Math.floor(cryptoRnd() * ps.length))
    let t = 0
    path.forEach(([pos, d], i) => {
      t += d
      later(() => { setLit(ring[pos]); step(i, path.length); buzz(6) }, t)
    })
    later(() => {
      setWinner(w)
      setPhase('done')
      play('COINS', 0.42)
      buzz(90)
      if (m === 'order') {
        setOrder(ord)
        ord.forEach((_, i) => later(() => { setShown(i + 1); if (i) step(i, ord.length) }, 250 + i * 280))
      }
    }, t + 350)
  }, [])

  const rearm = useCallback(() => {
    window.clearTimeout(arm.current)
    setCount(0)
    if (st.current.phase !== 'wait' || live.current.size < 2) return
    const tick = (n: number) => {
      setCount(n)
      if (!n) return decide()
      play('CLICK', 0.22, 0.8 + (3 - n) * 0.12)
      buzz(7)
      arm.current = window.setTimeout(tick, COUNT_MS, n - 1)
    }
    arm.current = window.setTimeout(tick, ARM_MS, 3)
  }, [decide])

  // Пальцы: pointer-события, по одному миплу на касание. Кнопки работают как обычно.
  useEffect(() => {
    const el = root.current
    if (!el) return
    const onTable = (e: Event) => !(e.target as HTMLElement).closest('button')
    const down = (e: PointerEvent) => {
      if (!onTable(e)) return
      e.preventDefault()
      if (st.current.phase === 'done' && live.current.size === 0) {
        // новая раздача: первый палец после итога всё сбрасывает
        clearTimers()
        setPhase('wait'); setLit(null); setWinner(null); setOrder([]); setShown(0); setTeam([])
        st.current.phase = 'wait'
        setPts([])
      }
      if (st.current.phase !== 'wait') return
      live.current.add(e.pointerId)
      setPts((p) => {
        const used = new Set(p.map((x) => x.color))
        const color = MEEPLE_COLORS.find((c) => !used.has(c)) ?? MEEPLE_COLORS[p.length % MEEPLE_COLORS.length]
        return [...p, { id: e.pointerId, x: e.clientX, y: e.clientY, color }]
      })
      buzz(5)
      window.setTimeout(rearm, 0)
    }
    const move = (e: PointerEvent) => {
      if (!live.current.has(e.pointerId) || st.current.phase !== 'wait') return
      setPts((p) => p.map((x) => (x.id === e.pointerId ? { ...x, x: e.clientX, y: e.clientY } : x)))
    }
    const up = (e: PointerEvent) => {
      if (!live.current.delete(e.pointerId)) return
      // после старта жеребьёвки миплы остаются на сукне, даже если палец убрали
      if (st.current.phase !== 'wait') return
      setPts((p) => p.filter((x) => x.id !== e.pointerId))
      window.setTimeout(rearm, 0)
    }
    // iPhone: без этого долгий палец вызывает лупу и выделение, а мультитач уходит в масштаб
    const touch = (e: TouchEvent) => { if (onTable(e)) e.preventDefault() }
    el.addEventListener('pointerdown', down)
    el.addEventListener('pointermove', move)
    el.addEventListener('pointerup', up)
    el.addEventListener('pointercancel', up)
    el.addEventListener('touchstart', touch, { passive: false })
    el.addEventListener('touchmove', touch, { passive: false })
    return () => {
      el.removeEventListener('pointerdown', down)
      el.removeEventListener('pointermove', move)
      el.removeEventListener('pointerup', up)
      el.removeEventListener('pointercancel', up)
      el.removeEventListener('touchstart', touch)
      el.removeEventListener('touchmove', touch)
    }
  }, [rearm])

  const switchMode = (m: PickMode) => {
    if (m === 'teams' && mode === 'teams') setTeams((k) => (k >= 4 ? 2 : k + 1))
    setMode(m)
    reset()
  }

  const grow = useGrow()
  const spot = phase === 'wait' ? null : lit ?? winner
  const sp = spot !== null ? pts[spot] : undefined
  // луч лампы плывёт от мипла к миплу пружиной, а не прыгает
  const lx = useMotionValue(window.innerWidth / 2)
  const ly = useMotionValue(window.innerHeight / 2)
  const spotOn = !!sp && mode !== 'teams' && !(mode === 'order' && phase === 'done')
  const tx = sp?.x
  const ty = sp ? sp.y - 30 : undefined
  const first = useRef(true)
  useEffect(() => {
    if (tx === undefined || ty === undefined) {
      first.current = true
      return
    }
    if (first.current) {
      first.current = false
      lx.set(window.innerWidth / 2)
      ly.set(window.innerHeight / 2)
    }
    const o = { type: 'spring', stiffness: 520, damping: 34, mass: 0.6 } as const
    const a = animate(lx, tx, o)
    const b = animate(ly, ty, o)
    return () => { a.stop(); b.stop() }
  }, [tx, ty, lx, ly])
  const n = pts.length
  const hint =
    phase === 'spin' ? (mode === 'teams' ? 'Делим…' : 'Лампа выбирает…')
    : phase === 'done' ? 'Коснись сукна — разыграть заново'
    : n === 0 ? 'Все кладут по пальцу на сукно'
    : n === 1 ? 'Ждём остальных…'
    : 'Держите пальцы…'

  return createPortal(
    <motion.div {...grow} id="fp" ref={root} className={`ph-${phase} md-${mode}`} role="dialog" aria-label={TITLES[mode]}>
      <motion.div className="lamp" animate={{ opacity: spotOn ? 0 : 1 }} transition={{ duration: 0.35 }} />
      <motion.div className="spot" style={{ x: lx, y: ly }} initial={false} animate={{ opacity: spotOn ? 1 : 0 }} transition={{ duration: 0.3 }} />
      <div className="top">
        <div className="plate">{TITLES[mode]}</div>
        <button type="button" className="pclose" aria-label="Закрыть" onClick={onClose}>×</button>
        <div className="modes" role="tablist">
          {MODES.map(([m, label]) => (
            <button key={m} type="button" role="tab" aria-selected={mode === m} onClick={() => switchMode(m)}>
              {label}{m === 'teams' && mode === 'teams' ? ` ×${teams}` : ''}
            </button>
          ))}
        </div>
      </div>
      {pts.map((p, i) => {
        const color = mode === 'teams' && team.length ? TEAM_COLORS[team[i]] : p.color
        const won = mode !== 'teams' && winner === i
        const out = phase === 'done' && mode === 'first' && winner !== i
        const num = mode === 'order' && order.length ? order.indexOf(i) : -1
        return (
          <div
            key={p.id}
            className={`mp${lit === i && phase === 'spin' ? ' lit' : ''}${won ? ' won' : ''}${out ? ' out' : ''}`}
            style={{ left: p.x, top: p.y, ['--c' as string]: color } as CSSProperties}
          >
            {won && (
              <>
                <motion.i className="burst" initial={{ scale: 0.2, opacity: 0.9 }} animate={{ scale: 3.2, opacity: 0 }} transition={{ duration: 0.9, ease: 'easeOut' }} />
                {Array.from({ length: 12 }, (_, k) => {
                  const a = (k / 12) * Math.PI * 2
                  const r = 90 + (k % 3) * 22
                  return (
                    <motion.i
                      key={k}
                      className="spark"
                      initial={{ x: 0, y: -60, scale: 1, opacity: 1 }}
                      animate={{ x: Math.cos(a) * r, y: -60 + Math.sin(a) * r, scale: 0.2, opacity: 0 }}
                      transition={{ duration: 0.85 + (k % 4) * 0.08, ease: [0.1, 0.8, 0.3, 1] }}
                    />
                  )
                })}
              </>
            )}
            {won && mode === 'first' && <img className="tok" src={token} alt="" />}
            <span className="fig"><i /></span>
            {num >= 0 && num < shown && <b className="num">{num + 1}</b>}
          </div>
        )
      })}
      {count > 0 && <b key={count} className="cnt" aria-live="polite">{count}</b>}
      <div className="hint">
        {hint}
        {phase === 'wait' && n === 0 && isIOS && <small>на iPhone — до 5 пальцев одновременно</small>}
      </div>
      {phase === 'done' && (
        <button type="button" className="again" onClick={() => { setPts([]); live.current.clear(); reset() }}>Ещё раз</button>
      )}
    </motion.div>,
    document.body,
  )
}
