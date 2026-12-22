import { useContext, useLayoutEffect, useRef, useState, type ReactNode } from 'react'
import { animate, motion, useMotionValue, useMotionValueEvent, useTransform, type MotionValue } from 'motion/react'
import { buzz, play } from '../sound'
import { PageTurn } from './PageTurn'
import { opening, part, slow } from './journalOpening'
import type { Sheet } from './pageFold'
import { JOURNAL_IN, JOURNAL_OUT, ToolWay, useCovering, usePassage } from './passage'
import { ToolFrame } from './ToolShell'
import cover from '../assets/scene/ledger_cover.webp'
import inner from '../assets/scene/ledger_page.webp'

/*
 * Журнал — книга (JournalBook.kt): выходит из кейса, открывается обложка, три её части листаются страницами.
 * Доли размеров — с рисунка раскрытой книги.
 */
const PAPER: Sheet = { left: 0.064, right: 0.872, top: 0.041, bottom: 0.949 }
/** Место над книгой для закладок. */
const RIBBONS = 40
const PULLED = 60
const TUCKED = 54

interface Props<T extends string> {
  title: string
  tabs: readonly (readonly [T, string])[]
  tab: T
  /** false — не из кейса, а с другого экрана: книгу кладут туда, где она откроется */
  fromCase: boolean
  onTab: (t: T) => void
  onClose: () => void
  action: ReactNode
  page: (t: T) => ReactNode
  children?: ReactNode
}

export function JournalBook<T extends string>({ title, tabs, tab, onTab, onClose, action, page, fromCase, children }: Props<T>) {
  const way = useContext(ToolWay)
  const [from] = useState(() => (fromCase ? way.book : undefined))
  const { at, leaving } = usePassage(JOURNAL_IN, JOURNAL_OUT)
  useCovering(at, leaving)
  useSounds(at, leaving)
  const words = useTransform(at, opening.words)
  const felt = useTransform(at, (k) => opening.felt(k, !!from))
  const room = useRef<HTMLDivElement>(null)
  const [size, setSize] = useState({ w: 0, h: 0, x: 0 })
  useLayoutEffect(() => {
    const el = room.current
    if (!el) return
    const measure = () => {
      const h = el.offsetHeight - RIBBONS
      // Корешок лежит у края экрана: другая страница была бы уже за ним.
      const w = Math.min(el.offsetWidth + 17, h * 0.78)
      setSize({ w, h, x: w < el.offsetWidth ? (el.offsetWidth - w) / 2 : -12 })
    }
    measure()
    const eye = new ResizeObserver(measure)
    eye.observe(el)
    return () => eye.disconnect()
  }, [])
  const { w, h, x } = size
  return (
    <ToolFrame title={title} onClose={onClose} className="t-journal" felt={felt} words={words} leaving={leaving}>
      <div className="jroom" ref={room}>
        {w > 0 && (
          <Flight at={at} from={from} w={w} h={h} x={x}>
            <div className="jlies" />
            <Ribbons tabs={tabs} tab={tab} onTab={onTab} words={words} />
            <Pages order={tabs.map(([t]) => t)} tab={tab} page={page} at={at} w={w} h={h} />
            <Cover at={at} />
          </Flight>
        )}
      </div>
      <motion.div className="jact" style={{ opacity: words }}>{action}</motion.div>
      {children}
    </ToolFrame>
  )
}

function useSounds(at: MotionValue<number>, leaving: boolean) {
  const last = useRef(0)
  useMotionValueEvent(at, 'change', (k) => {
    const b = last.current
    last.current = k
    if (!leaving) {
      if (opening.cover(b) <= 0.04 && opening.cover(k) > 0.04) { play('FOLDER', 0.45); buzz(7) }
      if (opening.leaf(b) <= 0.15 && opening.leaf(k) > 0.15) play('PAGE', 0.35)
    } else if (opening.cover(b) >= 0.12 && opening.cover(k) < 0.12) { play('CLOSE', 0.5); buzz(15) }
  })
}

/** Книга как вещь: летит между кейсом и своим местом. */
function Flight({ at, from, w, h, x, children }: { at: MotionValue<number>; from?: { x: number; y: number; w: number; h: number }; w: number; h: number; x: number; children: ReactNode }) {
  const me = useRef<HTMLDivElement>(null)
  const home = useRef<{ x: number; y: number } | null>(null)
  useLayoutEffect(() => {
    const r = me.current?.parentElement?.getBoundingClientRect()
    if (r) home.current = { x: r.left + x, y: r.top + RIBBONS }
  }, [x, w, h])
  const transform = useTransform(at, (v) => {
    const k = opening.flight(v)
    if (k >= 1) return 'none'
    if (!from || !home.current) {
      const s = 0.93 + 0.07 * k
      return `translate(${(w * (1 - s)) / 2}px,${(h * (1 - s)) / 2}px) scale(${s})`
    }
    const mix = (a: number, b: number) => a + (b - a) * k
    return `translate(${mix(from.x - home.current.x, 0)}px,${mix(from.y - home.current.y, 0)}px) scale(${mix(from.w / w, 1)},${mix(from.h / h, 1)})`
  })
  const opacity = useTransform(at, (v) => (from ? 1 : Math.min(1, opening.flight(v) * 3)))
  return <motion.div ref={me} className="jbook" style={{ width: w, height: h, left: x, top: RIBBONS, transform, opacity }}>{children}</motion.div>
}

/** Обложка поворачивается на корешке; до того, как она встанет, страница лежит в её тени. */
function Cover({ at }: { at: MotionValue<number> }) {
  const turn = useTransform(at, (k) => `perspective(1080px) rotateY(${-180 * opening.cover(k)}deg)`)
  const shade = useTransform(at, (k) => 1 - 0.42 * Math.sin(Math.PI * opening.cover(k)))
  const filter = useTransform(shade, (s) => `brightness(${s})`)
  const dark = useTransform(at, (k) => 0.7 * (1 - part(opening.cover(k), 0.1, 0.8)))
  const front = useTransform(at, (k) => (opening.cover(k) < 0.5 ? 'visible' : 'hidden'))
  const back = useTransform(at, (k) => (opening.cover(k) >= 0.5 && opening.cover(k) < 1 ? 'visible' : 'hidden'))
  return (
    <>
      <motion.i className="jdark" style={{ opacity: dark }} />
      <motion.div className="jcover" style={{ transform: turn, filter }}>
        <motion.img src={cover} alt="" draggable={false} style={{ visibility: front }} />
        <motion.img className="in" src={inner} alt="" draggable={false} style={{ visibility: back }} />
      </motion.div>
    </>
  )
}

function Pages<T extends string>({ order, tab, page, at, w, h }: { order: T[]; tab: T; page: (t: T) => ReactNode; at: MotionValue<number>; w: number; h: number }) {
  const [settled, setSettled] = useState(tab)
  const [pair, setPair] = useState<[T, T] | null>(null)
  const turn = useMotionValue(0)
  const leaf = useTransform(at, opening.leaf)
  const [leafed, setLeafed] = useState(false)
  useMotionValueEvent(leaf, 'change', (k) => setLeafed(k >= 1))
  const [seen, setSeen] = useState(tab)
  // Новую вкладку начинаем листать в том же кадре, чтобы страница не мигнула.
  if (seen !== tab) {
    setSeen(tab)
    const a = order.indexOf(settled), b = order.indexOf(tab)
    setPair(a === b ? null : [order[Math.min(a, b)], order[Math.max(a, b)]])
  }
  useLayoutEffect(() => {
    if (tab === settled) return
    const ahead = order.indexOf(tab) > order.indexOf(settled)
    turn.set(ahead ? 0 : 1)
    const run = animate(turn, ahead ? 1 : 0, { duration: 0.9, ease: slow, onComplete: () => { setSettled(tab); setPair(null) } })
    return () => run.stop()
    // eslint-disable-next-line react-hooks/exhaustive-deps -- поворот начинается только сменой вкладки
  }, [tab])
  const pad = { padding: `${h * PAPER.top + 20}px ${w * (1 - PAPER.right + 0.04)}px ${h * (1 - PAPER.bottom) + 8}px ${w * (PAPER.left + 0.045)}px` }
  const sheet = (t: T) => <div className="jpage" key={t} style={pad}><div className="jscroll">{page(t)}</div></div>
  return (
    <>
      {sheet(pair ? pair[1] : settled)}
      {pair && <PageTurn turn={turn} sheet={PAPER}><div className="jsheet" />{sheet(pair[0])}</PageTurn>}
      {!leafed && <PageTurn turn={leaf} sheet={PAPER}><div className="jsheet" /></PageTurn>}
    </>
  )
}

/** Закладки лежат между страниц: над обрезом видны только концы, у выбранной длиннее. */
function Ribbons<T extends string>({ tabs, tab, onTab, words }: { tabs: readonly (readonly [T, string])[]; tab: T; onTab: (t: T) => void; words: MotionValue<number> }) {
  const y = useTransform(words, (v) => `${(1 - v) * 100}%`)
  return (
    <div className="ribbons" role="tablist">
      {tabs.map(([t, label]) => (
        <motion.button key={t} type="button" role="tab" data-quiet aria-selected={tab === t} onClick={() => onTab(t)} style={{ y, ['--out' as string]: `${PULLED - (tab === t ? PULLED : TUCKED)}px` }}>
          <span className="jrib"><i /><em>{label}</em></span>
        </motion.button>
      ))}
    </div>
  )
}
