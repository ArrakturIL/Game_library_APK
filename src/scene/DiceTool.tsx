import { useEffect, useRef, useState } from 'react'
import { motion } from 'motion/react'
import { ToolShell } from './ToolShell'
import { DICE_STYLES, type DiceStyle } from './diceSkin'
import { buzz, play, type Sfx } from '../sound'
import type { DiceScene, Knock } from './dice3d'

const KEY = 'nastolki:dice'

const STYLE_KEY = 'nastolki:diceStyle'

const FELT: Sfx[] = ['DICE_FELT_A', 'DICE_FELT_B', 'DICE_FELT_C']
const WOOD: Sfx[] = ['DICE_WOOD_A', 'DICE_WOOD_B', 'DICE_WOOD_C']
/** Глухо о сукно, звонко о борт, щелчок кубика о кубик; чем сильнее удар, тем громче и чуть ниже (DiceSounds.kt). */
function knock(force: number, by: Knock) {
  if (force < { felt: 1.1, rim: 0.8, die: 0.7 }[by]) return
  const loud = Math.min(1, Math.max(0.08, force / 9))
  const any = Math.floor(Math.random() * 3)
  const [name, gain] = by === 'felt' ? [FELT[any], 0.75] as const : by === 'rim' ? [WOOD[any], 0.6] as const : ['DICE_CLACK', 0.5] as const
  play(name, gain * loud, 1.08 - loud * 0.14 + Math.random() * 0.08)
}

/** Кубики: настоящие 3D-кости с физикой (three.js + cannon-es), бросок тапом по сукну, сумма на медали. */
export function DiceTool({ onClose }: { onClose: () => void }) {
  const [count, setCount] = useState(() => Math.min(6, Math.max(1, Number(localStorage.getItem(KEY)) || 2)))
  const [vals, setVals] = useState<number[] | null>(null)
  const [n, setN] = useState(0)
  const [failed, setFailed] = useState(false)
  const canvas = useRef<HTMLCanvasElement>(null)
  const sc = useRef<DiceScene | null>(null)
  const countRef = useRef(count)
  const [style, setStyle] = useState<DiceStyle>(() => DICE_STYLES.find((d) => d.id === localStorage.getItem(STYLE_KEY))?.id ?? 'ruby')
  const styleRef = useRef(style)

  useEffect(() => {
    let alive = true
    let s: DiceScene | null = null
    import('./dice3d')
      .then(({ createDiceScene }) => {
        if (!alive || !canvas.current) return
        s = createDiceScene(canvas.current, {
          count: countRef.current,
          style: styleRef.current,
          onResult: (v) => setVals(v),
          onHit: (f, by) => {
            knock(f, by)
            if (f > 6) buzz(Math.min(25, 6 + f))
          },
        })
        sc.current = s
      })
      .catch(() => setFailed(true))
    return () => {
      alive = false
      s?.dispose()
      sc.current = null
    }
  }, [])

  const throwDice = (k = count) => {
    if (!sc.current) return
    setVals(null)
    setN((x) => x + 1)
    play('DICE_GRAB', 0.45, 0.94 + Math.random() * 0.12)
    sc.current.throwDice(k)
  }
  const setCountN = (k: number) => {
    const c = Math.min(6, Math.max(1, k))
    setCount(c)
    countRef.current = c
    localStorage.setItem(KEY, String(c))
    throwDice(c)
  }
  const pick = (d: DiceStyle) => {
    if (d === style) return
    setStyle(d)
    styleRef.current = d
    localStorage.setItem(STYLE_KEY, d)
    sc.current?.setStyle(d)
    throwDice()
  }
  const sum = vals?.reduce((a, b) => a + b, 0)
  return (
    <ToolShell title="Кубики" onClose={onClose} className="t-dice">
      <button type="button" className="dtable" data-quiet onClick={() => throwDice()} aria-label="Бросить">
        <canvas ref={canvas} className="dcanvas" />
        {failed && <em className="dhint">Не удалось включить 3D на этом телефоне</em>}
        <div className="dfoot">
          {sum !== undefined && (
            <motion.span className="dsum" key={n} initial={n ? { scale: 0.4, opacity: 0 } : false} animate={{ scale: 1, opacity: 1 }} transition={{ type: 'spring', stiffness: 380, damping: 16 }}>
              <b>{sum}</b>
            </motion.span>
          )}
          <em className="dhint">Тап по сукну — бросить</em>
        </div>
      </button>
      <div className="presets">
        <button type="button" disabled={count <= 1} onClick={() => setCountN(count - 1)} aria-label="Меньше кубиков">−</button>
        <span className="dcount">{count} {count === 1 ? 'кубик' : count < 5 ? 'кубика' : 'кубиков'}</span>
        <button type="button" disabled={count >= 6} onClick={() => setCountN(count + 1)} aria-label="Больше кубиков">+</button>
      </div>
      <div className="gems" role="radiogroup" aria-label="Материал кубиков">
        {DICE_STYLES.map((d) => (
          <button key={d.id} type="button" role="radio" aria-checked={d.id === style} aria-label={`Кубики: ${d.title}`} style={{ ['--g' as string]: d.swatch }} onClick={() => pick(d.id)}><i /></button>
        ))}
      </div>
    </ToolShell>
  )
}
