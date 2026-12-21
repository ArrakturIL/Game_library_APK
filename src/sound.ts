/**
 * Звуки комнаты, те же, что в APK (Kenney «RPG Audio» / «Casino Audio», CC0, и наши записи сукна и песка).
 * Один список «что нажали → чем звучит» на всё приложение (RoomSound.kt); слушатель один, на документе.
 */
const urls = import.meta.glob<string>('./assets/sound/*.mp3', { eager: true, query: '?url', import: 'default' })

const FILES = {
  SPINE: 'ui_spine', CARD: 'ui_card', FOLDER: 'ui_folder', TOKEN: 'ui_token', SLIDE: 'case_slide', SET_DOWN: 'case_close',
  CLOTH: 'case3d_cloth_soft', CLICK: 'case3d_click', KNOCK: 'case3d_knock', FELT: 'party_dice_felt', COINS: 'party_coins',
  PAGE: 'party_page', CLOSE: 'party_close', SAND_END: 'party_sand_end',
  CASE_CLOTH: 'case3d_cloth', LATCH: 'case3d_latch', STEP_A: 'case3d_step_a', STEP_B: 'case3d_step_b', STEP_C: 'case3d_step_c',
  DICE_GRAB: 'dice_grab', DICE_CLACK: 'dice_clack',
  DICE_FELT_A: 'dice_felt_a', DICE_FELT_B: 'dice_felt_b', DICE_FELT_C: 'dice_felt_c',
  DICE_WOOD_A: 'dice_wood_a', DICE_WOOD_B: 'dice_wood_b', DICE_WOOD_C: 'dice_wood_c',
} as const
export type Sfx = keyof typeof FILES

const KEY = 'nastolki:sound'
export const soundOn = () => localStorage.getItem(KEY) !== '0'
export function setSound(on: boolean) {
  localStorage.setItem(KEY, on ? '1' : '0')
}

let ctx: AudioContext | undefined
const ready = new Map<Sfx, AudioBuffer>()

/** Звук в браузере открывается только жестом: первый же тап готовит все записи. */
function unlock() {
  if (!soundOn() || typeof AudioContext === 'undefined') return
  if (ctx) {
    // iPhone усыпляет звук, пока приложение свёрнуто
    if (ctx.state !== 'running') void ctx.resume().catch(() => undefined)
    return
  }
  const c = (ctx = new AudioContext())
  for (const [name, file] of Object.entries(FILES) as [Sfx, string][]) {
    fetch(urls[`./assets/sound/${file}.mp3`])
      .then((r) => r.arrayBuffer())
      .then((b) => c.decodeAudioData(b))
      .then((b) => ready.set(name, b))
      // без звука приложение работает так же
      .catch(() => undefined)
  }
}

export function play(name: Sfx, volume: number, rate = 1) {
  const buffer = ready.get(name)
  if (!ctx || !buffer || ctx.state !== 'running' || !soundOn()) return
  const src = ctx.createBufferSource()
  const gain = ctx.createGain()
  src.buffer = buffer
  src.playbackRate.value = Math.min(2, Math.max(0.5, rate))
  gain.gain.value = volume
  src.connect(gain).connect(ctx.destination)
  src.start()
}

/** Короткая отдача в палец (Android; на iPhone браузер её не даёт). */
export const buzz = (ms = 7) => void navigator.vibrate?.(ms)

/** [что нажали, звук, громкость, высота] — первый подошедший; остальные кнопки щёлкают тихо. */
export const TAPS: [string, Sfx, number, number?][] = [
  ['[data-quiet]', 'CLICK', 0],
  ['#win .box', 'SPINE', 0.36],
  ['.side .face', 'SPINE', 0.36, 0.9],
  ['#plaque', 'CLICK', 0.22, 0.85],
  ['#medal', 'TOKEN', 0.28],
  ['#find', 'CLICK', 0.26, 0.8],
  ['#felt .die', 'FELT', 0.4, 1.1],
  ['#felt .f', 'CLOTH', 0.3],
  ['#ftray .opts button', 'TOKEN', 0.2],
  ['#favb[aria-pressed="true"]', 'TOKEN', 0.26, 0.9],
  ['#favb,#edit', 'TOKEN', 0.26, 1.1],
  ['#bar [data-tap="catalog"]', 'SLIDE', 0.32],
  ['#bar [data-tap="profile"]', 'FOLDER', 0.32],
  ['.choice', 'CARD', 0.3],
  ['.kc', 'CARD', 0.34],
  ['.inkcheck', 'PAGE', 0.22, 1.2],
  ['#play .it', 'SPINE', 0.34, 0.9],
  ['#play .back', 'CLICK', 0.22, 0.9],
  ['.tool .red', 'TOKEN', 0.2],
  ['.save', 'TOKEN', 0.3],
  ['button,label,[role="button"],[role="tab"]', 'CLICK', 0.16],
]

export function tapFor(el: Element) {
  return TAPS.find(([sel]) => el.closest(sel))
}

/** Включить звуки нажатий на всё приложение. */
export function startSounds(): () => void {
  const down = () => unlock()
  const click = (e: Event) => {
    if (!(e.target instanceof Element)) return
    const hit = tapFor(e.target)
    if (!hit || !hit[2]) return
    play(hit[1], hit[2], hit[3])
    buzz()
  }
  addEventListener('pointerdown', down, true)
  addEventListener('touchend', down, true)
  addEventListener('click', click, true)
  return () => {
    removeEventListener('pointerdown', down, true)
    removeEventListener('touchend', down, true)
    removeEventListener('click', click, true)
  }
}
