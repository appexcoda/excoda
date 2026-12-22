@file:OptIn(kotlin.contracts.ExperimentalContracts::class, ExperimentalUnsignedTypes::class)

package app.excoda.ui.reader.alphatab

import alphaTab.rendering.utils.BarBounds
import alphaTab.rendering.utils.BeatBounds
import alphaTab.rendering.utils.BoundsLookup
import alphaTab.rendering.utils.MasterBarBounds
import alphaTab.rendering.utils.StaffSystemBounds
import kotlin.math.abs

internal data class CapturedPoint(
    val staffIndex: Int,
    val staffId: String,
    val masterBarIndex: Int,
    val beatId: Int,
    val xOffsetFromBeat: Float,
    val yMusical: Float,
)

internal class AlphaTabInkCapture(private val lookup: BoundsLookup?, private val displayScale: Float) {

    private class StaffChoice(val index: Int, val id: String, val top: Float)

    private class Ranked(val point: CapturedPoint, val distance: Float)

    private class Resolved(val beatX: Float, val barLeft: Float, val barRight: Float, val staffTop: Float)

    fun capturePoint(musicX: Float, musicY: Float): CapturedPoint? {
        val systems = lookup?.staffSystems ?: return null
        val ranked = systems.mapNotNull { candidateInSystem(it, musicX, musicY) }
        return ranked.minByOrNull { it.distance }?.point
    }

    fun normalizePoint(musicX: Float, musicY: Float, staffIndex: Int, staffId: String): CapturedPoint? {
        val lookup = lookup ?: return null
        val containing = lookup.staffSystems.firstOrNull { systemContains(it, musicX, musicY) }
        val system = containing ?: nearestSystemByY(lookup.staffSystems, musicX, musicY)
        val normalized = system?.let { normalizeInSystem(it, musicX, musicY, staffIndex, staffId) }
        return normalized
    }

    fun reprojectToScore(
        pointBars: List<Int>,
        pointBeats: List<Int>,
        points: List<Float>,
        staffIndex: Int,
        staffId: String,
        out: FloatArray,
        outTops: FloatArray? = null,
    ): Boolean {
        val lookup = lookup
        val numPoints = pointBeats.size
        val countsMatch = numPoints > 0 && numPoints == pointBars.size
        val usable = lookup != null && displayScale > 0f && countsMatch
        val projected = if (usable) {
            reprojectPoints(lookup, pointBars, pointBeats, points, staffIndex, staffId, displayScale, out, outTops)
        } else {
            false
        }
        return projected
    }

    private fun reprojectPoints(
        lookup: BoundsLookup,
        pointBars: List<Int>,
        pointBeats: List<Int>,
        points: List<Float>,
        staffIndex: Int,
        staffId: String,
        s: Float,
        out: FloatArray,
        outTops: FloatArray?,
    ): Boolean {
        var cachedBeat = -1
        var cachedBeatX = 0f
        var cachedBarLeft = 0f
        var cachedBarRight = 0f
        var cachedTop = 0f
        for (i in pointBeats.indices) {
            val beatId = pointBeats[i]
            val barIdx = pointBars[i]
            if (beatId != cachedBeat) {
                val resolved = resolveBeat(lookup, beatId, barIdx, staffIndex, staffId) ?: return false
                cachedBeat = beatId
                cachedBeatX = resolved.beatX
                cachedBarLeft = resolved.barLeft
                cachedBarRight = resolved.barRight
                cachedTop = resolved.staffTop
            }
            val pi = i * 2
            out[pi] = reprojectedX(cachedBeatX, points[pi], s, cachedBarLeft, cachedBarRight)
            out[pi + 1] = reprojectedY(cachedTop, points[pi + 1], s)
            outTops?.set(i, cachedTop)
        }
        return true
    }

    private fun resolveBeat(
        lookup: BoundsLookup,
        beatId: Int,
        barIdx: Int,
        staffIndex: Int,
        staffId: String,
    ): Resolved? {
        val byStaff = lookup.findBeatBoundsById(beatId.toDouble(), staffId)
        val resolved = byStaff?.let { bb ->
            val mb = bb.barBounds.masterBarBounds
            val beatX = bb.realBounds.x.toFloat()
            val left = mb.realBounds.x.toFloat()
            val right = left + mb.realBounds.w.toFloat()
            val top = staveTopFor(mb, staffIndex, staffId) ?: bb.barBounds.realBounds.y.toFloat()
            Resolved(beatX, left, right, top)
        }
        val byBar = resolved ?: lookup.findMasterBarByIndex(barIdx.toDouble())?.let { mb ->
            val top = staveTopFor(mb, staffIndex, staffId) ?: return null
            val left = mb.realBounds.x.toFloat()
            Resolved(left, left, left + mb.realBounds.w.toFloat(), top)
        }
        return byBar
    }

    private fun candidateInSystem(sys: StaffSystemBounds, musicX: Float, musicY: Float): Ranked? {
        val mb = findMasterBarInSystem(sys, musicX)
        val staff = mb?.takeIf { it.realBounds.w.toFloat() > 0f }?.let { nearestStaff(it, musicY) }
        val beatData = staff?.let { chosen ->
            val yMusical = if (displayScale > 0f) (musicY - chosen.top) / displayScale else 0f
            val anchored = findBeatInMasterBar(mb, musicX, chosen.index, chosen.id, displayScale)
            anchored?.let { (beatId, xOffset, _) ->
                CapturedPoint(
                    chosen.index,
                    chosen.id,
                    mb.index.toInt(),
                    beatId,
                    xOffset,
                    yMusical,
                )
            }
        }
        val sysTop = sys.visualBounds.y.toFloat()
        val sysH = sys.visualBounds.h.toFloat()
        val contains = musicY in sysTop..(sysTop + sysH)
        val dist = if (contains) 0f else abs(musicY - (sysTop + sysH / 2f))
        val ranked = beatData?.let { Ranked(it, dist) }
        return ranked
    }

    private fun nearestStaff(mb: MasterBarBounds, musicY: Float): StaffChoice? {
        var choice: StaffChoice? = null
        var bestDist = Float.MAX_VALUE
        for (bar in mb.bars) {
            val vTop = bar.visualBounds.y.toFloat()
            val vBottom = vTop + bar.visualBounds.h.toFloat()
            val dst = if (musicY in vTop..vBottom) 0f else abs(musicY - (vTop + vBottom) / 2f)
            if (dst < bestDist) {
                val idx = staffIndexOf(bar) ?: continue
                bestDist = dst
                choice = StaffChoice(idx, bar.staffId, bar.realBounds.y.toFloat())
            }
        }
        return choice
    }

    private fun normalizeInSystem(
        sys: StaffSystemBounds,
        musicX: Float,
        musicY: Float,
        staffIndex: Int,
        staffId: String,
    ): CapturedPoint? {
        val mb = findMasterBarInSystem(sys, musicX)
        val beatData = mb?.let { findBeatInMasterBar(it, musicX, staffIndex, staffId, displayScale) }
        val top = mb?.let { staveTopFor(it, staffIndex, staffId) }
        val complete = mb != null && beatData != null && top != null
        val captured = if (complete) {
            val yMusical = if (displayScale > 0f) (musicY - top) / displayScale else 0f
            CapturedPoint(staffIndex, staffId, mb.index.toInt(), beatData.first, beatData.second, yMusical)
        } else {
            null
        }
        return captured
    }

    private fun systemContains(sys: StaffSystemBounds, musicX: Float, musicY: Float): Boolean {
        val left = sys.realBounds.x.toFloat()
        val top = sys.visualBounds.y.toFloat()
        return musicX in left..(left + sys.realBounds.w.toFloat()) &&
            musicY in top..(top + sys.visualBounds.h.toFloat())
    }

    private fun nearestSystemByY(
        systems: alphaTab.collections.List<StaffSystemBounds>,
        musicX: Float,
        musicY: Float,
    ): StaffSystemBounds? {
        var best: StaffSystemBounds? = null
        var bestDist = Float.MAX_VALUE
        for (sys in systems) {
            val sysLeft = sys.realBounds.x.toFloat()
            val sysRight = sysLeft + sys.realBounds.w.toFloat()
            if (musicX in sysLeft..sysRight) {
                val mid = sys.visualBounds.y.toFloat() + sys.visualBounds.h.toFloat() / 2f
                val dist = abs(musicY - mid)
                if (dist < bestDist) {
                    bestDist = dist
                    best = sys
                }
            }
        }
        return best
    }

    private fun findBeatInMasterBar(
        mb: MasterBarBounds,
        scoreX: Float,
        staffIndex: Int,
        staffId: String,
        displayScale: Float,
    ): Triple<Int, Float, Float>? {
        var matchedBar: BarBounds? = null
        for (bar in mb.bars) {
            if (bar.staffId == staffId && staffIndexOf(bar) == staffIndex) {
                matchedBar = bar
                break
            }
        }
        val chosen = matchedBar ?: if (mb.bars.length > 0.0) mb.bars[0] else null
        val triple = chosen?.let { bar ->
            val beatBounds = bar.findBeatAtPos(scoreX.toDouble())
            beatBounds?.let {
                val xOffset = if (displayScale > 0f) (scoreX - it.realBounds.x.toFloat()) / displayScale else 0f
                Triple(it.beat.id.toInt(), xOffset, it.realBounds.x.toFloat())
            }
        }
        return triple
    }

    private fun findMasterBarInSystem(sys: StaffSystemBounds, scoreX: Float): MasterBarBounds? {
        for (mb in sys.bars) {
            val left = mb.realBounds.x.toFloat()
            val w = mb.realBounds.w.toFloat()
            if (scoreX in left..(left + w)) return mb
        }
        return null
    }

    private fun staveTopFor(mb: MasterBarBounds, staffIndex: Int, staffId: String): Float? {
        for (bar in mb.bars) {
            if (bar.staffId == staffId && staffIndexOf(bar) == staffIndex) {
                return bar.realBounds.y.toFloat()
            }
        }
        return null
    }

    fun findBeatBoundsById(beatId: Int, staffId: String): BeatBounds? =
        lookup?.findBeatBoundsById(beatId.toDouble(), staffId)

    private fun staffIndexOf(bar: BarBounds): Int? = try {
        bar.bar.staff.index.toInt()
    } catch (_: UninitializedPropertyAccessException) {
        null
    }
}
