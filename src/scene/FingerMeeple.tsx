import { useEffect, useRef, useState, type CSSProperties } from 'react'
import { animate, motion, useMotionValue, useTransform } from 'motion/react'
import token from '../assets/scene/first_token.webp'
import type { Point } from '../data/lampRun'

/** Пружина Compose: доля затухания и жёсткость при массе 1. */
const spring = (ratio: number, stiffness: number, velocity?: number) => ({ type: 'spring', stiffness, damping: 2 * ratio * Math.sqrt(stiffness), velocity, restDelta: 0.01 }) as const
/** Точек в секунду за секунду. */
const GRAVITY = 1500

interface Spark { angle: number; push: number; size: number; life: number }

function burst(g: CanvasRenderingContext2D, sparks: Spark[], t: number) {
  g.clearRect(-180, -260, 360, 360)
  if (t <= 0 || t >= 1) return
  const wave = 1 - (1 - Math.min(1, t / 0.5)) ** 2
  if (wave < 1) {
    g.globalAlpha = 0.8 * (1 - wave)
    g.strokeStyle = '#FFE3A3'
    g.lineWidth = 4 - 3 * wave
    g.beginPath()
    g.arc(0, -60, 50 * (0.2 + 2.6 * wave), 0, 7)
    g.stroke()
  }
  for (const s of sparks) {
    const k = t / s.life
    if (k >= 1) continue
    const way = s.push * (1 - (1 - k) ** 2) * 0.62
    const x = Math.cos(s.angle) * way
    const y = -60 + Math.sin(s.angle) * way + 150 * k * k
    const r = s.size * (1 - 0.7 * k) * 2
    const glow = g.createRadialGradient(x, y, 0, x, y, r)
    glow.addColorStop(0, '#FFF6D8')
    glow.addColorStop(0.5, '#F2B84B')
    glow.addColorStop(1, 'rgba(242,184,75,0)')
    g.globalAlpha = 1 - k * k
    g.fillStyle = glow
    g.fillRect(x - r, y - r, r * 2, r * 2)
  }
  g.globalAlpha = 1
}

interface Props {
  at: Point
  color: string
  waiting: boolean
  lit: boolean
  won: boolean
  out: boolean
  /** класть ли к победителю фишку первого игрока */
  coin: boolean
  /** где сейчас лампа; без неё светит комната */
  lamp: () => Point | null
  /** «кадр лампы»: меняется, пока она едет */
  onLamp: (f: () => void) => () => void
  number?: number
}

/**
 * Мипл под пальцем (FingerMeeple.kt): у фигурки есть вес. Встаёт с покачиванием, отстаёт от пальца,
 * вздрагивает от проходящей лампы и подпрыгивает, когда выбран. Тень ложится от лампы.
 */
export function FingerMeeple({ at, color, waiting, lit, won, out, coin, lamp, onLamp, number }: Props) {
  const [own] = useState(() => {
    const r = Math.random
    return {
      lean: (8 + r() * 9) * (r() < 0.5 ? 1 : -1), beat: 0.68 + r() * 0.26, rest: (5 + r() * 6) * (r() < 0.5 ? 1 : -1), wait: 0.04 + r() * 0.22, side: r() < 0.5 ? 1 : -1,
      sparks: Array.from({ length: 22 }, (): Spark => ({ angle: -Math.PI * (0.02 + 0.96 * r()), push: 120 + 190 * r(), size: 2.2 + 3.2 * r(), life: 0.55 + 0.45 * r() })),
    }
  })
  const drop = useMotionValue(0)
  const lean = useMotionValue(own.lean)
  const hop = useMotionValue(0)
  const scale = useMotionValue(1)
  const canvas = useRef<HTMLCanvasElement>(null)
  const shadow = useRef<HTMLElement>(null)

  useEffect(() => {
    void animate(drop, 1, spring(0.42, 520))
    void animate(lean, 0, spring(0.22, 190))
  }, [drop, lean])

  // Отстаёт от пальца, который его тащит.
  const before = useRef(at.x)
  useEffect(() => {
    const pull = at.x - before.current
    before.current = at.x
    if (Math.abs(pull) > 0.3) void animate(lean, 0, spring(0.25, 170, Math.max(-260, Math.min(260, lean.getVelocity() - pull * 26))))
  }, [at.x, lean])

  useEffect(() => {
    if (!lit) return
    const from = lamp()
    void animate(hop, 0, spring(0.5, 420, -170))
    void animate(lean, 0, spring(0.24, 210, (from && from.x >= at.x ? -1 : 1) * 130))
    // eslint-disable-next-line react-hooks/exhaustive-deps -- вздрагивает один раз, когда свет пришёл
  }, [lit])

  useEffect(() => { void animate(scale, won ? 1.25 : lit ? 1.12 : 1, spring(0.5, 300)) }, [won, lit, scale])

  useEffect(() => {
    let alive = true
    if (won) {
      // Два прыжка, второй ниже, приземляется на ноги.
      void (async () => {
        for (const v of [330, 210]) {
          void animate(lean, 0, spring(0.3, 260, v * 0.45 * own.side))
          const air = (2 * v) / GRAVITY
          await animate(0, air, { duration: air, ease: 'linear', onUpdate: (t) => alive && hop.set(-Math.max(0, v * t - (GRAVITY * t * t) / 2)) })
          if (!alive) return
        }
      })()
      const g = canvas.current?.getContext('2d')
      const k = Math.min(2, window.devicePixelRatio || 1)
      if (g && canvas.current) {
        canvas.current.width = canvas.current.height = 360 * k
        g.setTransform(k, 0, 0, k, 180 * k, 260 * k)
        const run = animate(0, 1, { duration: 1.25, ease: 'linear', onUpdate: (t) => burst(g, own.sparks, t) })
        return () => { alive = false; run.stop() }
      }
    } else if (out) void animate(lean, own.rest, { ...spring(0.35, 90), delay: own.wait })
    return () => { alive = false }
  }, [won, out, own, lean, hop])

  // Тень лежит от лампы; без лампы — от света комнаты сверху.
  useEffect(() => {
    const lay = () => {
      const l = lamp()
      const dx = l ? at.x - l.x : 0, dy = l ? at.y - l.y : 0
      const far = l ? Math.min(1.2, Math.hypot(dx, dy) / 150) : 0.35
      const side = l ? Math.atan2(dx, Math.abs(dy) + 40) : 0.55
      if (shadow.current) shadow.current.style.transform = `rotate(${side * (0.4 + 0.6 * Math.min(1, far))}rad) scaleY(${0.55 + 0.45 * far})`
    }
    lay()
    return onLamp(lay)
  }, [at.x, at.y, lamp, onLamp])

  const figure = useTransform(() => {
    const d = drop.get()
    // Приземляясь, на миг приплющивается: дерево так не умеет, а игрушки всегда.
    const flat = (d - 1) * 0.9
    const s = scale.get() * (1.3 - 0.3 * Math.min(1, d))
    return `translateY(${-60 * Math.max(0, 1 - d) - Math.max(0, -hop.get())}px) rotate(${lean.get()}deg) scale(${s * (1 + flat)},${s * (1 - flat)})`
  })
  const seen = useTransform(drop, (d) => Math.min(1, Math.max(0, d)))
  return (
    <div className={`mp${waiting ? ' wait' : ''}${lit || won ? ' glow' : ''}${out ? ' out' : ''}`} style={{ left: at.x, top: at.y, ['--c']: color, ['--beat']: `${own.beat}s` } as CSSProperties}>
      <motion.i className="msh" style={{ opacity: seen }}><i ref={shadow} /></motion.i>
      <canvas ref={canvas} aria-hidden="true" />
      {won && coin && (
        <motion.img className="tok" src={token} alt="" initial={{ y: -90, rotate: -70, rotateX: 160, scale: 1.35, opacity: 0 }}
          animate={{ y: 0, rotate: 0, rotateX: 0, scale: 1, opacity: 1 }} transition={{ ...spring(0.38, 260), delay: 0.42, opacity: { duration: 0.1, delay: 0.42 } }} />
      )}
      <motion.span className="fig" style={{ transform: figure, opacity: seen }}><i /></motion.span>
      {number !== undefined && <motion.b className="num" initial={{ y: -46, rotate: -50, opacity: 0 }} animate={{ y: 0, rotate: 0, opacity: 1 }} transition={{ ...spring(0.4, 320), opacity: { duration: 0.1 } }}>{number}</motion.b>}
    </div>
  )
}
