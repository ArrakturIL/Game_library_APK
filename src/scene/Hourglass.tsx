import { useEffect, useRef, useState } from 'react'
import { animate, motion, useMotionValue } from 'motion/react'
import { ToolShell } from './ToolShell'
import { createSand } from './sand'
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
 * Песок рисуется кодом на canvas поверх пустой колбы (src/scene/sand.ts).
 */
export function Hourglass({ onClose }: { onClose: () => void }) {
  const [total, setTotal] = useState(() => Number(localStorage.getItem(KEY)) || 60)
  // сколько секунд песка наверху; в начале весь песок внизу — первый тап переворачивает и запускает
  const [left, setLeft] = useState(0)
  const [running, setRunning] = useState(false)
  const [flip, setFlip] = useState(false)
  const [ring, setRing] = useState(false)
  const end = useRef(0)
  const rot = useMotionValue(0)
  const lift = useMotionValue(1)
  const [upside, setUpside] = useState(false)
  const canvas = useRef<HTMLCanvasElement>(null)
  const live = useRef({ top: 0, running: false, upside: false })
  useEffect(() => {
    live.current = { top: total ? left / total : 0, running, upside }
  }, [left, total, running, upside])
  useEffect(() => {
    const img = new Image()
    let stop: (() => void) | undefined
    let alive = true
    img.onload = () => {
      if (alive && canvas.current) stop = createSand(canvas.current, img, () => live.current)
    }
    img.src = glass
    return () => {
      alive = false
      stop?.()
    }
  }, [])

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

  // переворот: часы приподнимаются, поворачиваются пружиной с лёгким перелётом и «садятся» на стол
  const turn = () => {
    if (flip) return
    setRing(false)
    setFlip(true)
    // пока переворачиваем — песок не течёт (как у настоящих часов, почти)
    end.current = Date.now() + left * 1000
    setRunning(false)
    animate(lift, [1, 1.07, 1], { duration: 0.75, times: [0, 0.4, 1], ease: 'easeInOut' })
    const to = Math.round(rot.get() / 180) * 180 + 180
    void animate(rot, to, { type: 'spring', stiffness: 170, damping: 15, mass: 0.9, restDelta: 0.5 }).then(() => {
      setUpside((u) => !u)
      const nl = total - left
      setLeft(nl)
      setFlip(false)
      end.current = Date.now() + nl * 1000
      setRunning(nl > 0)
      try { navigator.vibrate?.(15) } catch { /* iPhone */ }
    })
  }
  // сброс: часы встают, весь песок внизу, на табло снова полное время
  const reset = () => {
    if (flip) return
    setRunning(false)
    setRing(false)
    setLeft(0)
  }
  const choose = (s: number) => {
    setTotal(s)
    localStorage.setItem(KEY, String(s))
    setRunning(false)
    setRing(false)
    setLeft(0)
  }

  return (
    <ToolShell title="Песочные часы" onClose={onClose} className="t-glass">
      <div className="glasswrap">
        <motion.button type="button" style={{ rotate: rot, scale: lift }} className={`hg${ring ? ' ring' : ''}`} onClick={turn} aria-label="Перевернуть часы">
          <canvas ref={canvas} />
        </motion.button>
        <div className="hgrow">
          <div className="hgtime">{fmt(flip ? total - left : running ? left : left > 0 ? left : total)}</div>
          {(running || (left > 0 && !flip)) && (
            <button type="button" className="hgreset" onClick={reset}>Сброс</button>
          )}
        </div>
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
