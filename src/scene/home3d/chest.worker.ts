/** Печёт лица коробок в стороне от главного потока, чтобы прокрутка не дёргалась. */
import { bakeChest, type ChestSpec } from './chestMaps'

self.onmessage = (e: MessageEvent<ChestSpec>) => {
  const px = bakeChest(e.data)
  self.postMessage({ key: e.data.key, w: e.data.w, h: e.data.h, px }, { transfer: [px.buffer] })
}
