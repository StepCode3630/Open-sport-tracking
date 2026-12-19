package org.ssmap

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileNavigationTest {
    @Test
    fun restoresOrderWithoutPinningPlusOrUnavailableSections() {
        val workouts = ProfileSection.WORKOUTS
        val routes = ProfileSection.ROUTES
        assertEquals(listOf(ProfileSection.STATISTICS, workouts, routes), ProfileSection.pinned(null))
        assertEquals(listOf(workouts, routes), ProfileSection.pinned("WORKOUTS,ROUTES"))
        assertEquals(listOf(routes, ProfileSection.STATISTICS), ProfileSection.pinned("ROUTES,STATISTICS"))
        assertEquals(listOf(ProfileSection.FAVORITES, workouts, routes), ProfileSection.pinned("FAVORITES,WORKOUTS,ROUTES"))
        assertEquals(listOf(ProfileSection.GOALS, workouts, ProfileSection.RECORDS),
            ProfileSection.pinned("GOALS,WORKOUTS,RECORDS,ROUTES"))
        assertEquals(listOf(ProfileSection.FAVORITES, ProfileSection.RECORDS, ProfileSection.GOALS),
            ProfileSection.available - ProfileSection.pinned(null).toSet())
        assertEquals(listOf(routes, workouts), ProfileSection.pinned("ROUTES,UNKNOWN,MORE,ROUTES,WORKOUTS"))
        assertEquals(listOf(routes), ProfileSection.pinned("ROUTES"))
        assertEquals(emptyList<ProfileSection>(), ProfileSection.pinned(""))
    }
}
