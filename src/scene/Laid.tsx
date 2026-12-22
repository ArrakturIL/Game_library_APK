import { type ReactNode } from 'react'
import { motion, useIsPresent } from 'motion/react'
import { SHEET_IN, SHEET_OUT, SOFT, SOFT_BACK } from './passage'

/** Лист кладут на стол: выезжает снизу и выпрямляется из лёгкого поворота; убирают так же (Modifier.laid). */
const laid = {
  away: { y: '30%', rotate: -3, opacity: 0, transition: { duration: SHEET_OUT, ease: SOFT_BACK, opacity: { duration: SHEET_OUT / 2.4, delay: SHEET_OUT * (1 - 1 / 2.4), ease: 'linear' } } },
  here: { y: 0, rotate: 0, opacity: 1, transition: { duration: SHEET_IN, ease: SOFT, opacity: { duration: SHEET_IN / 2.4, ease: 'linear' } } },
} as const

/** Лист комнаты поверх затемнённых полок. Ставить внутрь AnimatePresence. */
export function Laid({ children }: { children: ReactNode }) {
  const here = useIsPresent()
  return <motion.div className={here ? 'laid' : 'laid away'} inert={!here} variants={laid} initial="away" animate="here" exit="away">{children}</motion.div>
}

/** Бумажный лист поверх инструмента, тап мимо закрывает. Ставить внутрь AnimatePresence. */
export function PaperSheet({ children, onClose, tall }: { children: ReactNode; onClose: () => void; tall?: boolean }) {
  const here = useIsPresent()
  return (
    <motion.div className="tsheet" inert={!here} onClick={onClose} initial={{ backgroundColor: 'rgba(5,3,2,0)' }} animate={{ backgroundColor: 'rgba(5,3,2,.6)', transition: { duration: SHEET_IN } }} exit={{ backgroundColor: 'rgba(5,3,2,0)', transition: { duration: SHEET_OUT } }}>
      <motion.div className={tall ? 'paper tall' : 'paper'} onClick={(e) => e.stopPropagation()} variants={laid} initial="away" animate="here" exit="away">{children}</motion.div>
    </motion.div>
  )
}
