package com.micro.nothingclock.ui.screens

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.micro.nothingclock.data.AppThemeMode
import com.micro.nothingclock.data.CalendarRepository
import com.micro.nothingclock.data.ClockThemePreset
import com.micro.nothingclock.data.NeedsRemoteConsentException
import com.micro.nothingclock.data.TasksRepository
import com.micro.nothingclock.data.UpcomingCalendarEvent
import com.micro.nothingclock.data.WeatherInfo
import com.micro.nothingclock.data.WeatherRepository
import com.micro.nothingclock.data.WidgetConfig
import com.micro.nothingclock.data.WidgetFontWeight
import com.micro.nothingclock.data.WidgetPreferences
import com.micro.nothingclock.ui.components.NothingCard
import com.micro.nothingclock.ui.components.NothingCardShape
import com.micro.nothingclock.ui.components.NothingChoicePill
import com.micro.nothingclock.ui.components.NothingCircleIconButton
import com.micro.nothingclock.ui.components.NothingInnerShape
import com.micro.nothingclock.ui.components.NothingSectionLabel
import com.micro.nothingclock.ui.components.NothingSlider
import com.micro.nothingclock.ui.components.NothingStatusDot
import com.micro.nothingclock.ui.components.NothingSwitch
import com.micro.nothingclock.ui.theme.GeistMonoFamily
import com.micro.nothingclock.ui.theme.Ndot57CapsFamily
import com.micro.nothingclock.ui.theme.NothingSansFamily
import com.micro.nothingclock.widget.NothingClockRenderer
import com.micro.nothingclock.widget.NothingClockWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClockPreviewScreen(
    initialConfig: WidgetConfig? = null,
    onAppConfigChanged: ((WidgetConfig) -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val prefs = remember { WidgetPreferences(context) }
    var config by remember { mutableStateOf(initialConfig ?: prefs.loadConfig()) }
    var currentMinuteEpoch by remember { mutableLongStateOf(System.currentTimeMillis() / 60_000L) }
    var hasConfigInitialized by remember { mutableStateOf(false) }
    var previewHeight by remember { mutableIntStateOf(461) }
    var selectedTab by remember { mutableIntStateOf(0) }
    val weatherRepo = remember { WeatherRepository(context) }
    var isWeatherRefreshing by remember { mutableStateOf(false) }
    var showWalkthrough by remember { mutableStateOf(!prefs.hasCompletedWalkthrough()) }
    var showRatePrompt by remember { mutableStateOf(!showWalkthrough && prefs.shouldShowRatingPrompt()) }

    val onGrantExactAlarm: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                try {
                    val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    context.startActivity(fallbackIntent)
                } catch (_: Exception) {
                    Toast.makeText(context, "Please enable exact alarms in system settings", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val onGrantBatteryOpt: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                try {
                    val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    context.startActivity(fallbackIntent)
                } catch (_: Exception) {
                    try {
                        val appSettings = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(appSettings)
                    } catch (_: Exception) {
                        Toast.makeText(context, "Please set battery to Unrestricted in system settings", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    fun updateConfig(newConfig: WidgetConfig) {
        if (newConfig == config) return
        config = newConfig
        prefs.saveConfig(newConfig)
        onAppConfigChanged?.invoke(newConfig)
    }

    // Debounce widget IPC refreshes so dragging sliders doesn't trigger 60 renders/sec
    LaunchedEffect(config) {
        if (!hasConfigInitialized) {
            hasConfigInitialized = true
            return@LaunchedEffect
        }
        delay(220)
        sendWidgetRefresh(context)
    }

    // Tick cleanly at each minute boundary instead of re-rendering a full bitmap every second
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            currentMinuteEpoch = now / 60_000L
            val delayToNextMinute = (60_000L - (now % 60_000L)) + 50L
            delay(delayToNextMinute)
        }
    }

    // Permission states
    var hasCalPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CALENDAR
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var hasLocPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var canExactAlarm by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                alarmManager?.canScheduleExactAlarms() ?: true
            } else true
        )
    }

    var isBatteryOptIgnored by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
            } else true
        )
    }

    // Real-time Lifecycle observer: automatically refreshes permission statuses when returning from system settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentMinuteEpoch = System.currentTimeMillis() / 60_000L
                val calGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_CALENDAR
                ) == PackageManager.PERMISSION_GRANTED
                val wasCalGranted = hasCalPerm
                hasCalPerm = calGranted

                val locGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                val wasLocGranted = hasLocPerm
                hasLocPerm = locGranted

                val alarmGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                    alarmManager?.canScheduleExactAlarms() ?: true
                } else true
                val wasAlarmGranted = canExactAlarm
                canExactAlarm = alarmGranted

                val batteryIgnored = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
                } else true
                val wasBatteryIgnored = isBatteryOptIgnored
                isBatteryOptIgnored = batteryIgnored

                if ((alarmGranted && !wasAlarmGranted) || (batteryIgnored && !wasBatteryIgnored)) {
                    NothingClockWidgetProvider.scheduleNextMinuteAlarm(context)
                    sendWidgetRefresh(context)
                }

                if (calGranted && !wasCalGranted && !config.useLiveCalendar && config.showCalendar) {
                    updateConfig(config.copy(useLiveCalendar = true))
                }

                if (locGranted && !wasLocGranted && !config.useLiveWeather) {
                    updateConfig(config.copy(useLiveWeather = true))
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val calPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCalPerm = granted
        if (granted) {
            updateConfig(config.copy(showCalendar = true, useLiveCalendar = true))
            Toast.makeText(context, "Calendar access granted!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Please enable Calendar in App Settings", Toast.LENGTH_SHORT).show()
            try {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                context.startActivity(intent)
            } catch (_: Exception) {}
        }
    }

    val locPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocPerm = granted
        if (granted) {
            updateConfig(config.copy(useLiveWeather = true))
            Toast.makeText(context, "Location access granted for weather!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Please enable Location in App Settings", Toast.LENGTH_SHORT).show()
            try {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                context.startActivity(intent)
            } catch (_: Exception) {}
        }
    }

    val calendarRepo = remember { CalendarRepository(context) }
    val tasksRepo = remember { TasksRepository(context) }
    var isTasksConnected by remember { mutableStateOf(tasksRepo.isConnected()) }
    var connectedTasksEmail by remember { mutableStateOf(tasksRepo.getConnectedAccountEmail()) }
    var isTasksSyncing by remember { mutableStateOf(false) }
    var tasksSyncVersion by remember { mutableStateOf(0) }

    val remoteConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        coroutineScope.launch {
            isTasksSyncing = true
            val retryRes = tasksRepo.syncTasks()
            isTasksSyncing = false
            tasksSyncVersion++
            if (retryRes.isSuccess) {
                val count = retryRes.getOrNull()?.size ?: 0
                Toast.makeText(context, "Synced $count tasks", Toast.LENGTH_SHORT).show()
                sendWidgetRefresh(context)
            } else {
                Toast.makeText(context, "Sync issue: ${retryRes.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Automatically sync Google Tasks when screen opens or when tasks integration is toggled on
    LaunchedEffect(isTasksConnected, config.includeGoogleTasks) {
        if (isTasksConnected && config.includeGoogleTasks) {
            isTasksSyncing = true
            val syncRes = tasksRepo.syncTasks()
            isTasksSyncing = false
            tasksSyncVersion++
            if (syncRes.isSuccess) {
                sendWidgetRefresh(context)
            } else {
                val err = syncRes.exceptionOrNull()
                if (err is NeedsRemoteConsentException) {
                    remoteConsentLauncher.launch(err.consentIntent)
                }
            }
        }
    }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val res = tasksRepo.handleSignInResult(result.data)
        if (res.isSuccess) {
            isTasksConnected = true
            connectedTasksEmail = tasksRepo.getConnectedAccountEmail()
            updateConfig(config.copy(includeGoogleTasks = true))
            Toast.makeText(context, "Google Tasks connected!", Toast.LENGTH_SHORT).show()
            coroutineScope.launch {
                isTasksSyncing = true
                val syncRes = tasksRepo.syncTasks()
                isTasksSyncing = false
                tasksSyncVersion++
                if (syncRes.isSuccess) {
                    val count = syncRes.getOrNull()?.size ?: 0
                    Toast.makeText(context, "Synced $count tasks", Toast.LENGTH_SHORT).show()
                    sendWidgetRefresh(context)
                } else {
                    val err = syncRes.exceptionOrNull()
                    if (err is NeedsRemoteConsentException) {
                        remoteConsentLauncher.launch(err.consentIntent)
                    } else {
                        Toast.makeText(context, "Sync issue: ${err?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        } else {
            Toast.makeText(context, "Sign-in failed: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
        }
    }

    val onConnectTasks: () -> Unit = {
        val activity = context as? Activity
        if (activity != null) {
            val signInIntent = tasksRepo.getGoogleSignInClient(activity).signInIntent
            googleSignInLauncher.launch(signInIntent)
        } else {
            Toast.makeText(context, "Unable to launch sign-in: Activity context unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    val onSyncTasks: () -> Unit = {
        coroutineScope.launch {
            isTasksSyncing = true
            Toast.makeText(context, "Syncing Google Tasks...", Toast.LENGTH_SHORT).show()
            val syncRes = tasksRepo.syncTasks()
            isTasksSyncing = false
            tasksSyncVersion++
            if (syncRes.isSuccess) {
                val count = syncRes.getOrNull()?.size ?: 0
                Toast.makeText(context, "Synced $count tasks", Toast.LENGTH_SHORT).show()
                sendWidgetRefresh(context)
            } else {
                val err = syncRes.exceptionOrNull()
                if (err is NeedsRemoteConsentException) {
                    remoteConsentLauncher.launch(err.consentIntent)
                } else {
                    Toast.makeText(context, "Sync failed: ${err?.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val onDisconnectTasks: () -> Unit = {
        val activity = context as? Activity
        if (activity != null) {
            tasksRepo.disconnect(activity) {
                isTasksConnected = false
                connectedTasksEmail = null
                tasksSyncVersion++
                Toast.makeText(context, "Google Tasks disconnected", Toast.LENGTH_SHORT).show()
                sendWidgetRefresh(context)
            }
        }
    }

    val event = remember(currentMinuteEpoch, config.showCalendar, config.useLiveCalendar, config.includeGoogleTasks, hasCalPerm, isTasksConnected, isTasksSyncing, tasksSyncVersion, config.fallbackEventTitle, config.fallbackMinutes) {
        if (!config.showCalendar) {
            UpcomingCalendarEvent("", -1L, hasEvent = false, isAllDay = false)
        } else if ((config.useLiveCalendar && hasCalPerm) || (config.includeGoogleTasks && isTasksConnected)) {
            calendarRepo.getNextUpcomingEvent(config.fallbackEventTitle, config.fallbackMinutes, config.includeGoogleTasks, config.useLiveCalendar)
        } else {
            val isAllDayFallback = config.fallbackMinutes == -2
            UpcomingCalendarEvent(
                config.fallbackEventTitle,
                if (isAllDayFallback) -1L else config.fallbackMinutes.toLong(),
                hasEvent = config.fallbackMinutes != -1,
                isAllDay = isAllDayFallback
            )
        }
    }

    // Live weather state initialized from cache or fallback
    val isFahrenheit = config.tempUnit.contains("F", ignoreCase = true)
    var liveWeather by remember {
        mutableStateOf(
            weatherRepo.getCachedOrDefault(
                fallbackTemp = config.tempCelsius,
                fallbackCondition = config.weatherCondition,
                isFahrenheit = isFahrenheit
            )
        )
    }

    // Fetch live weather when enabled or when settings change
    LaunchedEffect(config.useLiveWeather, config.tempUnit, config.weatherRefreshIntervalMinutes, hasLocPerm) {
        if (config.useLiveWeather && hasLocPerm) {
            val isF = config.tempUnit.contains("F", ignoreCase = true)
            val result = weatherRepo.fetchWeather(
                isFahrenheit = isF,
                refreshIntervalMinutes = config.weatherRefreshIntervalMinutes,
                fallbackTemp = config.tempCelsius,
                fallbackCondition = config.weatherCondition
            )
            liveWeather = result
        }
    }

    val refreshWeatherAction: () -> Unit = {
        coroutineScope.launch {
            isWeatherRefreshing = true
            Toast.makeText(context, "Fetching latest weather...", Toast.LENGTH_SHORT).show()
            val isF = config.tempUnit.contains("F", ignoreCase = true)
            val result = weatherRepo.fetchWeather(
                isFahrenheit = isF,
                refreshIntervalMinutes = config.weatherRefreshIntervalMinutes,
                forceRefresh = true,
                fallbackTemp = config.tempCelsius,
                fallbackCondition = config.weatherCondition
            )
            liveWeather = result
            updateConfig(config.copy(tempCelsius = result.temperature, weatherCondition = result.condition))
            isWeatherRefreshing = false
            Toast.makeText(context, "Weather updated: ${result.temperature}°${if (isF) "F" else "C"} ${result.condition}", Toast.LENGTH_SHORT).show()
        }
    }

    val displayTemp = if (config.useLiveWeather && hasLocPerm) liveWeather.temperature else config.tempCelsius
    val displayCond = if (config.useLiveWeather && hasLocPerm) liveWeather.condition else config.weatherCondition

    val systemWallpaperColor = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            try {
                val wm = WallpaperManager.getInstance(context)
                wm?.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.primaryColor?.toArgb()
            } catch (_: Exception) {
                null
            }
        } else null
    }

    val previewBitmap = remember(currentMinuteEpoch, config, event, displayTemp, displayCond, previewHeight, systemWallpaperColor) {
        NothingClockRenderer.renderToBitmap(
            context = context,
            width = 1024,
            height = previewHeight,
            config = config,
            eventTitle = event.title,
            minutesLeft = event.minutesUntilStart,
            temp = displayTemp,
            condition = displayCond,
            isAllDay = event.isAllDay,
            isTask = event.isTask,
            hasEvent = event.hasEvent,
            previewBgColor = if (config.themePreset == ClockThemePreset.TRANSPARENT_FLOATING) {
                systemWallpaperColor ?: 0xFF3E4857.toInt()
            } else null
        )
    }

    val onManualRefresh: () -> Unit = {
        hasCalPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED

        hasLocPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        canExactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            alarmManager?.canScheduleExactAlarms() ?: true
        } else true

        if (canExactAlarm) {
            NothingClockWidgetProvider.scheduleNextMinuteAlarm(context)
        }
        if (config.useLiveWeather && hasLocPerm) {
            refreshWeatherAction()
        } else {
            sendWidgetRefresh(context)
            Toast.makeText(context, "Widget refreshed!", Toast.LENGTH_SHORT).show()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
    ) {
        val isTabletLandscape = maxWidth >= 840.dp
        val isCompactWidth = maxWidth < 400.dp
        val horizontalPadding = if (isCompactWidth) 12.dp else 20.dp

        if (isTabletLandscape) {
            // Tablet Landscape & Desktop: 2-pane dashboard
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // Left Pane: Sticky Preview, Header, and Add Button
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AppHeader(
                        config = config,
                        onConfigChanged = { updateConfig(it) },
                        onManualRefresh = onManualRefresh,
                        onLaunchWalkthrough = { showWalkthrough = true },
                        onRateApp = { showRatePrompt = true }
                    )
                    PreviewSizeDropdown(
                        selectedHeight = previewHeight,
                        onHeightSelected = { previewHeight = it }
                    )
                    LivePreviewCard(
                        config = config,
                        bitmap = previewBitmap,
                        previewHeight = previewHeight,
                        systemWallpaperColor = systemWallpaperColor
                    )
                    AddToHomeScreenButton(
                        context = context,
                        config = config,
                        previewHeight = previewHeight
                    )
                }

                // Right Pane: Categorized Tab Panels
                Column(
                    modifier = Modifier
                        .weight(1.2f)
                        .fillMaxSize()
                ) {
                    CategoryTabRow(
                        selectedTab = selectedTab,
                        onTabSelected = { selectedTab = it }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        when (selectedTab) {
                            0 -> StyleAndFaceTab(
                                config = config,
                                onConfigChanged = { updateConfig(it) }
                            )
                            1 -> CalendarTab(
                                config = config,
                                hasCalPerm = hasCalPerm,
                                calPermLauncher = calPermLauncher,
                                calendarRepo = calendarRepo,
                                isTasksConnected = isTasksConnected,
                                connectedTasksEmail = connectedTasksEmail,
                                isTasksSyncing = isTasksSyncing,
                                onConnectTasks = onConnectTasks,
                                onSyncTasks = onSyncTasks,
                                onDisconnectTasks = onDisconnectTasks,
                                onConfigChanged = { updateConfig(it) }
                            )
                            2 -> WeatherTab(
                                config = config,
                                hasLocPerm = hasLocPerm,
                                locPermLauncher = locPermLauncher,
                                liveWeather = liveWeather,
                                isWeatherRefreshing = isWeatherRefreshing,
                                onRefreshWeather = refreshWeatherAction,
                                onConfigChanged = { updateConfig(it) }
                            )
                            3 -> SystemAndThemeTab(
                                context = context,
                                config = config,
                                hasCalPerm = hasCalPerm,
                                calPermLauncher = calPermLauncher,
                                hasLocPerm = hasLocPerm,
                                locPermLauncher = locPermLauncher,
                                canExactAlarm = canExactAlarm,
                                isBatteryOptIgnored = isBatteryOptIgnored,
                                onGrantBatteryOpt = onGrantBatteryOpt,
                                onConfigChanged = { updateConfig(it) },
                                onManualRefresh = onManualRefresh,
                                onLaunchWalkthrough = { showWalkthrough = true },
                                onRateApp = { showRatePrompt = true }
                            )
                        }
                    }
                }
            }
        } else {
            // Phone, Tablet Portrait, & Foldable
            val scrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPadding, vertical = 6.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AppHeader(
                        config = config,
                        onConfigChanged = { updateConfig(it) },
                        onManualRefresh = onManualRefresh,
                        onLaunchWalkthrough = { showWalkthrough = true },
                        onRateApp = { showRatePrompt = true }
                    )

                    LivePreviewCard(
                        config = config,
                        bitmap = previewBitmap,
                        previewHeight = previewHeight,
                        systemWallpaperColor = systemWallpaperColor
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            PreviewSizeDropdown(
                                selectedHeight = previewHeight,
                                onHeightSelected = { previewHeight = it }
                            )
                        }
                        AddToHomeScreenButton(
                            context = context,
                            config = config,
                            previewHeight = previewHeight,
                            modifier = Modifier.weight(1.3f)
                        )
                    }

                    CategoryTabRow(
                        selectedTab = selectedTab,
                        onTabSelected = { selectedTab = it }
                    )

                    when (selectedTab) {
                        0 -> StyleAndFaceTab(
                            config = config,
                            onConfigChanged = { updateConfig(it) }
                        )
                        1 -> CalendarTab(
                            config = config,
                            hasCalPerm = hasCalPerm,
                            calPermLauncher = calPermLauncher,
                            calendarRepo = calendarRepo,
                            isTasksConnected = isTasksConnected,
                            connectedTasksEmail = connectedTasksEmail,
                            isTasksSyncing = isTasksSyncing,
                            onConnectTasks = onConnectTasks,
                            onSyncTasks = onSyncTasks,
                            onDisconnectTasks = onDisconnectTasks,
                            onConfigChanged = { updateConfig(it) }
                        )
                        2 -> WeatherTab(
                            config = config,
                            hasLocPerm = hasLocPerm,
                            locPermLauncher = locPermLauncher,
                            liveWeather = liveWeather,
                            isWeatherRefreshing = isWeatherRefreshing,
                            onRefreshWeather = refreshWeatherAction,
                            onConfigChanged = { updateConfig(it) }
                        )
                        3 -> SystemAndThemeTab(
                            context = context,
                            config = config,
                            hasCalPerm = hasCalPerm,
                            calPermLauncher = calPermLauncher,
                            hasLocPerm = hasLocPerm,
                            locPermLauncher = locPermLauncher,
                            canExactAlarm = canExactAlarm,
                            isBatteryOptIgnored = isBatteryOptIgnored,
                            onGrantBatteryOpt = onGrantBatteryOpt,
                            onConfigChanged = { updateConfig(it) },
                            onManualRefresh = onManualRefresh,
                            onLaunchWalkthrough = { showWalkthrough = true },
                            onRateApp = { showRatePrompt = true }
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }

        AnimatedVisibility(
            visible = showWalkthrough,
            enter = fadeIn(animationSpec = tween(250)),
            exit = fadeOut(animationSpec = tween(200)),
            modifier = Modifier.fillMaxSize()
        ) {
            PermissionWalkthrough(
                hasCalPerm = hasCalPerm,
                onGrantCalPerm = { calPermLauncher.launch(Manifest.permission.READ_CALENDAR) },
                hasLocPerm = hasLocPerm,
                onGrantLocPerm = { locPermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                canExactAlarm = canExactAlarm,
                onGrantExactAlarm = onGrantExactAlarm,
                isBatteryOptIgnored = isBatteryOptIgnored,
                onGrantBatteryOpt = onGrantBatteryOpt,
                onPinWidget = { pinAppWidget(context, config, previewHeight) },
                onDismiss = {
                    prefs.setWalkthroughCompleted(true)
                    showWalkthrough = false
                }
            )
        }

        if (showRatePrompt && !showWalkthrough) {
            RateAppPromptDialog(
                onRateNow = {
                    prefs.setRatedOrDismissed(true)
                    showRatePrompt = false
                    openPlayStoreForRating(context)
                },
                onRemindLater = {
                    prefs.snoozeRatingPrompt()
                    showRatePrompt = false
                },
                onNoThanks = {
                    prefs.setRatedOrDismissed(true)
                    showRatePrompt = false
                    Toast.makeText(context, "Thanks for supporting MicroNothing!", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
private fun AppHeader(
    config: WidgetConfig,
    onConfigChanged: (WidgetConfig) -> Unit,
    onManualRefresh: () -> Unit,
    onLaunchWalkthrough: () -> Unit,
    onRateApp: () -> Unit
) {
    var themeMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "MICRONOTHING",
            fontFamily = Ndot57CapsFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 22.sp,
            color = MaterialTheme.colorScheme.onSurface,
            letterSpacing = 1.sp
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Theme Mode Selector Button & Dropdown
            Box {
                NothingCircleIconButton(onClick = { themeMenuExpanded = true }) {
                    val icon = when (config.appThemeMode) {
                        AppThemeMode.LIGHT -> Icons.Default.LightMode
                        AppThemeMode.DARK -> Icons.Default.DarkMode
                        AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                    }
                    Icon(
                        icon,
                        contentDescription = "Appearance & Menu",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = themeMenuExpanded,
                    onDismissRequest = { themeMenuExpanded = false },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.BrightnessAuto, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Follow system", fontFamily = NothingSansFamily, fontSize = 13.sp)
                                if (config.appThemeMode == AppThemeMode.SYSTEM) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        onClick = {
                            onConfigChanged(config.copy(appThemeMode = AppThemeMode.SYSTEM))
                            themeMenuExpanded = false
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.LightMode, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Light mode", fontFamily = NothingSansFamily, fontSize = 13.sp)
                                if (config.appThemeMode == AppThemeMode.LIGHT) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        onClick = {
                            onConfigChanged(config.copy(appThemeMode = AppThemeMode.LIGHT))
                            themeMenuExpanded = false
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.DarkMode, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Dark mode", fontFamily = NothingSansFamily, fontSize = 13.sp)
                                if (config.appThemeMode == AppThemeMode.DARK) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        onClick = {
                            onConfigChanged(config.copy(appThemeMode = AppThemeMode.DARK))
                            themeMenuExpanded = false
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.ColorLens, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("Dynamic color", fontFamily = NothingSansFamily, fontSize = 13.sp)
                                }
                                NothingSwitch(
                                    checked = config.useDynamicColor,
                                    onCheckedChange = {
                                        onConfigChanged(config.copy(useDynamicColor = it))
                                    },
                                    modifier = Modifier.size(width = 36.dp, height = 24.dp)
                                )
                            }
                        },
                        onClick = {
                            onConfigChanged(config.copy(useDynamicColor = !config.useDynamicColor))
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Setup walkthrough", fontFamily = NothingSansFamily, fontSize = 13.sp)
                            }
                        },
                        onClick = {
                            themeMenuExpanded = false
                            onLaunchWalkthrough()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text("Rate on Google Play", fontFamily = NothingSansFamily, fontSize = 13.sp)
                            }
                        },
                        onClick = {
                            themeMenuExpanded = false
                            onRateApp()
                        }
                    )
                }
            }

            // Sync / Refresh Action Button
            NothingCircleIconButton(onClick = onManualRefresh) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Sync Widgets & Data",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun LivePreviewCard(
    config: WidgetConfig,
    bitmap: Bitmap,
    previewHeight: Int,
    systemWallpaperColor: Int?
) {
    val wallpaperBg = when (config.themePreset) {
        ClockThemePreset.OS5_BLUEPRINT -> Color(0xFF8B9FB0)
        ClockThemePreset.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceContainerHigh
        ClockThemePreset.FROSTED_GLASS -> Color(0xFF283140)
        ClockThemePreset.AMOLED_DARK -> Color(0xFF0A0A0C)
        ClockThemePreset.NOTHING_RED -> Color(0xFF160708)
        ClockThemePreset.TRANSPARENT_FLOATING -> systemWallpaperColor?.let { Color(it) } ?: Color(0xFF3E4857)
    }

    val dotColor = if (NothingClockRenderer.calculatePerceivedLuminance(wallpaperBg.toArgb()) > 0.55) {
        Color.Black.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.11f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(NothingCardShape)
            .background(wallpaperBg)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                shape = NothingCardShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val spacing = 14.dp.toPx()
            val radius = 1.dp.toPx()
            var y = spacing / 2f
            while (y < size.height) {
                var x = spacing / 2f
                while (x < size.width) {
                    drawCircle(color = dotColor, radius = radius, center = Offset(x, y))
                    x += spacing
                }
                y += spacing
            }
        }

        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "MicroNothing Clock Face Preview",
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .aspectRatio(1024f / previewHeight.toFloat())
        )
    }
}

@Composable
private fun PreviewSizeDropdown(
    selectedHeight: Int,
    onHeightSelected: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    val sizes = listOf(
        "4×2 Standard (Recommended)" to 461,
        "4×1 Slim Ribbon" to 260,
        "4×3 Tall Grid" to 700,
        "4×4 Full Square" to 1024,
        "5×2 Wide Landscape" to 360,
        "3×2 Compact Card" to 600
    )

    val currentLabel = sizes.find { it.second == selectedHeight }?.first ?: "4×2 Standard"

    Box {
        OutlinedCard(
            onClick = { expanded = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = CircleShape,
            colors = CardDefaults.outlinedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = currentLabel.substringBefore(" ("),
                    fontFamily = NothingSansFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = "Expand Sizes",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            sizes.forEach { (label, height) ->
                val isSelected = selectedHeight == height
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                fontFamily = NothingSansFamily,
                                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp
                            )
                            if (isSelected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    onClick = {
                        onHeightSelected(height)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun AddToHomeScreenButton(
    context: Context,
    config: WidgetConfig,
    previewHeight: Int,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = { pinAppWidget(context, config, previewHeight) },
        modifier = modifier.height(48.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        shape = CircleShape
    ) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "Add widget",
            fontFamily = NothingSansFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun CategoryTabRow(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit
) {
    val tabs = listOf("Style", "Calendar", "Weather", "System")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                shape = CircleShape
            )
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { index, title ->
            val isSelected = selectedTab == index
            val pillBg by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                animationSpec = tween(160),
                label = "tabBg"
            )
            val labelColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(160),
                label = "tabText"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(pillBg)
                    .clickable { onTabSelected(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = title,
                    fontFamily = NothingSansFamily,
                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    fontSize = 13.sp,
                    color = labelColor
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StyleAndFaceTab(
    config: WidgetConfig,
    onConfigChanged: (WidgetConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        // Theme Presets
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NothingSectionLabel("Theme presets")
            NothingCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ClockThemePreset.entries.chunked(2).forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowPresets.forEach { preset ->
                                NothingChoicePill(
                                    label = preset.displayName,
                                    selected = config.themePreset == preset,
                                    onClick = { onConfigChanged(config.copy(themePreset = preset)) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowPresets.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                if (config.themePreset.description.isNotEmpty()) {
                    Text(
                        text = config.themePreset.description,
                        fontFamily = NothingSansFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Geometry & Surface
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NothingSectionLabel("Surface geometry")
            NothingCard {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Card translucency",
                            fontFamily = NothingSansFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${config.cardOpacityPercent}%",
                            fontFamily = GeistMonoFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    NothingSlider(
                        value = config.cardOpacityPercent.toFloat(),
                        onValueChange = { onConfigChanged(config.copy(cardOpacityPercent = it.toInt())) },
                        valueRange = 20f..100f
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Corner curvature",
                            fontFamily = NothingSansFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${config.cornerRadiusDp} dp",
                            fontFamily = GeistMonoFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    NothingSlider(
                        value = config.cornerRadiusDp.toFloat(),
                        onValueChange = { onConfigChanged(config.copy(cornerRadiusDp = it.toInt())) },
                        valueRange = 16f..40f
                    )
                }
            }
        }

        // Widget Font Weight
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NothingSectionLabel("Widget typography")
            NothingCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WidgetFontWeight.entries.chunked(3).forEach { rowWeights ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowWeights.forEach { weightOption ->
                                val composeWeight = when (weightOption) {
                                    WidgetFontWeight.LIGHT -> FontWeight.Light
                                    WidgetFontWeight.REGULAR -> FontWeight.Normal
                                    WidgetFontWeight.MEDIUM -> FontWeight.Medium
                                    WidgetFontWeight.SEMI_BOLD -> FontWeight.SemiBold
                                    WidgetFontWeight.BOLD -> FontWeight.Bold
                                }
                                NothingChoicePill(
                                    label = weightOption.displayName,
                                    selected = config.fontWeight == weightOption,
                                    onClick = { onConfigChanged(config.copy(fontWeight = weightOption)) },
                                    modifier = Modifier.weight(1f),
                                    fontFamily = GeistMonoFamily,
                                    fontWeight = composeWeight
                                )
                            }
                        }
                    }
                }

                Text(
                    text = config.fontWeight.description.ifEmpty {
                        "Adjust glyph thickness on the widget face."
                    },
                    fontFamily = NothingSansFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Clock Display Format
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NothingSectionLabel("Clock format")
            NothingCard {
                SettingToggleRow(
                    title = "24-hour format",
                    subtitle = "Display time from 00:00 to 23:59",
                    checked = config.is24Hour,
                    onCheckedChange = { onConfigChanged(config.copy(is24Hour = it)) }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                SettingToggleRow(
                    title = "Time zone badge",
                    subtitle = "Show starburst time zone icon next to clock",
                    checked = config.showTimezone,
                    onCheckedChange = { onConfigChanged(config.copy(showTimezone = it)) }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                SettingToggleRow(
                    title = "Terminal cursor",
                    subtitle = "Show block cursor after time readout",
                    checked = config.showCursor,
                    onCheckedChange = { onConfigChanged(config.copy(showCursor = it)) }
                )
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontFamily = NothingSansFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontFamily = NothingSansFamily,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        NothingSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarTab(
    config: WidgetConfig,
    hasCalPerm: Boolean,
    calPermLauncher: ManagedActivityResultLauncher<String, Boolean>,
    calendarRepo: CalendarRepository,
    isTasksConnected: Boolean,
    connectedTasksEmail: String?,
    isTasksSyncing: Boolean,
    onConnectTasks: () -> Unit,
    onSyncTasks: () -> Unit,
    onDisconnectTasks: () -> Unit,
    onConfigChanged: (WidgetConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        // Grouped Calendar & Agenda Card
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NothingSectionLabel("Agenda")
            NothingCard {
                SettingToggleRow(
                    title = "Show calendar",
                    subtitle = if (config.showCalendar) {
                        "Display next event and countdown on widget"
                    } else {
                        "Hidden — shows time and weather only"
                    },
                    checked = config.showCalendar,
                    onCheckedChange = { onConfigChanged(config.copy(showCalendar = it)) }
                )

                if (config.showCalendar) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                    SettingToggleRow(
                        title = "Hide when no events",
                        subtitle = if (config.hideCalendarWhenNoEvents) {
                            "Collapse agenda lines when schedule is open"
                        } else {
                            "Keep agenda lines visible with open-day placeholders"
                        },
                        checked = config.hideCalendarWhenNoEvents,
                        onCheckedChange = { onConfigChanged(config.copy(hideCalendarWhenNoEvents = it)) }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                    SettingToggleRow(
                        title = "Live device calendar",
                        subtitle = "Read upcoming events automatically",
                        checked = config.useLiveCalendar,
                        onCheckedChange = { enableLive ->
                            if (enableLive && !hasCalPerm) {
                                calPermLauncher.launch(Manifest.permission.READ_CALENDAR)
                            } else {
                                onConfigChanged(config.copy(useLiveCalendar = enableLive))
                            }
                        }
                    )

                    if (config.useLiveCalendar && !hasCalPerm) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(NothingInnerShape)
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Calendar permission required",
                                fontFamily = NothingSansFamily,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { calPermLauncher.launch(Manifest.permission.READ_CALENDAR) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                            ) {
                                Text("Grant", fontFamily = NothingSansFamily, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    } else if (config.useLiveCalendar) {
                        NothingStatusDot(label = "Calendar connected")
                    }
                }
            }
        }

        if (config.showCalendar) {
            // Google Tasks Integration Card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NothingSectionLabel("Google Tasks")
                NothingCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Include Google Tasks",
                                fontFamily = NothingSansFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isTasksConnected) {
                                    connectedTasksEmail ?: "Google account connected"
                                } else {
                                    "Sync to-dos alongside your calendar agenda"
                                },
                                fontFamily = if (isTasksConnected) GeistMonoFamily else NothingSansFamily,
                                fontSize = if (isTasksConnected) 11.sp else 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (isTasksConnected) {
                            NothingSwitch(
                                checked = config.includeGoogleTasks,
                                onCheckedChange = { onConfigChanged(config.copy(includeGoogleTasks = it)) }
                            )
                        }
                    }

                    if (isTasksConnected) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = onSyncTasks,
                                enabled = !isTasksSyncing,
                                shape = CircleShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isTasksSyncing) "Syncing…" else "Sync now",
                                    fontFamily = NothingSansFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            OutlinedButton(
                                onClick = onDisconnectTasks,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Disconnect",
                                    fontFamily = NothingSansFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = onConnectTasks,
                            modifier = Modifier.fillMaxWidth(),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text(
                                text = "Connect Google Tasks",
                                fontFamily = NothingSansFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            // Manual Event & Hand Gesture Simulator Card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NothingSectionLabel(if (config.useLiveCalendar) "Fallback preview" else "Manual preview")
                NothingCard {
                    OutlinedTextField(
                        value = config.fallbackEventTitle,
                        onValueChange = { onConfigChanged(config.copy(fallbackEventTitle = it)) },
                        label = { Text("Event title", fontFamily = NothingSansFamily) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = NothingInnerShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = config.fallbackMinutes.toString(),
                            onValueChange = {
                                val mins = it.toIntOrNull() ?: 0
                                onConfigChanged(config.copy(fallbackMinutes = mins))
                            },
                            label = { Text("Minutes left", fontFamily = NothingSansFamily) },
                            modifier = Modifier.weight(1f),
                            shape = NothingInnerShape,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                            )
                        )

                        Column(
                            modifier = Modifier
                                .clip(NothingInnerShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "TALLY",
                                fontFamily = GeistMonoFamily,
                                fontSize = 9.sp,
                                letterSpacing = 0.8.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = NothingClockRenderer.calculateHandGestures(
                                    config.fallbackMinutes.toLong(),
                                    isAllDay = config.fallbackMinutes == -2
                                ),
                                fontFamily = GeistMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Text(
                        text = "QUICK SCENARIOS",
                        fontFamily = GeistMonoFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NothingChoicePill(
                            label = "Now",
                            selected = config.fallbackMinutes == 0,
                            onClick = { onConfigChanged(config.copy(fallbackEventTitle = "WEEKLY DESIGN SYNC", fallbackMinutes = 0)) }
                        )
                        NothingChoicePill(
                            label = "38 min",
                            selected = config.fallbackMinutes == 38,
                            onClick = { onConfigChanged(config.copy(fallbackEventTitle = "WEEKLY DESIGN SYNC", fallbackMinutes = 38)) }
                        )
                        NothingChoicePill(
                            label = "49 min",
                            selected = config.fallbackMinutes == 49,
                            onClick = { onConfigChanged(config.copy(fallbackEventTitle = "STANDUP REVIEW", fallbackMinutes = 49)) }
                        )
                        NothingChoicePill(
                            label = "5 hours",
                            selected = config.fallbackMinutes == 300,
                            onClick = { onConfigChanged(config.copy(fallbackEventTitle = "FLIGHT DEPARTURE", fallbackMinutes = 300)) }
                        )
                        NothingChoicePill(
                            label = "All day",
                            selected = config.fallbackMinutes == -2,
                            onClick = { onConfigChanged(config.copy(fallbackEventTitle = "MOM'S BIRTHDAY", fallbackMinutes = -2)) }
                        )
                        NothingChoicePill(
                            label = "Open day",
                            selected = config.fallbackMinutes == -1,
                            onClick = {
                                val quippy = calendarRepo.getRandomQuippyPlaceholder()
                                onConfigChanged(config.copy(fallbackEventTitle = quippy, fallbackMinutes = -1))
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeatherTab(
    config: WidgetConfig,
    hasLocPerm: Boolean,
    locPermLauncher: ManagedActivityResultLauncher<String, Boolean>,
    liveWeather: WeatherInfo?,
    isWeatherRefreshing: Boolean,
    onRefreshWeather: () -> Unit,
    onConfigChanged: (WidgetConfig) -> Unit
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        // Live Weather & Forecast
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NothingSectionLabel("Live weather")
            NothingCard {
                SettingToggleRow(
                    title = "Live Open-Meteo weather",
                    subtitle = "Automatic location forecast and condition icons",
                    checked = config.useLiveWeather,
                    onCheckedChange = { enableLive ->
                        if (enableLive && !hasLocPerm) {
                            locPermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        } else {
                            onConfigChanged(config.copy(useLiveWeather = enableLive))
                        }
                    }
                )

                if (config.useLiveWeather) {
                    if (hasLocPerm) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(NothingInnerShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                NothingStatusDot(label = "Forecast active")
                                Text(
                                    text = "${liveWeather?.temperature ?: config.tempCelsius}${config.tempUnit} ${liveWeather?.condition ?: config.weatherCondition}",
                                    fontFamily = GeistMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            FilledTonalButton(
                                onClick = onRefreshWeather,
                                enabled = !isWeatherRefreshing,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.onSurface,
                                    contentColor = MaterialTheme.colorScheme.background
                                ),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isWeatherRefreshing) "Syncing…" else "Sync",
                                    fontFamily = NothingSansFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(NothingInnerShape)
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Location permission needed",
                                    fontFamily = NothingSansFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = "Allow approximate location for local weather",
                                    fontFamily = NothingSansFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                                )
                            }
                            Button(
                                onClick = { locPermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                            ) {
                                Text("Enable", fontFamily = NothingSansFamily, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Full weather forecast",
                            fontFamily = NothingSansFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap the weather row on your widget anytime",
                            fontFamily = NothingSansFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val weatherIntent = WeatherRepository.createGoogleWeatherIntent(context)
                            context.startActivity(weatherIntent)
                        },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Open",
                            fontFamily = NothingSansFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Units & Sync Interval
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NothingSectionLabel("Units & refresh")
            NothingCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Temperature unit",
                            fontFamily = NothingSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Fahrenheit or Celsius",
                            fontFamily = NothingSansFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), CircleShape)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        listOf("°F", "°C").forEach { unit ->
                            val isSelected = config.tempUnit == unit
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent)
                                    .clickable {
                                        if (unit != config.tempUnit) {
                                            val converted = if (unit == "°F") {
                                                (config.tempCelsius * 9 / 5 + 32)
                                            } else {
                                                ((config.tempCelsius - 32) * 5 / 9)
                                            }
                                            onConfigChanged(config.copy(tempUnit = unit, tempCelsius = converted))
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = unit,
                                    fontFamily = GeistMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                if (config.useLiveWeather) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Background sync interval",
                            fontFamily = NothingSansFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        val intervals = listOf(
                            1 to "1 min",
                            5 to "5 min",
                            15 to "15 min",
                            30 to "30 min",
                            60 to "1 hour"
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            intervals.chunked(3).forEach { rowIntervals ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowIntervals.forEach { (mins, label) ->
                                        NothingChoicePill(
                                            label = label,
                                            selected = config.weatherRefreshIntervalMinutes == mins,
                                            onClick = { onConfigChanged(config.copy(weatherRefreshIntervalMinutes = mins)) },
                                            modifier = Modifier.weight(1f),
                                            fontFamily = GeistMonoFamily
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Manual Forecast Override Card (when live weather is disabled)
        if (!config.useLiveWeather) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NothingSectionLabel("Manual preview")
                NothingCard {
                    OutlinedTextField(
                        value = config.tempCelsius.toString(),
                        onValueChange = {
                            val temp = it.toIntOrNull() ?: 72
                            onConfigChanged(config.copy(tempCelsius = temp))
                        },
                        label = { Text("Temperature (${config.tempUnit})", fontFamily = NothingSansFamily) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = NothingInnerShape,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        )
                    )

                    Text(
                        text = "CONDITION",
                        fontFamily = GeistMonoFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "SUNNY" to "Sunny",
                            "CLEAR NIGHT" to "Clear night",
                            "RAINY" to "Rainy",
                            "CLOUDY" to "Cloudy",
                            "SNOW" to "Snow",
                            "THUNDER" to "Thunder",
                            "BREEZY" to "Breezy",
                            "HAZE" to "Haze"
                        ).forEach { (cond, label) ->
                            NothingChoicePill(
                                label = label,
                                selected = config.weatherCondition.contains(cond),
                                onClick = { onConfigChanged(config.copy(weatherCondition = cond)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemAndThemeTab(
    context: Context,
    config: WidgetConfig,
    hasCalPerm: Boolean,
    calPermLauncher: ManagedActivityResultLauncher<String, Boolean>,
    hasLocPerm: Boolean,
    locPermLauncher: ManagedActivityResultLauncher<String, Boolean>,
    canExactAlarm: Boolean,
    isBatteryOptIgnored: Boolean = true,
    onGrantBatteryOpt: () -> Unit = {},
    onConfigChanged: (WidgetConfig) -> Unit,
    onManualRefresh: () -> Unit,
    onLaunchWalkthrough: () -> Unit,
    onRateApp: () -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        // App Appearance & Theme
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NothingSectionLabel("Appearance")
            NothingCard {
                // Theme Mode Segmented Pill Picker
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), CircleShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(
                        AppThemeMode.SYSTEM to "System",
                        AppThemeMode.LIGHT to "Light",
                        AppThemeMode.DARK to "Dark"
                    ).forEach { (mode, label) ->
                        val isSelected = config.appThemeMode == mode
                        val segBg by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                            animationSpec = tween(160),
                            label = "themeModeBg"
                        )
                        val segText by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(160),
                            label = "themeModeText"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(segBg)
                                .clickable { onConfigChanged(config.copy(appThemeMode = mode)) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontFamily = NothingSansFamily,
                                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                fontSize = 13.sp,
                                color = segText
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                SettingToggleRow(
                    title = "Dynamic color accents",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        "Uses your wallpaper accent over a monochrome canvas"
                    } else {
                        "Requires Android 12+ (using Nothing Red accent)"
                    },
                    checked = config.useDynamicColor,
                    onCheckedChange = { onConfigChanged(config.copy(useDynamicColor = it)) }
                )
            }
        }

        // Permissions & Background Services
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NothingSectionLabel("Permissions")
                TextButton(
                    onClick = onLaunchWalkthrough,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Replay walkthrough",
                        fontFamily = NothingSansFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            NothingCard {
                PermissionStatusRow(
                    title = "Calendar access",
                    desc = "Syncs upcoming meetings and hand gestures",
                    isGranted = hasCalPerm,
                    onGrantClick = { calPermLauncher.launch(Manifest.permission.READ_CALENDAR) }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                PermissionStatusRow(
                    title = "Location access",
                    desc = "Queries local weather via Open-Meteo",
                    isGranted = hasLocPerm,
                    onGrantClick = { locPermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                    PermissionStatusRow(
                        title = "Unrestricted battery",
                        desc = "Prevents OS from pausing minute ticks",
                        isGranted = isBatteryOptIgnored,
                        onGrantClick = onGrantBatteryOpt
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                    PermissionStatusRow(
                        title = "Exact alarms",
                        desc = "Keeps clock synced at the minute boundary",
                        isGranted = canExactAlarm,
                        onGrantClick = {
                            try {
                                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                try {
                                    val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    context.startActivity(fallbackIntent)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Please enable exact alarms in system settings", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
        }

        // Actions & Maintenance
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NothingSectionLabel("Widget actions")
            NothingCard {
                OutlinedButton(
                    onClick = onManualRefresh,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Refresh all widgets",
                        fontFamily = NothingSansFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                OutlinedButton(
                    onClick = { pinAppWidget(context, config, 461) },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Pin widget to home screen",
                        fontFamily = NothingSansFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Support & Rating
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NothingSectionLabel("Support")
            NothingCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Enjoying MicroNothing?",
                        fontFamily = NothingSansFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Built independently with zero ads or tracking. A quick rating on Google Play helps others discover the widget.",
                        fontFamily = NothingSansFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }

                Button(
                    onClick = onRateApp,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Rate on Google Play",
                        fontFamily = NothingSansFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    desc: String,
    isGranted: Boolean,
    onGrantClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontFamily = NothingSansFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = desc,
                fontFamily = NothingSansFamily,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (isGranted) {
            NothingStatusDot(label = "Active")
        } else {
            Button(
                onClick = onGrantClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Enable",
                    fontFamily = NothingSansFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

private fun pinAppWidget(
    context: Context,
    config: WidgetConfig,
    previewHeight: Int = 461
) {
    val appWidgetManager = AppWidgetManager.getInstance(context)
    val provider = ComponentName(context, NothingClockWidgetProvider::class.java)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        if (appWidgetManager.isRequestPinAppWidgetSupported) {
            val previewViews = NothingClockWidgetProvider.buildPreviewRemoteViews(
                context = context,
                config = config,
                canvasWidth = 1024,
                canvasHeight = previewHeight
            )
            val extras = Bundle().apply {
                putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, previewViews)
            }
            appWidgetManager.requestPinAppWidget(provider, extras, null)
            Toast.makeText(context, "Adding MicroNothing Widget to Home Screen...", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Pinning not supported by your launcher. Long-press your home screen to add manually.", Toast.LENGTH_LONG).show()
        }
    } else {
        Toast.makeText(context, "Long-press your home screen and select 'MicroNothing'.", Toast.LENGTH_LONG).show()
    }
}

private fun sendWidgetRefresh(context: Context) {
    val intent = Intent(context, NothingClockWidgetProvider::class.java).apply {
        action = "com.micro.nothingclock.ACTION_REFRESH_WIDGET"
    }
    context.sendBroadcast(intent)
}
