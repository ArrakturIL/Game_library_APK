package app.nastolki.prototype.feature.tools

import java.security.SecureRandom
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Real dice physics for the APK, after src/scene/dice3d.ts (cannon-es there): gravity, bounces off the felt and
 * the table edges, dice knocking each other, friction and rest. The result is not chosen in advance: it is the
 * face that ends up on top. Throw strength and spin come from SecureRandom.
 */

internal class V3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun set(a: Float, b: Float, c: Float) = apply { x = a; y = b; z = c }
    fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    fun len() = sqrt(dot(this))
}

private fun cross(a: V3, b: V3) = V3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)

/** Unit quaternion (w, x, y, z). */
internal class Quat(var w: Float = 1f, var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun rotate(v: V3): V3 {
        val tx = 2 * (y * v.z - z * v.y); val ty = 2 * (z * v.x - x * v.z); val tz = 2 * (x * v.y - y * v.x)
        return V3(v.x + w * tx + (y * tz - z * ty), v.y + w * ty + (z * tx - x * tz), v.z + w * tz + (x * ty - y * tx))
    }
    /** Inverse rotation (world → die). */
    fun unrotate(v: V3) = Quat(w, -x, -y, -z).rotate(v)
    fun spin(o: V3, dt: Float) {
        val hx = .5f * dt * o.x; val hy = .5f * dt * o.y; val hz = .5f * dt * o.z
        val nw = w - hx * x - hy * y - hz * z
        val nx = x + hx * w + hy * z - hz * y
        val ny = y + hy * w + hz * x - hx * z
        val nz = z + hz * w + hx * y - hy * x
        val n = sqrt(nw * nw + nx * nx + ny * ny + nz * nz)
        w = nw / n; x = nx / n; y = ny / n; z = nz / n
    }
}

internal class Die {
    val pos = V3(); val vel = V3(); val spin = V3(); val q = Quat()
}

internal class DiceWorld(private val random: SecureRandom = SecureRandom()) {
    val dice = ArrayList<Die>()
    var xMax = 2f; var zMin = -4f; var zMax = 4f
    var rolling = false; private set
    private var rollTime = 0f
    private var still = 0f
    /**
     * Strongest knock per die and surface since the reader last looked: index die * 3 + [FELT], [RIM] or [DIE].
     * The tool turns them into separate sounds (felt thud, wooden rim, dice clacking together).
     */
    var hits = FloatArray(0); private set
    private var current = 0

    private fun rnd(a: Float, b: Float) = a + random.nextFloat() * (b - a)

    fun setCount(n: Int) {
        while (dice.size > n) dice.removeAt(dice.size - 1)
        while (dice.size < n) dice += Die()
        if (hits.size != n * 3) hits = FloatArray(n * 3)
    }

    /** Takes the knocks gathered since the last call; returns the strongest overall (for the vibration). */
    fun takeHits(out: FloatArray): Float {
        var top = 0f
        for (i in hits.indices) { out[i] = hits[i]; if (hits[i] > top) top = hits[i]; hits[i] = 0f }
        return top
    }

    /** Lay the dice calmly on the felt, each on a random face (the tool just opened). */
    fun layOut() {
        val cols = min(3, dice.size)
        val rows = (dice.size + cols - 1) / cols
        dice.forEachIndexed { i, d ->
            val row = i / cols; val col = i % cols
            val inRow = min(cols, dice.size - row * cols)
            d.pos.set((col - (inRow - 1) / 2f) * 1.5f + rnd(-.15f, .15f), HALF, (row - (rows - 1) / 2f) * 1.5f - .5f)
            val ups = listOf(V3(0f, 0f, 0f), V3(HALF_PI, 0f, 0f), V3(-HALF_PI, 0f, 0f), V3(PI_F, 0f, 0f), V3(0f, 0f, HALF_PI), V3(0f, 0f, -HALF_PI))
            val u = ups[random.nextInt(6)]
            val angle = u.x + u.z
            val tip = Quat(cos(angle / 2), if (u.x != 0f) sin(angle / 2) else 0f, 0f, if (u.z != 0f) sin(angle / 2) else 0f)
            val yaw = rnd(-.5f, .5f)
            mul(Quat(cos(yaw / 2), 0f, sin(yaw / 2), 0f), tip).let { d.q.w = it.w; d.q.x = it.x; d.q.y = it.y; d.q.z = it.z }
            d.vel.set(0f, 0f, 0f); d.spin.set(0f, 0f, 0f)
        }
    }

    fun throwDice(n: Int) {
        setCount(n)
        // One hand throws them all: a shared direction with a little spread, each die tumbling over the way it
        // flies (spin axis across the flight), plus some wobble so no two throws look alike.
        val aim = rnd(-.35f, .35f)
        val speed = rnd(4.2f, 6.2f)
        dice.forEachIndexed { i, d ->
            d.pos.set(((i % 3) - 1) * 1.25f + rnd(-.1f, .1f) + aim * 1.5f, 2.2f + (i / 3) * 1.3f + rnd(0f, .2f), zMax - .7f - (i / 3) * 1.3f)
            val g = FloatArray(4) { random.nextGaussian().toFloat() }
            val gn = sqrt(g.sumOf { (it * it).toDouble() }).toFloat().coerceAtLeast(1e-3f)
            d.q.w = g[0] / gn; d.q.x = g[1] / gn; d.q.y = g[2] / gn; d.q.z = g[3] / gn
            val vx = (aim + rnd(-.25f, .25f)) * speed; val vz = -speed * rnd(.85f, 1.1f)
            d.vel.set(vx, rnd(1.5f, 3.5f), vz)
            // Rolling forward: ω = (v_z, 0, −v_x) / r, a bit faster than pure rolling, then random wobble.
            val k = rnd(1.6f, 2.6f) / HALF
            d.spin.set(vz * k * .5f + rnd(-5f, 5f), rnd(-6f, 6f), -vx * k * .5f + rnd(-5f, 5f))
        }
        rolling = true; still = 0f; rollTime = 0f
    }

    /** Advances the world; returns the top faces once the dice have come to rest after a throw. */
    fun step(dt: Float): List<Int>? {
        val sub = 4
        val h = dt / sub
        repeat(sub) { substep(h) }
        if (!rolling) return null
        rollTime += dt
        val calm = dice.all { it.vel.len() < .08f && it.spin.len() < .15f }
        still = if (calm) still + dt else 0f
        if (rollTime > 5f) { rolling = false; return values() }
        if (still > .2f) {
            val tilted = dice.firstOrNull { d -> AXES.none { d.q.rotate(it).y > .97f } }
            if (tilted == null) { rolling = false; return values() }
            // Balanced on an edge: a small push over to the side it leans to, like a nudge of the table.
            val up = AXES.maxBy { tilted.q.rotate(it).y }.let { tilted.q.rotate(it) }
            tilted.vel.set(up.x * .8f, 1.2f, up.z * .8f); tilted.spin.set(up.z * 5f, 0f, -up.x * 5f); still = 0f
        }
        return null
    }

    fun values() = dice.map { d ->
        AXES.indices.maxBy { d.q.rotate(AXES[it]).y }.let { FACE_VALUES[it] }
    }

    private fun substep(dt: Float) {
        val damp = (1f - .12f * dt); val spinDamp = (1f - .15f * dt)
        for (d in dice) {
            d.vel.y -= 26f * dt
            d.vel.set(d.vel.x * damp, d.vel.y * damp, d.vel.z * damp)
            d.spin.set(d.spin.x * spinDamp, d.spin.y * spinDamp, d.spin.z * spinDamp)
            d.pos.set(d.pos.x + d.vel.x * dt, d.pos.y + d.vel.y * dt, d.pos.z + d.vel.z * dt)
            d.q.spin(d.spin, dt)
        }
        repeat(2) {
            for (d in dice) planes(d)
            for (i in dice.indices) for (j in dice.indices) if (i != j) boxes(dice[i], dice[j])
        }
        // Lying flat and barely moving: the felt soaks the rest up, as rolling resistance would.
        for (d in dice) if (d.pos.y < HALF * 1.04f && d.vel.len() < .6f && d.spin.len() < 1.5f) {
            d.vel.set(d.vel.x * .9f, d.vel.y * .9f, d.vel.z * .9f); d.spin.set(d.spin.x * .9f, d.spin.y * .9f, d.spin.z * .9f)
        }
    }

    private fun planes(d: Die) {
        val walls = arrayOf(
            floatArrayOf(0f, 1f, 0f, 0f), floatArrayOf(1f, 0f, 0f, -xMax), floatArrayOf(-1f, 0f, 0f, -xMax),
            floatArrayOf(0f, 0f, 1f, zMin), floatArrayOf(0f, 0f, -1f, -zMax),
        )
        for ((wi, w) in walls.withIndex()) {
            val n = V3(w[0], w[1], w[2])
            current = if (wi == 0) FELT else RIM
            var deepest = 0f
            for (c in CORNERS) {
                val r = d.q.rotate(c)
                val depth = d.pos.x * n.x + d.pos.y * n.y + d.pos.z * n.z + r.dot(n) - w[3]
                if (depth < 0f) {
                    deepest = min(deepest, depth)
                    if (current == FELT) contact(d, null, r, null, n, .3f, .6f) else contact(d, null, r, null, n, .55f, .25f)
                }
            }
            if (deepest < 0f) d.pos.set(d.pos.x - n.x * deepest * .8f, d.pos.y - n.y * deepest * .8f, d.pos.z - n.z * deepest * .8f)
        }
    }

    /**
     * Corners and edge midpoints of [a] inside box [b]: push apart along b's nearest face. Two cubes can never be
     * closer than one edge between centres, so anything closer is pushed straight apart too (owner, 12.12: dice
     * melted into each other).
     */
    private fun boxes(a: Die, b: Die) {
        val dx = a.pos.x - b.pos.x; val dy = a.pos.y - b.pos.y; val dz = a.pos.z - b.pos.z
        val d2 = dx * dx + dy * dy + dz * dz
        if (d2 > 2.8f) return
        if (d2 < SIZE * SIZE) {
            val d = sqrt(d2).coerceAtLeast(1e-4f)
            val n = if (d2 < 1e-8f) V3(1f, 0f, 0f) else V3(dx / d, dy / d, dz / d)
            val k = (SIZE - d) * .5f
            a.pos.set(a.pos.x + n.x * k, a.pos.y + n.y * k, a.pos.z + n.z * k)
            b.pos.set(b.pos.x - n.x * k, b.pos.y - n.y * k, b.pos.z - n.z * k)
            val vn = (a.vel.x - b.vel.x) * n.x + (a.vel.y - b.vel.y) * n.y + (a.vel.z - b.vel.z) * n.z
            if (vn < 0f) {
                val j = -vn * .75f
                a.vel.set(a.vel.x + n.x * j, a.vel.y + n.y * j, a.vel.z + n.z * j)
                b.vel.set(b.vel.x - n.x * j, b.vel.y - n.y * j, b.vel.z - n.z * j)
            }
        }
        for (c in PROBES) {
            val ra = a.q.rotate(c)
            val local = b.q.unrotate(V3(a.pos.x + ra.x - b.pos.x, a.pos.y + ra.y - b.pos.y, a.pos.z + ra.z - b.pos.z))
            val px = HALF - abs(local.x); val py = HALF - abs(local.y); val pz = HALF - abs(local.z)
            if (px <= 0f || py <= 0f || pz <= 0f) continue
            val axis = when { px <= py && px <= pz -> V3(if (local.x > 0) 1f else -1f, 0f, 0f)
                py <= pz -> V3(0f, if (local.y > 0) 1f else -1f, 0f); else -> V3(0f, 0f, if (local.z > 0) 1f else -1f) }
            val n = b.q.rotate(axis)
            val depth = min(px, min(py, pz))
            val rb = V3(a.pos.x + ra.x - b.pos.x, a.pos.y + ra.y - b.pos.y, a.pos.z + ra.z - b.pos.z)
            current = DIE
            contact(a, b, ra, rb, n, .5f, .3f)
            val k = depth * .4f
            a.pos.set(a.pos.x + n.x * k, a.pos.y + n.y * k, a.pos.z + n.z * k)
            b.pos.set(b.pos.x - n.x * k, b.pos.y - n.y * k, b.pos.z - n.z * k)
        }
    }

    /** Impulse at a contact point with normal [n] (pointing into [a]); [b] null = the fixed table. */
    private fun contact(a: Die, b: Die?, ra: V3, rb: V3?, n: V3, bounce: Float, friction: Float) {
        val va = cross(a.spin, ra).let { V3(a.vel.x + it.x, a.vel.y + it.y, a.vel.z + it.z) }
        val vb = if (b != null && rb != null) cross(b.spin, rb).let { V3(b.vel.x + it.x, b.vel.y + it.y, b.vel.z + it.z) } else V3()
        val rel = V3(va.x - vb.x, va.y - vb.y, va.z - vb.z)
        val vn = rel.dot(n)
        if (vn >= 0f) return
        val slot = dice.indexOf(a) * 3 + current
        if (slot >= 0 && slot < hits.size && -vn > hits[slot]) hits[slot] = -vn
        fun mass(r: V3, dir: V3) = INV_MASS + INV_I * cross(cross(r, dir), r).dot(dir)
        val k = mass(ra, n) + if (b != null && rb != null) mass(rb, n) else 0f
        val e = if (-vn < .7f) 0f else bounce
        val j = -(1 + e) * vn / k
        apply(a, ra, n, j); if (b != null && rb != null) apply(b, rb, n, -j)
        val t = V3(rel.x - vn * n.x, rel.y - vn * n.y, rel.z - vn * n.z)
        val vt = t.len()
        if (vt < 1e-4f) return
        t.set(t.x / vt, t.y / vt, t.z / vt)
        val kt = mass(ra, t) + if (b != null && rb != null) mass(rb, t) else 0f
        val jt = -min(vt / kt, friction * j)
        apply(a, ra, t, jt); if (b != null && rb != null) apply(b, rb, t, -jt)
    }

    private fun apply(d: Die, r: V3, dir: V3, j: Float) {
        d.vel.set(d.vel.x + dir.x * j * INV_MASS, d.vel.y + dir.y * j * INV_MASS, d.vel.z + dir.z * j * INV_MASS)
        val tq = cross(r, dir)
        d.spin.set(d.spin.x + tq.x * j * INV_I, d.spin.y + tq.y * j * INV_I, d.spin.z + tq.z * j * INV_I)
    }

    companion object {
        const val FELT = 0
        const val RIM = 1
        const val DIE = 2
        const val SIZE = .95f
        const val HALF = SIZE / 2
        private const val INV_MASS = 1f
        private const val INV_I = 6f / (SIZE * SIZE)
        private const val PI_F = 3.1415927f
        private const val HALF_PI = PI_F / 2
        /** Faces +x, −x, +y, −y, +z, −z, as in the PWA (opposite faces add up to 7). */
        val FACE_VALUES = intArrayOf(3, 4, 2, 5, 1, 6)
        val AXES = listOf(V3(1f, 0f, 0f), V3(-1f, 0f, 0f), V3(0f, 1f, 0f), V3(0f, -1f, 0f), V3(0f, 0f, 1f), V3(0f, 0f, -1f))
        /** Corners and the middles of the twelve edges: catches edge-on-edge hits that corners alone miss. */
        val PROBES by lazy { CORNERS + buildList {
            for (a in -1..1 step 2) for (b in -1..1 step 2) {
                add(V3(0f, a * HALF, b * HALF)); add(V3(a * HALF, 0f, b * HALF)); add(V3(a * HALF, b * HALF, 0f))
            }
        } }
        val CORNERS = buildList { for (x in -1..1 step 2) for (y in -1..1 step 2) for (z in -1..1 step 2) add(V3(x * HALF, y * HALF, z * HALF)) }
        fun mul(a: Quat, b: Quat) = Quat(
            a.w * b.w - a.x * b.x - a.y * b.y - a.z * b.z, a.w * b.x + a.x * b.w + a.y * b.z - a.z * b.y,
            a.w * b.y - a.x * b.z + a.y * b.w + a.z * b.x, a.w * b.z + a.x * b.y - a.y * b.x + a.z * b.w,
        )
    }
}
