@file:OptIn(kotlin.contracts.ExperimentalContracts::class, ExperimentalUnsignedTypes::class)

package app.excoda.ui.reader.alphatab

import alphaTab.model.Score
import alphaTab.model.Staff

data class StaffVisibility(val standardNotation: Boolean, val tablature: Boolean)

object AlphaTabStaffVisibility {
    fun snapshot(score: Score): List<StaffVisibility> = stavesOf(score).map(::current)

    fun apply(score: Score, profile: AlphaTabStaveProfile, original: List<StaffVisibility>) {
        val staves = stavesOf(score)
        for (index in staves.indices) {
            val staff = staves[index]
            val target = targetFor(profile, original.getOrNull(index) ?: inferredFrom(staff))
            staff.showStandardNotation = target.standardNotation
            staff.showTablature = target.tablature && !staff.isPercussion
        }
    }

    fun targetFor(profile: AlphaTabStaveProfile, original: StaffVisibility): StaffVisibility = when (profile) {
        AlphaTabStaveProfile.DEFAULT -> original
        AlphaTabStaveProfile.SCORE_TAB -> StaffVisibility(standardNotation = true, tablature = true)
        AlphaTabStaveProfile.SCORE -> StaffVisibility(standardNotation = true, tablature = false)
        AlphaTabStaveProfile.TAB -> StaffVisibility(standardNotation = false, tablature = true)
    }

    private fun stavesOf(score: Score): List<Staff> {
        val tracks = score.tracks
        val staves = ArrayList<Staff>()
        for (trackIndex in 0 until tracks.length.toInt()) {
            val trackStaves = tracks[trackIndex].staves
            for (staffIndex in 0 until trackStaves.length.toInt()) {
                staves += trackStaves[staffIndex]
            }
        }
        return staves
    }

    private fun current(staff: Staff): StaffVisibility =
        StaffVisibility(standardNotation = staff.showStandardNotation, tablature = staff.showTablature)

    private fun inferredFrom(staff: Staff): StaffVisibility = StaffVisibility(
        standardNotation = true,
        tablature = staff.tuning.length > 0.0 && !staff.isPercussion,
    )
}
