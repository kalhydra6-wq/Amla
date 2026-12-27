package com.amala.app.model

import java.util.Locale
import kotlin.math.floor
import kotlin.math.min

/**
 * EQ shapes are stored as five reference points in the range -1f..1f and
 * resampled to however many bands the device actually exposes.
 */
enum class Preset(
    val label: String,
    val shape: List<Float>,
    val preampDb: Int = 0,
    val bass: Int = 0,
    val virtualizer: Int = 0,
    val loudness: Int = 0,
    val reverb: Int = 0,
) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    CUSTOM("Custom", listOf(0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("Bass Boost", listOf(0.85f, 0.55f, 0.15f, -0.1f, -0.2f), -3, 500, 0, 150, 0),
    TREBLE("Treble", listOf(-0.2f, -0.1f, 0.1f, 0.55f, 0.85f), -2, 0, 150, 100, 1),
    VOCAL("Vocal", listOf(-0.25f, 0.1f, 0.65f, 0.4f, -0.1f), -2, 0, 0, 120, 2),
    ROCK("Rock", listOf(0.65f, 0.25f, -0.2f, 0.25f, 0.65f), -3, 300, 100, 200, 0),
    POP("Pop", listOf(0.25f, 0.5f, 0.7f, 0.3f, 0f), -2, 250, 200, 180, 1),
    JAZZ("Jazz", listOf(0.35f, 0f, 0.2f, 0.45f, 0.65f), -2, 100, 300, 80, 3),
    CLASSICAL("Classical", listOf(0.45f, 0.15f, -0.1f, 0.35f, 0.55f), -2, 0, 350, 60, 4),
    ELECTRONIC("Electronic", listOf(0.75f, 0.35f, -0.1f, 0.35f, 0.75f), -4, 450, 150, 250, 0),
    ACOUSTIC("Acoustic", listOf(0.25f, 0.3f, 0.45f, 0.3f, 0.15f), -1, 80, 200, 80, 2),
    PODCAST("Podcast", listOf(-0.45f, -0.1f, 0.55f, 0.7f, 0.3f), -2, 0, 0, 150, 0),
    STUDIO_NEUTRAL("Studio Neutral", listOf(0.1f, 0f, 0f, 0f, 0.1f), -1, 0, 0, 0, 0),
    DEEP_PUNCH("Deep Punch", listOf(0.9f, 0.4f, -0.05f, -0.1f, 0.1f), -4, 600, 0, 220, 0),
    CRYSTAL_VOCAL("Crystal Vocal", listOf(-0.3f, 0.05f, 0.75f, 0.5f, 0.1f), -2, 0, 0, 140, 2),
    WARM_ANALOG("Warm Analog", listOf(0.35f, 0.3f, 0.05f, 0.1f, -0.1f), -2, 180, 150, 90, 1),
    CONCERT_LIVE("Concert Live", listOf(0.2f, 0.05f, 0.1f, 0.35f, 0.55f), -2, 120, 450, 120, 5),
    NIGHT_EASY("Night Easy", listOf(0.15f, 0.05f, 0f, -0.2f, -0.45f), -2, 120, 100, 80, 2),
    BASS_HEAD("Bass Head", listOf(1f, 0.6f, 0f, -0.2f, -0.3f), -5, 700, 0, 280, 0),
    AIRY_TREBLE("Airy Treble", listOf(-0.25f, -0.1f, 0.1f, 0.6f, 0.9f), -2, 0, 250, 120, 2),
    // Requested signature presets, appended to preserve existing enum ordinals.
    DEEP_BASS("Deep Bass", listOf(0.95f, 0.65f, 0.2f, -0.1f, -0.15f), -5, 700, 0, 220, 0),
    EDM("EDM", listOf(0.85f, 0.45f, -0.1f, 0.3f, 0.8f), -4, 550, 200, 260, 0),
    GAMING("Gaming", listOf(0.55f, 0.25f, 0.1f, 0.6f, 0.75f), -3, 300, 350, 200, 1),
    MOVIE("Movie", listOf(0.7f, 0.35f, 0.05f, 0.35f, 0.5f), -3, 400, 450, 180, 4);

    companion object {
        fun fromKey(key: String?): Preset = entries.firstOrNull { it.name == key } ?: FLAT
    }
}

/** A saved EQ configuration. Band levels and strengths use Android's raw units. */
data class EqualizerProfile(
    val preset: Preset,
    val bands: List<Int>,
    val bassBoost: Int = 0,
    val virtualizer: Int = 0,
    val loudness: Int = 0,
    val reverb: Int = 0,
    val preamp: Int = 0,
    val limiterEnabled: Boolean = false,
    val limiterStrength: Int = 500,
    val gearType: String = GearEqType.OTHER.name,
    val typeCurveEnabled: Boolean = false,
    val typeCurveStrength: Int = 100,
    val typeCurveUsePreamp: Boolean = true,
    val moodKey: String = "",
    val macroVocal: Int = 0,
    val macroTreble: Int = 0,
    val macroWarmth: Int = 0,
    val macroPunch: Int = 0,
    val reverbIntensity: Int = 50,
    val aiOffsets: List<Int> = emptyList(),
    val eqMode: String = AdvancedEq.SIMPLE,
    val advancedBandCount: Int = 10,
    val advancedGains: List<Int> = emptyList(),
    val enabled: Boolean = true,
    val custom: Boolean = false,
    /** Optional PA-CEQ parametric curve for the native Player engine (Global mode unaffected). */
    val paCeqParametric: Boolean = false,
    val paCeqFrequencies: List<Float> = emptyList(),
    val paCeqGains: List<Float> = emptyList(),
    val paCeqQ: List<Float> = emptyList(),
)

/** Reverb "room" options mapped to Android's PresetReverb indices. */
enum class ReverbPreset(
    val label: String,
    val androidPreset: Short,
    val custom: Boolean = false,
) {
    OFF("Off", 0),
    SMALL_ROOM("Small room", 1),
    MEDIUM_ROOM("Medium room", 2),
    LARGE_ROOM("Large room", 3),
    MEDIUM_HALL("Medium hall", 4),
    LARGE_HALL("Large hall", 5),
    PLATE("Plate", 6),
    STUDIO("Studio", 2, true),
    CATHEDRAL("Cathedral", 5, true);

    companion object {
        fun fromIndex(index: Int): ReverbPreset =
            entries.getOrNull(index) ?: OFF
    }
}

/** Pure, testable math used to turn preset shapes into real equalizer levels. */
object ProfileMath {
    const val MIN_PREAMP = -1_200
    const val MAX_PREAMP = 600

    /** Resamples [shape] to [size] bands using linear interpolation. */
    fun resample(shape: List<Float>, size: Int): List<Float> {
        val target = size.coerceAtLeast(1)
        if (shape.isEmpty()) return List(target) { 0f }
        if (shape.size == target) return shape
        if (target == 1) return listOf(shape.average().toFloat())

        return List(target) { index ->
            val position = index.toFloat() * (shape.size - 1) / (target - 1)
            val lower = floor(position).toInt()
            val upper = min(lower + 1, shape.size - 1)
            val fraction = position - lower
            shape[lower] * (1f - fraction) + shape[upper] * fraction
        }
    }

    /**
     * Converts a preset shape into band levels in millibels, clamped to the
     * range reported by the device's Equalizer.
     */
    fun levels(preset: Preset, bandCount: Int, minLevel: Int, maxLevel: Int): List<Int> {
        val min = minOf(minLevel, maxLevel)
        val max = maxOf(minLevel, maxLevel)
        return resample(preset.shape, bandCount).map { value ->
            val normalized = value.coerceIn(-1f, 1f)
            val raw = if (normalized >= 0f) normalized * max else normalized * -min
            raw.toInt().coerceIn(min, max)
        }
    }

    fun defaultPreset(category: DeviceCategory): Preset = when (category) {
        DeviceCategory.BLUETOOTH -> Preset.BASS_BOOST
        DeviceCategory.USB_DAC -> Preset.FLAT
        DeviceCategory.WIRED -> Preset.ACOUSTIC
        DeviceCategory.SPEAKER -> Preset.VOCAL
        DeviceCategory.OTHER -> Preset.FLAT
    }

    fun defaultFor(
        category: DeviceCategory,
        bandCount: Int,
        minLevel: Int,
        maxLevel: Int,
    ): EqualizerProfile {
        val preset = defaultPreset(category)
        return EqualizerProfile(
            preset = preset,
            bands = levels(preset, bandCount, minLevel, maxLevel),
            enabled = true,
            custom = false,
        )
    }

    /** Adapts a stored profile to a device with a different number of bands. */
    fun fit(profile: EqualizerProfile, bandCount: Int, minLevel: Int, maxLevel: Int): EqualizerProfile =
        profile.copy(
            bands = resample(profile.bands.map { it.toFloat() }, bandCount)
                .map { it.toInt().coerceIn(minOf(minLevel, maxLevel), maxOf(minLevel, maxLevel)) },
            bassBoost = profile.bassBoost.coerceIn(0, 1000),
            virtualizer = profile.virtualizer.coerceIn(0, 1000),
            loudness = profile.loudness.coerceIn(0, 1000),
            reverb = profile.reverb.coerceIn(0, ReverbPreset.entries.size - 1),
            preamp = profile.preamp.coerceIn(MIN_PREAMP, MAX_PREAMP),
            limiterEnabled = profile.limiterEnabled,
            limiterStrength = profile.limiterStrength.coerceIn(0, 1000),
            gearType = GearEqType.fromKey(profile.gearType).name,
            typeCurveEnabled = profile.typeCurveEnabled,
            typeCurveStrength = profile.typeCurveStrength.coerceIn(0, 100),
            typeCurveUsePreamp = profile.typeCurveUsePreamp,
            moodKey = profile.moodKey,
            macroVocal = profile.macroVocal.coerceIn(0, 100),
            macroTreble = profile.macroTreble.coerceIn(0, 100),
            macroWarmth = profile.macroWarmth.coerceIn(0, 100),
            macroPunch = profile.macroPunch.coerceIn(0, 100),
            reverbIntensity = profile.reverbIntensity.coerceIn(0, 100),
        )

    /** Strongest single boost from the EQ bands or bass boost, in dB. */
    fun maxBoostDb(profile: EqualizerProfile): Float {
        val bandBoost = (profile.bands.maxOfOrNull { it } ?: 0).coerceAtLeast(0) / 100f
        val bassBoost = profile.bassBoost.coerceAtLeast(0) / 100f
        return maxOf(bandBoost, bassBoost)
    }

    /** Auto gain: set preamp to minus half of the strongest boost, within limits. */
    fun compensatedPreamp(profile: EqualizerProfile): Int {
        val compensation = (maxBoostDb(profile) / 2f * 100f).toInt()
        return (-compensation).coerceIn(MIN_PREAMP, MAX_PREAMP)
    }

    /** Sum of all positive band boosts plus bass boost, in dB. */
    fun totalBoostDb(profile: EqualizerProfile): Float {
        val bands = profile.bands.filter { it > 0 }.sum() / 100f
        return bands + profile.bassBoost.coerceAtLeast(0) / 100f
    }

    /**dB offsets of a gear type curve, scaled to the device's real band count.*/
    fun typeCurveBands(type: GearEqType, bandCount: Int): List<Int> =
        resample(type.bandsDb.map { it * 100f }, bandCount)
            .map { it.toInt().coerceIn(-600, 600) }

    /**
     * Adds the gear type curve on top of the user's own EQ. The stored profile is
     * never modified, so switching the layer off restores the manual settings.
     */
    fun withTypeCurve(
        profile: EqualizerProfile,
        bandCount: Int,
        minLevel: Int,
        maxLevel: Int,
    ): EqualizerProfile {
        if (!profile.typeCurveEnabled) return profile
        val type = GearEqType.fromKey(profile.gearType)
        val strength = profile.typeCurveStrength.coerceIn(0, 100) / 100f
        val offsets = typeCurveBands(type, bandCount).map { (it * strength).toInt().coerceIn(-600, 600) }
        val bands = profile.bands.mapIndexed { index, level ->
            (level + (offsets.getOrNull(index) ?: 0))
                .coerceIn(minOf(minLevel, maxLevel), maxOf(minLevel, maxLevel))
        }
        val preampDelta = if (profile.typeCurveUsePreamp) {
            (type.preampDb * 100 * strength).toInt()
        } else {
            0
        }
        val preamp = (profile.preamp + preampDelta).coerceIn(MIN_PREAMP, MAX_PREAMP)
        return profile.copy(bands = bands, preamp = preamp)
    }

    /** All EQ layers combined, in hardware units. One source of truth for the UI and DSP. */
    fun layerOffsets(profile: EqualizerProfile, bandCount: Int): List<Int> {
        val type = GearEqType.fromKey(profile.gearType)
        val typeStrength = if (profile.typeCurveEnabled) profile.typeCurveStrength.coerceIn(0, 100) / 100f else 0f
        val typeOffsets = if (typeStrength > 0f) {
            typeCurveBands(type, bandCount).map { (it * typeStrength).toInt() }
        } else {
            List(bandCount) { 0 }
        }
        val vocal = profile.macroVocal.coerceIn(0, 100) / 100f
        val treble = profile.macroTreble.coerceIn(0, 100) / 100f
        val warmth = profile.macroWarmth.coerceIn(0, 100) / 100f
        val punch = profile.macroPunch.coerceIn(0, 100) / 100f
        val macroShape = listOf(
            punch * 300f + warmth * 60f,
            warmth * 200f,
            vocal * 200f,
            vocal * 100f + treble * 100f,
            treble * 300f,
        )
        val macroOffsets = resample(macroShape, bandCount).map { it.toInt() }
        return typeOffsets.indices.map { i ->
            ((typeOffsets.getOrNull(i) ?: 0) + (macroOffsets.getOrNull(i) ?: 0))
                .coerceIn(-600, 600)
        }
    }

    fun effectiveBands(
        profile: EqualizerProfile,
        bandCount: Int,
        minLevel: Int,
        maxLevel: Int,
    ): List<Int> {
        // All layers are summed in EqChainMath; do not duplicate the math here.
        val raw = EqChainMath.rawSimpleBandsDb(profile, bandCount)
        val lower = minOf(minLevel, maxLevel)
        val upper = maxOf(minLevel, maxLevel)
        return raw.map { (it * 100f).toInt().coerceIn(lower, upper) }
    }

    /** Maps the 7 AI analysis bands onto the device's real EQ bands. */
    fun withAiOffsets(
        profile: EqualizerProfile,
        bandCount: Int,
        minLevel: Int,
        maxLevel: Int,
    ): EqualizerProfile {
        if (profile.aiOffsets.isEmpty()) return profile
        val source = profile.aiOffsets.map { it.toFloat() / 100f }
        val mapped = resample(source, bandCount).map { (it * 100).toInt().coerceIn(-400, 400) }
        var remaining = 600
        val bounded = mapped.map { value ->
            val allowed = value.coerceIn(-remaining, remaining)
            remaining -= kotlin.math.abs(allowed)
            allowed
        }
        val bands = profile.bands.mapIndexed { index, base ->
            (base + (bounded.getOrNull(index) ?: 0))
                .coerceIn(minOf(minLevel, maxLevel), maxOf(minLevel, maxLevel))
        }
        return profile.copy(bands = bands)
    }

    fun effectivePreamp(profile: EqualizerProfile): Int {
        val type = GearEqType.fromKey(profile.gearType)
        val strength = profile.typeCurveStrength.coerceIn(0, 100) / 100f
        val delta = if (profile.typeCurveEnabled && profile.typeCurveUsePreamp && strength > 0f) {
            (type.preampDb * 100 * strength).toInt()
        } else {
            0
        }
        return (profile.preamp + delta).coerceIn(MIN_PREAMP, MAX_PREAMP)
    }

    fun basePreampForEffective(profile: EqualizerProfile, effectiveValue: Int): Int {
        val delta = effectivePreamp(profile) - profile.preamp
        return (effectiveValue - delta).coerceIn(MIN_PREAMP, MAX_PREAMP)
    }

    fun baseBandForEffective(
        profile: EqualizerProfile,
        index: Int,
        effectiveValue: Int,
        bandCount: Int,
        minLevel: Int,
        maxLevel: Int,
    ): Int {
        val offset = layerOffsets(profile, bandCount).getOrNull(index) ?: 0
        return (effectiveValue - offset).coerceIn(minOf(minLevel, maxLevel), maxOf(minLevel, maxLevel))
    }

    /** Macros are gentle, bounded EQ offsets driven by simple sliders. */
    fun applyMacros(
        profile: EqualizerProfile,
        bandCount: Int,
        minLevel: Int,
        maxLevel: Int,
    ): EqualizerProfile {
        val vocal = profile.macroVocal.coerceIn(0, 100) / 100f
        val treble = profile.macroTreble.coerceIn(0, 100) / 100f
        val warmth = profile.macroWarmth.coerceIn(0, 100) / 100f
        val punch = profile.macroPunch.coerceIn(0, 100) / 100f
        val shape = listOf(
            punch * 300f + warmth * 60f,
            warmth * 200f,
            vocal * 200f,
            vocal * 100f + treble * 100f,
            treble * 300f,
        )
        val offsets = resample(shape, bandCount).map { it.toInt().coerceIn(-300, 300) }
        val bands = profile.bands.mapIndexed { index, level ->
            (level + (offsets.getOrNull(index) ?: 0))
                .coerceIn(minOf(minLevel, maxLevel), maxOf(minLevel, maxLevel))
        }
        return profile.copy(bands = bands)
    }

    fun formatLevel(level: Int): String = String.format(Locale.US, "%+.1f dB", level / 100f)

    /** Android's Equalizer.getCenterFreq() returns millihertz. */
    fun hzFromMilliHz(milliHz: Int): Int = milliHz / 1_000

    fun formatFrequency(hz: Int): String =
        if (hz >= 1000) String.format(Locale.US, "%.1f kHz", hz / 1000f) else "$hz Hz"
}
