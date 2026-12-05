/**
 * Чтение штрихкодов камерой. В Chrome на Android есть встроенный BarcodeDetector;
 * в Safari на iPhone его нет — тогда тот же интерфейс даёт ZXing (WebAssembly), файл лежит у нас, работает без сети.
 */
import wasmUrl from 'zxing-wasm/reader/zxing_reader.wasm?url'

const FORMATS = ['ean_13', 'ean_8', 'upc_a', 'upc_e'] as const

export interface Detector {
  detect(source: CanvasImageSource): Promise<{ rawValue: string; format: string }[]>
}

let detector: Promise<Detector> | undefined

export function getDetector(): Promise<Detector> {
  detector ??= (async () => {
    const Native = (globalThis as { BarcodeDetector?: { new (o: { formats: readonly string[] }): Detector; getSupportedFormats(): Promise<string[]> } }).BarcodeDetector
    if (Native) {
      try {
        const supported = await Native.getSupportedFormats()
        if (FORMATS.every((f) => supported.includes(f))) return new Native({ formats: FORMATS })
      } catch {
        // встроенный есть, но не работает — берём ZXing
      }
    }
    const { BarcodeDetector, prepareZXingModule } = await import('barcode-detector/ponyfill')
    prepareZXingModule({
      overrides: { locateFile: (path: string, prefix: string) => (path.endsWith('.wasm') ? wasmUrl : prefix + path) },
      fireImmediately: true,
    })
    return new BarcodeDetector({ formats: [...FORMATS] })
  })()
  detector.catch(() => (detector = undefined))
  return detector
}

/** EAN/UPC: проверяем контрольную цифру, чтобы не ловить мусор с размытого кадра. */
export function validCheckDigit(code: string): boolean {
  if (!/^\d{8,14}$/.test(code)) return false
  const d = [...code].map(Number)
  const check = d.pop()!
  const sum = d.reverse().reduce((s, x, i) => s + x * (i % 2 === 0 ? 3 : 1), 0)
  return (10 - (sum % 10)) % 10 === check
}

/** UPC-A внутри EAN-13 начинается с 0 — приводим к одному виду, чтобы один код не жил в двух записях. */
export function canonicalCode(code: string): string {
  return code.length === 12 ? `0${code}` : code
}

export class CameraError extends Error {}

export async function openCamera(video: HTMLVideoElement): Promise<MediaStream> {
  if (!navigator.mediaDevices?.getUserMedia) throw new CameraError('Этот браузер не даёт доступ к камере')
  let stream: MediaStream
  try {
    stream = await navigator.mediaDevices.getUserMedia({
      audio: false,
      video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 }, height: { ideal: 720 } },
    })
  } catch (e) {
    const name = (e as DOMException).name
    if (name === 'NotAllowedError' || name === 'SecurityError') throw new CameraError('Нет доступа к камере. Разреши его в настройках браузера')
    if (name === 'NotFoundError' || name === 'OverconstrainedError') throw new CameraError('Камера не найдена')
    throw new CameraError('Камера не включилась')
  }
  video.srcObject = stream
  video.setAttribute('playsinline', '')
  video.muted = true
  await video.play().catch(() => undefined)
  return stream
}

export function closeCamera(stream: MediaStream | undefined) {
  stream?.getTracks().forEach((t) => t.stop())
}

let audio: AudioContext | undefined
/** Короткий «пик» и вибрация (на Android), чтобы при скане подряд не смотреть на экран. */
export function beep(ok = true) {
  try {
    audio ??= new AudioContext()
    const o = audio.createOscillator()
    const g = audio.createGain()
    o.frequency.value = ok ? 1320 : 440
    g.gain.setValueAtTime(0.15, audio.currentTime)
    g.gain.exponentialRampToValueAtTime(0.001, audio.currentTime + 0.12)
    o.connect(g).connect(audio.destination)
    o.start()
    o.stop(audio.currentTime + 0.13)
  } catch {
    // без звука — не страшно
  }
  navigator.vibrate?.(ok ? 60 : [40, 60, 40])
}
