package com.voxflow.app.overlay

import kotlin.math.exp

class DampedSpring(
    private val k: Float = 280f,
    private val c: Float = 24f,
    private val target: Float = 0f
) {
    var p: Float = 0f
    var v: Float = 0f
    private var currentTarget: Float = target

    fun setTarget(newTarget: Float) {
        currentTarget = newTarget
    }

    fun step(dt: Float): Float {
        val a = -k * (p - currentTarget) - c * v
        v += a * dt
        p += v * dt
        return p
    }

    fun reset(newTarget: Float = target) {
        p = newTarget
        v = 0f
        currentTarget = newTarget
    }
}

fun ema(current: Float, previous: Float, alpha: Float = 0.22f): Float {
    return previous + alpha * (current - previous)
}

fun gaussianWeight(i: Int, sigma: Float = 1.35f): Float {
    val d = i - 2
    return exp(-(d * d) / (2f * sigma * sigma))
}

fun smoothstep(t: Float): Float {
    val clamped = t.coerceIn(0f, 1f)
    return clamped * clamped * (3f - 2f * clamped)
}

fun clamp(value: Float, min: Float, max: Float): Float {
    return value.coerceIn(min, max)
}

fun lerp(a: Float, b: Float, t: Float): Float {
    return a + (b - a) * t
}

fun cosineBlink(t: Float, duration: Float = 0.16f): Float {
    // 1f -> 0.08f -> 1f over duration
    val normalized = (t % duration) / duration
    return if (normalized < 0.5f) {
        1f - 0.92f * (normalized * 2f)
    } else {
        0.08f + 0.92f * ((normalized - 0.5f) * 2f)
    }
}