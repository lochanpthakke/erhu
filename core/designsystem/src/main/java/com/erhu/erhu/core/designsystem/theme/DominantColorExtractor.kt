package com.erhu.erhu.core.designsystem.theme

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ArtworkColors(
    val primary: Color,
    val topColor: Color,
    val bottomColor: Color,
    val accentColor: Color = primary,
    val secondaryAccentColor: Color? = null,
    val tertiaryAccentColor: Color? = null,
    val isAchromatic: Boolean = false,
)

object DominantColorExtractor {
    private const val SAMPLE_SIZE = 64
    private const val MIN_SECONDARY_HUE_SEPARATION = 38f
    private const val MIN_TERTIARY_HUE_SEPARATION = 45f
    private val DEFAULT_SLATE = Color(0xFF1E2228)

    private data class AccentCandidate(
        val color: Color,
        val hue: Float,
        val saturation: Float,
        val lightnessScore: Float,
        val populationWeight: Float,
        val score: Float,
    )

    @Suppress("MagicNumber", "CyclomaticComplexMethod")
    fun extractColors(bitmap: Bitmap?): ArtworkColors {
        if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) {
            return ArtworkColors(DEFAULT_SLATE, DEFAULT_SLATE, DEFAULT_SLATE, Color(0xFFE53935))
        }

        return try {
            val scaled = Bitmap.createScaledBitmap(bitmap, SAMPLE_SIZE, SAMPLE_SIZE, true)
            val pixels = IntArray(SAMPLE_SIZE * SAMPLE_SIZE)
            scaled.getPixels(pixels, 0, SAMPLE_SIZE, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE)
            extractColorsFromPixels(pixels)
        } catch (_: Exception) {
            ArtworkColors(DEFAULT_SLATE, DEFAULT_SLATE, DEFAULT_SLATE, Color(0xFFE53935))
        }
    }

    @Suppress("MagicNumber")
    internal fun extractColorsFromPixels(pixels: IntArray): ArtworkColors {
        if (pixels.isEmpty()) {
            return ArtworkColors(DEFAULT_SLATE, DEFAULT_SLATE, DEFAULT_SLATE, Color(0xFFE53935))
        }

        val primary = findDominantInPixels(pixels, 0, pixels.size) ?: averageColor(pixels) ?: DEFAULT_SLATE
        val topColor = findDominantInPixels(pixels, 0, pixels.size / 3) ?: primary
        val bottomColor = findDominantInPixels(pixels, (pixels.size * 2) / 3, pixels.size) ?: primary
        val mainHsl = colorToHsl(primary)
        val strictAccents = rankAccentBuckets(pixels, mainHsl[0], mainHsl[2], minS = 0.36f, minL = 0.22f, maxL = 0.84f, isRelaxed = false)
        val relaxedAccents = rankAccentBuckets(pixels, mainHsl[0], mainHsl[2], minS = 0.12f, minL = 0.16f, maxL = 0.86f, isRelaxed = true)
        val primaryPool = strictAccents.ifEmpty { relaxedAccents }
        val isAchromatic = primaryPool.isEmpty() && mainHsl[1] < 0.12f

        val accentCandidate = primaryPool.firstOrNull()
        val accentColor = accentCandidate?.color ?: primary

        // Prefer strict vibrant contrasting hues first; only fall back to the relaxed pool for
        // substantial real regions (e.g. muted green roads) — never tiny low-saturation noise.
        val secondaryCandidate =
            accentCandidate?.let { first ->
                pickBestContrastCandidate(strictAccents, first, MIN_SECONDARY_HUE_SEPARATION)
                    ?: pickBestContrastCandidate(relaxedAccents, first, MIN_SECONDARY_HUE_SEPARATION)
            }
        // Tertiary (icon/Play button) only accepts genuinely vibrant hues from the strict pool,
        // preventing stray shadow/JPEG pixels from turning into neon cyan, lime, or purple.
        val tertiaryCandidate =
            accentCandidate?.let { first ->
                val excluded = listOfNotNull(first, secondaryCandidate)
                pickBestTertiaryCandidate(strictAccents, excluded, MIN_TERTIARY_HUE_SEPARATION)
            }

        return ArtworkColors(
            primary = primary,
            topColor = topColor,
            bottomColor = bottomColor,
            accentColor = accentColor,
            secondaryAccentColor = secondaryCandidate?.color,
            tertiaryAccentColor = tertiaryCandidate?.color,
            isAchromatic = isAchromatic,
        )
    }

    private fun averageColor(pixels: IntArray): Color? {
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0
        for (pixel in pixels) {
            val alpha = (pixel shr 24) and 0xFF
            if (alpha < 128) continue
            rSum += (pixel shr 16) and 0xFF
            gSum += (pixel shr 8) and 0xFF
            bSum += pixel and 0xFF
            count++
        }
        if (count == 0) return null
        return Color((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
    }

    @Suppress("MagicNumber", "CyclomaticComplexMethod")
    private fun findDominantInPixels(
        pixels: IntArray,
        startIndex: Int,
        endIndex: Int,
    ): Color? {
        val safeEnd = endIndex.coerceAtMost(pixels.size)
        val safeStart = startIndex.coerceIn(0, safeEnd)
        if (safeStart >= safeEnd) return null

        val frequencyMap = mutableMapOf<Int, Float>()
        val colorSumMap = mutableMapOf<Int, LongArray>()
        val hsl = FloatArray(3)

        var chromaticBucketCount = 0

        for (i in safeStart until safeEnd) {
            val pixel = pixels[i]
            val alpha = (pixel shr 24) and 0xFF
            if (alpha < 128) continue

            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF

            rgbToHsl(r, g, b, hsl)
            val s = hsl[1]
            val l = hsl[2]

            // Filter out pitch black, blown-out white, or completely achromatic gray/snow
            // Includes S >= 0.08f and L in 0.05f..0.82f for warm earth tones/portraits
            if (l < 0.05f || l > 0.82f || s < 0.08f) continue

            chromaticBucketCount++

            // Quantize into 16x16x16 color bins
            val rBin = r shr 4
            val gBin = g shr 4
            val bBin = b shr 4
            val bucketKey = (rBin shl 8) or (gBin shl 4) or bBin

            val weight = 1f + (s * 2f)
            frequencyMap[bucketKey] = (frequencyMap[bucketKey] ?: 0f) + weight

            val sums = colorSumMap.getOrPut(bucketKey) { LongArray(4) }
            sums[0] += r.toLong()
            sums[1] += g.toLong()
            sums[2] += b.toLong()
            sums[3] += 1L
        }

        // Fallback if no chromatic pixels passed filter (e.g. monochrome/grayscale cover)
        if (chromaticBucketCount == 0 || frequencyMap.isEmpty()) {
            return unweightedDominantPixelAverage(pixels, safeStart, safeEnd)
        }

        var maxWeight = -1f
        var bestBucketKey = -1

        for ((bucketKey, weight) in frequencyMap) {
            if (weight > maxWeight) {
                maxWeight = weight
                bestBucketKey = bucketKey
            }
        }

        if (bestBucketKey == -1 || maxWeight <= 0f) return null

        val sums = colorSumMap[bestBucketKey] ?: return null
        val count = sums[3]
        if (count <= 0) return null

        val avgR = (sums[0] / count).toInt().coerceIn(0, 255)
        val avgG = (sums[1] / count).toInt().coerceIn(0, 255)
        val avgB = (sums[2] / count).toInt().coerceIn(0, 255)

        return Color(avgR, avgG, avgB)
    }

    private fun unweightedDominantPixelAverage(
        pixels: IntArray,
        startIndex: Int,
        endIndex: Int,
    ): Color? {
        val frequencyMap = mutableMapOf<Int, Int>()
        val colorSumMap = mutableMapOf<Int, LongArray>()

        for (i in startIndex until endIndex) {
            val pixel = pixels[i]
            val alpha = (pixel shr 24) and 0xFF
            if (alpha < 128) continue

            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF

            val rBin = r shr 4
            val gBin = g shr 4
            val bBin = b shr 4
            val bucketKey = (rBin shl 8) or (gBin shl 4) or bBin

            frequencyMap[bucketKey] = (frequencyMap[bucketKey] ?: 0) + 1
            val sums = colorSumMap.getOrPut(bucketKey) { LongArray(4) }
            sums[0] += r.toLong()
            sums[1] += g.toLong()
            sums[2] += b.toLong()
            sums[3] += 1L
        }

        if (frequencyMap.isEmpty()) return null

        val bestBucket = frequencyMap.maxByOrNull { it.value }?.key ?: return null
        val sums = colorSumMap[bestBucket] ?: return null
        val count = sums[3]
        if (count <= 0) return null

        val avgR = (sums[0] / count).toInt().coerceIn(0, 255)
        val avgG = (sums[1] / count).toInt().coerceIn(0, 255)
        val avgB = (sums[2] / count).toInt().coerceIn(0, 255)

        return Color(avgR, avgG, avgB)
    }

    @Suppress("MagicNumber")
    private fun pickBestContrastCandidate(
        pool: List<AccentCandidate>,
        anchor: AccentCandidate,
        minHueSeparation: Float,
    ): AccentCandidate? =
        pool
            .asSequence()
            .filter { hueDistance(it.hue, anchor.hue) >= minHueSeparation }
            .maxByOrNull { candidate ->
                val contrastDiff = hueDistance(candidate.hue, anchor.hue) / 180f
                // Reward complementary/triadic hue contrast + high vibrancy + solid pixel coverage
                (candidate.saturation * 2.4f) +
                    (contrastDiff * 2.6f) +
                    (candidate.populationWeight * 1.8f) +
                    (candidate.lightnessScore * 0.8f)
            }

    @Suppress("MagicNumber")
    private fun pickBestTertiaryCandidate(
        pool: List<AccentCandidate>,
        excluded: List<AccentCandidate>,
        minHueSeparation: Float,
    ): AccentCandidate? =
        pool
            .asSequence()
            .filter { candidate -> excluded.all { hueDistance(candidate.hue, it.hue) >= minHueSeparation } }
            .maxByOrNull { candidate ->
                val minDiff = excluded.minOfOrNull { hueDistance(candidate.hue, it.hue) } ?: 180f
                val contrastDiff = minDiff / 180f
                (candidate.saturation * 2.5f) +
                    (contrastDiff * 2.2f) +
                    (candidate.populationWeight * 1.4f) +
                    (candidate.lightnessScore * 0.8f)
            }

    @Suppress("MagicNumber", "CyclomaticComplexMethod", "LongMethod")
    private fun rankAccentBuckets(
        pixels: IntArray,
        mainH: Float,
        mainL: Float,
        minS: Float,
        minL: Float,
        maxL: Float,
        isRelaxed: Boolean,
    ): List<AccentCandidate> {
        // 24 circular 15-degree hue bins prevent natural regions (e.g. green roads or neon accents)
        // from being fragmented across overly narrow bins.
        val binCount = 24
        val hueBuckets = Array<MutableList<Int>?>(binCount) { null }
        val hsl = FloatArray(3)
        var totalValidPixels = 0

        for (pixel in pixels) {
            val alpha = (pixel shr 24) and 0xFF
            if (alpha < 128) continue

            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF

            rgbToHsl(r, g, b, hsl)
            val s = hsl[1]
            val l = hsl[2]

            if (s < minS || l < minL || l > maxL) continue

            totalValidPixels++
            val hueBin = (hsl[0] / 15f).toInt().coerceIn(0, binCount - 1)
            val list = hueBuckets[hueBin] ?: mutableListOf<Int>().also { hueBuckets[hueBin] = it }
            list.add(pixel)
        }

        if (totalValidPixels == 0) return emptyList()

        val isDarkImage = mainL < 0.22f

        // Population thresholds: reject tiny compression/shadow noise flecks while keeping
        // genuine secondary/contrast regions (e.g. bright red accents on dark covers or green roads).
        val minPopulationFraction =
            when {
                isDarkImage && !isRelaxed -> 0.015f
                isDarkImage -> 0.050f
                !isRelaxed -> 0.025f
                else -> 0.060f
            }
        val minAbsolutePixels =
            when {
                isDarkImage && !isRelaxed -> 14
                isDarkImage -> 48
                !isRelaxed -> 24
                else -> 64
            }
        val minClusterSize = (totalValidPixels * minPopulationFraction).roundToInt().coerceAtLeast(minAbsolutePixels)

        val candidates = mutableListOf<AccentCandidate>()

        for (bin in 0 until binCount) {
            val center = hueBuckets[bin] ?: continue
            // Merge adjacent 15-degree neighbor if it is smaller than this peak, consolidating broad hues
            val prevIdx = (bin - 1 + binCount) % binCount
            val nextIdx = (bin + 1) % binCount
            val prev = hueBuckets[prevIdx]
            val next = hueBuckets[nextIdx]
            val isLocalPeak = (prev == null || center.size >= prev.size) && (next == null || center.size > next.size)
            if (!isLocalPeak && center.size < minClusterSize) continue

            var rSum = 0L
            var gSum = 0L
            var bSum = 0L
            var count = 0

            fun accumulate(list: List<Int>?) {
                if (list == null) return
                for (p in list) {
                    rSum += (p shr 16) and 0xFF
                    gSum += (p shr 8) and 0xFF
                    bSum += p and 0xFF
                    count++
                }
            }

            accumulate(center)
            if (isLocalPeak) {
                if (prev != null && prev.size < center.size) accumulate(prev)
                if (next != null && next.size < center.size) accumulate(next)
            }

            if (count < minClusterSize) continue

            val avgR = (rSum / count).toInt()
            val avgG = (gSum / count).toInt()
            val avgB = (bSum / count).toInt()

            rgbToHsl(avgR, avgG, avgB, hsl)
            val h = hsl[0]
            val s = hsl[1]
            val l = hsl[2]

            val hueDiff = hueDistance(h, mainH)
            val normalizedHueDiff = hueDiff / 180f

            val lightnessScore = 1f - (abs(l - 0.55f) / 0.45f).coerceIn(0f, 1f)
            val populationWeight = (count.toFloat() / totalValidPixels).coerceIn(0f, 0.5f) * 2f

            val score =
                if (isDarkImage) {
                    (s * 2.2f) + (normalizedHueDiff * 2.8f) + (lightnessScore * 1.0f) + (populationWeight * 0.5f)
                } else {
                    (s * 1.5f) + (populationWeight * 2.5f) + (lightnessScore * 1.2f) + (normalizedHueDiff * 0.8f)
                }

            candidates.add(
                AccentCandidate(
                    color = Color(avgR, avgG, avgB),
                    hue = h,
                    saturation = s,
                    lightnessScore = lightnessScore,
                    populationWeight = populationWeight,
                    score = score,
                ),
            )
        }

        return candidates.sortedByDescending { it.score }
    }

    fun createThemeFromAccent(
        accentColor: Color,
        isGradient: Boolean = false,
    ): ThemeManifest = createThemeFromColors(mainColor = accentColor, accentColor = accentColor, isGradient = isGradient)

    @Suppress("MagicNumber", "LongMethod")
    fun createThemeFromColors(
        mainColor: Color,
        accentColor: Color,
        isGradient: Boolean = false,
        secondaryAccentColor: Color? = null,
        tertiaryAccentColor: Color? = null,
        isAchromatic: Boolean = false,
    ): ThemeManifest {
        val mainHsl = colorToHsl(mainColor)
        val mainH = mainHsl[0]
        val mainS = mainHsl[1]

        val backgroundColor: Color
        val surfaceColor: Color
        val containerColor: Color

        if (mainS > 0.08f) {
            if (mainH in 20f..50f) {
                // Warm earth-tones (taupe, bronze, gold)
                val bgS = (mainS * 0.90f).coerceIn(0.22f, 0.50f)
                backgroundColor = hslToColor(mainH, bgS, 0.09f)
                surfaceColor = hslToColor(mainH, bgS * 0.85f, 0.13f)
                containerColor = hslToColor(mainH, bgS * 0.75f, 0.19f)
            } else {
                val bgS = (mainS * 0.85f).coerceIn(0.25f, 0.65f)
                backgroundColor = hslToColor(mainH, bgS, 0.07f)
                surfaceColor = hslToColor(mainH, bgS * 0.75f, 0.11f)
                containerColor = hslToColor(mainH, bgS * 0.65f, 0.17f)
            }
        } else {
            backgroundColor = Color(0xFF0F1014)
            surfaceColor = Color(0xFF1B1D22)
            containerColor = Color(0xFF282B32)
        }

        val accentHsl = colorToHsl(accentColor)
        val treatAsAchromatic = isAchromatic || (accentHsl[1] < 0.12f && mainS < 0.12f && secondaryAccentColor == null)

        val finalAccent: Color
        val primaryTextColor: Color
        val secondaryTextColor: Color

        if (treatAsAchromatic) {
            finalAccent = Color(0xFFF3F4F6)
            primaryTextColor = Color(0xFFF8F9FA)
            secondaryTextColor = Color(0xFFA0AEC0)
        } else {
            // Primary text: luminous, high-contrast ink derived from the dominant vibrant accent
            primaryTextColor =
                hslToColor(
                    h = accentHsl[0],
                    s = accentHsl[1].coerceIn(0.60f, 0.90f),
                    l = accentHsl[2].coerceIn(0.74f, 0.85f),
                )

            // Secondary text: distinct secondary hue (or harmonious +38deg shift for single-hue art)
            val secHsl =
                secondaryAccentColor?.let { colorToHsl(it) }
                    ?: floatArrayOf((accentHsl[0] + 38f) % 360f, accentHsl[1].coerceIn(0.45f, 0.72f), 0.68f)
            secondaryTextColor =
                hslToColor(
                    h = secHsl[0],
                    s = secHsl[1].coerceIn(0.38f, 0.85f),
                    l = secHsl[2].coerceIn(0.62f, 0.76f),
                )

            // Icons & accents: use a third distinct vibrant hue when available, else secondary or primary accent.
            // Never blast a low-saturation muted color straight into neon.
            val iconSourceHsl = colorToHsl(tertiaryAccentColor ?: secondaryAccentColor ?: accentColor)
            val iconS = iconSourceHsl[1]
            val finalS = if (iconS < 0.25f) iconS.coerceAtMost(0.32f) else iconS.coerceAtLeast(0.62f)
            finalAccent =
                hslToColor(
                    h = iconSourceHsl[0],
                    s = finalS,
                    l = iconSourceHsl[2].coerceIn(0.54f, 0.70f),
                )
        }

        val finalAccentArgb = finalAccent.toArgb()
        val finalR = (finalAccentArgb shr 16) and 0xFF
        val finalG = (finalAccentArgb shr 8) and 0xFF
        val finalB = finalAccentArgb and 0xFF

        val accentLong = (0xFF000000L or (finalAccentArgb.toLong() and 0xFFFFFFFFL))
        val primaryTextLong = (0xFF000000L or (primaryTextColor.toArgb().toLong() and 0xFFFFFFFFL))
        val secondaryTextLong = (0xFF000000L or (secondaryTextColor.toArgb().toLong() and 0xFFFFFFFFL))
        val bgLong = (0xFF000000L or (backgroundColor.toArgb().toLong() and 0xFFFFFFFFL))
        val surfaceLong = (0xFF000000L or (surfaceColor.toArgb().toLong() and 0xFFFFFFFFL))
        val containerLong = (0xFF000000L or (containerColor.toArgb().toLong() and 0xFFFFFFFFL))

        val accentLuminance = (0.299f * (finalR / 255f) + 0.587f * (finalG / 255f) + 0.114f * (finalB / 255f))
        val onPrimaryLong = if (accentLuminance > 0.55f) 0xFF0A0C0EL else 0xFFFFFFFFL

        val themeId = BuiltInThemes.DOMINANT_COLOR_ID
        val themeName = "Dominant Color"

        return ThemeManifest(
            id = themeId,
            name = themeName,
            author = "erhu",
            isDark = true,
            colors =
                ErhuColors(
                    primary = accentLong,
                    onPrimary = onPrimaryLong,
                    primaryContainer = containerLong,
                    onPrimaryContainer = primaryTextLong,
                    secondary = secondaryTextLong,
                    onSecondary = 0xFF0A0C0EL,
                    background = bgLong,
                    onBackground = primaryTextLong,
                    surface = surfaceLong,
                    onSurface = primaryTextLong,
                    surfaceVariant = containerLong,
                    onSurfaceVariant = secondaryTextLong,
                    outline = containerLong,
                    bevelLight = 0xFF4A5568L,
                    bevelDark = 0xFF0A0C0EL,
                    lcdBackground = surfaceLong,
                    lcdText = primaryTextLong,
                    lcdGlow = accentLong,
                    cardBackground = surfaceLong,
                    glassScrim = 0x99101216L,
                ),
            shapes = BuiltInThemes.DEFAULT_DARK.shapes,
            widgetConfig = BuiltInThemes.DEFAULT_DARK.widgetConfig,
        )
    }

    private fun colorToHsl(color: Color): FloatArray {
        val argb = color.toArgb()
        return rgbToHsl((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
    }

    private fun hueDistance(
        h1: Float,
        h2: Float,
    ): Float {
        val raw = abs(h1 - h2)
        return 180f - abs(raw - 180f)
    }

    private fun rgbToHsl(
        r: Int,
        g: Int,
        b: Int,
        outHsl: FloatArray = FloatArray(3),
    ): FloatArray {
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f

        val maxC = max(rf, max(gf, bf))
        val minC = min(rf, min(gf, bf))
        val delta = maxC - minC

        val l = (maxC + minC) / 2f
        val s =
            if (delta == 0f) {
                0f
            } else if (l <= 0.5f) {
                delta / (maxC + minC)
            } else {
                delta / (2f - maxC - minC)
            }

        var h =
            if (delta == 0f) {
                0f
            } else if (maxC == rf) {
                ((gf - bf) / delta) % 6f
            } else if (maxC == gf) {
                ((bf - rf) / delta) + 2f
            } else {
                ((rf - gf) / delta) + 4f
            }
        h *= 60f
        if (h < 0f) h += 360f

        outHsl[0] = h
        outHsl[1] = s
        outHsl[2] = l
        return outHsl
    }

    private fun hslToColor(
        h: Float,
        s: Float,
        l: Float,
    ): Color {
        val normH = (h % 360f + 360f) % 360f
        val normS = s.coerceIn(0f, 1f)
        val normL = l.coerceIn(0f, 1f)

        val c = (1f - abs(2f * normL - 1f)) * normS
        val x = c * (1f - abs((normH / 60f) % 2f - 1f))
        val m = normL - c / 2f

        val (r1, g1, b1) =
            when {
                normH < 60f -> Triple(c, x, 0f)
                normH < 120f -> Triple(x, c, 0f)
                normH < 180f -> Triple(0f, c, x)
                normH < 240f -> Triple(0f, x, c)
                normH < 300f -> Triple(x, 0f, c)
                else -> Triple(c, 0f, x)
            }

        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)

        return Color(r, g, b)
    }
}
