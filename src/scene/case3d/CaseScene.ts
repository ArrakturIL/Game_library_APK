/** Стол с кейсом у соседней стены (CaseScene.kt): та же модель, лампа и камера, что в APK. */
import {
  AmbientLight, Color, type Material, Mesh, type MeshBasicMaterial, NoToneMapping, type Object3D, PCFShadowMap, PerspectiveCamera, PointLight, Scene,
  SpotLight, SRGBColorSpace, CanvasTexture, WebGLRenderer,
} from 'three'
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js'
import model from '../../assets/models/case_room.glb?url'
import { END, FOV, type Frame, latch, lid, pose, TABLE_X } from './timeline'

const MODEL_ASPECT = 390 / 844

export class CaseScene {
  private renderer: WebGLRenderer
  private scene = new Scene()
  private camera = new PerspectiveCamera(FOV, 1, 0.02, 40)
  private wall?: Object3D
  private lid?: Object3D
  private latch?: Object3D
  private shelves?: CanvasTexture
  private width = 0
  private height = 0
  private onLost: () => void
  private canvas: HTMLCanvasElement
  frame: Frame = { height: 0.532, x: 0.5, y: 0.507 }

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
    // В Filament рассеянный свет уже поделён на π, в three — нет.
    this.scene.add(new AmbientLight(new Color().setRGB(0.6, 0.5, 0.38), 0.45 * Math.PI))
    const lamp = new SpotLight(new Color().setRGB(1, 0.79, 0.54), 11, 6, 0.95, 0.74, 2)
    lamp.position.set(TABLE_X - 0.05, 2.55, 0.08)
    lamp.target.position.set(TABLE_X, 0.78, 0)
    lamp.castShadow = true
    lamp.shadow.mapSize.set(2048, 2048)
    lamp.shadow.radius = 6
    lamp.shadow.bias = -0.0006
    lamp.shadow.normalBias = 0.004
    lamp.shadow.camera.near = 0.3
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
      scene.traverse((o) => { if (o instanceof Mesh) o.castShadow = o.receiveShadow = true })
      s.wall = scene.getObjectByName('WallA')
      s.lid = scene.getObjectByName('LidHinge')
      s.latch = scene.getObjectByName('LatchPivot')
      s.scene.add(scene)
      // Первый кадр собирает шейдеры и загружает картинки: делаем это заранее, а не на ходу.
      s.resize(90, 200)
      s.lid?.rotateX(-1)
      s.lid?.updateMatrixWorld()
      await s.renderer.compileAsync(s.scene, s.camera)
      s.lid?.rotateX(1)
      s.render(END)
    } catch (e) {
      s.dispose()
      throw e
    }
    return s
  }

  resize(w: number, h: number) {
    if (w === this.width && h === this.height) return
    this.width = w
    this.height = h
    this.renderer.setSize(w, h, false)
    this.camera.aspect = w / h
    this.camera.updateProjectionMatrix()
    // Стена с полками в модели — под экран 390×844; растягиваем, чтобы снимок занял всё окно.
    if (this.wall) this.wall.scale.x = w / h / MODEL_ASPECT
  }

  /** Полки, от которых отворачиваемся: снимок комнаты на стене за спиной. */
  setShelves(picture: HTMLCanvasElement) {
    if (!(this.wall instanceof Mesh)) return
    this.shelves?.dispose()
    const t = (this.shelves = new CanvasTexture(picture))
    t.colorSpace = SRGBColorSpace
    t.flipY = false
    t.generateMipmaps = false
    t.minFilter = 1006
    const m = this.wall.material as MeshBasicMaterial
    m.map = t
    m.needsUpdate = true
  }

  render(t: number, closing = false) {
    const p = pose(t, this.width / this.height, this.frame)
    this.camera.position.copy(p.eye)
    this.camera.quaternion.copy(p.q)
    if (this.lid) this.lid.rotation.x = -lid(t, closing)
    if (this.latch) this.latch.rotation.x = latch(t)
    this.renderer.render(this.scene, this.camera)
  }

  dispose() {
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
    this.renderer.dispose()
  }
}
