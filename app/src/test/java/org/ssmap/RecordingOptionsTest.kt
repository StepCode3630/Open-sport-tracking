package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingOptionsTest {
    @Test
    fun lastSportRestoresKnownNamesAndDefaultsToCycling() {
        Sport.entries.forEach { assertEquals(it, lastRecordingSport(it.name)) }
        assertEquals(Sport.CYCLING, lastRecordingSport(null))
        assertEquals(Sport.CYCLING, lastRecordingSport("UNKNOWN"))
    }

    @Test
    fun mapFollowsAppUnlessOverriddenAndOutdoorTemporarilyRaisesContrast() {
        val defaults = MapAppearance()
        assertEquals(true, defaults.isDark(true))
        assertEquals(false, defaults.isDark(false))
        assertEquals(false, defaults.copy(theme = Appearance.LIGHT).isDark(true))
        assertEquals(true, defaults.copy(theme = Appearance.DARK).isDark(false))
        val outside = defaults.copy(outdoor = true)
        assertEquals(true, outside.enhanced)
        assertEquals(false, outside.copy(outdoor = false).enhanced)
        assertEquals(true, outside.copy(outdoor = false, highContrast = true).enhanced)
    }

    @Test
    fun sportPausePreferenceOverridesLegacySettingForThatSportOnly() {
        val stored = mutableMapOf("auto-pause" to true, autoPauseKey(Sport.WALKING) to false)
        fun read(key: String, fallback: Boolean) = stored[key] ?: fallback
        assertEquals(true, autoPauseEnabled(Sport.CYCLING, ::read))
        assertEquals(false, autoPauseEnabled(Sport.WALKING, ::read))
        stored.clear()
        assertEquals(false, autoPauseEnabled(Sport.RUNNING, ::read))
        stored[autoPauseKey(Sport.RUNNING)] = true
        assertEquals(true, autoPauseEnabled(Sport.RUNNING, ::read))
        assertEquals(false, autoPauseEnabled(Sport.CYCLING, ::read))
    }

    @Test
    fun restoresThreeDistinctMetricsWithSportDefaults() {
        assertEquals(listOf(RecordingMetric.DISTANCE, RecordingMetric.TIME, RecordingMetric.CURRENT),
            RecordingMetric.restore(Sport.WALKING, null))
        assertEquals(listOf(RecordingMetric.ALTITUDE, RecordingMetric.TIME, RecordingMetric.CURRENT),
            RecordingMetric.restore(Sport.RUNNING, "ALTITUDE,unknown,ALTITUDE,TIME"))
    }

    @Test
    fun selectingAnExistingMetricSwapsItsSlot() {
        val defaults = RecordingMetric.restore(Sport.CYCLING, null)
        val reordered = defaults.selectMetric(0, RecordingMetric.TIME)
        assertEquals(listOf(RecordingMetric.TIME, RecordingMetric.DISTANCE, RecordingMetric.CURRENT), reordered)
        assertEquals(listOf(RecordingMetric.TIME, RecordingMetric.GAIN, RecordingMetric.CURRENT),
            reordered.selectMetric(1, RecordingMetric.GAIN))
    }

    @Test
    fun previewAndRecordingShareTheSameOrderedMetrics() {
        val selected = listOf(RecordingMetric.GAIN, RecordingMetric.CURRENT, RecordingMetric.TIME)
        assertEquals(emptyList<RecordingMetric>(), selected.visibleMetrics(RecordingPanelSize.COMPACT))
        assertEquals(selected, selected.visibleMetrics(RecordingPanelSize.STANDARD))
        assertEquals(selected + listOf(RecordingMetric.DISTANCE, RecordingMetric.AVERAGE,
            RecordingMetric.ALTITUDE, RecordingMetric.CLOCK), selected.visibleMetrics(RecordingPanelSize.EXPANDED))
        assertEquals(selected - RecordingMetric.CURRENT, selected.visibleMetrics(RecordingPanelSize.STANDARD, paused = true))
    }

    @Test
    fun handleSettlesAtNearestHeightOrFlingsToAnEnd() {
        assertEquals(RecordingPanelSize.COMPACT, panelDestination(49f, 100f, 280f, 0f))
        assertEquals(RecordingPanelSize.STANDARD, panelDestination(189f, 100f, 280f, 0f))
        assertEquals(RecordingPanelSize.EXPANDED, panelDestination(191f, 100f, 280f, 0f))
        assertEquals(RecordingPanelSize.COMPACT, panelDestination(270f, 100f, 280f, 1000f))
        assertEquals(RecordingPanelSize.EXPANDED, panelDestination(10f, 100f, 280f, -1000f))
        assertEquals(RecordingPanelSize.STANDARD, panelDestination(10f, 100f, null, -1000f))
    }

    @Test
    fun panelStepsBetweenAdjacentSizesAndStopsAtEitherEnd() {
        val compact = RecordingPanelSize.COMPACT
        val standard = RecordingPanelSize.STANDARD
        val expanded = RecordingPanelSize.EXPANDED
        assertEquals(compact, compact.step(false))
        assertEquals(standard, compact.step(true))
        assertEquals(compact, standard.step(false))
        assertEquals(expanded, standard.step(true))
        assertEquals(standard, expanded.step(false))
        assertEquals(expanded, expanded.step(true))
    }

    @Test
    fun savedGpxKeepsSeparateSegmentsWhilePlannedRouteUsesOneLine() {
        val route = SavedItinerary(departure = "A", arrival = "B", profile = ItineraryProfile.GPX,
            distanceMeters = 500.0,
            geometry = """{"type":"MultiLineString","coordinates":[[[7,46],[7.01,46]],[[7.02,46],[7.03,46]]]}""")
        assertEquals(listOf(2, 2), route.routeSegments().map { it.size })
        val planned = route.copy(profile = ItineraryProfile.BIKE,
            geometry = """{"type":"LineString","coordinates":[[7,46],[7.03,46]]}""")
        assertEquals(listOf(2), planned.routeSegments().map { it.size })
    }
}
