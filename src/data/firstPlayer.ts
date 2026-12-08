/** Выбор первого игрока, порядка хода и команд: чистая логика без интерфейса. */

export type PickMode = 'first' | 'order' | 'teams'

/** Цвета миплов по порядку касаний: хорошо различимы на зелёном сукне. */
export const MEEPLE_COLORS = ['#D23A2A', '#2F6FD0', '#F2C230', '#8A4FC8', '#F07F22', '#F4F0E6', '#2B2B2B', '#E35A9A', '#3FB8B0', '#7BC043']
/** Цвета команд (красные, синие, жёлтые, фиолетовые). */
export const TEAM_COLORS = ['#D23A2A', '#2F6FD0', '#F2C230', '#8A4FC8']

export type Rnd = () => number

/** Случайное число [0, 1) из криптогенератора: честнее Math.random. */
export const cryptoRnd: Rnd = () => {
  const a = new Uint32Array(1)
  crypto.getRandomValues(a)
  return a[0] / 2 ** 32
}

export function shuffle<T>(xs: readonly T[], rnd: Rnd = cryptoRnd): T[] {
  const a = [...xs]
  for (let i = a.length - 1; i > 0; i--) {
    const j = Math.floor(rnd() * (i + 1))
    ;[a[i], a[j]] = [a[j], a[i]]
  }
  return a
}

/** Порядок хода: перестановка индексов 0..n-1, первый — тот, кто ходит первым. */
export function pickOrder(n: number, rnd: Rnd = cryptoRnd): number[] {
  return shuffle(Array.from({ length: n }, (_, i) => i), rnd)
}

/** Команды: номер команды для каждого игрока, составы отличаются не больше чем на одного. */
export function pickTeams(n: number, teams: number, rnd: Rnd = cryptoRnd): number[] {
  const order = pickOrder(n, rnd)
  const res = new Array<number>(n)
  order.forEach((p, i) => (res[p] = i % teams))
  return res
}

/**
 * «Пробежка» света лампы по миплам перед остановкой: последовательность [индекс, задержка мс].
 * Свет обходит игроков по кругу, замедляясь, и последним останавливается на победителе.
 */
export function spinPath(n: number, winner: number, steps = 14): [number, number][] {
  if (n < 2) return [[winner, 0]]
  // сколько шагов до победителя так, чтобы обход закончился ровно на нём
  const total = steps - ((steps - 1 - winner) % n + n) % n
  const path: [number, number][] = []
  for (let i = 0; i < total; i++) {
    const t = i / Math.max(1, total - 1)
    path.push([(winner - (total - 1 - i) + n * 100) % n, Math.round(70 + 330 * t * t)])
  }
  return path
}

/** Порядок обхода по кругу вокруг центра стола (как сидят игроки), начиная сверху по часовой. */
export function clockwise(points: { x: number; y: number }[], cx: number, cy: number): number[] {
  const ang = (p: { x: number; y: number }) => (Math.atan2(p.y - cy, p.x - cx) + Math.PI * 2.5) % (Math.PI * 2)
  return points.map((p, i) => [ang(p), i] as const).sort((a, b) => a[0] - b[0]).map(([, i]) => i)
}
