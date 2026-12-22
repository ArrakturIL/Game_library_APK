import { play } from '../sound'
import { useCallback, useEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { motion, useMotionValue } from 'motion/react'
import { useGrow } from './passage'
import { MEEPLE_COLORS, TEAM_COLORS, clockwise, cryptoRnd, pickOrder, pickTeams, type PickMode } from '../data/firstPlayer'
import { COUNT_BEATS, LampRun, lampWay, type Point } from '../data/lampRun'
import { FingerMeeple } from './FingerMeeple'

interface Pt { id: number; x: number; y: number; color: string }
type Phase = 'wait' | 'spin' | 'done'

/** Пауза, потом видимый отсчёт 3-2-1, потом лампа (как в APK). */
const ARM_MS = 350
const isIOS = typeof navigator !== 'undefined' && /iP(hone|ad|od)/.test(navigator.userAgent)
/** Лампа щёлкает от мипла к миплу, чем ближе к концу, тем выше. */
const step = (i: number, of: number, loud = 0.2) => play('CLICK', loud, 0.85 + (0.45 * i) / Math.max(1, of))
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
  // Лампа едет сама по себе, кадр за кадром: React знает только, над кем она сейчас.
  const lampAt = useRef<Point | null>(null)
  const watchers = useRef(new Set<() => void>())
  const run = useRef(0)
  const lx = useMotionValue(0)
  const ly = useMotionValue(0)
  const lamp = useCallback(() => lampAt.current, [])
  const onLamp = useCallback((f: () => void) => { watchers.current.add(f); return () => void watchers.current.delete(f) }, [])
  const shine = useCallback((at: Point | null) => {
    lampAt.current = at
    if (at) { lx.set(at.x); ly.set(at.y) }
    watchers.current.forEach((f) => f())
  }, [lx, ly])
  const root = useRef<HTMLDivElement>(null)
  const st = useRef({ phase, pts, mode, teams })
  useEffect(() => {
    st.current = { phase, pts, mode, teams }
  }, [phase, pts, mode, teams])

  const clearTimers = () => {
    timers.current.forEach((t) => window.clearTimeout(t))
    timers.current = []
    window.clearTimeout(arm.current)
    cancelAnimationFrame(run.current)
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
    shine(null)
    setPts((p) => p.filter((x) => live.current.has(x.id)))
  }, [shine])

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
      // Тасуем, как карты: быстрый шелест, который выдыхается.
      let t = 0
      for (let i = 0; i < 11; i++) {
        t += 45 + 3.2 * i * i + cryptoRnd() * 18
        later(() => { setTeam(pickTeams(ps.length, k)); step(i, 11, 0.24 - 0.01 * i); buzz(8) }, t)
      }
      later(() => { setTeam(pickTeams(ps.length, k)); setPhase('done'); play('COINS', 0.42); buzz(70) }, t + 420)
      return
    }
    const ord = pickOrder(ps.length)
    const miss = (0.2 + 0.24 * cryptoRnd()) * (cryptoRnd() < 0.5 ? 1 : -1)
    const way = new LampRun(ps.length, ring.indexOf(ord[0]), Math.max(2, Math.floor(11 / ps.length)), miss)
    const stops = ring.map((i) => ({ x: ps[i].x, y: ps[i].y - 30 }))
    const done = () => {
      setWinner(ord[0])
      setPhase('done')
      play('COINS', 0.42)
      buzz(90)
      if (m !== 'order') return
      setOrder(ord)
      let t = 0
      ord.forEach((_, i) => {
        t += (i ? Math.max(150, 330 - i * 28) : 320) + cryptoRnd() * 50
        later(() => { setShown(i + 1); if (i) step(i, ord.length) }, t)
      })
    }
    let from = 0
    let near = -1
    const roll = (now: number) => {
      from ||= now
      const t = (now - from) / 1000
      shine(lampWay(stops, way.at(t)))
      if (ring[way.nearest(t)] !== near) {
        near = ring[way.nearest(t)]
        // Быстрые проходы едва тикают, последние медленные падают, как капли.
        const slow = 1 / (1 + Math.abs(way.speed(t)) * 0.35)
        setLit(near)
        play('CLICK', 0.12 + 0.2 * slow, 0.85 + 0.5 * slow)
        buzz(6)
      }
      if (t < way.length) run.current = requestAnimationFrame(roll)
      else later(done, 120)
    }
    run.current = requestAnimationFrame(roll)
  }, [shine])

  const rearm = useCallback(() => {
    window.clearTimeout(arm.current)
    setCount(0)
    if (st.current.phase !== 'wait' || live.current.size < 2) return
    const tick = (n: number) => {
      setCount(n)
      if (!n) return decide()
      play('CLICK', 0.22, 0.8 + (3 - n) * 0.12)
      buzz(7)
      arm.current = window.setTimeout(tick, COUNT_BEATS[3 - n], n - 1)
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
        shine(null)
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
  }, [rearm, shine])

  const switchMode = (m: PickMode) => {
    if (m === 'teams' && mode === 'teams') setTeams((k) => (k >= 4 ? 2 : k + 1))
    setMode(m)
    reset()
  }

  const grow = useGrow()
  const spot = phase === 'wait' ? null : lit ?? winner
  const spotOn = spot !== null && mode !== 'teams' && !(mode === 'order' && phase === 'done')
  const n = pts.length
  const hint =
    phase === 'spin' ? (mode === 'teams' ? 'Делим…' : 'Лампа выбирает…')
    : phase === 'done' ? 'Коснись сукна — разыграть заново'
    : n === 0 ? 'Все кладут по пальцу на сукно'
    : n === 1 ? 'Ждём остальных…'
    : 'Держите пальцы…'

  return createPortal(
    <motion.div {...grow} id="fp" ref={root} className={`ph-${phase} md-${mode}`} role="dialog" aria-label={TITLES[mode]}>
      <div className="tfelt" />
      <motion.div className="dusk" initial={false} animate={{ opacity: spotOn ? 1 : 0 }} transition={{ duration: 0.42 }}><motion.div className="spot" style={{ x: lx, y: ly }} /></motion.div>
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
        const num = mode === 'order' && order.length ? order.indexOf(i) : -1
        return (
          <FingerMeeple
            key={p.id}
            at={p}
            color={color}
            waiting={phase === 'wait'}
            lit={lit === i && phase === 'spin'}
            won={mode !== 'teams' && winner === i}
            out={phase === 'done' && mode === 'first' && winner !== i}
            coin={mode === 'first'}
            lamp={lamp}
            onLamp={onLamp}
            number={num >= 0 && num < shown ? num + 1 : undefined}
          />
        )
      })}
      {count > 0 && <b key={count} className={count === 1 ? 'cnt last' : 'cnt'} style={{ animationDuration: `${COUNT_BEATS[3 - count] * 0.95}ms` }} aria-live="polite">{count}</b>}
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
