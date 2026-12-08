import { useEffect, useRef, useState } from 'react'
import { animate, motion } from 'motion/react'
import { cryptoRnd } from '../data/firstPlayer'
import { ToolShell } from './ToolShell'

const PIPS: Record<number, number[]> = { 1: [4], 2: [0, 8], 3: [0, 4, 8], 4: [0, 2, 6, 8], 5: [0, 2, 4, 6, 8], 6: [0, 2, 3, 5, 6, 8] }
/** Грань → поворот, который ставит её лицом к зрителю (противоположные грани в сумме 7). */
const FACES: { v: number; rx: number; ry: number }[] = [
  { v: 1, rx: 0, ry: 0 },
  { v: 6, rx: 0, ry: 180 },
  { v: 3, rx: 0, ry: -90 },
  { v: 4, rx: 0, ry: 90 },
  { v: 2, rx: -90, ry: 0 },
  { v: 5, rx: 90, ry: 0 },
]
const KEY = 'nastolki:dice'
const roll = () => 1 + Math.floor(cryptoRnd() * 6)

interface Throw { v: number; rx: number; ry: number; rz: number; dx: number }

/** Следующий бросок: значение + накопленный угол (2–3 полных оборота сверху), чтобы куб катился, а не прыгал. */
function nextThrow(prev: Throw | undefined, i: number): Throw {
  const v = roll()
  const f = FACES.find((x) => x.v === v)!
  const base = (a: number) => Math.round(a / 360) * 360
  const turnsX = 360 * (2 + Math.floor(cryptoRnd() * 2))
  const turnsY = 360 * (1 + Math.floor(cryptoRnd() * 2))
  return {
    v,
    rx: base(prev?.rx ?? 0) + turnsX + f.rx,
    ry: base(prev?.ry ?? 0) + turnsY + f.ry,
    rz: (i % 2 ? 1 : -1) * (6 + cryptoRnd() * 14),
    dx: (cryptoRnd() - 0.5) * 30,
  }
}

function Die({ t, n, i }: { t: Throw; n: number; i: number }) {
  const box = useRef<HTMLSpanElement>(null)
  const shadow = useRef<HTMLElement>(null)
  useEffect(() => {
    if (!n || !box.current || !shadow.current) return
    const times = [0, 0.45, 0.62, 0.78, 0.9, 1]
    const o = { duration: 0.95, times, ease: 'easeOut', delay: i * 0.05 } as const
    const a = animate(box.current, { y: [-150 - i * 20, 0, -18, 0, -4, 0], x: [t.dx - 40, t.dx * 0.3, t.dx * 0.3, t.dx * 0.3, t.dx * 0.3, t.dx * 0.3], scale: [1.25, 1, 1, 1, 1, 1] }, o)
    const b = animate(shadow.current, { scale: [0.3, 1, 0.7, 1, 0.9, 1], opacity: [0.1, 0.55, 0.35, 0.55, 0.5, 0.55] }, o)
    return () => { a.stop(); b.stop() }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [n])
  return (
    <span className="die3" ref={box}>
      {/* наклон на сукне отдельно: иначе он встаёт между поворотами куба и грань ложится криво */}
      <motion.span className="tilt" initial={false} animate={{ rotate: t.rz }} transition={{ duration: 1.05, ease: 'easeOut', delay: i * 0.05 }}>
      <motion.span
        className="cube"
        initial={false}
        animate={{ rotateX: t.rx, rotateY: t.ry }}
        transition={{ duration: 1.05, ease: [0.15, 0.7, 0.25, 1], delay: i * 0.05 }}
      >
        {/* сердцевина: три сечения, чтобы на скруглённых рёбрах не просвечивала пустота */}
        <i className="core" />
        <i className="core" style={{ transform: 'rotateX(90deg)' }} />
        <i className="core" style={{ transform: 'rotateY(90deg)' }} />
        {FACES.map((f) => (
          <span key={f.v} className="side" style={{ transform: `rotateY(${-f.ry}deg) rotateX(${-f.rx}deg) translateZ(var(--half))` }}>
            {Array.from({ length: 9 }, (_, j) => <i key={j} className={PIPS[f.v].includes(j) ? (f.v === 1 ? 'p red' : 'p') : ''} />)}
          </span>
        ))}
      </motion.span>
      </motion.span>
      <i className="dshadow" ref={shadow} />
    </span>
  )
}

/** Кубики: от 1 до 6 объёмных d6, бросок тапом по сукну — падают, катятся и подпрыгивают; сумма на медали. */
export function DiceTool({ onClose }: { onClose: () => void }) {
  const [count, setCount] = useState(() => Math.min(6, Math.max(1, Number(localStorage.getItem(KEY)) || 2)))
  const [dice, setDice] = useState<Throw[]>(() => Array.from({ length: count }, (_, i) => nextThrow(undefined, i)))
  const [n, setN] = useState(0)
  const busy = useRef(0)
  const throwDice = (k = count) => {
    const now = Date.now()
    if (now - busy.current < 350) return
    busy.current = now
    setDice((d) => Array.from({ length: k }, (_, i) => nextThrow(d[i], i)))
    setN((x) => x + 1)
    try { navigator.vibrate?.(30) } catch { /* iPhone */ }
  }
  const setCountN = (k: number) => {
    const c = Math.min(6, Math.max(1, k))
    setCount(c)
    localStorage.setItem(KEY, String(c))
    busy.current = 0
    throwDice(c)
  }
  const sum = dice.reduce((a, b) => a + b.v, 0)
  return (
    <ToolShell title="Кубики" onClose={onClose} className="t-dice">
      <button type="button" className="dtable" onClick={() => throwDice()} aria-label="Бросить">
        <div className="dgrid">
          {dice.map((t, i) => <Die key={i} t={t} n={n} i={i} />)}
        </div>
        <motion.span className="dsum" key={n} initial={n ? { scale: 0.4, opacity: 0 } : false} animate={{ scale: 1, opacity: 1 }} transition={{ type: 'spring', stiffness: 380, damping: 16, delay: 0.9 }}>
          <b>{sum}</b>
        </motion.span>
        <em className="dhint">Тап по сукну — бросить</em>
      </button>
      <div className="presets">
        <button type="button" onClick={() => setCountN(count - 1)} aria-label="Меньше кубиков">−</button>
        <span className="dcount">{count} {count === 1 ? 'кубик' : count < 5 ? 'кубика' : 'кубиков'}</span>
        <button type="button" onClick={() => setCountN(count + 1)} aria-label="Больше кубиков">+</button>
      </div>
    </ToolShell>
  )
}
