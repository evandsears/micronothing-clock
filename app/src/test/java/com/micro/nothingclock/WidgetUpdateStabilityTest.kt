package com.micro.nothingclock

import com.micro.nothingclock.data.UpcomingCalendarEvent
import com.micro.nothingclock.data.WeatherInfo
import com.micro.nothingclock.data.WidgetConfig
import com.micro.nothingclock.widget.NothingClockWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetUpdateStabilityTest {

    @Test
    fun testCalculateCanvasDimensions_boundsMemoryAcrossFormFactors() {
        val cases = listOf(
            Triple(340, 155, 3.0f), // Standard phone 4x2 (e.g. Pixel 11 Pro)
            Triple(280, 280, 2.5f), // Square widget (e.g. Titan 2 Elite)
            Triple(480, 160, 2.0f), // Wide tablet widget (e.g. Galaxy Tab S11)
            Triple(240, 480, 3.0f), // Tall portrait widget
            Triple(340, 70, 3.0f),  // Shallow 4x1 banner
            Triple(0, 0, 2.0f)      // Missing/invalid dp fallback
        )

        for ((wDp, hDp, density) in cases) {
            val (w, h) = NothingClockWidgetProvider.calculateCanvasDimensions(wDp, hDp, density)
            val pixels = w.toLong() * h.toLong()
            val argbBytes = pixels * 4L

            assertTrue("Width $w out of bounds for ${wDp}x${hDp}", w in NothingClockWidgetProvider.MIN_WIDGET_BITMAP_EDGE..NothingClockWidgetProvider.MAX_WIDGET_BITMAP_EDGE)
            assertTrue("Height $h out of bounds for ${wDp}x${hDp}", h in NothingClockWidgetProvider.MIN_WIDGET_BITMAP_EDGE..NothingClockWidgetProvider.MAX_WIDGET_BITMAP_EDGE)
            assertTrue("ARGB_8888 size $argbBytes bytes must stay safely below 1 MB Binder limit", argbBytes <= 1_000_000L)

            if (wDp > 0 && hDp > 0) {
                val expectedAspect = wDp.toFloat() / hDp.toFloat()
                val actualAspect = w.toFloat() / h.toFloat()
                assertEquals("Aspect ratio must be preserved for ${wDp}x${hDp}", expectedAspect, actualAspect, 0.05f)
            }
        }
    }

    @Test
    fun testSplitForegroundAndBackgroundDimensions_neverSquishAndStayUnderBinderLimit() {
        val cases = listOf(
            Triple(340, 155, 3.0f), // Standard phone 4x2 (Pixel 11 Pro)
            Triple(280, 280, 2.5f), // Square widget (Titan 2 Elite)
            Triple(220, 320, 2.5f), // Tall portrait options mismatch
            Triple(480, 150, 2.0f), // Wide tablet widget (Galaxy Tab S11)
            Triple(340, 70, 3.0f)   // Shallow 4x1 banner
        )

        for (showCalendar in listOf(true, false)) {
            for ((wDp, hDp, density) in cases) {
                val (canvasW, canvasH) = NothingClockWidgetProvider.calculateCanvasDimensions(wDp, hDp, density)

                // Card theme: background + foreground combined must stay safely under 1 MB Binder limit
                val (bgW, bgH) = NothingClockWidgetProvider.calculateBackgroundDimensions(canvasW, canvasH)
                val (fgW, fgH) = NothingClockWidgetProvider.calculateForegroundDimensions(
                    canvasWidth = canvasW,
                    canvasHeight = canvasH,
                    showCalendar = showCalendar,
                    hasBackground = true
                )
                val combinedBytes = (bgW.toLong() * bgH.toLong() + fgW.toLong() * fgH.toLong()) * 4L
                assertTrue(
                    "Combined card payload $combinedBytes bytes must stay safely below 1 MB for ${wDp}x${hDp}",
                    combinedBytes <= 1_000_000L
                )

                val fgAspect = fgW.toFloat() / fgH.toFloat()
                if (showCalendar) {
                    assertTrue("4-row foreground aspect $fgAspect should stay within [1.45, 3.85]", fgAspect in 1.45f..3.85f)
                } else {
                    assertTrue("2-row foreground aspect $fgAspect should stay within [2.75, 4.85]", fgAspect in 2.75f..4.85f)
                }

                // Floating Glyph mode: foreground alone uses full pixel budget under 1 MB
                val (floatW, floatH) = NothingClockWidgetProvider.calculateForegroundDimensions(
                    canvasWidth = canvasW,
                    canvasHeight = canvasH,
                    showCalendar = showCalendar,
                    hasBackground = false
                )
                val floatBytes = floatW.toLong() * floatH.toLong() * 4L
                assertTrue(
                    "Floating foreground payload $floatBytes bytes must stay safely below 1 MB",
                    floatBytes <= 1_000_000L
                )
            }
        }
    }

    @Test
    fun testShouldUseLeftAlignedScale_wideAndStandardUseFitStart_squareUsesFitCenter() {
        assertTrue(NothingClockWidgetProvider.shouldUseLeftAlignedScale(720, 200)) // Wide banner
        assertTrue(NothingClockWidgetProvider.shouldUseLeftAlignedScale(640, 288)) // Standard 4x2
        assertTrue(NothingClockWidgetProvider.shouldUseLeftAlignedScale(515, 334)) // Medium 1.54:1
        assertFalse(NothingClockWidgetProvider.shouldUseLeftAlignedScale(480, 480)) // Square 1:1
        assertFalse(NothingClockWidgetProvider.shouldUseLeftAlignedScale(360, 500)) // Tall portrait
    }

    @Test
    fun testShouldSkipDuplicatePush_coalescesIdenticalBurstWithinWindow() {
        val snapshot = NothingClockWidgetProvider.WidgetVisualSnapshot(
            width = 725,
            height = 330,
            minuteEpoch = 29_944_000L,
            timezoneId = "America/Chicago",
            config = WidgetConfig(),
            eventTitle = "WEEKLY DESIGN SYNC",
            minutesLeft = 6L,
            temp = 72,
            condition = "SUNNY",
            isAllDay = false,
            isTask = false,
            hasEvent = true,
            nightMode = 0
        )
        val lastEntry = NothingClockWidgetProvider.LastPushedEntry(
            snapshot = snapshot,
            pushedAtElapsedMs = 10_000L
        )

        // Identical non-forced push 150ms later (e.g. ACTION_USER_PRESENT + deferred alarm) -> skip
        assertTrue(
            NothingClockWidgetProvider.shouldSkipDuplicatePush(
                lastEntry = lastEntry,
                nextSnapshot = snapshot,
                nowElapsedMs = 10_150L,
                force = false
            )
        )

        // Forced push (e.g. explicit refresh, resize, wallpaper change) -> never skip
        assertFalse(
            NothingClockWidgetProvider.shouldSkipDuplicatePush(
                lastEntry = lastEntry,
                nextSnapshot = snapshot,
                nowElapsedMs = 10_150L,
                force = true
            )
        )

        // Same state after dedup window elapsed (e.g. unlocking 20s later to heal launcher) -> allow
        assertFalse(
            NothingClockWidgetProvider.shouldSkipDuplicatePush(
                lastEntry = lastEntry,
                nextSnapshot = snapshot,
                nowElapsedMs = 30_000L,
                force = false
            )
        )

        // Minute rolled over -> allow immediately
        assertFalse(
            NothingClockWidgetProvider.shouldSkipDuplicatePush(
                lastEntry = lastEntry,
                nextSnapshot = snapshot.copy(minuteEpoch = snapshot.minuteEpoch + 1L),
                nowElapsedMs = 10_050L,
                force = false
            )
        )

        // Timezone badge toggled -> allow immediately
        assertFalse(
            NothingClockWidgetProvider.shouldSkipDuplicatePush(
                lastEntry = lastEntry,
                nextSnapshot = snapshot.copy(config = snapshot.config.copy(showTimezone = false)),
                nowElapsedMs = 10_050L,
                force = false
            )
        )
    }

    @Test
    fun testHasVisualContentChanged_ignoresUnchangedBackgroundFetch() {
        val eventA = UpcomingCalendarEvent(
            title = "TEAM SYNC",
            minutesUntilStart = 12L,
            hasEvent = true,
            isAllDay = false,
            eventBeginMillis = 1000L,
            isTask = false,
            eventEndMillis = 4600L
        )
        // Different non-visual metadata (eventEndMillis), identical rendered fields
        val eventB = eventA.copy(eventEndMillis = 7200L)
        val weather = WeatherInfo(temperature = 72, condition = "SUNNY", isFahrenheit = true)

        assertFalse(
            NothingClockWidgetProvider.hasVisualContentChanged(
                previousEvent = eventA,
                nextEvent = eventB,
                previousWeather = weather,
                nextWeather = weather.copy(),
                previousMinuteEpoch = 100L,
                nextMinuteEpoch = 100L
            )
        )

        // Weather temperature changed -> changed
        assertTrue(
            NothingClockWidgetProvider.hasVisualContentChanged(
                previousEvent = eventA,
                nextEvent = eventB,
                previousWeather = weather,
                nextWeather = weather.copy(temperature = 73),
                previousMinuteEpoch = 100L,
                nextMinuteEpoch = 100L
            )
        )

        // Countdown changed -> changed
        assertTrue(
            NothingClockWidgetProvider.hasVisualContentChanged(
                previousEvent = eventA,
                nextEvent = eventA.copy(minutesUntilStart = 11L),
                previousWeather = weather,
                nextWeather = weather,
                previousMinuteEpoch = 100L,
                nextMinuteEpoch = 100L
            )
        )

        // Minute ticked during network call -> changed
        assertTrue(
            NothingClockWidgetProvider.hasVisualContentChanged(
                previousEvent = eventA,
                nextEvent = eventA,
                previousWeather = weather,
                nextWeather = weather,
                previousMinuteEpoch = 100L,
                nextMinuteEpoch = 101L
            )
        )
    }
}
