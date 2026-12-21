/** Мастерская коробок: печёт лица в воркере, рисует надписи и держит около дюжины рядов готовыми. */
import { CanvasTexture, DataTexture, LinearFilter, LinearMipmapLinearFilter, SRGBColorSpace, type Texture } from 'three'
import { bakeChest, type ChestSpec } from './chestMaps'
import { drawLabel } from './chestLabel'
import { hash } from '../layout'
import { readableUrl } from '../../data/coverColor'

export interface Box {
  title: string
  /** #rrggbb */
  color: string
  /** размер лица в единицах сцены */
  w: number
  h: number
  lampDx: number
  /** обложка (только у коробок лицом к нам) */
  cover?: string
  side: boolean
}

export interface Finish { front: Texture; label?: Texture }

const KEEP = 104

export class Chests {
  private done = new Map<string, Finish>()
  private busy = new Set<string>()
  private specs = new Map<string, Box>()
  private worker?: Worker
  private fonts?: Promise<unknown>
  private dead = false
  private r: number
  private onReady: () => void
  constructor(r: number, onReady: () => void) {
    this.r = r
    this.onReady = onReady
    try {
      this.worker = new Worker(new URL('./chest.worker.ts', import.meta.url), { type: 'module' })
      this.worker.onmessage = (e: MessageEvent<{ key: string; w: number; h: number; px: Uint8ClampedArray<ArrayBuffer> }>) => void this.baked(e.data)
      this.worker.onerror = () => {
        // Воркер не запустился — печём здесь же, по одной.
        this.worker?.terminate()
        this.worker = undefined
        for (const key of this.busy) this.here(key)
      }
    } catch {
      this.worker = undefined
    }
  }

  private key = (b: Box) => `${b.side ? 'L' : 'S'}|${b.title}|${b.color}|${b.w.toFixed(2)}|${b.lampDx.toFixed(1)}|${b.cover ?? ''}`

  /** Готовое лицо коробки; если его ещё нет — ставит в очередь и возвращает undefined. */
  get(b: Box): Finish | undefined {
    const key = this.key(b)
    const f = this.done.get(key)
    if (f) {
      this.done.delete(key)
      this.done.set(key, f)
      return f
    }
    if (!this.busy.has(key)) {
      this.busy.add(key)
      this.specs.set(key, b)
      if (b.cover) this.photo(key, b)
      else this.bake(key)
    }
    return undefined
  }

  private spec(key: string): ChestSpec {
    const b = this.specs.get(key)!
    return { key, seed: hash(b.title), color: parseInt(b.color.slice(1, 7), 16), w: Math.round(b.w * this.r), h: Math.round(b.h * this.r), r: this.r, lampDx: b.lampDx }
  }
  private bake(key: string) {
    if (this.worker) this.worker.postMessage(this.spec(key))
    else this.here(key)
  }
  private here(key: string) {
    setTimeout(() => {
      if (this.dead || !this.specs.has(key)) return
      const s = this.spec(key)
      void this.baked({ key, w: s.w, h: s.h, px: bakeChest(s) })
    }, 0)
  }

  private async baked({ key, w, h, px }: { key: string; w: number; h: number; px: Uint8ClampedArray<ArrayBuffer> }) {
    this.fonts ??= Promise.race([
      Promise.all(['абвАБВ', 'abcABC'].map((t) => document.fonts.load('20px Kurale', t))),
      new Promise((ok) => setTimeout(ok, 3000)),
    ]).catch(() => undefined)
    await this.fonts
    const b = this.specs.get(key)
    if (this.dead || !b) return
    // Строки сверху вниз, как в картинке: у GLB развёртка без переворота.
    const front = new DataTexture(px, w, h)
    front.flipY = false
    this.put(key, { front: tune(front), label: tune(plain(drawLabel(b.title, b.w, b.h, Math.min(8, this.r * 1.35), b.side))) })
  }

  private photo(key: string, b: Box) {
    const img = new Image()
    img.crossOrigin = 'anonymous'
    img.onload = () => {
      if (this.dead) return
      const c = document.createElement('canvas')
      c.width = Math.round(b.w * this.r)
      c.height = Math.round(b.h * this.r)
      const g = c.getContext('2d')!
      g.fillStyle = b.color
      g.fillRect(0, 0, c.width, c.height)
      const k = Math.min(c.width / img.naturalWidth, c.height / img.naturalHeight)
      const w = img.naturalWidth * k
      const h = img.naturalHeight * k
      g.imageSmoothingQuality = 'high'
      g.drawImage(img, (c.width - w) / 2, (c.height - h) / 2, w, h)
      const soft = g.createLinearGradient(0, 0, 0, c.height)
      soft.addColorStop(0, 'rgba(15,8,3,.03)')
      soft.addColorStop(1, 'rgba(22,8,2,.16)')
      g.fillStyle = soft
      g.fillRect(0, 0, c.width, c.height)
      this.put(key, { front: tune(plain(c)) })
    }
    // Картинку не прочитать — коробка остаётся сундуком с названием.
    img.onerror = () => this.bake(key)
    img.src = readableUrl(b.cover!)
  }

  private put(key: string, f: Finish) {
    this.busy.delete(key)
    this.specs.delete(key)
    this.done.set(key, f)
    for (const [k, old] of this.done) {
      if (this.done.size <= KEEP) break
      this.done.delete(k)
      old.front.dispose()
      old.label?.dispose()
    }
    this.onReady()
  }

  dispose() {
    this.dead = true
    this.worker?.terminate()
    for (const f of this.done.values()) {
      f.front.dispose()
      f.label?.dispose()
    }
    this.done.clear()
  }
}

function plain(c: HTMLCanvasElement) {
  const t = new CanvasTexture(c)
  t.flipY = false
  return t
}

function tune<T extends Texture>(t: T): T {
  t.colorSpace = SRGBColorSpace
  t.minFilter = LinearMipmapLinearFilter
  t.magFilter = LinearFilter
  t.generateMipmaps = true
  t.anisotropy = 4
  t.needsUpdate = true
  return t
}
