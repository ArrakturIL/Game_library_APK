import { useEffect, useLayoutEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react'
import { coverColorVersion, readableUrl, subscribeCoverColors } from '../data/coverColor'
import { coverSrc, ensureThumbs, subscribeThumbs, thumbVersion } from '../data/coverThumb'
import type { Game } from '../data/types'
import { buzz, play } from '../sound'
import { cssMatrix, FACES, faceMatrix, lit, pose, type Rect, settleOf, shadowOf, type Flight } from './boxFlight'
import { blankArt, blankLid, chestSide, plain, printed } from './boxSkin'
import { boxColors } from './layout'
import { openBox } from './openBox'
import { openP } from './openMove'

/** Ширина обложки в вёрстке; дальше её только масштабирует полёт. */
const BASE = 140
/** запас точек при рисовании */
const SPARE = 1.3

interface Props {
  game: Game
  source: Rect
  h: number
  mid: number
  /** коробка лежит: по ней можно смахнуть вверх, чтобы вернуть на полку */
  resting: boolean
  /** комната объёмная: коробку рисует она же, под тем же светом (home3d/opened.ts) */
  solid: boolean
  onFlick: () => void
}

/** Во сколько раз наклон сжимает грань по высоте, когда коробка лежит. */
const SQUASH: Partial<Record<(typeof FACES)[number]['skin'], number>> = { cover: 0.79, spine: 0.62 }
/** Картинки готовятся с запасом и заранее ужимаются до размера на экране: иначе браузер ужимает сам, и буквы идут зубцами. */
function dress(els: (HTMLDivElement | null)[], skin: Partial<Record<(typeof FACES)[number]['skin'], HTMLCanvasElement>>) {
  FACES.forEach((f, i) => {
    const c = skin[f.skin]
    const el = els[i]
    if (!c || !el) return
    const out = document.createElement('canvas')
    out.width = Math.max(1, Math.round(c.width / SPARE))
    out.height = Math.max(1, Math.round((c.height / SPARE) * (SQUASH[f.skin] ?? 1)))
    const g = out.getContext('2d')!
    g.imageSmoothingQuality = 'high'
    g.drawImage(c, 0, 0, out.width, out.height)
    el.style.backgroundImage = `url(${out.toDataURL()})`
  })
}
/** Лежачую картинку — стоймя (боковые грани вытянуты вниз). */
function upright(flat: HTMLCanvasElement) {
  const c = document.createElement('canvas')
  c.width = flat.height
  c.height = flat.width
  const g = c.getContext('2d')!
  g.translate(c.width, 0)
  g.rotate(Math.PI / 2)
  g.drawImage(flat, 0, 0)
  return c
}

/** Коробка в настоящем объёме: снимается с полки, летит, ложится на сукно и остаётся лежать (FlyingBox в OnTable.kt). */
export function FlyingBox({ game, source, h, mid, resting, solid, onFlick }: Props) {
  useSyncExternalStore(subscribeCoverColors, coverColorVersion)
  useSyncExternalStore(subscribeThumbs, thumbVersion)
  const [face, ink] = boxColors(game)
  // На столе обложка — маленькой копией, если она уже есть на телефоне; иначе оригинал (не ждём).
  const src = coverSrc(game.coverUrl, false)
  useLayoutEffect(() => {
    void ensureThumbs([game.coverUrl], false)
  }, [game.coverUrl])
  const [picture, setPicture] = useState<{ src: string; aspect: number }>()
  useEffect(() => {
    if (!src) return
    let alive = true
    const img = new Image()
    img.onload = () => alive && setPicture({ src, aspect: Math.min(1.6, Math.max(0.6, img.naturalWidth / img.naturalHeight || 1)) })
    img.src = src
    return () => { alive = false }
  }, [src])
  // Копия и оригинал — одна и та же картинка: пока грузится новая, лежит прежняя.
  const shown = src ? picture : undefined
  const aspect = shown?.aspect ?? 1
  const thick = Math.min(0.5, Math.max(0.22, source.width / source.height))
  const paper = !game.coverUrl
  const size = useMemo(() => [BASE, BASE / aspect, BASE * thick] as const, [aspect, thick])

  const [fonts, setFonts] = useState(0)
  useEffect(() => {
    let alive = true
    void document.fonts?.load('20px Kurale', game.title).then(() => alive && setFonts((n) => n + 1)).catch(() => undefined)
    return () => { alive = false }
  }, [game.title])

  const [blank, setBlank] = useState<HTMLImageElement>()
  useEffect(() => {
    if (!paper) return
    let alive = true
    void blankArt().then((a) => alive && setBlank(a)).catch(() => undefined)
    return () => { alive = false }
  }, [paper])

  useLayoutEffect(() => {
    if (!solid) return
    openBox.set({ ...openBox.get(), aspect, thick, source, land: 1 })
  }, [solid, aspect, thick, source])
  useEffect(() => () => openBox.set(undefined), [])

  const skins = useRef<(HTMLDivElement | null)[]>([])
  const px = Math.min(3.2, (window.devicePixelRatio || 1) * 1.06) * SPARE
  // Бока — тот же окованный сундук, что на полке. Печётся дольше крышки, поэтому отдельно: обложка доехала — бока не трогаем.
  useLayoutEffect(() => {
    const [w, hh, t] = size.map((v) => v * px)
    const side = chestSide(hh, t, face, game.title, false)
    if (solid) return openBox.patch({ spine: chestSide(w, t, face, game.title, true), body: chestSide(w, t, face, game.title, false) })
    dress(skins.current, {
      spine: chestSide(w, t, face, game.title, true),
      cap: chestSide(w, t, face, game.title, false),
      side: upright(side),
      back: plain(w, hh, face),
    })
  }, [size, px, face, game.title, fonts, solid])
  useLayoutEffect(() => {
    if (solid) return
    if (shown) {
      const el = skins.current[FACES.findIndex((f) => f.skin === 'cover')]
      if (el) el.style.backgroundImage = `linear-gradient(135deg,rgba(255,234,194,.125),transparent 50%,rgba(11,6,4,.133)),url("${shown.src}")`
      return
    }
    const [w, hh] = size.map((v) => v * px)
    dress(skins.current, { cover: paper ? blankLid(w, hh, game.title, face, blank) : printed(w, hh, face, ink, game.title) })
  }, [size, px, paper, face, ink, game.title, shown, fonts, blank, solid])
  useLayoutEffect(() => {
    if (!solid) return
    const [w, hh] = size.map((v) => v * px)
    const drawn = () => (paper ? blankLid(w, hh, game.title, face, blank) : printed(w, hh, face, ink, game.title))
    if (!shown) return openBox.patch({ cover: drawn() })
    let alive = true
    const img = new Image()
    img.crossOrigin = 'anonymous'
    img.onload = () => {
      if (!alive) return
      const c = document.createElement('canvas')
      c.width = Math.round(w)
      c.height = Math.round(hh)
      const g = c.getContext('2d')!
      g.imageSmoothingQuality = 'high'
      g.drawImage(img, 0, 0, c.width, c.height)
      openBox.patch({ cover: c })
    }
    img.onerror = () => alive && openBox.patch({ cover: drawn() })
    if (!openBox.get()?.cover) openBox.patch({ cover: printed(w, hh, face, ink, game.title) })
    img.src = readableUrl(shown.src)
    return () => { alive = false }
  }, [size, px, paper, face, ink, game.title, shown, fonts, blank, solid])

  const box = useRef<HTMLDivElement>(null)
  const shade = useRef<HTMLDivElement>(null)
  const land = useRef(1)
  useLayoutEffect(() => {
    const flight: Flight = { aspect, thick, source, target: { left: 125, top: 360 + mid, width: 140, height: 140 }, w: 390, h }
    const settle = settleOf(flight)
    let raf = 0
    const draw = () => {
      if (solid) return openBox.patch({ land: land.current })
      const p = openP.get()
      const at = pose(flight, p, land.current, settle)
      if (box.current) box.current.style.transform = cssMatrix(at, BASE)
      FACES.forEach((f, i) => {
        const veil = skins.current[i]?.firstElementChild as HTMLElement | null
        if (!veil) return
        // Корешок уже освещён, как на полке: затемнять его второй раз нельзя.
        const k = f.skin === 'spine' ? 1 : lit(at.q, f.n)
        veil.style.background = k < 1 ? '#000' : '#fff'
        veil.style.opacity = `${k < 1 ? 1 - k : (k - 1) * 0.5}`
      })
      const s = shadowOf(flight, p, settle)
      if (shade.current) {
        const el = shade.current
        el.style.opacity = `${s.alpha}`
        el.style.filter = `blur(${Math.max(1, s.blur * 0.6).toFixed(1)}px)`
        el.style.transform = `translate(${s.dx}px,${s.dy}px) scale(${s.grow})`
        el.style.transformOrigin = `${s.cx}px ${s.cy}px`
        const foot = el.firstElementChild as HTMLElement
        foot.style.clipPath = `polygon(${s.points.map(([x, y]) => `${x.toFixed(1)}px ${y.toFixed(1)}px`).join(',')})`
      }
    }
    const settleDown = () => {
      // Картон коснулся сукна: звук сразу, а коробка ещё чуть подпрыгивает.
      play('SET_DOWN', 0.34)
      buzz(12)
      const from = performance.now()
      const step = (now: number) => {
        land.current = Math.min(1, (now - from) / 650)
        draw()
        if (land.current < 1) raf = requestAnimationFrame(step)
      }
      cancelAnimationFrame(raf)
      raf = requestAnimationFrame(step)
    }
    draw()
    let last = openP.get()
    const off = openP.on('change', (v) => {
      if (v >= 0.97 && last < 0.97) settleDown()
      last = v
      draw()
    })
    return () => {
      off()
      cancelAnimationFrame(raf)
      land.current = 1
    }
  }, [aspect, thick, source, h, mid, solid])

  const from = useRef<number>(undefined)
  return (
    <div id="fly" aria-hidden="true">
      {!solid && <><div className="fsh" ref={shade}><i /></div>
      <div className="f3d" style={{ perspective: h * 1.5 }}>
        <div className="fbx" ref={box}>
          {FACES.map((f, i) => {
            const [w, hh] = f.skin === 'cover' || f.skin === 'back' ? [size[0], size[1]] : f.skin === 'side' ? [size[2], size[1]] : [size[0], size[2]]
            return <div key={i} ref={(el) => { skins.current[i] = el }} className="ff" style={{ width: w, height: hh, transform: faceMatrix(f.at, f.n, size) }}><i /></div>
          })}
        </div>
      </div></>}
      {resting && (
        <div
          className="flick"
          style={{ top: 360 + mid }}
          onPointerDown={(e) => { from.current = e.clientY; e.currentTarget.setPointerCapture(e.pointerId) }}
          onPointerUp={(e) => {
            const d = from.current === undefined ? 0 : e.clientY - from.current
            from.current = undefined
            if (d < -42 || Math.abs(d) < 8) onFlick()
          }}
          onPointerCancel={() => { from.current = undefined }}
        />
      )}
    </div>
  )
}
