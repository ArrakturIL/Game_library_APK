/** Отрисовка 3D-комнаты: те же модели, камера и свет, что в APK (HomeScene.kt, HomeMeshes.kt), только на three.js. */
import {
  AmbientLight, CanvasTexture, Color, type Material, Matrix4, Mesh, type MeshBasicMaterial, type MeshStandardMaterial, NoToneMapping,
  type Object3D, PCFShadowMap, PerspectiveCamera, Plane, Scene, SRGBColorSpace, Vector3, WebGLRenderer,
} from 'three'
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js'
import type { Draw } from './cabinet'
import type { Finish } from './chests'
import { Lamps, LIFT, OPEN_LIFT, SHADED, towards } from './light'
import { TABLE_DEPTH } from './opened'
import { FOV, projection, type Projection, type Tilt } from './projection'

export interface SceneDraw extends Draw {
  finish?: Finish
  /** прозрачность: кнопки и предметы гаснут, когда открывают игру */
  fade?: number
  /** предмет открытой игры: табличка сама тени не бросает и чужую не ловит */
  arrives?: boolean
  /** лампочка своей ячейки, в пикселях сцены */
  lamp?: [x: number, y: number]
}

interface Node {
  root: Object3D
  parts: Mesh[]
}

/** Лампочка ячейки (HomeLamps.kt) светит только на стенки и коробки своей ячейки, поэтому считаем её прямо в их материале: */
/** восемнадцать настоящих источников замедлили бы всю комнату. */
function lampLit(m: MeshStandardMaterial) {
  const at = (m.userData.lamp = { value: new Vector3(0, 0, -99) })
  m.onBeforeCompile = (s) => {
    s.uniforms.cubbyLamp = at
    s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nvarying vec3 vRoom;\nvarying vec3 vRoomN;')
      .replace('#include <project_vertex>', `#include <project_vertex>
        vRoom = (modelMatrix * vec4(position, 1.0)).xyz;
        vRoomN = normalize(mat3(modelMatrix) * (normal / vec3(dot(modelMatrix[0], modelMatrix[0]), dot(modelMatrix[1], modelMatrix[1]), dot(modelMatrix[2], modelMatrix[2]))));`)
    s.fragmentShader = s.fragmentShader.replace('#include <common>', '#include <common>\nuniform vec3 cubbyLamp;\nvarying vec3 vRoom;\nvarying vec3 vRoomN;')
      .replace('#include <opaque_fragment>', `
        vec3 way = cubbyLamp - vRoom;
        float d2 = max(dot(way, way), 1e-4);
        float reach = clamp(1.0 - pow(d2 / 0.64, 2.0), 0.0, 1.0);
        outgoingLight += diffuseColor.rgb * RECIPROCAL_PI * vec3(1.0, 0.63, 0.31) * 0.16 * max(0.0, dot(normalize(vRoomN), way / sqrt(d2))) * reach * reach / d2;
        #include <opaque_fragment>`)
  }
  m.customProgramCacheKey = () => 'cubby-lamp'
  return m
}

/** Что гаснет вместе с шапкой и сукном. */
const FADES = /^(Chain|Plaque|RoundButton|Medal|Drawer|FindButton|CaseEdge|CaseRivet|Meeple|Hourglass|Weight|Age|Cards|Played|Owner|Die)/
const CHEST = /^(Spine|Side|Label)_/

/** Рисованные предметы берут весь свет от ламп комнаты; цвет только выравнивает слишком тёмный рисунок (HomeMeshes.dim). */
const PAINTS: Record<string, [r: number, g: number, b: number][]> = {
  Stat: [[0.8, 0.8, 0.8]],
  Note: [[0.5, 0.5, 0.5]],
  Drawer: [[1.35, 1.35, 1.35], [0.3, 0.13, 0.065]],
  Meeple: [[0.9, 0.9, 0.9]],
  Die: [[1.1, 1.1, 1.1]],
  Age: [[1.3, 1.3, 1.3], [0.17, 0.062, 0.029], [0.72, 0.4, 0.098]],
  Played: [[1.2, 1.2, 1.2], [0.45, 0.23, 0.063]],
  Owner: [[1.2, 1.2, 1.2], [0.45, 0.23, 0.063]],
  Cards: [0, 1, 2].flatMap(() => [[1.1, 1.1, 1.1], [0.34, 0.29, 0.22]] as [number, number, number][]),
  Weight: [[1.3, 1.3, 1.3], [1.3, 1.3, 1.3]],
  Hourglass: [[1.3, 1.3, 1.3], [1.3, 1.3, 1.3], [0.74, 0.8, 0.75]],
  Open: [[1, 1, 1]],
}
/** Под живой лампой орех шкафа выцветал: возвращаем ему прежний тёмный тёплый тон (замечание владельца, 22.12). */
const WALNUT = new Color().setRGB(0.5, 0.35, 0.23)
/** стенки ниш светлее шкафа: на совсем тёмных тень от лампы не видна */
const NICHE = new Color().setRGB(0.23, 0.075, 0.031)
const kind = (node: string) => node.replace(/_.*$/, '')
const SIGNS = ['Любимые', 'Частые']

export class HomeScene {
  readonly renderer: WebGLRenderer
  private scene = new Scene()
  private camera = new PerspectiveCamera(FOV, 1, 0.02, 40)
  private lamps = new Lamps(this.scene)
  private twins = new Map<string, number[]>()
  private lift = LIFT
  private nodes = new Map<string, Node>()
  private live = new Set<string>()
  private paints = new Map<string, string>()
  private p: Projection = projection(390, 844)
  private size: [number, number] = [390, 844]
  /** Окно, в котором видно едущие полки: выше карниза и ниже цоколя их режут эти две плоскости. */
  private slot = [new Plane(new Vector3(0, -1, 0), 9), new Plane(new Vector3(0, 1, 0), 9)]

  private constructor(canvas: HTMLCanvasElement) {
    this.renderer = new WebGLRenderer({ canvas, antialias: true, alpha: false, powerPreference: 'default' })
    const r = this.renderer
    r.setPixelRatio(1)
    r.outputColorSpace = SRGBColorSpace
    r.toneMapping = NoToneMapping
    r.shadowMap.enabled = true
    r.shadowMap.type = PCFShadowMap
    // Тени пересчитываем, только когда что-то сдвинулось: предмет или лампа.
    r.shadowMap.autoUpdate = false
    r.localClippingEnabled = true
    this.scene.background = new Color().setRGB(0.026, 0.014, 0.009)
    // Рассеянный свет Filament уже поделён на π, в three — нет. Его здесь меньше, а ламп больше, чем в APK (0.54):
    // общая яркость та же, но тени на сукне и в нишах темнее, иначе их не видно.
    this.scene.add(new AmbientLight(new Color().setRGB(1, 0.92, 0.82), 0.22 * Math.PI))
    this.scene.matrixWorldAutoUpdate = true
  }

  static async create(canvas: HTMLCanvasElement, model: string): Promise<HomeScene> {
    const s = new HomeScene(canvas)
    try {
      const gltf = await new GLTFLoader().loadAsync(model)
      const names: string[] = gltf.parser.json.nodes.map((n: { name: string }) => n.name)
      const roots = (await gltf.parser.getDependencies('node')) as Object3D[]
      roots.forEach((root, i) => {
        const parts: Mesh[] = []
        root.traverse((o) => { if ((o as Mesh).isMesh) parts.push(o as Mesh) })
        root.removeFromParent()
        root.matrixAutoUpdate = false
        s.nodes.set(names[i], { root, parts })
      })
      for (const [name, n] of s.nodes) s.prepare(name, n)
    } catch (e) {
      s.dispose()
      throw e
    }
    return s
  }

  /** Материалы один раз: свои у всего, что меняет цвет или гаснет, и порядок отрисовки. */
  private prepare(name: string, n: Node) {
    const twin = name.startsWith('Shade_')
    const slides = /^(Spine|Label)_/.test(name) || Number(/^Cubby_(\d+)/.exec(name)?.[1]) >= 8 || Number(/^Beam_(\d+)/.exec(name)?.[1]) >= 15
    const cubby = /^(Cubby|Spine|Side)_/.test(name)
    n.parts.forEach((m, i) => {
      m.frustumCulled = false
      if (twin) {
        m.castShadow = true
        const mat = m.material as MeshBasicMaterial
        mat.colorWrite = mat.depthWrite = false
        return
      }
      const beam = name.startsWith('Beam_')
      if (beam || cubby || slides || CHEST.test(name) || PAINTS[kind(name)]?.[i] || FADES.test(name)) m.material = (m.material as Material).clone()
      if (cubby) m.material = lampLit(m.material as MeshStandardMaterial)
      const mat = m.material as MeshBasicMaterial | MeshStandardMaterial
      const wall = name.startsWith('Cubby_') && i === 1
      if (beam || wall) {
        if (wall) mat.color.copy(NICHE)
        else mat.color.multiply(WALNUT)
        ;(mat as MeshStandardMaterial).roughness = 1 // блёклость шла от белёсого отблеска
      }
      if (slides) {
        mat.clippingPlanes = this.slot
        mat.clipShadows = true
      }
      if (mat.map) mat.map.anisotropy = 4
      if (name === 'Wall') m.renderOrder = -2
      else if (name === 'Veil') m.renderOrder = 6
      else if (name.startsWith('Label_')) {
        m.renderOrder = 4
        mat.depthWrite = false
      } else if (mat.alphaTest > 0) mat.alphaToCoverage = true
    })
    if (name.startsWith('Sign_')) this.engrave(n.parts[0], SIGNS[Number(name.slice(5))])
    if (name === 'Veil') (n.parts[0].material as MeshBasicMaterial).color.setRGB(0.003, 0.0015, 0.0006)
  }

  /** Слово вырезано в латуни: сам вырез тёмный, нижняя кромка ловит свет (SideSign в SideShelf.kt). */
  private engrave(m: Mesh, word: string) {
    const mat = (m.material = (m.material as Material).clone()) as MeshStandardMaterial
    const plate = mat.map?.image as CanvasImageSource | undefined
    const c = document.createElement('canvas')
    c.width = 57 * 6
    c.height = Math.round(17.5 * 6)
    const g = c.getContext('2d')!
    const cut = () => {
      if (plate) g.drawImage(plate, 0, 0, c.width, c.height)
      g.font = `${11.6 * 6}px "Marck Script"`
      g.textAlign = 'center'
      const y = c.height / 2 + 3.4 * 6
      g.fillStyle = 'rgba(255,233,176,.8)'
      g.fillText(word, c.width / 2, y + 0.7 * 6)
      g.fillStyle = g.strokeStyle = '#2A1203'
      g.lineWidth = 2.4
      g.fillText(word, c.width / 2, y)
      g.strokeText(word, c.width / 2, y)
      map.needsUpdate = true
      this.renderer.shadowMap.needsUpdate = true
      this.onChange()
    }
    const map = new CanvasTexture(c)
    map.flipY = false
    map.colorSpace = SRGBColorSpace
    map.anisotropy = 4
    mat.map = map
    cut()
    void document.fonts?.load('20px "Marck Script"', word).then(cut).catch(() => undefined)
  }
  /** картинка на модели обновилась сама (догрузился шрифт) */
  onChange: () => void = () => undefined

  resize(w: number, h: number, pxW: number, pxH: number) {
    this.size = [w, h]
    this.p = projection(w, h)
    this.renderer.setSize(pxW, pxH, false)
    this.camera.aspect = w / h
    this.camera.updateProjectionMatrix()
  }
  get view() {
    return this.p
  }
  get stage() {
    return this.size
  }

  /** Верх и низ окна на экране, на глубине фасада. */
  window(top: number, bottom: number, z: number) {
    this.slot[0].constant = this.p.unproject(195, top, z)[1]
    this.slot[1].constant = -this.p.unproject(195, bottom, z)[1]
  }

  /** seconds — сколько прошло с прошлого кадра; true, пока лампа ещё качается и нужны новые кадры. */
  render(draws: SceneDraw[], tilt: Tilt, moved: boolean, seconds: number): boolean {
    if (moved) this.place(draws)
    const was = this.lamps.sway
    const [x, y] = [was.x, was.y]
    const swings = this.lamps.sway.step(tilt, seconds)
    if (moved || x !== was.x || y !== was.y) {
      this.lamps.place()
      for (const [node, m] of this.twins) {
        const root = this.nodes.get(`Shade_${node}`)!.root
        root.matrix.fromArray(towards(this.lamps.at, m, this.lift))
        root.matrixWorldNeedsUpdate = true
      }
      this.renderer.shadowMap.needsUpdate = true
    }
    this.camera.position.set(...this.p.eye(tilt))
    this.camera.lookAt(0, 0, 0)
    this.renderer.render(this.scene, this.camera)
    return swings
  }
  /** Крышка, корешок и бока открытой коробки. */
  dress(node: string, picture: HTMLCanvasElement) {
    const mat = this.nodes.get(node)?.parts[0].material as MeshStandardMaterial | undefined
    if (!mat || mat.map?.image === picture) return
    const map = new CanvasTexture(picture)
    map.flipY = false
    map.colorSpace = SRGBColorSpace
    map.anisotropy = 4
    if (mat.map?.userData.dressed) mat.map.dispose()
    map.userData.dressed = true
    mat.map = map
  }
  /** Лампу чуть толкнули: комната открылась. */
  push() {
    this.lamps.sway.push(1.1)
  }

  private place(draws: SceneDraw[]) {
    const seen = new Set<string>()
    this.twins.clear()
    const table = draws.find((d) => d.node === 'Table')
    if (table) this.lift = LIFT + (OPEN_LIFT - LIFT) * Math.min(1, Math.max(0, (table.depth - TABLE_DEPTH) / 1.2))
    for (const d of draws) {
      const n = this.nodes.get(d.node) ?? this.link(d.node)
      if (!n) continue
      seen.add(d.node)
      if (d.model) n.root.matrix.fromArray(d.model)
      else this.matrix(d, n.root.matrix)
      n.root.matrixWorldNeedsUpdate = true
      this.paint(d, n)
      const twin = SHADED.has(d.node) && (d.fade ?? 1) > 0.6 && this.nodes.has(`Shade_${d.node}`)
      if (twin) {
        this.twins.set(d.node, [...n.root.matrix.elements])
        this.show(`Shade_${d.node}`, seen)
      }
      for (const m of n.parts) {
        m.castShadow = !!d.lit && !twin
        m.receiveShadow = !twin && !d.node.startsWith('Label_') && (!!d.lit || !d.arrives)
      }
      this.show(d.node, seen)
    }
    for (const name of this.live)
      if (!seen.has(name)) {
        this.live.delete(name)
        this.nodes.get(name)!.root.removeFromParent()
      }
  }
  private show(name: string, seen: Set<string>) {
    seen.add(name)
    if (this.live.has(name)) return
    this.live.add(name)
    this.scene.add(this.nodes.get(name)!.root)
  }

  /** Лишние звенья цепочек: в файле их три. */
  private link(name: string): Node | undefined {
    const first = name.startsWith('Chain_') ? this.nodes.get('Chain_0') : undefined
    if (!first) return undefined
    const root = first.root.clone()
    const parts: Mesh[] = []
    root.traverse((o) => { if ((o as Mesh).isMesh) parts.push(o as Mesh) })
    for (const m of parts) m.material = (m.material as Material).clone()
    const n = { root, parts }
    this.nodes.set(name, n)
    return n
  }

  private matrix(d: SceneDraw, out: Matrix4) {
    const b = d.rect
    const l = this.p.unproject(b.x, b.y, d.z)
    const r = this.p.unproject(b.x + b.w, b.y + b.h, d.z)
    const x = r[0] - l[0]
    const y = l[1] - r[1]
    const c = Math.cos(d.angle ?? 0)
    const s = Math.sin(d.angle ?? 0)
    out.fromArray([c * x, s * x, 0, 0, -s * y, c * y, 0, 0, 0, 0, d.depth, 0, (l[0] + r[0]) / 2, (l[1] + r[1]) / 2, d.z, 1])
  }

  private fade(n: Node, k: number) {
    for (const m of n.parts) {
      const mat = m.material as MeshBasicMaterial
      const own = (mat.userData.own ??= { opacity: mat.opacity, transparent: mat.transparent })
      mat.opacity = own.opacity * k
      if (mat.transparent !== (own.transparent || k < 1)) {
        mat.transparent = own.transparent || k < 1
        mat.needsUpdate = true
      }
    }
  }

  private paint(d: SceneDraw, n: Node) {
    const first = n.parts[0].material as MeshBasicMaterial
    if (d.finish) {
      const map = d.node.startsWith('Label_') ? d.finish.label! : d.finish.front
      if (first.map !== map) first.map = map
    }
    if (d.lamp) {
      const at = this.p.unproject(d.lamp[0], d.lamp[1], 0.14)
      for (const m of n.parts) (m.material as Material).userData.lamp?.value.set(...at)
    }
    const light = d.light ?? 1
    const state = `${light}|${d.fade ?? 1}`
    if (this.paints.get(d.node) === state) return
    this.paints.set(d.node, state)
    if (d.node === 'Veil') {
      first.opacity = light
      return
    }
    if (FADES.test(d.node)) this.fade(n, d.fade ?? 1)
    if (CHEST.test(d.node)) first.color.setRGB(light, light, light)
    else PAINTS[kind(d.node)]?.forEach(([r, g, b], i) => (n.parts[i]?.material as MeshStandardMaterial | undefined)?.color.setRGB(r * light, g * light, b * light))
  }

  dispose() {
    for (const n of this.nodes.values())
      for (const m of n.parts) {
        m.geometry.dispose()
        const mat = m.material as MeshBasicMaterial
        if (!m.parent?.name.match(/^(Spine|Side|Label)_/)) mat.map?.dispose()
        mat.dispose()
      }
    this.lamps.dispose()
    this.renderer.dispose()
  }
}
