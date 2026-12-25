/** Стол с кейсом у соседней стены (CaseScene.kt, CaseThings.kt, CaseLight.kt): та же модель, лампа и камера, что в APK. */
import {
  AmbientLight, CanvasTexture, Color, DataTexture, EquirectangularReflectionMapping, FloatType, type Material, Matrix4, Mesh, type MeshBasicMaterial, NoToneMapping,
  type Object3D, PCFShadowMap, PerspectiveCamera, PMREMGenerator, PointLight, Quaternion, Scene, SpotLight, SRGBColorSpace, Vector3, WebGLRenderer, type WebGLRenderTarget,
} from 'three'
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js'
import model from '../../assets/models/case_room.glb?url'
import { LampSway } from '../home3d/light'
import { END, FOV, type Frame, HALF, type Item, latch, LEAN, leaned, lid, LID_OPEN, pose, ray, type Spot, TABLE_TOP, TABLE_X } from './timeline'

const MODEL_ASPECT = 390 / 844
/** Лампа за откинутой крышкой и левее: крышка, кейс и вещи бросают тени вниз и вправо. */
const LAMP = new Vector3(TABLE_X + 0.75, 2.25, -0.8)

/** Что ставит вёрстка: [узел, на крышке, надпись, высота над столом или глубина в крышке]. */
const PARTS = {
  plate: ['Plate', true, false, 0.031], words: ['Words', true, true, 0.028],
  back: ['Back', false, false, 0], backWords: ['BackWords', false, true, 0.002],
} as const
export type Part = keyof typeof PARTS
/** Табличка утоплена в сукно между бортами крышки и за них не выходит. */
const IN_LID = 0.365

/** Вещь под пальцем: дальний край приподнимается, будто её вынимают из гнезда. */
class Press {
  aim = 0
  private at = 0
  private speed = 0
  private q: Quaternion
  private y: Vector3
  private node: Object3D
  constructor(node: Object3D) {
    this.node = node
    this.q = node.quaternion.clone()
    this.y = node.position.clone()
  }
  step(seconds: number): boolean {
    if (this.at === this.aim && this.speed === 0) return false
    for (let left = Math.min(0.1, seconds); left > 0; left -= 0.004) {
      const dt = Math.min(left, 0.004)
      this.speed += ((this.aim - this.at) * 700 - this.speed * 30) * dt
      this.at += this.speed * dt
    }
    if (Math.abs(this.aim - this.at) < 0.002 && Math.abs(this.speed) < 0.02) {
      this.at = this.aim
      this.speed = 0
    }
    this.node.quaternion.copy(this.q).multiply(new Quaternion().setFromAxisAngle(new Vector3(1, 0, 0), this.at * 0.085))
    this.node.position.copy(this.y).addScaledVector(new Vector3(0, 1, 0).applyQuaternion(this.q), this.at * 0.005)
    return true
  }
}

/** Комната, какой её видят латунь и стекло: лампа, тёплый отсвет полок, сукно внизу. */
function roomInBrass(r: WebGLRenderer): WebGLRenderTarget {
  const W = 128, H = 64
  const glows = [
    { from: new Vector3(0.45, 0.85, -0.5).normalize(), c: [1, 0.82, 0.55], power: 3.2, width: 0.1 },
    { from: new Vector3(-0.5, 0.5, 0.7).normalize(), c: [0.9, 0.55, 0.28], power: 0.8, width: 0.25 },
    { from: new Vector3(0, -1, 0), c: [0.1, 0.2, 0.12], power: 0.7, width: 0.7 },
  ]
  const px = new Float32Array(W * H * 4)
  const d = new Vector3()
  for (let y = 0, k = 0; y < H; y++) for (let x = 0; x < W; x++) {
    // Так three раскладывает направления по прямоугольной картинке.
    const u = ((x + 0.5) / W - 0.5) * 2 * Math.PI, v = ((y + 0.5) / H - 0.5) * Math.PI
    d.set(Math.cos(v) * Math.cos(u), Math.sin(v), Math.cos(v) * Math.sin(u))
    const c = [0.1, 0.07, 0.05]
    for (const g of glows) {
      const light = g.power * Math.exp((d.dot(g.from) - 1) / g.width)
      for (let i = 0; i < 3; i++) c[i] += g.c[i] * light
    }
    for (let i = 0; i < 3; i++) px[k++] = Math.min(1, c[i] / 2)
    px[k++] = 1
  }
  const flat = new DataTexture(px, W, H, undefined, FloatType)
  flat.mapping = EquirectangularReflectionMapping
  flat.needsUpdate = true
  const gen = new PMREMGenerator(r)
  const out = gen.fromEquirectangular(flat)
  gen.dispose()
  flat.dispose()
  return out
}

export class CaseScene {
  private renderer: WebGLRenderer
  private scene = new Scene()
  private camera = new PerspectiveCamera(FOV, 1, 0.02, 40)
  private lamp = new SpotLight(new Color().setRGB(1, 0.79, 0.54), 15.6, 4.5, 0.6, 1 - 0.2 / 0.6, 2)
  private sway = new LampSway()
  private mirror?: WebGLRenderTarget
  private wall?: Object3D
  private lid?: Object3D
  private latch?: Object3D
  private items = new Map<Item, Press>()
  private parts = new Map<Part, Object3D>()
  private spots = new Map<Part, Spot>()
  private seats = new Map<Part, Matrix4>()
  private shelves?: CanvasTexture
  private width = 0
  private height = 0
  private onLost: () => void
  private canvas: HTMLCanvasElement
  private raf = 0
  private last = 0
  private t = END
  private closing = false
  private tilt = { x: 0, y: 0 }
  /** кейс закрыт инструментом: рисовать незачем */
  resting = false
  private place: Frame = { height: 0.532, x: 0.5, y: 0.507 }

  private constructor(canvas: HTMLCanvasElement, onLost: () => void) {
    this.canvas = canvas
    this.onLost = onLost
    const r = (this.renderer = new WebGLRenderer({ canvas, antialias: true, alpha: false }))
    r.setPixelRatio(1)
    r.outputColorSpace = SRGBColorSpace
    r.toneMapping = NoToneMapping
    r.shadowMap.enabled = true
    r.shadowMap.type = PCFShadowMap
    this.scene.background = new Color().setRGB(0.04, 0.024, 0.016)
    // Рассеянный свет Filament уже поделён на π, в three — нет; часть его приходит с отражениями.
    this.scene.add(new AmbientLight(new Color().setRGB(0.9, 0.75, 0.57), 0.43 * Math.PI))
    this.mirror = roomInBrass(r)
    this.scene.environment = this.mirror.texture
    this.scene.environmentIntensity = 0.5
    const lamp = this.lamp
    lamp.position.copy(LAMP)
    lamp.target.position.set(TABLE_X, TABLE_TOP, 0)
    lamp.castShadow = true
    lamp.shadow.mapSize.set(2048, 2048)
    lamp.shadow.radius = 5
    lamp.shadow.bias = -0.0004
    lamp.shadow.normalBias = 0.003
    lamp.shadow.camera.near = 0.5
    const far = new PointLight(new Color().setRGB(1, 0.6, 0.31), 0.8, 5, 2)
    far.position.set(0.6, 2.2, -1.2)
    this.scene.add(lamp, lamp.target, far)
    canvas.addEventListener('webglcontextlost', this.lost)
  }

  private lost = () => this.onLost()

  static async create(canvas: HTMLCanvasElement, onLost: () => void): Promise<CaseScene> {
    const s = new CaseScene(canvas, onLost)
    try {
      const { scene } = await new GLTFLoader().loadAsync(model)
      scene.traverse((o) => {
        if (!(o instanceof Mesh)) return
        const lampPart = /^(Bulb|Shade|Cord)$/.test(o.name)
        const words = /Words$/.test(o.name)
        o.castShadow = !lampPart && !words && !/^Item_glass\.?glass$/.test(o.name)
        o.receiveShadow = !lampPart && !words
        const map = (o.material as MeshBasicMaterial).map
        if (map) map.anisotropy = 4
      })
      s.wall = scene.getObjectByName('WallA')
      s.lid = scene.getObjectByName('LidHinge')
      s.latch = scene.getObjectByName('LatchPivot')
      for (const item of ['first', 'score', 'journal', 'dice', 'glass'] as Item[]) {
        const node = scene.getObjectByName(`Item_${item}`)
        if (node) s.items.set(item, new Press(node))
      }
      s.scene.add(scene)
      for (const part of Object.keys(PARTS) as Part[]) {
        const node = scene.getObjectByName(PARTS[part][0])
        if (!node) continue
        node.matrixAutoUpdate = false
        node.visible = false
        s.parts.set(part, node)
        if (PARTS[part][2]) {
          // Надпись лежит на сукне: ворс на волос выше не должен её съедать.
          const m = (node as Mesh).material as MeshBasicMaterial
          m.depthTest = m.depthWrite = false
          node.renderOrder = 7
        }
      }
      // Первый кадр собирает шейдеры и загружает картинки: делаем это заранее, а не на ходу.
      s.resize(90, 200)
      s.lid?.rotateX(-1)
      s.lid?.updateMatrixWorld()
      await s.renderer.compileAsync(s.scene, s.camera)
      s.lid?.rotateX(1)
      s.draw()
    } catch (e) {
      s.dispose()
      throw e
    }
    return s
  }

  get aspect() {
    return this.width / this.height
  }
  get frame() {
    return this.place
  }
  set frame(f: Frame) {
    const p = this.place
    if (Math.abs(f.height - p.height) + Math.abs(f.x - p.x) + Math.abs(f.y - p.y) < 1e-5) return
    this.place = f
    this.seats.clear()
  }

  resize(w: number, h: number) {
    if (w === this.width && h === this.height) return
    this.width = w
    this.height = h
    this.seats.clear()
    this.renderer.setSize(w, h, false)
    this.camera.aspect = w / h
    this.camera.updateProjectionMatrix()
    // Стена с полками в модели — под экран 390×844; растягиваем, чтобы снимок занял всё окно.
    if (this.wall) this.wall.scale.x = w / h / MODEL_ASPECT
  }

  private texture(picture: HTMLCanvasElement) {
    const t = new CanvasTexture(picture)
    t.colorSpace = SRGBColorSpace
    t.flipY = false
    t.generateMipmaps = false
    t.minFilter = 1006
    return t
  }

  /** Полки, от которых отворачиваемся: снимок комнаты на стене за спиной. */
  setShelves(picture: HTMLCanvasElement) {
    if (!(this.wall instanceof Mesh)) return
    this.shelves?.dispose()
    const m = this.wall.material as MeshBasicMaterial
    m.map = this.shelves = this.texture(picture)
    m.needsUpdate = true
  }

  /** Табличка, кнопка или надпись стоит там, где её место в вёрстке. */
  put(part: Part, spot: Spot, picture?: HTMLCanvasElement) {
    const old = this.spots.get(part)
    if (!old || old.x !== spot.x || old.y !== spot.y || old.w !== spot.w || old.h !== spot.h) {
      this.spots.set(part, spot)
      this.seats.delete(part)
    }
    const node = this.parts.get(part)
    if (picture && node) {
      const m = (node as Mesh).material as MeshBasicMaterial
      m.map?.dispose()
      m.map = this.texture(picture)
      m.needsUpdate = true
    }
  }

  press(item: Item, down: boolean) {
    const p = this.items.get(item)
    if (p) p.aim = down ? 1 : 0
    this.wake()
  }
  lean(x: number, y: number) {
    this.tilt = { x, y }
    if (!this.resting) this.wake()
  }

  private wake() {
    if (this.raf || this.width < 100) return
    this.raf = requestAnimationFrame((now) => {
      this.raf = 0
      const seconds = this.last ? (now - this.last) / 1000 : 1 / 60
      let moving = this.sway.step(this.tilt, seconds)
      for (const i of this.items.values()) moving = i.step(seconds) || moving
      this.draw()
      this.last = moving ? now : 0
      if (moving && !this.resting) this.wake()
    })
  }

  /** Кадр поездки. */
  render(t: number, closing = false) {
    this.t = t
    this.closing = closing
    this.draw()
  }

  private draw() {
    const p = leaned(pose(this.t, this.aspect, this.place), this.t, this.place, this.tilt.x, this.tilt.y)
    this.camera.position.copy(p.eye)
    this.camera.quaternion.copy(p.q)
    // Лампа ходит шире, чем в APK, и навстречу взгляду: раньше сдвиг тени и сдвиг камеры гасили друг друга,
    // и тень казалась нарисованной (владелец, 24.12).
    this.lamp.position.set(LAMP.x + 0.6 * this.sway.y, LAMP.y, LAMP.z - 1.1 * this.sway.x)
    if (this.lid) this.lid.rotation.x = -lid(this.t, this.closing)
    if (this.latch) this.latch.rotation.x = latch(this.t)
    this.seat()
    this.renderer.render(this.scene, this.camera)
  }

  private seat() {
    if (!this.lid) return
    this.lid.updateWorldMatrix(true, false)
    for (const [part, spot] of this.spots) {
      const node = this.parts.get(part)
      if (!node) continue
      let at = this.seats.get(part)
      if (!at) this.seats.set(part, (at = this.measure(part, spot)))
      node.visible = true
      if (PARTS[part][1]) node.matrix.multiplyMatrices(this.lid.matrixWorld, at)
      else node.matrix.copy(at)
      node.matrixWorldNeedsUpdate = true
    }
  }

  /** Единица модели становится шириной места; на крышке — вдоль самой крышки. */
  private measure(part: Part, spot: Spot): Matrix4 {
    const [, onLid, printed, height] = PARTS[part]
    const aspect = this.aspect
    const last = pose(END, aspect, this.place)
    const way = ray(spot.x + spot.w / 2, spot.y + spot.h / 2, last, aspect)
    const scale = spot.w * 2 * HALF * aspect
    const long = printed ? spot.h / (spot.w * aspect) / Math.cos(LEAN) : 1
    const m = new Matrix4()
    if (!onLid) {
      const depth = (TABLE_TOP + height - last.eye.y) / way.y
      const at = last.eye.clone().addScaledVector(way, depth)
      const s = scale * depth
      return m.fromArray([0, 0, s, 0, 0, s, 0, 0, -s * long, 0, 0, 0, at.x, at.y, at.z, 1])
    }
    const lid = this.lid!
    const open = new Matrix4().compose(lid.position, new Quaternion().setFromAxisAngle(new Vector3(1, 0, 0), -LID_OPEN), lid.scale)
    const inside = new Matrix4().multiplyMatrices(lid.parent!.matrixWorld, open).invert()
    const eye = last.eye.clone().applyMatrix4(inside)
    const dir = last.eye.clone().add(way).applyMatrix4(inside).sub(eye)
    const depth = (height - eye.y) / dir.y
    const s = printed ? scale * depth : Math.min(scale * depth, IN_LID)
    // Крышка лежит на спине: «вверх» от её сукна — вниз в её осях.
    return m.fromArray([s, 0, 0, 0, 0, -s, 0, 0, 0, 0, -s * long, 0, eye.x + dir.x * depth, height, eye.z + dir.z * depth, 1])
  }

  dispose() {
    cancelAnimationFrame(this.raf)
    this.canvas.removeEventListener('webglcontextlost', this.lost)
    this.scene.traverse((o) => {
      if (!(o instanceof Mesh)) return
      o.geometry.dispose()
      for (const m of [o.material].flat() as Material[]) {
        ;(m as MeshBasicMaterial).map?.dispose()
        m.dispose()
      }
    })
    this.shelves?.dispose()
    this.mirror?.dispose()
    this.lamp.dispose()
    this.renderer.dispose()
  }
}
