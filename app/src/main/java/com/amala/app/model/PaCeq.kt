package com.amala.app.model

import kotlin.math.ln

/**
 * PA-CEQ 3.0 preset values (GPL-3.0, GanstaKingofSA / PA-CEQ).
 * The curves are interpolated onto Amla's advanced-EQ band table; no audio is
 * downloaded, stored or sent, and the app's safety cap still applies.
 */
object PaCeq {

    data class Point(val frequencyHz: Double, val gainDb: Double, val q: Double = 1.5)

    /** PA-CEQ 3.0 graphic curve, taken from the project's exported JSON. */
    val graphic = listOf(
        Point(31.0, 0.0),
        Point(62.0, -0.5534720420837402),
        Point(124.0, 4.281429767608643),
        Point(249.0, 4.281431198120117),
        Point(498.0, 3.355713367462158),
        Point(996.0, 3.52101993560791),
        Point(1995.0, 4.281431198120117),
        Point(3993.0, -1.8349037170410156),
        Point(7993.0, 0.9091848134994507),
        Point(16000.0, 0.0),
    )

    /** PA-CEQ 3 Parametric: 6 bands, Q 1.5, from the project's exported JSON. */
    val parametric = listOf(
        Point(61.0, -0.7353463768959045, 1.5),
        Point(109.0, 4.160186767578125, 1.5),
        Point(265.0, 4.2515997886657715, 1.5),
        Point(715.0, 4.251598358154297, 1.5),
        Point(2250.0, 4.150032043457031, 1.5),
        Point(6400.0, -0.8171841502189636, 1.5),
    )

    /** Log-frequency linear interpolation, clamped at the ends. */
    fun interpolate(points: List<Point>, frequencyHz: Float): Double {
        if (points.isEmpty()) return 0.0
        val f = frequencyHz.toDouble().coerceIn(20.0, 20_000.0)
        if (f <= points.first().frequencyHz) return points.first().gainDb
        if (f >= points.last().frequencyHz) return points.last().gainDb
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            if (f <= b.frequencyHz) {
                val t = (ln(f) - ln(a.frequencyHz)) / (ln(b.frequencyHz) - ln(a.frequencyHz))
                return a.gainDb + t * (b.gainDb - a.gainDb)
            }
        }
        return points.last().gainDb
    }

    fun gainsDb(points: List<Point>, frequencies: List<Float>): FloatArray =
        FloatArray(frequencies.size) { interpolate(points, frequencies[it]).toFloat() }

    /**
     * Graphic PA-CEQ on Amla's advanced EQ: layers are cleared so the curve is
     * not doubled with presets/gear/tone/AI boosts. Safety clamp/cap stays on.
     */
    /** PA-CEQ 3 Parametric on the native Player engine only; Global mode is left alone. */
    fun applyParametric(profile: EqualizerProfile): EqualizerProfile = profile.copy(
        paCeqParametric = true,
        paCeqFrequencies = parametric.map { it.frequencyHz.toFloat() },
        paCeqGains = parametric.map { it.gainDb.toFloat() },
        paCeqQ = parametric.map { it.q.toFloat() },
        enabled = true,
    )

    fun applyGraphic(profile: EqualizerProfile, bandCount: Int): EqualizerProfile {
        val count = if (bandCount == 31) 31 else 10
        val gains = gainsDb(graphic, AdvancedEq.frequencies(count))
        return profile.copy(
            eqMode = AdvancedEq.ADVANCED,
            advancedBandCount = count,
            advancedGains = gains.map { (it * 100f).toInt().coerceIn(-1_500, 1_500) },
            preamp = 0,
            enabled = true,
            typeCurveEnabled = false,
            macroVocal = 0,
            macroTreble = 0,
            macroWarmth = 0,
            macroPunch = 0,
            aiOffsets = emptyList(),
            custom = true,
            paCeqParametric = false,
            paCeqFrequencies = emptyList(),
            paCeqGains = emptyList(),
            paCeqQ = emptyList(),
        )
    }
}
