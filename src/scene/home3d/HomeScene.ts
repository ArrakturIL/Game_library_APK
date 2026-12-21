/** Отрисовка 3D-комнаты: те же модели, камера и свет, что в APK (HomeScene.kt, HomeMeshes.kt), только на three.js. */
import {
  AmbientLight, Color, DirectionalLight, type Material, Matrix4, Mesh, MeshBasicMaterial, MeshStandardMaterial, NoToneMapping,
  type Object3D, PCFShadowMap, PerspectiveCamera, Plane, PointLight, Scene, ShadowMaterial, SRGBColorSpace, Vector3, WebGLRenderer,
} from 'three'
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js'
import type { Draw } from './cabinet'
import { contactMatrix, PROPS } from './seat'
import { FOV, projection, type Projection, type Tilt } from './projection'
import type { Finish } from './chests'

export interface SceneDraw extends Draw {
  finish?: Finish
  /** прозрачность: кнопки и предметы гаснут, когда открывают игру */
  fade?: number
}

interface Node {
  root: Object3D
  parts: Mesh[]
}

const DIMMABLE = new Set(['Meeple', 'Hourglass', 'Weight', 'Age', 'Cards', 'Played', 'Owner', 'Die'])
/** ShadowMaterial в three не умеет отсечения: дописываем ему те же куски, что у остальных материалов. */
function clippedShadow(slot: Plane[]) {
  const m = new ShadowMaterial({ opacity: 0.28, transparent: true, depthWrite: false, clippingPlanes: slot })
  m.onBeforeCompile = (s) => {
    s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\n#include <clipping_planes_pars_vertex>')
      .replace('#include <worldpos_vertex>', '#include <worldpos_vertex>\n#include <clipping_planes_vertex>')
    s.fragmentShader = s.fragmentShader.replace('#include <common>', '#include <common>\n#include <clipping_planes_pars_fragment>')
      .replace('void main() {', 'void main() {\n#include <clipping_planes_fragment>')
  }
  return m
}

/**
 * Лампа ячейки (HomeLamps.kt: точечный свет .70 кд, радиус .9) освещает только стенки своей же ячейки, поэтому считаем её
 * прямо в их материале: восемнадцать настоящих источников замедлили бы всю комнату.
 */
function lampLit(m: MeshStandardMaterial) {
  m.onBeforeCompile = (s) => {
    s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nvarying vec3 vLampTo;\nvarying vec3 vLampN;')
      .replace('#include <project_vertex>', `#include <project_vertex>
        vec3 at = (modelMatrix * vec4(position, 1.0)).xyz;
        vLampTo = (modelMatrix * vec4(0.0, 0.38, -0.096, 1.0)).xyz - at;
        vLampN = normalize(mat3(modelMatrix) * (normal / vec3(dot(modelMatrix[0], modelMatrix[0]), dot(modelMatrix[1], modelMatrix[1]), dot(modelMatrix[2], modelMatrix[2]))));`)
    s.fragmentShader = s.fragmentShader.replace('#include <common>', '#include <common>\nvarying vec3 vLampTo;\nvarying vec3 vLampN;')
      .replace('#include <opaque_fragment>', `
        float d2 = max(dot(vLampTo, vLampTo), 1e-4);
        float far = clamp(1.0 - pow(d2 / 0.81, 2.0), 0.0, 1.0);
        outgoingLight += diffuseColor.rgb * RECIPROCAL_PI * vec3(1.0, 0.63, 0.31) * 0.70 * abs(dot(normalize(vLampN), vLampTo / sqrt(d2))) * far * far / d2;
        #include <opaque_fragment>`)
  }
  m.customProgramCacheKey = () => 'cubby-lamp'
  return m
}

/** Что гаснет вместе с шапкой и сукном. */
const FADES = /^(Chain|Plaque|RoundButton|Medal|Drawer|FindButton|CaseEdge|CaseRivet|Meeple|Hourglass|Weight|Age|Cards|Played|Owner|Die)/

export class HomeScene {
  readonly renderer: WebGLRenderer
  private scene = new Scene()
  private camera = new PerspectiveCamera(FOV, 1, 0.02, 40)
  private sun = new DirectionalLight(new Color().setRGB(1, 0.8, 0.58), 2.75)
  private nodes = new Map<string, Node>()
  private live = new Set<string>()
  private paints = new Map<string, string>()
  private p: Projection = projection(390, 844)
  private size: [number, number] = [390, 844]
  /** Окно, в котором видно едущие полки: выше карниза и ниже цоколя их режут эти две плоскости. */
  private slot = [new Plane(new Vector3(0, -1, 0), 9), new Plane(new Vector3(0, 1, 0), 9)]
  private slideShadow = clippedShadow(this.slot)
  private shadow = new ShadowMaterial({ opacity: 0.28, transparent: true, depthWrite: false })

  private constructor(canvas: HTMLCanvasElement) {
    this.renderer = new WebGLRenderer({ canvas, antialias: true, alpha: false, powerPreference: 'default' })
    const r = this.renderer
    r.setPixelRatio(1)
    r.outputColorSpace = SRGBColorSpace
    r.toneMapping = NoToneMapping
    r.shadowMap.enabled = true
    r.shadowMap.type = PCFShadowMap
    // Тени пересчитываем, только когда что-то сдвинулось; наклон телефона их не меняет.
    r.shadowMap.autoUpdate = false
    r.localClippingEnabled = true
    this.scene.background = new Color().setRGB(0.026, 0.014, 0.009)
    // В Filament рассеянный свет уже поделён на π, в three — нет.
    this.scene.add(new AmbientLight(new Color().setRGB(0.82, 0.68, 0.49), 1.3 * Math.PI))
    const fill = new PointLight(new Color().setRGB(1, 0.64, 0.36), 6, 9)
    fill.position.set(0, 1.1, 2.5)
    this.scene.add(fill)
    this.sun.position.set(-0.25 * 6, 0.67 * 6, 0.51 * 6)
    this.sun.castShadow = true
    this.sun.shadow.mapSize.set(1024, 2048)
    this.sun.shadow.radius = 3
    this.sun.shadow.bias = -0.0012
    this.sun.shadow.normalBias = 0.004
    const cam = this.sun.shadow.camera
    cam.left = -2.3; cam.right = 2.3; cam.top = 4.2; cam.bottom = -4.2; cam.near = 0.5; cam.far = 13
    this.scene.add(this.sun, this.sun.target)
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

  /** Материалы один раз: приёмники теней, порядок отрисовки. */
  private prepare(name: string, n: Node) {
    n.parts.forEach((m, i) => {
      m.frustumCulled = false
      const recv = (name === 'Table' && i === 4) || (/^Cubby_/.test(name) && i === 2)
      const slides = /^(Spine|Label)_/.test(name) || Number(/^Cubby_(\d+)/.exec(name)?.[1]) >= 8 || Number(/^Beam_(\d+)/.exec(name)?.[1]) >= 15
      if (recv) {
        m.material = slides ? this.slideShadow : this.shadow
        m.receiveShadow = true
        m.renderOrder = 5
        return
      }
      if (/^(Spine|Side|Label)_/.test(name) ? i === 0 : DIMMABLE.has(name) || FADES.test(name) || slides) m.material = (m.material as Material).clone()
      if (/^Cubby_/.test(name) && i === 1) m.material = lampLit((m.material as MeshStandardMaterial).clone())
      const mat = m.material as MeshBasicMaterial | MeshStandardMaterial
      if (slides) {
        mat.clippingPlanes = this.slot
        mat.clipShadows = true
      }
      if (mat.map) mat.map.anisotropy = 4
      if (name === 'Wall') m.renderOrder = -2
      else if (name.endsWith('Contact')) {
        m.renderOrder = 6
        mat.depthWrite = false
      } else if (name.startsWith('Label_')) {
        m.renderOrder = 4
        mat.depthWrite = false
      } else if (mat.alphaTest > 0) mat.alphaToCoverage = true
    })
  }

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

  render(draws: SceneDraw[], tilt: Tilt, moved: boolean) {
    if (moved) this.place(draws)
    const e = this.p.eye(tilt)
    this.camera.position.set(...e)
    this.camera.lookAt(0, 0, 0)
    if (moved) this.renderer.shadowMap.needsUpdate = true
    this.renderer.render(this.scene, this.camera)
  }

  private place(draws: SceneDraw[]) {
    const seen = new Set<string>()
    const table = draws.find((d) => d.node === 'Table')
    for (const d of draws) {
      const n = this.nodes.get(d.node) ?? this.link(d.node)
      if (!n) continue
      seen.add(d.node)
      this.matrix(d, n.root.matrix)
      n.root.matrixWorldNeedsUpdate = true
      this.paint(d, n)
      if (!this.live.has(d.node)) {
        this.live.add(d.node)
        this.scene.add(n.root)
        for (const m of n.parts) if (!(m.material instanceof ShadowMaterial)) m.castShadow = m.receiveShadow = !!d.lit
      }
      if (PROPS.includes(d.node) && table) {
        const c = contactMatrix(this.p, table, d)
        const shade = this.nodes.get(d.node + 'Contact')
        if (c && shade) {
          const name = d.node + 'Contact'
          seen.add(name)
          shade.root.matrix.fromArray(c)
          shade.root.matrixWorldNeedsUpdate = true
          this.fade(shade, d.fade ?? 1)
          if (!this.live.has(name)) {
            this.live.add(name)
            this.scene.add(shade.root)
          }
        }
      }
    }
    for (const name of this.live)
      if (!seen.has(name)) {
        this.live.delete(name)
        this.nodes.get(name)!.root.removeFromParent()
      }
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
    // Коробка на боковой полке показывает бок и верх внутрь своей ячейки, а лицо остаётся на месте.
    const slot = d.node.startsWith('Side_') ? Number(d.node.slice(5)) : -1
    const sx = slot < 0 ? 0 : slot < 4 ? x * 0.048 : -x * 0.048
    const sy = slot < 0 ? 0 : y * 0.072
    out.fromArray([c * x, s * x, 0, 0, -s * y, c * y, 0, 0, -sx, -sy, d.depth, 0, (l[0] + r[0]) / 2, (l[1] + r[1]) / 2, d.z, 1])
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
    const light = d.light ?? 1
    const state = `${light}|${d.fade ?? 1}`
    if (this.paints.get(d.node) === state) return
    this.paints.set(d.node, state)
    if (FADES.test(d.node)) this.fade(n, d.fade ?? 1)
    if (/^(Spine|Side|Label)_/.test(d.node)) {
      first.color.setRGB(light, light, light)
      return
    }
    if (!DIMMABLE.has(d.node)) return
    const lit = (i: number, base: number, glow: number) => {
      const m = n.parts[i]?.material as MeshStandardMaterial | undefined
      if (!m) return
      m.color.setRGB(base * light, base * light, base * light)
      m.emissive.setRGB(glow * light, glow * light, glow * light)
    }
    const flat = (i: number, r: number, g: number, b: number) =>
      (n.parts[i]?.material as MeshStandardMaterial | undefined)?.color.setRGB(r * light, g * light, b * light)
    switch (d.node) {
      case 'Meeple': return lit(0, 0.48, 0.18)
      case 'Die': return lit(0, 0.78, 0.25)
      case 'Age': lit(0, 0.55, 0.28); flat(1, 0.17, 0.062, 0.029); return flat(2, 0.72, 0.4, 0.098)
      case 'Played': case 'Owner': lit(0, 0.55, 0.29); return flat(1, 0.45, 0.23, 0.063)
      case 'Cards':
        for (const i of [0, 2, 4]) { lit(i, 0.53, 0.27); flat(i + 1, 0.34, 0.29, 0.22) }
        return
      case 'Weight': lit(0, 1, 0.53); return lit(1, 1, 0.53)
      case 'Hourglass': lit(0, 0.7, 0.3); lit(1, 0.62, 0.29); return flat(2, 0.74, 0.8, 0.75)
    }
  }

  dispose() {
    for (const n of this.nodes.values())
      for (const m of n.parts) {
        m.geometry.dispose()
        const mat = m.material as MeshBasicMaterial
        if (!m.parent?.name.match(/^(Spine|Side|Label)_/)) mat.map?.dispose()
        mat.dispose()
      }
    this.shadow.dispose()
    this.slideShadow.dispose()
    this.renderer.dispose()
  }
}
