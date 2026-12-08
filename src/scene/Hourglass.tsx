import { useEffect, useRef, useState } from 'react'
import { ToolShell } from './ToolShell'
import glass from '../assets/scene/hourglass_empty.webp'

const PRESETS = [30, 60, 120, 180]
const KEY = 'nastolki:glass'
const fmt = (s: number) => `${Math.floor(s / 60)}:${String(Math.ceil(s % 60) === 60 ? 0 : Math.ceil(s % 60)).padStart(2, '0')}`

/** Короткий звон в конце (WebAudio, без файлов). */
function chime() {
  try {
    const Ctx = window.AudioContext ?? (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext
    const ac = new Ctx()
    for (const [f, d] of [[880, 0], [1320, 0.12]] as const) {
      const o = ac.createOscillator()
      const g = ac.createGain()
      o.frequency.value = f
      g.gain.setValueAtTime(0.0001, ac.currentTime + d)
      g.gain.exponentialRampToValueAtTime(0.3, ac.currentTime + d + 0.02)
      g.gain.exponentialRampToValueAtTime(0.0001, ac.currentTime + d + 0.9)
      o.connect(g).connect(ac.destination)
      o.start(ac.currentTime + d)
      o.stop(ac.currentTime + d + 1)
    }
  } catch { /* без звука */ }
}

/**
 * Песочные часы: тап переворачивает (как настоящие: сколько насыпалось вниз — столько теперь сыплется).
 * Песок рисуется кодом поверх пустой колбы.
 */
export function Hourglass({ onClose }: { onClose: () => void }) {
  const [total, setTotal] = useState(() => Number(localStorage.getItem(KEY)) || 60)
  // сколько секунд песка наверху; в начале весь песок внизу — первый тап переворачивает и запускает
  const [left, setLeft] = useState(0)
  const [running, setRunning] = useState(false)
  const [flip, setFlip] = useState(false)
  const [ring, setRing] = useState(false)
  const end = useRef(0)

  useEffect(() => {
    if (!running) return
    let raf = 0
    const tick = () => {
      const s = Math.max(0, (end.current - Date.now()) / 1000)
      setLeft(s)
      if (s <= 0) {
        setRunning(false)
        setRing(true)
        chime()
        try { navigator.vibrate?.([200, 100, 200]) } catch { /* iPhone */ }
        return
      }
      raf = requestAnimationFrame(tick)
    }
    raf = requestAnimationFrame(tick)
    return () => cancelAnimationFrame(raf)
  }, [running])

  const turn = () => {
    if (flip) return
    setRing(false)
    setFlip(true)
    window.setTimeout(() => {
      const nl = total - left
      setLeft(nl)
      setFlip(false)
      end.current = Date.now() + nl * 1000
      setRunning(nl > 0)
    }, 550)
  }
  const choose = (s: number) => {
    setTotal(s)
    localStorage.setItem(KEY, String(s))
    setRunning(false)
    setRing(false)
    setLeft(0)
  }

  const top = total ? left / total : 0
  // уровни песка в координатах картинки 246×500 (колба: верх 112–266, низ 272–428)
  const topY = 266 - 132 * Math.pow(top, 0.75)
  const h = 120 * Math.pow(1 - top, 0.8)

  return (
    <ToolShell title="Песочные часы" onClose={onClose} className="t-glass">
      <div className="glasswrap">
        <button type="button" className={`hg${flip ? ' flip' : ''}${ring ? ' ring' : ''}`} onClick={turn} aria-label="Перевернуть часы">
          <img src={glass} alt="" draggable={false} />
          <svg viewBox="0 0 246 500" aria-hidden="true">
            <defs>
              <clipPath id="hgT"><path d="M56,128 C56,108 190,108 190,128 C190,196 138,236 126,266 L120,266 C108,236 56,196 56,128 Z" /></clipPath>
              <clipPath id="hgB"><path d="M120,272 C108,300 56,340 56,408 C56,430 190,430 190,408 C190,340 138,300 126,272 Z" /></clipPath>
              <linearGradient id="hgS" x1="0" x2="1"><stop offset="0" stopColor="#B7832F" /><stop offset=".45" stopColor="#F1CF85" /><stop offset="1" stopColor="#A4712A" /></linearGradient>
            </defs>
            <rect x="40" y={topY} width="170" height={268 - topY} fill="url(#hgS)" clipPath="url(#hgT)" />
            <path d={`M40,430 L40,${428 - h * 0.35} Q123,${428 - h * 1.3} 206,${428 - h * 0.35} L206,430 Z`} fill="url(#hgS)" clipPath="url(#hgB)" />
            {running && left > 0.05 && <rect className="stream" x="122" y="262" width="2.4" height={Math.max(0, 428 - h * 0.95 - 262)} fill="#E9C477" />}
          </svg>
        </button>
        <div className="hgtime">{fmt(running || flip ? left : left > 0 ? left : total)}</div>
        <p className="hghint">{running ? 'Тап — перевернуть' : ring ? 'Время! Тап — заново' : 'Тап по часам — пуск'}</p>
      </div>
      <div className="presets">
        {PRESETS.map((s) => (
          <button key={s} type="button" className={total === s ? 'on' : ''} onClick={() => choose(s)}>{s < 60 ? `${s} с` : `${s / 60} мин`}</button>
        ))}
        <button type="button" onClick={() => choose(Math.max(10, total - 10))} aria-label="Меньше на 10 секунд">−10</button>
        <button type="button" onClick={() => choose(Math.min(3600, total + 10))} aria-label="Больше на 10 секунд">+10</button>
      </div>
    </ToolShell>
  )
}
