/** Что и где стоит в 3D-комнате: собирает кадр из раскладки полок, предметов в DOM, прокрутки и наклона. */
import { artBounds, cabinetFrame, cabinetTop, type Draw, moved, railTop, ROW, SIDE_BOX, SIDE_W, SPINE_H, cubbyLeft, slideWindow, slidingShelves, spineStart, type Stage, tableRect } from './cabinet'
import { type Box, Chests } from './chests'
import { HomeScene, type SceneDraw } from './HomeScene'
import { type Rect, shiftAt, type Tilt } from './projection'
import { PROPS, seat } from './seat'

export interface ShelfBox { id: string; title: string; color: string; w: number; lampDx: number }
export interface SideBox { id: string; title: string; color: string; cover?: string }

export interface RoomInput {
  stage: Stage
  scale: number
  rows: ShelfBox[][][]
  /** [любимые, частые] */
  sides: [SideBox[], SideBox[]]
  matches?: Set<string>
  focusId?: string
  hiddenId?: string
  /** игра открыта: предметы на сукне и кнопки гаснут */
  busy: boolean
}

/** Предмет, место которого берём из DOM: атрибут data-h3d. */
interface Prop { node: string; rect: Rect; dim: boolean }

const DEPTH: Record<string, [number, number]> = {
  Plaque: [0.27, 0.064], Medal: [0.3, 0.048], Drawer: [0.39, 0.063], FindButton: [0.4, 0.08],
  CaseEdge: [0.35, 0.065], CaseRivet: [0.352, 0.035], Die: [0.6, 0.15],
}
const depthOf = (node: string): [number, number] =>
  node === 'RoundButton_0' ? [0.316, 0.056] : node.startsWith('RoundButton') ? [0.39, 0.063] : DEPTH[node.replace(/_\d+$/, '')] ?? [0.6, 0.125]
const BAR = /^(RoundButton_[1-9]|Drawer|FindButton)/
const BAR_FRONT = 0.78

const MAX_DPR = 3

export class Room {
  private input?: RoomInput
  private props: Prop[] = []
  private chests: Chests
  private queued = 0
  private layoutDirty = true
  private paused = false
  private lost = false
  private shownOnce = false
  private hold = false
  private tilt: Tilt = { x: 0, y: 0 }
  private seated = new Map<string, number>()
  private places = new WeakMap<Element, [number, number]>()
  private size = ''
  private fadeFrom = 0
  private fadeK = 1
  /** прогресс открытия игры 0…1 и оборот кубика 0…1 */
  private p = 0
  spin = 0
  get progress() {
    return this.p
  }
  set progress(v: number) {
    if (v === 0 && this.p > 0) this.fadeFrom = performance.now()
    this.p = v
  }
  scrollTop: () => number = () => 0

  private scene: HomeScene
  private canvas: HTMLCanvasElement
  private root: HTMLElement
  private onShown: (on: boolean) => void

  private constructor(scene: HomeScene, canvas: HTMLCanvasElement, root: HTMLElement, onShown: (on: boolean) => void) {
    this.scene = scene
    this.canvas = canvas
    this.root = root
    this.onShown = onShown
    const px = Math.min(MAX_DPR, window.devicePixelRatio || 1)
    this.chests = new Chests(Math.min(5.5, Math.max(3.5, px * 1.7)), () => this.touch())
    canvas.addEventListener('webglcontextlost', this.onLost)
    canvas.addEventListener('webglcontextrestored', this.onRestored)
  }
  static async create(canvas: HTMLCanvasElement, model: string, root: HTMLElement, onShown: (on: boolean) => void) {
    return new Room(await HomeScene.create(canvas, model), canvas, root, onShown)
  }

  private onLost = (e: Event) => {
    e.preventDefault()
    this.lost = true
    this.shownOnce = false
    this.onShown(false)
  }
  private onRestored = () => {
    this.lost = false
    this.touch()
  }

  update(input: RoomInput) {
    if (input.busy !== this.input?.busy) this.fadeFrom = performance.now()
    this.input = input
    this.touch()
  }

  /** Места предметов из DOM. Только пока комната стоит на месте: при открытой игре DOM увеличен. */
  measure() {
    const s = this.input
    if (!s || s.busy || this.progress > 0) return
    this.places = new WeakMap()
    const o = this.root.getBoundingClientRect()
    const k = o.width / 390
    const next: Prop[] = []
    this.root.querySelectorAll<HTMLElement>('[data-h3d]').forEach((el) => {
      const r = el.getBoundingClientRect()
      if (r.width < 1) return
      const node = el.dataset.h3d!
      next.push({ node, rect: artBounds(node, { x: (r.left - o.left) / k, y: (r.top - o.top) / k, w: r.width / k, h: r.height / k }), dim: !!el.closest('.dimrest') && !el.closest('.lit') })
    })
    if (JSON.stringify(next) === JSON.stringify(this.props)) return
    this.props = next
    this.touch()
  }

  touch() {
    this.layoutDirty = true
    this.request()
  }
  setTilt(t: Tilt) {
    if (Math.max(Math.abs(t.x - this.tilt.x), Math.abs(t.y - this.tilt.y)) < 0.012) return
    this.tilt = t
    this.request()
  }
  pause(on: boolean) {
    this.paused = on
    if (!on) this.request()
  }
  private request() {
    if (this.queued || this.paused || this.lost) return
    this.queued = requestAnimationFrame(() => {
      this.queued = 0
      this.draw()
    })
  }

  private fit(s: RoomInput) {
    const dpr = Math.min(MAX_DPR, window.devicePixelRatio || 1)
    const w = Math.round(390 * s.scale * dpr)
    const h = Math.round(s.stage.h * s.scale * dpr)
    const key = `${w}x${h}x${s.stage.h}`
    if (key === this.size) return
    this.size = key
    this.canvas.style.height = `${s.stage.h}px`
    this.scene.resize(390, s.stage.h, w, h)
  }

  private draw() {
    const s = this.input
    if (!s || this.paused || this.lost) return
    this.fit(s)
    if (this.layoutDirty) {
      const { draws, ready } = this.collect(s)
      this.layoutDirty = false
      // Первый кадр показываем, только когда готовы все видимые коробки: иначе полки мигнут пустыми.
      if (!this.shownOnce && !ready) return
      this.scene.render(draws, this.tilt, true)
      if (!this.shownOnce) {
        this.shownOnce = true
        this.onShown(true)
      }
    } else if (this.shownOnce) this.scene.render([], this.tilt, false)
    this.shift()
    if (this.fadeK > 0 && this.fadeK < 1) this.touch()
  }

  private collect(s: RoomInput): { draws: SceneDraw[]; ready: boolean } {
    const { stage } = s
    const view = this.scene.view
    const cabY = cabinetTop(stage)
    const at = (x: number, y: number, w: number, h: number): Rect => ({ x, y: y + cabY, w, h })
    const visible = 4 - stage.cutRows
    const top = Math.min(Math.max(0, this.scrollTop()), Math.max(0, (s.rows.length - visible) * ROW))
    const first = Math.floor(top / ROW + 1e-3)
    const slide = Math.max(0, top - first * ROW)
    const table: Draw = { node: 'Table', rect: tableRect(stage), z: 0.48, depth: 0.42, lit: true }
    const [a, b] = slideWindow(visible).map((y) => moved({ node: 'Beam_5', rect: at(0, y, 1, 1), z: 0.17, depth: 1 }, this.progress, stage).rect.y)
    this.scene.window(a, b, 0.17 - 0.26 * this.progress)
    let ready = true
    const out: SceneDraw[] = [
      { node: 'Wall', rect: { x: -390 * 0.11, y: -8, w: 390 * 1.22, h: stage.h + 16 }, z: -0.7, depth: 0.03 },
      ...cabinetFrame(visible, at), ...slidingShelves(visible, slide, at), table,
    ]

    const lightOf = (id: string) => (id === s.focusId ? 1.65 : !s.matches || s.matches.has(id) ? 1 : 0.28)
    const chest = (node: string, label: string, b: Box, rect: Rect, z: number, depth: number, light: number) => {
      const finish = this.chests.get(b)
      if (!finish) return false
      out.push({ node, rect, z, depth, light, lit: true, finish })
      if (finish.label) out.push({ node: label, rect, z: z + 0.0018, depth: 0.01, light, finish })
      return true
    }
    const lastRow = Math.min(s.rows.length, first + visible + (slide > 0.01 ? 1 : 0))
    for (let row = first; row < lastRow; row++)
      s.rows[row].forEach((cubby, c) => {
        let x = 79.7 + spineStart(c)
        cubby.forEach((g, i) => {
          const slot = (row % 5) * 8 + c * 4 + i
          const rect = at(x, railTop(row - first) - slide - SPINE_H, g.w, SPINE_H)
          x += g.w + 1
          if (g.id === s.hiddenId) return
          if (!chest(`Spine_${slot}`, `Label_${slot}`, this.box(g), rect, 0.075, 0.142, lightOf(g.id))) ready = false
        })
      })
    s.sides.forEach((games, side) =>
      games.slice(0, visible).forEach((g, i) => {
        if (g.id === s.hiddenId) return
        const slot = i + side * 4
        const [w, h] = SIDE_BOX
        const rect = at(cubbyLeft(side * 3) + (SIDE_W - w) / 2, railTop(i) - h, w, h)
        const light = !s.matches || s.matches.has(g.id) ? 1 : 0.32
        const b: Box = { title: g.title, color: g.color, cover: g.cover, w, h, lampDx: 0, side: true }
        // Обложка могла ещё не доехать: до тех пор стоит сундук с названием, комнату не держим.
        if (!chest(`Side_${slot}`, `Label_${52 + slot}`, b, rect, 0.085, 0.205, light) && !(g.cover && chest(`Side_${slot}`, `Label_${52 + slot}`, { ...b, cover: undefined }, rect, 0.085, 0.205, light))) ready = false
      }))
    // Соседние ряды печём заранее, чтобы при прокрутке не появлялись пустые места.
    if (ready) for (const row of [lastRow, lastRow + 1, first - 1, lastRow + 2, lastRow + 3, first - 2]) s.rows[row]?.flat().forEach((g) => this.chests.get(this.box(g)))

    const age = Math.min(1, (performance.now() - this.fadeFrom) / 260)
    this.fadeK = s.busy ? 1 - age : this.progress > 0 ? 0 : age
    if (s.busy ? age < 1 : age < 1 && this.progress <= 0) this.fadeK = Math.min(0.999, Math.max(0.001, this.fadeK))
    const fade = this.fadeK
    if (fade > 0.002 && !this.hold) {
      // Цепочки вывески и монеты уходят вверх за край экрана: на iPhone звеньев больше (там строка статуса выше).
      let n = 0
      for (const [x, h] of [[119, 18], [260, 18], [352, 27]])
        for (let y = stage.top; y > -18; y -= 18)
          out.push({ node: `Chain_${n++}`, rect: { x, y, w: 10, h: y === stage.top ? h : 19 }, z: 0.24, depth: 0.055, lit: fade > 0.6, fade })
      for (const p of this.props) {
        const [far, depth] = depthOf(p.node)
        // На коротком экране (Safari с панелями) нижний ряд кнопок заходит на стол: тогда он перед столом, а не под ним.
        const z = BAR.test(p.node) && p.rect.y < table.rect.y + table.rect.h ? BAR_FRONT : far
        if (z !== far) this.seated.set(p.node, z)
        else this.seated.delete(p.node)
        let d: SceneDraw = { node: p.node, rect: p.rect, z, depth, lit: fade > 0.6, light: p.dim ? 0.55 : 1, fade, angle: p.node === 'Die' ? -6 * Math.PI * this.spin : 0 }
        if (PROPS.includes(p.node)) {
          d = { ...d, ...seat(view, table, d) }
          this.seated.set(p.node, d.z)
        }
        out.push(d)
      }
    }
    return { draws: this.progress > 0 ? out.map((d) => ({ ...d, ...moved(d, this.progress, stage) })) : out, ready }
  }

  private box = (g: ShelfBox): Box => ({ title: g.title, color: g.color, w: g.w, h: SPINE_H, lampDx: g.lampDx, side: false })

  /** Надписи DOM едут вместе с предметами, на которых написаны: data-z — глубина, data-on — предмет на сукне. */
  private shift() {
    const els = [...this.root.querySelectorAll<HTMLElement>('[data-z]')]
    if (this.tilt.x === 0 && this.tilt.y === 0) return els.forEach((el) => { if (el.style.translate) el.style.translate = '' })
    // Сначала все места, потом все сдвиги: иначе браузер пересчитывает вёрстку на каждой надписи.
    const at = els.map((el) => this.place(el))
    els.forEach((el, i) => {
      const z = (el.dataset.on && this.seated.get(el.dataset.on)) || Number(el.dataset.z)
      const [x, y] = shiftAt(this.scene.view, at[i][0], at[i][1], z, this.tilt)
      el.style.translate = `${x.toFixed(2)}px ${y.toFixed(2)}px`
    })
  }

  /** Середина надписи в покое. От места зависит сдвиг: у края экрана поворот камеры заметнее, чем в центре. */
  private place(el: HTMLElement): [number, number] {
    const known = this.places.get(el)
    if (known) return known
    const o = this.root.getBoundingClientRect(), r = el.getBoundingClientRect(), k = o.width / 390
    const [dx, dy = 0] = (el.style.translate || '0 0').split(' ').map((v) => parseFloat(v) || 0)
    const at: [number, number] = [(r.left + r.width / 2 - o.left) / k - dx, (r.top + r.height / 2 - o.top) / k - dy]
    this.places.set(el, at)
    return at
  }

  /** Полки без кнопок и надписей — картинкой: стена позади, когда камера поворачивает к столу с кейсом. */
  snapshot(): HTMLCanvasElement | undefined {
    const s = this.input
    if (!s || this.lost || !this.shownOnce) return undefined
    this.hold = true
    this.scene.render(this.collect(s).draws, { x: 0, y: 0 }, true)
    const c = document.createElement('canvas')
    c.width = this.canvas.width
    c.height = this.canvas.height
    c.getContext('2d')!.drawImage(this.canvas, 0, 0)
    this.hold = false
    // Комната под кейсом остаётся с кнопками: они гаснут и проступают вместе с ним, а не скачком.
    this.scene.render(this.collect(s).draws, this.tilt, true)
    return c
  }

  dispose() {
    cancelAnimationFrame(this.queued)
    this.canvas.removeEventListener('webglcontextlost', this.onLost)
    this.canvas.removeEventListener('webglcontextrestored', this.onRestored)
    this.chests.dispose()
    this.scene.dispose()
  }
}
