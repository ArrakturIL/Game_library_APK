import { describe, expect, it } from 'vitest'
import { LampRun, lampWay } from './lampRun'

describe('ход лампы', () => {
  it('останавливается на победителе, куда бы ни промахнулась', () => {
    for (let n = 2; n <= 10; n++) for (let w = 0; w < n; w++) for (const miss of [-0.44, -0.2, 0.2, 0.44]) {
      const run = new LampRun(n, w, Math.max(2, Math.floor(11 / n)), miss)
      expect(run.at(0)).toBeCloseTo(0, 6)
      expect(run.nearest(run.length)).toBe(w)
      expect(run.at(run.length)).toBeCloseTo(run.at(run.length + 5), 3)
    }
  })
  it('едет без рывков и замедляется', () => {
    const run = new LampRun(5, 3, 2, 0.3)
    for (let t = 0; t < run.length; t += 1 / 60) expect(Math.abs(run.at(t + 1 / 60) - run.at(t))).toBeLessThan(0.3)
    expect(run.speed(0.1)).toBeGreaterThan(run.speed(1.5) * 2)
  })
  it('путь проходит через каждого и замкнут', () => {
    for (const stops of [[{ x: 0, y: 0 }, { x: 100, y: 40 }], [{ x: 0, y: 0 }, { x: 100, y: 0 }, { x: 50, y: 90 }]]) for (let i = 0; i < stops.length * 2; i++) {
      const p = lampWay(stops, i)
      expect(p.x).toBeCloseTo(stops[i % stops.length].x, 6)
      expect(p.y).toBeCloseTo(stops[i % stops.length].y, 6)
    }
  })
})
