package com.micro.nothingclock.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.micro.nothingclock.MainActivity
import com.micro.nothingclock.R
import com.micro.nothingclock.data.CalendarRepository
import com.micro.nothingclock.data.ClockThemePreset
import com.micro.nothingclock.data.TasksRepository
import com.micro.nothingclock.data.UpcomingCalendarEvent
import com.micro.nothingclock.data.WeatherInfo
import com.micro.nothingclock.data.WeatherRepository
import com.micro.nothingclock.data.WidgetConfig
import com.micro.nothingclock.data.WidgetPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt

class NothingClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isNotEmpty()) {
            val pendingResult = goAsync()
            updateAllWidgets(context, appWidgetManager, appWidgetIds, pendingResult, force = true)
            scheduleNextMinuteAlarm(context)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val pendingResult = goAsync()
        updateSingleWidget(context, appWidgetManager, appWidgetId, newOptions, pendingResult, force = true)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        for (id in appWidgetIds) {
            lastPushedByWidgetId.remove(id)
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleNextMinuteAlarm(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        lastPushedByWidgetId.clear()
        cancelMinuteAlarm(context)
    }

    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_TIME_TICK,
            Intent.ACTION_USER_PRESENT -> {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val thisWidget = ComponentName(context, NothingClockWidgetProvider::class.java)
                val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget)
                if (appWidgetIds.isNotEmpty()) {
                    val pendingResult = goAsync()
                    updateAllWidgets(context, appWidgetManager, appWidgetIds, pendingResult, force = false)
                    scheduleNextMinuteAlarm(context)
                }
            }
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_PROVIDER_CHANGED,
            Intent.ACTION_WALLPAPER_CHANGED,
            "com.micro.nothingclock.ACTION_REFRESH_WIDGET" -> {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val thisWidget = ComponentName(context, NothingClockWidgetProvider::class.java)
                val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget)
                if (appWidgetIds.isNotEmpty()) {
                    val pendingResult = goAsync()
                    updateAllWidgets(context, appWidgetManager, appWidgetIds, pendingResult, force = true)
                    scheduleNextMinuteAlarm(context)
                }
            }
        }
    }

    internal data class WidgetVisualSnapshot(
        val width: Int,
        val height: Int,
        val minuteEpoch: Long,
        val timezoneId: String,
        val config: WidgetConfig,
        val eventTitle: String,
        val minutesLeft: Long,
        val temp: Int,
        val condition: String,
        val isAllDay: Boolean,
        val isTask: Boolean,
        val hasEvent: Boolean,
        val nightMode: Int
    )

    internal data class LastPushedEntry(
        val snapshot: WidgetVisualSnapshot,
        val pushedAtElapsedMs: Long
    )

    companion object {
        // Keep total RemoteViews ARGB_8888 bitmap memory under ~960 KB so Binder IPC
        // stays safely below Android's 1 MB transaction buffer across all aspect ratios
        // (phones, square devices, and tablets).
        internal const val MAX_WIDGET_BITMAP_PIXELS = 240_000
        internal const val MAX_FOREGROUND_PIXELS_WITH_BG = 172_000
        internal const val MAX_BACKGROUND_PIXELS = 64_000
        internal const val MAX_WIDGET_BITMAP_EDGE = 960
        internal const val MIN_WIDGET_BITMAP_EDGE = 64
        internal const val DUPLICATE_PUSH_WINDOW_MS = 3_000L
        private const val BACKGROUND_FETCH_TIMEOUT_MS = 7_000L

        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val pushLock = Any()
        private val lastPushedByWidgetId = ConcurrentHashMap<Int, LastPushedEntry>()

        internal fun shouldSkipDuplicatePush(
            lastEntry: LastPushedEntry?,
            nextSnapshot: WidgetVisualSnapshot,
            nowElapsedMs: Long,
            force: Boolean,
            dedupWindowMs: Long = DUPLICATE_PUSH_WINDOW_MS
        ): Boolean {
            if (force || lastEntry == null) return false
            if (lastEntry.snapshot != nextSnapshot) return false
            val ageMs = nowElapsedMs - lastEntry.pushedAtElapsedMs
            return ageMs in 0..dedupWindowMs
        }

        internal fun hasVisualContentChanged(
            previousEvent: UpcomingCalendarEvent,
            nextEvent: UpcomingCalendarEvent,
            previousWeather: WeatherInfo,
            nextWeather: WeatherInfo,
            previousMinuteEpoch: Long,
            nextMinuteEpoch: Long
        ): Boolean {
            if (previousMinuteEpoch != nextMinuteEpoch) return true
            if (previousWeather.temperature != nextWeather.temperature ||
                previousWeather.condition != nextWeather.condition ||
                previousWeather.isFahrenheit != nextWeather.isFahrenheit
            ) {
                return true
            }
            return previousEvent.title != nextEvent.title ||
                previousEvent.minutesUntilStart != nextEvent.minutesUntilStart ||
                previousEvent.hasEvent != nextEvent.hasEvent ||
                previousEvent.isAllDay != nextEvent.isAllDay ||
                previousEvent.isTask != nextEvent.isTask
        }

        internal fun clampCanvasDimensions(
            widthPx: Int,
            heightPx: Int,
            maxPixels: Int = MAX_WIDGET_BITMAP_PIXELS,
            maxEdgePx: Int = MAX_WIDGET_BITMAP_EDGE
        ): Pair<Int, Int> {
            var w = widthPx.coerceAtLeast(MIN_WIDGET_BITMAP_EDGE).toFloat()
            var h = heightPx.coerceAtLeast(MIN_WIDGET_BITMAP_EDGE).toFloat()

            val maxEdge = maxOf(w, h)
            if (maxEdge > maxEdgePx) {
                val scale = maxEdgePx / maxEdge
                w *= scale
                h *= scale
            }

            val pixels = w * h
            if (pixels > maxPixels) {
                val scale = sqrt(maxPixels.toFloat() / pixels)
                w *= scale
                h *= scale
            }

            return Pair(
                w.toInt().coerceIn(MIN_WIDGET_BITMAP_EDGE, maxEdgePx),
                h.toInt().coerceIn(MIN_WIDGET_BITMAP_EDGE, maxEdgePx)
            )
        }

        internal fun calculateBackgroundDimensions(
            canvasWidth: Int,
            canvasHeight: Int
        ): Pair<Int, Int> {
            return clampCanvasDimensions(
                widthPx = canvasWidth,
                heightPx = canvasHeight,
                maxPixels = MAX_BACKGROUND_PIXELS,
                maxEdgePx = 640
            )
        }

        /**
         * Returns true when the foreground ImageView should use fitStart (left-aligned
         * Nothing OS 5.0 positioning on standard and wide widgets), and false when
         * fitCenter should be used to keep truly square/tall widgets vertically centered.
         */
        internal fun shouldUseLeftAlignedScale(
            canvasWidth: Int,
            canvasHeight: Int
        ): Boolean {
            val safeW = canvasWidth.coerceAtLeast(MIN_WIDGET_BITMAP_EDGE).toFloat()
            val safeH = canvasHeight.coerceAtLeast(MIN_WIDGET_BITMAP_EDGE).toFloat()
            return (safeW / safeH) >= 1.4f
        }

        /**
         * Computes distortion-free foreground dimensions for the foreground ImageView.
         * Clamps aspect ratio to the natural typography bounds (4-row vs 2-row) so
         * square/tall widgets never waste pixel budget on empty vertical bands and
         * uniform scaling (fitStart / fitCenter) guarantees 1:1 circles and glyphs.
         */
        internal fun calculateForegroundDimensions(
            canvasWidth: Int,
            canvasHeight: Int,
            showCalendar: Boolean,
            hasBackground: Boolean
        ): Pair<Int, Int> {
            val safeW = canvasWidth.coerceAtLeast(MIN_WIDGET_BITMAP_EDGE).toFloat()
            val safeH = canvasHeight.coerceAtLeast(MIN_WIDGET_BITMAP_EDGE).toFloat()
            val rawAspect = safeW / safeH
            val clampedAspect = if (showCalendar) {
                rawAspect.coerceIn(1.5f, 3.8f)
            } else {
                rawAspect.coerceIn(2.8f, 4.8f)
            }
            val pixelBudget = if (hasBackground) MAX_FOREGROUND_PIXELS_WITH_BG else MAX_WIDGET_BITMAP_PIXELS
            val targetW = sqrt(pixelBudget.toFloat() * clampedAspect).toInt()
            val targetH = (targetW / clampedAspect).toInt()
            return clampCanvasDimensions(
                widthPx = targetW,
                heightPx = targetH,
                maxPixels = pixelBudget,
                maxEdgePx = MAX_WIDGET_BITMAP_EDGE
            )
        }

        fun calculateCanvasDimensions(
            widthDp: Int,
            heightDp: Int,
            density: Float
        ): Pair<Int, Int> {
            val safeWidthDp = if (widthDp > 0) widthDp else 320
            val safeHeightDp = if (heightDp > 0) heightDp else 144
            val safeDensity = density.coerceIn(1.5f, 3.0f)

            val rawW = (safeWidthDp * safeDensity).toInt()
            val rawH = (safeHeightDp * safeDensity).toInt()
            return clampCanvasDimensions(rawW, rawH)
        }

        fun getWidgetDimensions(context: Context, options: Bundle?): Pair<Int, Int> {
            val defaultW = 320
            val defaultH = 144
            val dm = context.resources.displayMetrics
            val density = dm.density
            if (options == null) return calculateCanvasDimensions(defaultW, defaultH, density)

            val isWideOrSquareScreen =
                context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                    dm.widthPixels >= dm.heightPixels
            var widthDp = if (isWideOrSquareScreen) {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
            } else {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            }
            var heightDp = if (isWideOrSquareScreen) {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            } else {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val sizes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                }
                if (!sizes.isNullOrEmpty()) {
                    val currentSize = if (isWideOrSquareScreen) {
                        sizes.maxByOrNull { it.width }
                    } else {
                        sizes.maxByOrNull { it.height }
                    }
                    if (currentSize != null && currentSize.width > 0 && currentSize.height > 0) {
                        widthDp = currentSize.width.toInt()
                        heightDp = currentSize.height.toInt()
                    }
                }
            }

            if (widthDp <= 0) widthDp = defaultW
            if (heightDp <= 0) heightDp = defaultH

            return calculateCanvasDimensions(widthDp, heightDp, density)
        }

        private fun currentMinuteEpoch(): Long = System.currentTimeMillis() / 60_000L

        private fun buildVisualSnapshot(
            context: Context,
            width: Int,
            height: Int,
            minuteEpoch: Long,
            config: WidgetConfig,
            event: UpcomingCalendarEvent,
            weather: WeatherInfo
        ): WidgetVisualSnapshot {
            val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return WidgetVisualSnapshot(
                width = width,
                height = height,
                minuteEpoch = minuteEpoch,
                timezoneId = TimeZone.getDefault().id,
                config = config,
                eventTitle = event.title,
                minutesLeft = event.minutesUntilStart,
                temp = weather.temperature,
                condition = weather.condition,
                isAllDay = event.isAllDay,
                isTask = event.isTask,
                hasEvent = event.hasEvent,
                nightMode = nightMode
            )
        }

        private fun pushWidgetIfNeeded(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            width: Int,
            height: Int,
            minuteEpoch: Long,
            config: WidgetConfig,
            event: UpcomingCalendarEvent,
            weather: WeatherInfo,
            force: Boolean
        ): Boolean {
            val snapshot = buildVisualSnapshot(
                context = context,
                width = width,
                height = height,
                minuteEpoch = minuteEpoch,
                config = config,
                event = event,
                weather = weather
            )
            synchronized(pushLock) {
                val nowElapsed = SystemClock.elapsedRealtime()
                if (shouldSkipDuplicatePush(lastPushedByWidgetId[appWidgetId], snapshot, nowElapsed, force)) {
                    return false
                }
                val views = buildRemoteViews(
                    context = context,
                    config = config,
                    eventTitle = event.title,
                    minutesLeft = event.minutesUntilStart,
                    temp = weather.temperature,
                    condition = weather.condition,
                    canvasWidth = width,
                    canvasHeight = height,
                    isAllDay = event.isAllDay,
                    isTask = event.isTask,
                    hasEvent = event.hasEvent
                )
                appWidgetManager.updateAppWidget(appWidgetId, views)
                lastPushedByWidgetId[appWidgetId] = LastPushedEntry(snapshot, SystemClock.elapsedRealtime())
                return true
            }
        }

        private fun buildRemoteViews(
            context: Context,
            config: WidgetConfig,
            eventTitle: String,
            minutesLeft: Long,
            temp: Int,
            condition: String,
            canvasWidth: Int = 1024,
            canvasHeight: Int = 461,
            isAllDay: Boolean = false,
            isTask: Boolean = false,
            hasEvent: Boolean = true
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_nothing_clock)
            val shouldShowCalendar = NothingClockRenderer.shouldShowCalendar(config, hasEvent)
            val hasBackground = config.themePreset != ClockThemePreset.TRANSPARENT_FLOATING

            if (hasBackground) {
                val (bgW, bgH) = calculateBackgroundDimensions(canvasWidth, canvasHeight)
                val bgBitmap = NothingClockRenderer.renderToBitmap(
                    context = context,
                    width = bgW,
                    height = bgH,
                    config = config,
                    drawBackground = true,
                    drawForeground = false
                )
                views.setViewVisibility(R.id.widget_background_image, View.VISIBLE)
                views.setImageViewBitmap(R.id.widget_background_image, bgBitmap)
            } else {
                views.setViewVisibility(R.id.widget_background_image, View.GONE)
            }

            val (fgW, fgH) = calculateForegroundDimensions(
                canvasWidth = canvasWidth,
                canvasHeight = canvasHeight,
                showCalendar = shouldShowCalendar,
                hasBackground = hasBackground
            )
            val fgBitmap = NothingClockRenderer.renderToBitmap(
                context = context,
                width = fgW,
                height = fgH,
                config = config,
                eventTitle = eventTitle,
                minutesLeft = minutesLeft,
                temp = temp,
                condition = condition,
                isAllDay = isAllDay,
                isTask = isTask,
                hasEvent = hasEvent,
                drawBackground = false,
                drawForeground = true
            )
            if (shouldUseLeftAlignedScale(canvasWidth, canvasHeight)) {
                views.setViewVisibility(R.id.widget_canvas_image, View.VISIBLE)
                views.setViewVisibility(R.id.widget_canvas_image_centered, View.GONE)
                views.setImageViewBitmap(R.id.widget_canvas_image, fgBitmap)
            } else {
                views.setViewVisibility(R.id.widget_canvas_image, View.GONE)
                views.setViewVisibility(R.id.widget_canvas_image_centered, View.VISIBLE)
                views.setImageViewBitmap(R.id.widget_canvas_image_centered, fgBitmap)
            }

            // 1. Clock hotspot -> open system clock
            val clockIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val clockPendingIntent = PendingIntent.getActivity(
                context,
                101,
                clockIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // 2. Weather hotspot -> open Google Weather full forecast
            val weatherIntent = WeatherRepository.createGoogleWeatherIntent(context)
            val weatherPendingIntent = PendingIntent.getActivity(
                context,
                104,
                weatherIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // 3. Calendar or Tasks hotspot -> open tasks if task item, else open calendar
            val targetAgendaIntent = if (isTask) {
                context.packageManager.getLaunchIntentForPackage("com.google.android.apps.tasks")
                    ?: Intent(Intent.ACTION_VIEW).apply {
                        data = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
            } else {
                Intent(Intent.ACTION_VIEW).apply {
                    data = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            }
            val calendarPendingIntent = PendingIntent.getActivity(
                context,
                102,
                targetAgendaIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (shouldShowCalendar) {
                views.setViewVisibility(R.id.hotspot_container_calendar, View.VISIBLE)
                views.setViewVisibility(R.id.hotspot_container_no_calendar, View.GONE)

                views.setOnClickPendingIntent(R.id.hotspot_clock, clockPendingIntent)
                views.setOnClickPendingIntent(R.id.hotspot_weather, weatherPendingIntent)
                views.setOnClickPendingIntent(R.id.hotspot_calendar, calendarPendingIntent)
            } else {
                views.setViewVisibility(R.id.hotspot_container_calendar, View.GONE)
                views.setViewVisibility(R.id.hotspot_container_no_calendar, View.VISIBLE)

                views.setOnClickPendingIntent(R.id.hotspot_clock_no_cal, clockPendingIntent)
                views.setOnClickPendingIntent(R.id.hotspot_weather_no_cal, weatherPendingIntent)
            }

            // 4. Root click -> open app settings
            val appIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val appPendingIntent = PendingIntent.getActivity(
                context,
                103,
                appIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, appPendingIntent)

            return views
        }

        fun buildPreviewRemoteViews(
            context: Context,
            config: WidgetConfig,
            canvasWidth: Int = 1024,
            canvasHeight: Int = 461
        ): RemoteViews {
            val calendarRepo = CalendarRepository(context)
            val useLiveCal = config.showCalendar && ((config.useLiveCalendar && calendarRepo.hasCalendarPermission()) || config.includeGoogleTasks)
            val isAllDayFallback = config.fallbackMinutes == -2
            val event = if (!config.showCalendar) {
                UpcomingCalendarEvent("", -1L, hasEvent = false, isAllDay = false)
            } else if (useLiveCal) {
                calendarRepo.getCachedOrDefault(config.fallbackEventTitle, config.fallbackMinutes, config.includeGoogleTasks, config.useLiveCalendar)
            } else {
                UpcomingCalendarEvent(
                    config.fallbackEventTitle,
                    if (isAllDayFallback) -1L else config.fallbackMinutes.toLong(),
                    hasEvent = config.fallbackMinutes != -1,
                    isAllDay = isAllDayFallback
                )
            }

            val (safeW, safeH) = clampCanvasDimensions(canvasWidth, canvasHeight)

            return buildRemoteViews(
                context = context,
                config = config,
                eventTitle = event.title,
                minutesLeft = event.minutesUntilStart,
                temp = config.tempCelsius,
                condition = config.weatherCondition,
                canvasWidth = safeW,
                canvasHeight = safeH,
                isAllDay = event.isAllDay,
                isTask = event.isTask,
                hasEvent = event.hasEvent
            )
        }

        fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle? = null,
            pendingResult: BroadcastReceiver.PendingResult? = null,
            force: Boolean = true
        ) {
            val opt = options ?: appWidgetManager.getAppWidgetOptions(appWidgetId)
            val (w, h) = getWidgetDimensions(context, opt)

            val prefs = WidgetPreferences(context)
            val config = prefs.loadConfig()
            val isF = config.tempUnit.contains("F", ignoreCase = true)
            val weatherRepo = WeatherRepository(context)
            val cachedWeather = weatherRepo.getCachedOrDefault(
                fallbackTemp = config.tempCelsius,
                fallbackCondition = config.weatherCondition,
                isFahrenheit = isF
            )

            val isAllDayFallback = config.fallbackMinutes == -2
            val calendarRepo = CalendarRepository(context)
            val useLiveCal = config.showCalendar && ((config.useLiveCalendar && calendarRepo.hasCalendarPermission()) || config.includeGoogleTasks)
            val initialCalendar = if (!config.showCalendar) {
                UpcomingCalendarEvent("", -1L, hasEvent = false, isAllDay = false)
            } else if (useLiveCal) {
                calendarRepo.getCachedOrDefault(config.fallbackEventTitle, config.fallbackMinutes, config.includeGoogleTasks, config.useLiveCalendar)
            } else {
                UpcomingCalendarEvent(
                    config.fallbackEventTitle,
                    if (isAllDayFallback) -1L else config.fallbackMinutes.toLong(),
                    hasEvent = config.fallbackMinutes != -1,
                    isAllDay = isAllDayFallback
                )
            }

            val initialMinuteEpoch = currentMinuteEpoch()

            // Fast synchronous render with cached data
            try {
                pushWidgetIfNeeded(
                    context = context,
                    appWidgetManager = appWidgetManager,
                    appWidgetId = appWidgetId,
                    width = w,
                    height = h,
                    minuteEpoch = initialMinuteEpoch,
                    config = config,
                    event = initialCalendar,
                    weather = cachedWeather,
                    force = force
                )
            } catch (e: Exception) {
                android.util.Log.e("MicroNothingWidget", "Single fast render failed", e)
            }

            // Background live update if live calendar, tasks (when calendar shown), or weather enabled
            if (useLiveCal || config.useLiveWeather) {
                widgetScope.launch {
                    try {
                        var lastEvent = initialCalendar
                        var lastWeather = cachedWeather
                        var lastMinute = initialMinuteEpoch

                        // Immediately query fresh device calendar events
                        val nextEvent = if (useLiveCal) {
                            try {
                                calendarRepo.getNextUpcomingEvent(config.fallbackEventTitle, config.fallbackMinutes, config.includeGoogleTasks, config.useLiveCalendar)
                            } catch (e: Exception) {
                                initialCalendar
                            }
                        } else {
                            initialCalendar
                        }

                        // Immediate UI update only if event visually differed from what we just pushed
                        val midMinute = currentMinuteEpoch()
                        if (hasVisualContentChanged(lastEvent, nextEvent, lastWeather, cachedWeather, lastMinute, midMinute)) {
                            pushWidgetIfNeeded(
                                context = context,
                                appWidgetManager = appWidgetManager,
                                appWidgetId = appWidgetId,
                                width = w,
                                height = h,
                                minuteEpoch = midMinute,
                                config = config,
                                event = nextEvent,
                                weather = cachedWeather,
                                force = false
                            )
                            lastEvent = nextEvent
                            lastMinute = midMinute
                        }

                        val tasksRepo = TasksRepository(context)
                        val shouldSyncTasks = config.includeGoogleTasks && tasksRepo.isConnected() &&
                            (tasksRepo.getCachedTasks().isEmpty() || System.currentTimeMillis() - tasksRepo.getLastSyncTime() >= 10 * 60 * 1000L)

                        val weather = withTimeoutOrNull(BACKGROUND_FETCH_TIMEOUT_MS) {
                            if (shouldSyncTasks) {
                                try { tasksRepo.syncTasks() } catch (_: Exception) {}
                            }
                            if (config.useLiveWeather) {
                                weatherRepo.fetchWeather(
                                    isFahrenheit = isF,
                                    refreshIntervalMinutes = config.weatherRefreshIntervalMinutes,
                                    fallbackTemp = config.tempCelsius,
                                    fallbackCondition = config.weatherCondition
                                )
                            } else {
                                cachedWeather
                            }
                        } ?: cachedWeather

                        val finalEvent = if (shouldSyncTasks && config.includeGoogleTasks && useLiveCal) {
                            try {
                                calendarRepo.getNextUpcomingEvent(config.fallbackEventTitle, config.fallbackMinutes, config.includeGoogleTasks, config.useLiveCalendar)
                            } catch (_: Exception) {
                                nextEvent
                            }
                        } else {
                            nextEvent
                        }

                        // Only push final RemoteViews if content or minute actually changed
                        val finalMinute = currentMinuteEpoch()
                        if (hasVisualContentChanged(lastEvent, finalEvent, lastWeather, weather, lastMinute, finalMinute)) {
                            pushWidgetIfNeeded(
                                context = context,
                                appWidgetManager = appWidgetManager,
                                appWidgetId = appWidgetId,
                                width = w,
                                height = h,
                                minuteEpoch = finalMinute,
                                config = config,
                                event = finalEvent,
                                weather = weather,
                                force = false
                            )
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("MicroNothingWidget", "Single live update failed", e)
                    } finally {
                        pendingResult?.finish()
                    }
                }
            } else {
                pendingResult?.finish()
            }
        }

        fun updateAllWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
            pendingResult: BroadcastReceiver.PendingResult? = null,
            force: Boolean = true
        ) {
            if (appWidgetIds.isEmpty()) {
                pendingResult?.finish()
                return
            }

            val prefs = WidgetPreferences(context)
            val config = prefs.loadConfig()
            val isF = config.tempUnit.contains("F", ignoreCase = true)
            val weatherRepo = WeatherRepository(context)
            val cachedWeather = weatherRepo.getCachedOrDefault(
                fallbackTemp = config.tempCelsius,
                fallbackCondition = config.weatherCondition,
                isFahrenheit = isF
            )

            val isAllDayFallback = config.fallbackMinutes == -2
            val calendarRepo = CalendarRepository(context)
            val useLiveCal = config.showCalendar && ((config.useLiveCalendar && calendarRepo.hasCalendarPermission()) || config.includeGoogleTasks)
            val initialCalendar = if (!config.showCalendar) {
                UpcomingCalendarEvent("", -1L, hasEvent = false, isAllDay = false)
            } else if (useLiveCal) {
                calendarRepo.getCachedOrDefault(config.fallbackEventTitle, config.fallbackMinutes, config.includeGoogleTasks, config.useLiveCalendar)
            } else {
                UpcomingCalendarEvent(
                    config.fallbackEventTitle,
                    if (isAllDayFallback) -1L else config.fallbackMinutes.toLong(),
                    hasEvent = config.fallbackMinutes != -1,
                    isAllDay = isAllDayFallback
                )
            }

            val initialMinuteEpoch = currentMinuteEpoch()

            // 1. Fast immediate synchronous render per widget dimension
            for (id in appWidgetIds) {
                val opt = appWidgetManager.getAppWidgetOptions(id)
                val (w, h) = getWidgetDimensions(context, opt)
                try {
                    pushWidgetIfNeeded(
                        context = context,
                        appWidgetManager = appWidgetManager,
                        appWidgetId = id,
                        width = w,
                        height = h,
                        minuteEpoch = initialMinuteEpoch,
                        config = config,
                        event = initialCalendar,
                        weather = cachedWeather,
                        force = force
                    )
                } catch (e: Exception) {
                    android.util.Log.e("MicroNothingWidget", "Fast render failed for widget $id", e)
                }
            }

            // 2. Background update for live calendar and/or live weather
            if (useLiveCal || config.useLiveWeather) {
                widgetScope.launch {
                    try {
                        var lastEvent = initialCalendar
                        var lastWeather = cachedWeather
                        var lastMinute = initialMinuteEpoch

                        // Immediately query fresh device calendar events
                        val nextEvent = if (useLiveCal) {
                            try {
                                calendarRepo.getNextUpcomingEvent(config.fallbackEventTitle, config.fallbackMinutes, config.includeGoogleTasks, config.useLiveCalendar)
                            } catch (e: Exception) {
                                initialCalendar
                            }
                        } else {
                            initialCalendar
                        }

                        // Immediate UI update only if event visually differed from what we just pushed
                        val midMinute = currentMinuteEpoch()
                        if (hasVisualContentChanged(lastEvent, nextEvent, lastWeather, cachedWeather, lastMinute, midMinute)) {
                            for (appWidgetId in appWidgetIds) {
                                val opt = appWidgetManager.getAppWidgetOptions(appWidgetId)
                                val (w, h) = getWidgetDimensions(context, opt)
                                pushWidgetIfNeeded(
                                    context = context,
                                    appWidgetManager = appWidgetManager,
                                    appWidgetId = appWidgetId,
                                    width = w,
                                    height = h,
                                    minuteEpoch = midMinute,
                                    config = config,
                                    event = nextEvent,
                                    weather = cachedWeather,
                                    force = false
                                )
                            }
                            lastEvent = nextEvent
                            lastMinute = midMinute
                        }

                        val tasksRepo = TasksRepository(context)
                        val shouldSyncTasks = config.includeGoogleTasks && tasksRepo.isConnected() &&
                            (tasksRepo.getCachedTasks().isEmpty() || System.currentTimeMillis() - tasksRepo.getLastSyncTime() >= 10 * 60 * 1000L)

                        val weather = withTimeoutOrNull(BACKGROUND_FETCH_TIMEOUT_MS) {
                            if (shouldSyncTasks) {
                                try { tasksRepo.syncTasks() } catch (_: Exception) {}
                            }
                            if (config.useLiveWeather) {
                                weatherRepo.fetchWeather(
                                    isFahrenheit = isF,
                                    refreshIntervalMinutes = config.weatherRefreshIntervalMinutes,
                                    fallbackTemp = config.tempCelsius,
                                    fallbackCondition = config.weatherCondition
                                )
                            } else {
                                cachedWeather
                            }
                        } ?: cachedWeather

                        val finalEvent = if (shouldSyncTasks && config.includeGoogleTasks && useLiveCal) {
                            try {
                                calendarRepo.getNextUpcomingEvent(config.fallbackEventTitle, config.fallbackMinutes, config.includeGoogleTasks, config.useLiveCalendar)
                            } catch (_: Exception) {
                                nextEvent
                            }
                        } else {
                            nextEvent
                        }

                        // Only push final RemoteViews if event, weather, or minute actually changed
                        val finalMinute = currentMinuteEpoch()
                        if (hasVisualContentChanged(lastEvent, finalEvent, lastWeather, weather, lastMinute, finalMinute)) {
                            for (appWidgetId in appWidgetIds) {
                                val opt = appWidgetManager.getAppWidgetOptions(appWidgetId)
                                val (w, h) = getWidgetDimensions(context, opt)
                                pushWidgetIfNeeded(
                                    context = context,
                                    appWidgetManager = appWidgetManager,
                                    appWidgetId = appWidgetId,
                                    width = w,
                                    height = h,
                                    minuteEpoch = finalMinute,
                                    config = config,
                                    event = finalEvent,
                                    weather = weather,
                                    force = false
                                )
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("MicroNothingWidget", "Live background update failed", e)
                    } finally {
                        pendingResult?.finish()
                    }
                }
            } else {
                pendingResult?.finish()
            }
        }

        fun scheduleNextMinuteAlarm(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, WidgetAlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                201,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Trigger at next exact minute boundary strictly in the future
            val now = System.currentTimeMillis()
            val calendar = Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.MINUTE, 1)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (calendar.timeInMillis <= now) {
                calendar.add(Calendar.MINUTE, 1)
            }

            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else true

            try {
                if (canExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC,
                        calendar.timeInMillis,
                        pendingIntent
                    )
                } else if (canExact) {
                    alarmManager.setExact(
                        AlarmManager.RTC,
                        calendar.timeInMillis,
                        pendingIntent
                    )
                } else {
                    // Fallback when exact alarms not permitted
                    alarmManager.set(AlarmManager.RTC, calendar.timeInMillis, pendingIntent)
                }
            } catch (_: SecurityException) {
                // If exact alarms not permitted, fallback to inexact
                alarmManager.set(AlarmManager.RTC, calendar.timeInMillis, pendingIntent)
            }
        }

        fun cancelMinuteAlarm(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, WidgetAlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                201,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)
        }
    }
}
