import { useEffect, useRef, useState } from 'react'
import { motion } from 'motion/react'
import { ToolShell } from './ToolShell'
import type { DiceScene } from './dice3d'

const KEY = 'nastolki:dice'

/** Стук кубика о стол: короткий щелчок шумом (WebAudio, без файлов). */
let ac: AudioContext | null = null
function clack(force: number) {
  try {
    const Ctx = window.AudioContext ?? (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext
    ac ??= new Ctx()
    const len = Math.floor(ac.sampleRate * 0.03)
    const buf = ac.createBuffer(1, len, ac.sampleRate)
    const d = buf.getChannelData(0)
    for (let i = 0; i < len; i++) d[i] = (Math.random() * 2 - 1) * Math.pow(1 - i / len, 4)
    const src = ac.createBufferSource()
    src.buffer = buf
    const f = ac.createBiquadFilter()
    f.type = 'bandpass'
    f.frequency.value = 1800 + Math.random() * 900
    f.Q.value = 1.2
    const g = ac.createGain()
    g.gain.value = Math.min(0.5, force / 30)
    src.connect(f).connect(g).connect(ac.destination)
    src.start()
  } catch { /* без звука */ }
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

  useEffect(() => {
    let alive = true
    let s: DiceScene | null = null
    import('./dice3d')
      .then(({ createDiceScene }) => {
        if (!alive || !canvas.current) return
        s = createDiceScene(canvas.current, {
          count: countRef.current,
          onResult: (v) => setVals(v),
          onHit: (f) => {
            clack(f)
            try { navigator.vibrate?.(Math.min(25, 6 + f)) } catch { /* iPhone */ }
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
    sc.current.throwDice(k)
  }
  const setCountN = (k: number) => {
    const c = Math.min(6, Math.max(1, k))
    setCount(c)
    countRef.current = c
    localStorage.setItem(KEY, String(c))
    throwDice(c)
  }
  const sum = vals?.reduce((a, b) => a + b, 0)
  return (
    <ToolShell title="Кубики" onClose={onClose} className="t-dice">
      <button type="button" className="dtable" onClick={() => throwDice()} aria-label="Бросить">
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
        <button type="button" onClick={() => setCountN(count - 1)} aria-label="Меньше кубиков">−</button>
        <span className="dcount">{count} {count === 1 ? 'кубик' : count < 5 ? 'кубика' : 'кубиков'}</span>
        <button type="button" onClick={() => setCountN(count + 1)} aria-label="Больше кубиков">+</button>
      </div>
    </ToolShell>
  )
}
