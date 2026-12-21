import * as THREE from 'three'
import { RoundedBoxGeometry } from 'three/examples/jsm/geometries/RoundedBoxGeometry.js'
import * as CANNON from 'cannon-es'
import { cryptoRnd } from '../data/firstPlayer'
import { DICE_STYLES, type DiceStyle, paintFace } from './diceSkin'

/**
 * Настоящие 3D-кубики: three.js рисует, cannon-es бросает (гравитация, удары о борта, отскоки).
 * Результат не задаётся заранее — его показывает верхняя грань, когда кубики остановились.
 * Начальная сила и вращение броска берутся из crypto.getRandomValues.
 */

// грани BoxGeometry по порядку: +x, -x, +y, -y, +z, -z (противоположные в сумме 7)
const FACE_VALUES = [3, 4, 2, 5, 1, 6]
const PIPS: Record<number, [number, number][]> = {
  1: [[0.5, 0.5]],
  2: [[0.27, 0.27], [0.73, 0.73]],
  3: [[0.27, 0.27], [0.5, 0.5], [0.73, 0.73]],
  4: [[0.27, 0.27], [0.73, 0.27], [0.27, 0.73], [0.73, 0.73]],
  5: [[0.27, 0.27], [0.73, 0.27], [0.5, 0.5], [0.27, 0.73], [0.73, 0.73]],
  6: [[0.27, 0.25], [0.73, 0.25], [0.27, 0.5], [0.73, 0.5], [0.27, 0.75], [0.73, 0.75]],
}
const SIZE = 0.95
const rnd = (a: number, b: number) => a + cryptoRnd() * (b - a)

/** Лунки точек для рельефа: одни на все материалы. */
function faceBump(v: number) {
  const S = 192
  const bump = document.createElement('canvas')
  bump.width = bump.height = S
  const b = bump.getContext('2d')!
  b.fillStyle = '#fff'
  b.fillRect(0, 0, S, S)
  const r = (v === 1 ? 0.12 : 0.085) * S
  for (const [x, y] of PIPS[v]) {
    const px = x * S
    const py = y * S
    const g = b.createRadialGradient(px, py, r * 0.2, px, py, r * 1.05)
    g.addColorStop(0, '#000')
    g.addColorStop(0.85, '#333')
    g.addColorStop(1, '#fff')
    b.fillStyle = g
    b.beginPath()
    b.arc(px, py, r * 1.05, 0, Math.PI * 2)
    b.fill()
  }
  return new THREE.CanvasTexture(bump)
}

export type Knock = 'felt' | 'rim' | 'die'

export interface DiceScene {
  throwDice(n: number): void
  setStyle(style: DiceStyle): void
  dispose(): void
}

export function createDiceScene(canvas: HTMLCanvasElement, opts: { count: number; style: DiceStyle; onResult: (vals: number[]) => void; onHit?: (force: number, by: Knock, die: number) => void }): DiceScene {
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true })
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2))
  renderer.shadowMap.enabled = true
  renderer.shadowMap.type = THREE.PCFShadowMap
  renderer.outputColorSpace = THREE.SRGBColorSpace
  renderer.toneMapping = THREE.ACESFilmicToneMapping
  renderer.toneMappingExposure = 1.05

  const scene = new THREE.Scene()
  const camera = new THREE.PerspectiveCamera(32, 1, 0.1, 100)
  camera.position.set(0, 17, 6)
  camera.lookAt(0, 0, 0.4)

  // тёплый свет лампы над столом + мягкий заполняющий
  scene.add(new THREE.HemisphereLight(0xfff1d6, 0x2a3a2c, 1.1))
  const key = new THREE.DirectionalLight(0xffe2b0, 2.6)
  key.position.set(-4, 12, 3)
  key.castShadow = true
  key.shadow.mapSize.set(1024, 1024)
  key.shadow.camera.left = -8
  key.shadow.camera.right = 8
  key.shadow.camera.top = 10
  key.shadow.camera.bottom = -10
  key.shadow.radius = 6
  key.shadow.bias = -0.0005
  scene.add(key)

  const floor = new THREE.Mesh(new THREE.PlaneGeometry(60, 60), new THREE.ShadowMaterial({ opacity: 0.55 }))
  floor.rotation.x = -Math.PI / 2
  floor.receiveShadow = true
  scene.add(floor)

  const geo = new RoundedBoxGeometry(SIZE, SIZE, SIZE, 5, SIZE * 0.14)
  const mats = FACE_VALUES.map((v) => new THREE.MeshStandardMaterial({ bumpMap: faceBump(v), bumpScale: 2.2, metalness: 0 }))
  const setStyle = (style: DiceStyle) =>
    mats.forEach((m, face) => {
      m.map?.dispose()
      const map = new THREE.CanvasTexture(paintFace(style, face, FACE_VALUES[face], PIPS[FACE_VALUES[face]]))
      map.colorSpace = THREE.SRGBColorSpace
      map.anisotropy = 4
      m.map = map
      m.roughness = DICE_STYLES.find((d) => d.id === style)!.rough
      m.needsUpdate = true
    })
  setStyle(opts.style)

  const world = new CANNON.World({ gravity: new CANNON.Vec3(0, -26, 0) })
  world.allowSleep = true
  const dieMat = new CANNON.Material('die')
  const floorMat = new CANNON.Material('floor')
  world.addContactMaterial(new CANNON.ContactMaterial(dieMat, floorMat, { friction: 0.35, restitution: 0.35 }))
  world.addContactMaterial(new CANNON.ContactMaterial(dieMat, dieMat, { friction: 0.2, restitution: 0.45 }))
  const ground = new CANNON.Body({ mass: 0, material: floorMat, shape: new CANNON.Plane() })
  ground.quaternion.setFromEuler(-Math.PI / 2, 0, 0)
  world.addBody(ground)

  let walls: CANNON.Body[] = []
  let bounds = { x: 2, z: 4 }
  /** Борта по краям видимой области стола: кубики не улетают за экран. */
  const buildWalls = () => {
    walls.forEach((w) => world.removeBody(w))
    const ray = new THREE.Raycaster()
    const plane = new THREE.Plane(new THREE.Vector3(0, 1, 0), 0)
    const hit = (x: number, y: number) => {
      ray.setFromCamera(new THREE.Vector2(x, y), camera)
      return ray.ray.intersectPlane(plane, new THREE.Vector3()) ?? new THREE.Vector3()
    }
    // сверху табличка, снизу медаль с суммой — кубики туда не закатываются
    const tl = hit(-1, 0.8)
    const br = hit(1, -0.62)
    const bl = hit(-1, -0.62)
    const m = 0.15
    const xMin = Math.max(tl.x, bl.x) + m
    const xMax = -xMin
    const zMin = tl.z + m
    const zMax = br.z - m
    bounds = { x: xMax, z: zMax }
    const mk = (pos: CANNON.Vec3, euler: [number, number, number]) => {
      const w = new CANNON.Body({ mass: 0, material: floorMat, shape: new CANNON.Plane() })
      w.position.copy(pos)
      w.quaternion.setFromEuler(...euler)
      world.addBody(w)
      return w
    }
    walls = [
      mk(new CANNON.Vec3(xMin, 0, 0), [0, Math.PI / 2, 0]),
      mk(new CANNON.Vec3(xMax, 0, 0), [0, -Math.PI / 2, 0]),
      mk(new CANNON.Vec3(0, 0, zMin), [0, 0, 0]),
      mk(new CANNON.Vec3(0, 0, zMax), [0, Math.PI, 0]),
      mk(new CANNON.Vec3(0, 14, 0), [Math.PI / 2, 0, 0]),
    ]
  }

  const dice: { mesh: THREE.Mesh; body: CANNON.Body }[] = []
  const setCount = (n: number) => {
    while (dice.length > n) {
      const d = dice.pop()!
      scene.remove(d.mesh)
      world.removeBody(d.body)
    }
    while (dice.length < n) {
      const mesh = new THREE.Mesh(geo, mats)
      mesh.castShadow = true
      scene.add(mesh)
      const body = new CANNON.Body({ mass: 1, material: dieMat, shape: new CANNON.Box(new CANNON.Vec3(SIZE / 2, SIZE / 2, SIZE / 2)), sleepSpeedLimit: 0.15, sleepTimeLimit: 0.25, linearDamping: 0.12, angularDamping: 0.15 })
      world.addBody(body)
      dice.push({ mesh, body })
    }
  }

  /** Спокойно разложить кубики на столе (без броска): при открытии. */
  const layOut = () => {
    dice.forEach((d, i) => {
      const cols = Math.min(3, dice.length)
      const row = Math.floor(i / cols)
      const col = i % cols
      const inRow = Math.min(cols, dice.length - row * cols)
      d.body.position.set((col - (inRow - 1) / 2) * 1.5 + rnd(-0.15, 0.15), SIZE / 2, (row - (Math.ceil(dice.length / cols) - 1) / 2) * 1.5 - 0.5)
      // случайная грань вверх и поворот вокруг вертикали
      const ups: [number, number, number][] = [[0, 0, 0], [Math.PI / 2, 0, 0], [-Math.PI / 2, 0, 0], [Math.PI, 0, 0], [0, 0, Math.PI / 2], [0, 0, -Math.PI / 2]]
      const u = ups[Math.floor(cryptoRnd() * 6)]
      const q1 = new CANNON.Quaternion().setFromEuler(...u)
      const q2 = new CANNON.Quaternion().setFromEuler(0, rnd(-0.5, 0.5), 0)
      d.body.quaternion.copy(q2.mult(q1))
      d.body.velocity.setZero()
      d.body.angularVelocity.setZero()
      d.body.sleep()
    })
  }

  const topValue = (b: CANNON.Body) => {
    const axes = [new CANNON.Vec3(1, 0, 0), new CANNON.Vec3(-1, 0, 0), new CANNON.Vec3(0, 1, 0), new CANNON.Vec3(0, -1, 0), new CANNON.Vec3(0, 0, 1), new CANNON.Vec3(0, 0, -1)]
    let best = 0
    let bestY = -2
    axes.forEach((a, i) => {
      const w = b.quaternion.vmult(a)
      if (w.y > bestY) {
        bestY = w.y
        best = i
      }
    })
    return FACE_VALUES[best]
  }

  let rolling = false
  let rollT = 0
  let still = 0
  dice.length = 0
  setCount(opts.count)

  const lastHit = new Map<string, number>()
  const onCollide = (e: { target: CANNON.Body; body: CANNON.Body; contact: CANNON.ContactEquation }) => {
    if (!rolling) return
    const die = dice.findIndex((d) => d.body === e.target)
    const other = dice.findIndex((d) => d.body === e.body)
    // удар двух кубиков приходит обоим — звучит один раз
    if (other >= 0 && other < die) return
    const by: Knock = other >= 0 ? 'die' : e.body === ground ? 'felt' : 'rim'
    const v = Math.abs(e.contact.getImpactVelocityAlongNormal())
    const now = performance.now()
    const key = `${die}${by}`
    if (now - (lastHit.get(key) ?? 0) < 55) return
    lastHit.set(key, now)
    opts.onHit?.(v, by, die)
  }

  const throwDice = (n: number) => {
    setCount(n)
    dice.forEach((d, i) => {
      d.body.removeEventListener('collide', onCollide)
      d.body.addEventListener('collide', onCollide)
      // бросок от себя: из нижнего края стола вверх по экрану
      d.body.position.set(((i % 3) - 1) * bounds.x * 0.45 + rnd(-0.3, 0.3), 2.6 + Math.floor(i / 3) * 1.2, bounds.z - 0.9 - Math.floor(i / 3) * 1.1)
      d.body.quaternion.setFromEuler(rnd(0, 6.28), rnd(0, 6.28), rnd(0, 6.28))
      d.body.velocity.set(rnd(-2.5, 2.5), rnd(2, 5), -rnd(5, 7.5))
      d.body.angularVelocity.set(rnd(-18, 18), rnd(-18, 18), rnd(-18, 18))
      d.body.wakeUp()
    })
    rolling = true
    still = 0
    rollT = 0
  }

  const resize = () => {
    const w = canvas.clientWidth
    const h = canvas.clientHeight
    if (!w || !h) return
    renderer.setSize(w, h, false)
    camera.aspect = w / h
    // на узком экране отодвигаем камеру, чтобы стол был не уже ~5 кубиков
    const need = 4.8
    const halfW = Math.tan(THREE.MathUtils.degToRad(camera.fov / 2)) * camera.aspect
    const dist = Math.max(15, need / 2 / halfW)
    camera.position.set(0, dist * 0.94, dist * 0.34)
    camera.lookAt(0, 0, 0.4)
    camera.updateProjectionMatrix()
    buildWalls()
  }
  const ro = new ResizeObserver(resize)
  ro.observe(canvas)
  resize()
  layOut()

  let raf = 0
  let last = performance.now()
  const loop = (t: number) => {
    const dt = Math.min(0.05, (t - last) / 1000)
    last = t
    world.step(1 / 120, dt, 6)
    for (const d of dice) {
      d.mesh.position.copy(d.body.position as unknown as THREE.Vector3)
      d.mesh.quaternion.copy(d.body.quaternion as unknown as THREE.Quaternion)
    }
    if (rolling) {
      const calm = dice.every((d) => d.body.sleepState === CANNON.Body.SLEEPING || (d.body.velocity.length() < 0.08 && d.body.angularVelocity.length() < 0.15))
      still = calm ? still + dt : 0
      rollT += dt
      if (rollT > 5) {
        // страховка: что-то застряло — считаем по ближайшей грани
        rolling = false
        opts.onResult(dice.map((d) => topValue(d.body)))
      } else if (still > 0.2) {
        // кубик лёг на ребро (опёрся о соседа/борт) — подтолкнуть
        const tilted = dice.find((d) => {
          const up = d.body.quaternion.vmult(new CANNON.Vec3(0, 1, 0))
          const ax = [Math.abs(up.x), Math.abs(up.y), Math.abs(up.z)]
          return Math.max(...ax) < 0.97
        })
        if (tilted) {
          tilted.body.wakeUp()
          tilted.body.velocity.set(rnd(-1, 1), 3, rnd(-1, 1))
          tilted.body.angularVelocity.set(rnd(-4, 4), 0, rnd(-4, 4))
          still = 0
        } else {
          rolling = false
          opts.onResult(dice.map((d) => topValue(d.body)))
        }
      }
    }
    renderer.render(scene, camera)
    raf = requestAnimationFrame(loop)
  }
  raf = requestAnimationFrame(loop)
  opts.onResult(dice.map((d) => topValue(d.body)))

  return {
    throwDice,
    setStyle,
    dispose() {
      cancelAnimationFrame(raf)
      ro.disconnect()
      geo.dispose()
      mats.forEach((m) => {
        m.map?.dispose()
        m.bumpMap?.dispose()
        m.dispose()
      })
      renderer.dispose()
    },
  }
}
