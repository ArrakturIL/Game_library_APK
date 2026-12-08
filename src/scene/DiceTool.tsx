import { useState } from 'react'
import { cryptoRnd } from '../data/firstPlayer'
import { ToolShell } from './ToolShell'

const PIPS: Record<number, number[]> = { 1: [4], 2: [0, 8], 3: [0, 4, 8], 4: [0, 2, 6, 8], 5: [0, 2, 4, 6, 8], 6: [0, 2, 3, 5, 6, 8] }
const KEY = 'nastolki:dice'
const roll = () => 1 + Math.floor(cryptoRnd() * 6)

/** Кубики: от 1 до 6 костей d6, бросок тапом по сукну, сумма на медали. */
export function DiceTool({ onClose }: { onClose: () => void }) {
  const [count, setCount] = useState(() => Math.min(6, Math.max(1, Number(localStorage.getItem(KEY)) || 2)))
  const [vals, setVals] = useState<number[]>(() => Array.from({ length: count }, roll))
  const [spin, setSpin] = useState(0)
  const throwDice = (k = count) => {
    setSpin((s) => s + 1)
    let i = 0
    const t = window.setInterval(() => {
      setVals(Array.from({ length: k }, roll))
      if (++i >= 7) window.clearInterval(t)
    }, 70)
    try { navigator.vibrate?.(30) } catch { /* iPhone */ }
  }
  const setN = (k: number) => {
    const n = Math.min(6, Math.max(1, k))
    setCount(n)
    localStorage.setItem(KEY, String(n))
    throwDice(n)
  }
  return (
    <ToolShell title="Кубики" onClose={onClose} className="t-dice">
      <button type="button" className="dtable" onClick={() => throwDice()} aria-label="Бросить">
        <div className="dgrid" key={spin}>
          {vals.map((v, i) => (
            <span key={i} className="die6" style={{ ['--r' as string]: `${(i % 2 ? 1 : -1) * (8 + i * 5)}deg`, animationDelay: `${i * 40}ms` }}>
              {Array.from({ length: 9 }, (_, j) => <i key={j} className={PIPS[v].includes(j) ? (v === 1 ? 'p red' : 'p') : ''} />)}
            </span>
          ))}
        </div>
        <span className="dsum"><b>{vals.reduce((a, b) => a + b, 0)}</b></span>
        <em className="dhint">Тап по сукну — бросить</em>
      </button>
      <div className="presets">
        <button type="button" onClick={() => setN(count - 1)} aria-label="Меньше кубиков">−</button>
        <span className="dcount">{count} {count === 1 ? 'кубик' : count < 5 ? 'кубика' : 'кубиков'}</span>
        <button type="button" onClick={() => setN(count + 1)} aria-label="Больше кубиков">+</button>
      </div>
    </ToolShell>
  )
}
