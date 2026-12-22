import { type RefObject, useEffect, useLayoutEffect, useRef } from 'react'
import model from '../../assets/models/home_room.glb?url'
import { diceSpin, drawerP, openP } from '../openMove'
import { tiltX, tiltY } from '../tilt'
import { setRoomSnapshot } from '../roomSnapshot'
import { Room, type RoomInput } from './room'

interface Props extends RoomInput {
  /** прокручиваемое окно шкафа */
  win: RefObject<HTMLDivElement | null>
  /** комнату не видно (открыт инструментарий) */
  paused: boolean
  onShown: (on: boolean) => void
  onFail: () => void
}

/** Объёмная комната под обычной страницей: сама страница остаётся для касаний, надписей и скринридера. */
export default function Home3D({ win, paused, onShown, onFail, ...input }: Props) {
  const canvas = useRef<HTMLCanvasElement>(null)
  const room = useRef<Room>(undefined)
  const latest = useRef(input)
  const pausedNow = useRef(paused)
  const report = useRef({ onShown, onFail })

  // После каждой перерисовки страницы: предметы на сукне могли сдвинуться (плашка фильтра, «чьи»).
  useLayoutEffect(() => {
    latest.current = input
    pausedNow.current = paused
    report.current = { onShown, onFail }
    room.current?.update(input)
    room.current?.measure()
  })

  useEffect(() => {
    const el = canvas.current!
    const root = el.parentElement!
    let alive = true
    const undo: (() => void)[] = []
    Room.create(el, model, root, (on) => report.current.onShown(on))
      .then((r) => {
        if (!alive) return r.dispose()
        room.current = r
        r.scrollTop = () => win.current?.scrollTop ?? 0
        r.progress = openP.get()
        r.setTilt({ x: tiltX.get(), y: tiltY.get() })
        r.update(latest.current)
        r.measure()
        r.pause(pausedNow.current || document.hidden)
        const scroll = () => r.touch()
        const w = win.current
        w?.addEventListener('scroll', scroll, { passive: true })
        const seen = () => r.pause(pausedNow.current || document.hidden)
        document.addEventListener('visibilitychange', seen)
        const turn = () => r.setTilt({ x: tiltX.get(), y: tiltY.get() })
        undo.push(
          () => w?.removeEventListener('scroll', scroll),
          () => document.removeEventListener('visibilitychange', seen),
          openP.on('change', (v) => { r.progress = v; r.touch(); if (v === 0) requestAnimationFrame(() => r.measure()) }),
          drawerP.on('change', (v) => { r.drawer = Math.max(0, v); r.touch() }),
          diceSpin.on('change', (v) => { r.spin = v; r.touch() }),
          tiltX.on('change', turn), tiltY.on('change', turn),
        )
        setRoomSnapshot(() => r.snapshot())
        void document.fonts?.ready.then(() => r.measure())
      })
      .catch((e: unknown) => {
        console.warn('3D-комната не открылась, остаётся рисованная', e)
        if (alive) report.current.onFail()
      })
    return () => {
      alive = false
      undo.forEach((f) => f())
      setRoomSnapshot(undefined)
      room.current?.dispose()
      room.current = undefined
    }
  }, [win])

  useEffect(() => { room.current?.pause(paused || document.hidden) }, [paused])

  return <canvas id="room3d" ref={canvas} aria-hidden="true" />
}
