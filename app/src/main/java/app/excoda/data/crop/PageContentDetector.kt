package app.excoda.data.crop

import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class RasterSize(val widthPx: Int, val heightPx: Int)

sealed interface CropThreshold {
    data class Fixed(val level: Int) : CropThreshold

    data class BackgroundRelative(val margin: Int) : CropThreshold

    data class Local(val windowFraction: Float, val bias: Float) : CropThreshold
}

data class CropDetectionConfig(
    val threshold: CropThreshold = CropThreshold.Local(windowFraction = 0.08f, bias = 0.12f),
    val despeckleRun: Int = 3,
    val minComponentArea: Int = 20,
    val borderStripThickness: Float = 0.03f,
    val borderStripLength: Float = 0.4f,
    val denseStripThickness: Float = 0.15f,
    val stripDensity: Float = 0.8f,
    val blockGray: Int = 64,
    val blockAreaFraction: Float = 0.04f,
    val frameBoxShare: Float = 0.85f,
    val frameInsetFraction: Float = 0.2f,
    val maxFrameInteriorShare: Float = 0.01f,
    val paddingFraction: Float = PageContentDetector.DEFAULT_PADDING_FRACTION,
    val minBoxWidth: Float = 0.2f,
    val minBoxHeight: Float = 0.1f,
    val minInkShare: Float = 0.003f,
    val maxInkShare: Float = 0.5f,
    val minContrast: Float = 0.3f,
    val fullContrast: Float = 1f,
    val minKeptShare: Float = 0.15f,
    val fullKeptShare: Float = 0.3f,
    val minConfidence: Float = 0.6f,
)

enum class CropDetectionReason {
    FOUND,
    NOTHING_TO_CROP,
    NO_CONTENT,
    DARK_PAGE,
    TOO_LITTLE_CONTENT,
    LOW_CONTRAST,
    EXTREME_ASPECT,
    RENDER_FAILED,
    LOW_CONFIDENCE,
}

data class PageContentDetection(
    val rect: PdfCropRect?,
    val confidence: Float,
    val reason: CropDetectionReason,
    val diagnostics: String? = null,
) {
    val usable: Boolean
        get() = reason == CropDetectionReason.FOUND || reason == CropDetectionReason.NOTHING_TO_CROP
}

object PageContentDetector {

    const val ANALYSIS_LONG_SIDE_PX = 1024

    const val ANALYSIS_MAX_SCALE_PX_PER_PT = 4f

    const val MIN_SHORT_SIDE_PX = 48

    const val NOTHING_TO_CROP_SHARE = 0.96f

    const val DEFAULT_PADDING_FRACTION = 0.012f

    private const val DARK_GRAY_LEVEL = 96

    private const val BACKGROUND_PERCENTILE = 0.9

    private const val GRAY_LEVELS = 256

    private const val PERCENT_SCALE = 100f

    private const val GRAY_MAX = 255

    private const val LUMINANCE_RED = 299

    private const val LUMINANCE_GREEN = 587

    private const val LUMINANCE_BLUE = 114

    private const val LUMINANCE_SCALE = 1000

    private const val COLOR_MASK = 0xFF

    private const val GREEN_SHIFT = 8

    private const val RED_SHIFT = 16

    fun rasterSize(widthPt: Int, heightPt: Int): RasterSize {
        val longSidePt = max(widthPt, heightPt)
        val scale = min(ANALYSIS_MAX_SCALE_PX_PER_PT, ANALYSIS_LONG_SIDE_PX.toFloat() / longSidePt)
        val widthPx = (widthPt * scale).roundToInt().coerceAtLeast(1)
        val heightPx = (heightPt * scale).roundToInt().coerceAtLeast(1)
        return RasterSize(widthPx, heightPx)
    }

    fun detect(
        width: Int,
        height: Int,
        argb: IntArray,
        config: CropDetectionConfig = CropDetectionConfig(),
    ): PageContentDetection {
        if (min(width, height) < MIN_SHORT_SIDE_PX) {
            return PageContentDetection(null, 0f, CropDetectionReason.EXTREME_ASPECT)
        }
        val plane = Plane(width, height, toGray(argb, width * height), config)
        val solid = plane.solidMask()
        val solidCount = solid.count { it == 1.toByte() }
        val labeled = plane.labeledComponents(solid)
        val partition = plane.partition(labeled.components, labeled.labels)
        val keptShare =
            partition.kept.sumOf { it.area }.toFloat() / max(solidCount - partition.edgeRemovedArea, 1)
        val contrast = plane.contrastFactor()
        val confidence = keptFactor(keptShare, config) * contrast
        val box = plane.unionBox(partition.kept)
        val outcome = plane.outcome(solidCount, contrast, confidence, box)
        val boxText = box?.let {
            val boxWidth = plane.boxWidthOf(it)
            val boxHeight = plane.boxHeightOf(it)
            "${fraction(boxWidth)}x${fraction(boxHeight)}"
        } ?: "none"
        val removedShare = partition.edgeRemovedArea.toFloat() / max(solidCount, 1)
        val diagnostics = listOf(
            "raster ${width}x$height",
            "dark ${percent(plane.darkShare)}",
            "ink ${percent(solidCount.toFloat() / (width * height))}",
            "eta ${fraction(plane.otsuEta)}",
            "contrast ${fraction(contrast)}",
            "kept ${partition.kept.size}, kept share ${percent(keptShare)}",
            "specks ${partition.speckCount}",
            "edge-removed ${partition.edgeRemovedCount} at ${percent(removedShare)}",
            "box $boxText",
            "reason ${outcome.reason} confidence ${fraction(outcome.confidence)}",
        ).joinToString(", ")
        return PageContentDetection(outcome.rect, outcome.confidence, outcome.reason, diagnostics)
    }

    private fun toGray(argb: IntArray, total: Int): ByteArray {
        val gray = ByteArray(total)
        for (index in 0 until total) {
            val pixel = argb[index]
            val red = (pixel shr RED_SHIFT) and COLOR_MASK
            val green = (pixel shr GREEN_SHIFT) and COLOR_MASK
            val blue = pixel and COLOR_MASK
            gray[index] = (
                (LUMINANCE_RED * red + LUMINANCE_GREEN * green + LUMINANCE_BLUE * blue) /
                    LUMINANCE_SCALE
                ).toByte()
        }
        return gray
    }

    private class Plane(
        val width: Int,
        val height: Int,
        val gray: ByteArray,
        private val config: CropDetectionConfig,
    ) {
        val total: Int get() = width * height

        val darkShare: Float by lazy {
            var dark = 0
            for (value in gray) {
                if ((value.toInt() and COLOR_MASK) <= DARK_GRAY_LEVEL) dark++
            }
            dark.toFloat() / total
        }

        fun solidMask(): ByteArray {
            val ink = thresholdInk()
            val solid = ByteArray(ink.size)
            markRuns(ink, solid, horizontal = true)
            markRuns(ink, solid, horizontal = false)
            return solid
        }

        fun unionBox(components: List<Component>): Component? =
            components.fold(null as Component?) { acc, component -> union(acc, component) }

        fun outcome(solidCount: Int, contrast: Float, confidence: Float, box: Component?): PageContentDetection {
            val solidShare = solidCount.toFloat() / total
            val boxWidth = box?.let { boxWidthOf(it) } ?: 0f
            val boxHeight = box?.let { boxHeightOf(it) } ?: 0f
            return when {
                isDark(solidShare) -> darkPage()

                box == null -> noContent()

                tooSmall(boxWidth, boxHeight) -> PageContentDetection(null, 0f, CropDetectionReason.TOO_LITTLE_CONTENT)

                solidShare < config.minInkShare -> noContent()

                contrast <= 0f -> PageContentDetection(null, 0f, CropDetectionReason.LOW_CONTRAST)

                confidence < config.minConfidence -> PageContentDetection(
                    null,
                    confidence,
                    CropDetectionReason.LOW_CONFIDENCE,
                )

                coversPage(boxWidth, boxHeight) -> {
                    PageContentDetection(null, confidence, CropDetectionReason.NOTHING_TO_CROP)
                }

                else -> PageContentDetection(paddedRect(box), confidence, CropDetectionReason.FOUND)
            }
        }

        private fun isDark(solidShare: Float): Boolean =
            darkShare > config.maxInkShare || solidShare > config.maxInkShare

        private fun tooSmall(boxWidth: Float, boxHeight: Float): Boolean =
            boxWidth < config.minBoxWidth || boxHeight < config.minBoxHeight

        private fun coversPage(boxWidth: Float, boxHeight: Float): Boolean =
            boxWidth >= NOTHING_TO_CROP_SHARE && boxHeight >= NOTHING_TO_CROP_SHARE

        private fun darkPage(): PageContentDetection = PageContentDetection(null, 0f, CropDetectionReason.DARK_PAGE)

        private fun noContent(): PageContentDetection = PageContentDetection(null, 0f, CropDetectionReason.NO_CONTENT)

        private fun thresholdInk(): ByteArray = when (val threshold = config.threshold) {
            is CropThreshold.Fixed -> fixedInk(threshold.level)
            is CropThreshold.BackgroundRelative -> backgroundInk(threshold.margin)
            is CropThreshold.Local -> localInk(threshold)
        }

        private fun fixedInk(level: Int): ByteArray =
            ByteArray(gray.size) { index -> if ((gray[index].toInt() and COLOR_MASK) < level) 1 else 0 }

        private fun backgroundInk(margin: Int): ByteArray {
            val levels = histogram()
            return fixedInk(backgroundLevel(levels) - margin)
        }

        private fun histogram(): IntArray {
            val histogram = IntArray(GRAY_LEVELS)
            gray.forEach { histogram[it.toInt() and COLOR_MASK]++ }
            return histogram
        }

        private fun backgroundLevel(histogram: IntArray): Int {
            var seen = 0
            for (level in 0 until GRAY_LEVELS) {
                seen += histogram[level]
                if (seen >= BACKGROUND_PERCENTILE * total) return level
            }
            return GRAY_MAX
        }

        private fun localInk(threshold: CropThreshold.Local): ByteArray {
            val window = (threshold.windowFraction * min(width, height)).roundToInt().coerceAtLeast(3)
            val side = if (window % 2 == 0) window + 1 else window
            val radius = side / 2
            val integral = integralImage()
            val ink = ByteArray(gray.size)
            for (y in 0 until height) {
                val top = max(0, y - radius)
                val bottom = min(height - 1, y + radius)
                for (x in 0 until width) {
                    val left = max(0, x - radius)
                    val right = min(width - 1, x + radius)
                    val area = (bottom - top + 1) * (right - left + 1)
                    val sum = rectSum(integral, left, top, right, bottom)
                    val level = gray[y * width + x].toInt() and COLOR_MASK
                    if (level < sum.toDouble() / area * (1 - threshold.bias) || level <= DARK_GRAY_LEVEL) {
                        ink[y * width + x] = 1
                    }
                }
            }
            return ink
        }

        private fun integralImage(): LongArray {
            val integral = LongArray((width + 1) * (height + 1))
            for (y in 0 until height) {
                var rowSum = 0L
                for (x in 0 until width) {
                    rowSum += gray[y * width + x].toInt() and COLOR_MASK
                    integral[(y + 1) * (width + 1) + x + 1] = integral[y * (width + 1) + x + 1] + rowSum
                }
            }
            return integral
        }

        private fun rectSum(integral: LongArray, left: Int, top: Int, right: Int, bottom: Int): Long {
            val stride = width + 1
            val bottomRight = integral[(bottom + 1) * stride + right + 1]
            val topLeft = integral[top * stride + left]
            val topRight = integral[top * stride + right + 1]
            val bottomLeft = integral[(bottom + 1) * stride + left]
            return bottomRight + topLeft - topRight - bottomLeft
        }

        private fun markRuns(ink: ByteArray, solid: ByteArray, horizontal: Boolean) {
            val outer = if (horizontal) height else width
            val inner = if (horizontal) width else height
            for (line in 0 until outer) {
                markLineRuns(ink, solid, horizontal, line, inner)
            }
        }

        private fun markLineRuns(ink: ByteArray, solid: ByteArray, horizontal: Boolean, line: Int, inner: Int) {
            var start = -1
            for (step in 0..inner) {
                val index = if (horizontal) line * width + step else step * width + line
                val isInk = step < inner && ink[index] == 1.toByte()
                if (isInk && start < 0) {
                    start = step
                } else if (!isInk && start >= 0) {
                    if (step - start >= config.despeckleRun) fillRun(solid, horizontal, line, start, step)
                    start = -1
                }
            }
        }

        private fun fillRun(solid: ByteArray, horizontal: Boolean, line: Int, start: Int, end: Int) {
            for (step in start until end) {
                val index = if (horizontal) line * width + step else step * width + line
                solid[index] = 1
            }
        }

        fun labeledComponents(solid: ByteArray): LabeledComponents {
            val labels = IntArray(total)
            val stack = IntArray(total)
            val components = ArrayList<Component>()
            for (start in 0 until total) {
                if (solid[start] == 1.toByte() && labels[start] == 0) {
                    components += floodFill(solid, labels, stack, start, components.size + 1)
                }
            }
            return LabeledComponents(components, labels)
        }

        private fun floodFill(solid: ByteArray, labels: IntArray, stack: IntArray, start: Int, label: Int): Component {
            var top = 0
            stack[top++] = start
            labels[start] = label
            var minX = start % width
            var maxX = minX
            var minY = start / width
            var maxY = minY
            var area = 0
            while (top > 0) {
                val index = stack[--top]
                val x = index % width
                val y = index / width
                area++
                minX = min(minX, x)
                maxX = max(maxX, x)
                minY = min(minY, y)
                maxY = max(maxY, y)
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val nx = x + dx
                        val ny = y + dy
                        val rowInside = nx >= 0 && nx < width
                        val columnInside = ny >= 0 && ny < height
                        if (!rowInside || !columnInside) continue
                        val next = ny * width + nx
                        if (solid[next] == 1.toByte() && labels[next] == 0) {
                            labels[next] = label
                            stack[top++] = next
                        }
                    }
                }
            }
            return Component(minX, minY, maxX, maxY, area)
        }

        fun partition(components: List<Component>, labels: IntArray): ComponentPartition {
            val kept = ArrayList<Component>(components.size)
            var edgeRemovedArea = 0
            var specks = 0
            var edgeRemoved = 0
            components.forEachIndexed { index, component ->
                when {
                    component.area < config.minComponentArea -> specks++

                    isEdgeStrip(component) ||
                        isEdgeBlock(component) ||
                        isEdgeFrame(component, index + 1, labels) -> {
                        edgeRemoved++
                        edgeRemovedArea += component.area
                    }

                    else -> kept += component
                }
            }
            return ComponentPartition(kept, edgeRemovedArea, specks, edgeRemoved)
        }

        private fun isEdgeStrip(component: Component): Boolean {
            val boxWidth = component.maxX - component.minX + 1
            val boxHeight = component.maxY - component.minY + 1
            val edges = listOf(
                Edge(component.minX == 0, boxWidth, boxHeight, width, height),
                Edge(component.maxX == width - 1, boxWidth, boxHeight, width, height),
                Edge(component.minY == 0, boxHeight, boxWidth, height, width),
                Edge(component.maxY == height - 1, boxHeight, boxWidth, height, width),
            )
            return edges.any { edge ->
                edge.touches &&
                    edge.alongPx >= config.borderStripLength * edge.alongSide &&
                    isStripAcross(edge, boxWidth, boxHeight, component.area)
            }
        }

        private fun isStripAcross(edge: Edge, boxWidth: Int, boxHeight: Int, area: Int): Boolean {
            if (edge.acrossPx <= config.borderStripThickness * edge.acrossSide) return true
            val density = area.toFloat() / (boxWidth * boxHeight)
            return density >= config.stripDensity && edge.acrossPx <= config.denseStripThickness * edge.acrossSide
        }

        private fun isEdgeFrame(component: Component, label: Int, labels: IntArray): Boolean {
            val spans = boxWidthOf(component) >= config.frameBoxShare && boxHeightOf(component) >= config.frameBoxShare
            if (!spans || !touchesBorder(component)) return false
            val boxWidth = component.maxX - component.minX + 1
            val boxHeight = component.maxY - component.minY + 1
            val insetX = (boxWidth * config.frameInsetFraction).toInt()
            val insetY = (boxHeight * config.frameInsetFraction).toInt()
            var own = 0
            var counted = 0
            for (y in component.minY + insetY..component.maxY - insetY) {
                for (x in component.minX + insetX..component.maxX - insetX) {
                    counted++
                    if (labels[y * width + x] == label) own++
                }
            }
            return counted > 0 && own.toFloat() / counted <= config.maxFrameInteriorShare
        }

        private fun isEdgeBlock(component: Component): Boolean {
            val bigEnough = boxAreaOf(component) >= config.blockAreaFraction * total
            return touchesBorder(component) && bigEnough && meanGray(component) <= config.blockGray
        }

        private fun touchesBorder(component: Component): Boolean {
            val vertical = touchesVerticalEdge(component)
            val horizontal = touchesHorizontalEdge(component)
            return vertical || horizontal
        }

        private fun touchesVerticalEdge(component: Component): Boolean =
            component.minX == 0 || component.maxX == width - 1

        private fun touchesHorizontalEdge(component: Component): Boolean =
            component.minY == 0 || component.maxY == height - 1

        private fun boxAreaOf(component: Component): Int =
            (component.maxX - component.minX + 1) * (component.maxY - component.minY + 1)

        private fun meanGray(component: Component): Float {
            var sum = 0L
            var count = 0
            for (y in component.minY..component.maxY) {
                for (x in component.minX..component.maxX) {
                    sum += gray[y * width + x].toInt() and COLOR_MASK
                    count++
                }
            }
            return (sum.toDouble() / count).toFloat()
        }

        fun union(acc: Component?, component: Component): Component {
            if (acc == null) return component
            return Component(
                min(acc.minX, component.minX),
                min(acc.minY, component.minY),
                max(acc.maxX, component.maxX),
                max(acc.maxY, component.maxY),
                acc.area + component.area,
            )
        }

        fun boxWidthOf(box: Component): Float = (box.maxX - box.minX + 1).toFloat() / width

        fun boxHeightOf(box: Component): Float = (box.maxY - box.minY + 1).toFloat() / height

        fun paddedRect(box: Component): PdfCropRect {
            val padding = config.paddingFraction * max(width, height)
            return PdfCropRect(
                ((box.minX - padding) / width).coerceIn(0f, 1f),
                ((box.minY - padding) / height).coerceIn(0f, 1f),
                ((box.maxX + 1 + padding) / width).coerceIn(0f, 1f),
                ((box.maxY + 1 + padding) / height).coerceIn(0f, 1f),
            )
        }

        fun contrastFactor(): Float =
            ((otsuEta - config.minContrast) / (config.fullContrast - config.minContrast)).coerceIn(0f, 1f)

        val otsuEta: Float by lazy {
            val levels = histogram()
            var weightedSum = 0L
            for (level in 0 until GRAY_LEVELS) {
                weightedSum += levels[level].toLong() * level
            }
            val mean = weightedSum.toDouble() / total
            var totalVariance = 0.0
            for (level in 0 until GRAY_LEVELS) {
                val share = levels[level].toDouble() / total
                totalVariance += share * (level - mean) * (level - mean)
            }
            if (totalVariance <= 0.0) {
                0f
            } else {
                val between = bestBetweenClassVariance(levels, weightedSum)
                (between / totalVariance).toFloat().coerceIn(0f, 1f)
            }
        }

        private fun bestBetweenClassVariance(histogram: IntArray, weightedSum: Long): Double {
            var best = 0.0
            var belowCount = 0L
            var belowSum = 0L
            for (level in 0 until GRAY_LEVELS - 1) {
                belowCount += histogram[level]
                belowSum += histogram[level].toLong() * level
                best = max(best, betweenClassVariance(weightedSum, belowCount, belowSum))
            }
            return best
        }

        private fun betweenClassVariance(weightedSum: Long, belowCount: Long, belowSum: Long): Double {
            val aboveCount = total - belowCount
            val splittable = belowCount > 0 && aboveCount > 0
            if (!splittable) return 0.0
            val belowMean = belowSum.toDouble() / belowCount
            val aboveMean = (weightedSum - belowSum).toDouble() / aboveCount
            val shareBelow = belowCount.toDouble() / total
            val separation = belowMean - aboveMean
            return shareBelow * (1 - shareBelow) * separation * separation
        }
    }

    private class Component(val minX: Int, val minY: Int, val maxX: Int, val maxY: Int, val area: Int)

    private class LabeledComponents(val components: List<Component>, val labels: IntArray)

    private class ComponentPartition(
        val kept: List<Component>,
        val edgeRemovedArea: Int,
        val speckCount: Int,
        val edgeRemovedCount: Int,
    )

    private fun keptFactor(keptShare: Float, config: CropDetectionConfig): Float =
        ((keptShare - config.minKeptShare) / (config.fullKeptShare - config.minKeptShare)).coerceIn(0f, 1f)

    private fun percent(value: Float): String = "${oneDecimal(value * PERCENT_SCALE)}%"

    private fun fraction(value: Float): String = oneDecimal(value)

    private fun oneDecimal(value: Float): String = String.format(Locale.ROOT, "%.1f", value)

    private data class Edge(
        val touches: Boolean,
        val acrossPx: Int,
        val alongPx: Int,
        val acrossSide: Int,
        val alongSide: Int,
    )
}
