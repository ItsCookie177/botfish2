package com.fishbot.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fishbot.capture.CaptureService
import com.fishbot.input.BackendPreference
import com.fishbot.ui.release.AboutScreen
import com.fishbot.ui.release.AmbientBackdrop
import com.fishbot.ui.release.BottomNav
import com.fishbot.ui.release.FishColors
import com.fishbot.ui.release.FishTab
import com.fishbot.ui.release.FishTheme
import com.fishbot.ui.release.GlassHost
import com.fishbot.ui.release.HistoryScreen
import com.fishbot.ui.release.HomeScreen
import com.fishbot.ui.release.LocalGlass
import com.fishbot.ui.release.OnboardingScreen
import com.fishbot.ui.release.ReleaseViewModel
import com.fishbot.ui.release.StatsScreen
import com.fishbot.ui.release.ToastHost
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {

    private lateinit var captureLauncher: ActivityResultLauncher<Intent>
    private var pendingCaptureAction: (() -> Unit)? = null
    private var pendingCaptureStart = false
    private var captureToken: Pair<Int, Intent>? = null
    private var askedNotification = false
    private lateinit var vm: ReleaseViewModel
    private val notificationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { vm.refreshPermissions() }
    private val shizukuBinderReceived = Shizuku.OnBinderReceivedListener { vm.refreshBackend() }
    private val shizukuBinderDead = Shizuku.OnBinderDeadListener { vm.refreshBackend() }
    private val shizukuPermission = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            vm.connectBackend(BackendPreference.SHIZUKU)
        } else {
            vm.refreshBackend()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        vm = ViewModelProvider(this)[ReleaseViewModel::class.java]
        runCatching {
            Shizuku.addBinderReceivedListener(shizukuBinderReceived)
            Shizuku.addBinderDeadListener(shizukuBinderDead)
            Shizuku.addRequestPermissionResultListener(shizukuPermission)
        }
        captureLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            val data = result.data
            if (result.resultCode == RESULT_OK && data != null) {
                val token = result.resultCode to data
                if (pendingCaptureStart) {
                    startCapture(token, pendingCaptureAction)
                } else {
                    captureToken = token
                    vm.onCaptureGranted()
                    pendingCaptureAction?.invoke()
                }
            } else {
                Toast.makeText(this, "Izin rekam layar ditolak", Toast.LENGTH_SHORT).show()
            }
            pendingCaptureAction = null
            pendingCaptureStart = false
        }
        setContent {
            FishTheme {
                ReleaseApp(
                    vm = vm,
                    requestCapture = { after, start ->
                        val token = captureToken
                        if (start && token != null) {
                            captureToken = null
                            startCapture(token, after)
                        } else {
                            pendingCaptureAction = after
                            pendingCaptureStart = start
                            val intent = ReleaseViewModel.captureIntent(this)
                            if (intent == null) {
                                pendingCaptureAction = null
                                Toast.makeText(this, "Capture tidak didukung", Toast.LENGTH_SHORT).show()
                            } else {
                                captureLauncher.launch(intent)
                            }
                        }
                    },
                    requestOverlay = {
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName"),
                            ),
                        )
                    },
                    requestNotification = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            runCatching {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        } else {
                            vm.refreshPermissions()
                        }
                    },
                )
            }
        }
    }

    private fun startCapture(token: Pair<Int, Intent>, after: (() -> Unit)?) {
        CaptureService.start(this, token.first, token.second)
        vm.onCaptureGranted()
        after?.invoke()
    }

    override fun onResume() {
        super.onResume()
        vm.refreshPermissions()
        vm.refreshBackend()
        vm.refreshAdbPortState()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotification) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotification = true
                runCatching { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
        }
    }

    override fun onDestroy() {
        runCatching {
            Shizuku.removeBinderReceivedListener(shizukuBinderReceived)
            Shizuku.removeBinderDeadListener(shizukuBinderDead)
            Shizuku.removeRequestPermissionResultListener(shizukuPermission)
        }
        super.onDestroy()
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabEnterTransition(): EnterTransition {
    val from = FishTab.entries.indexOfFirst { it.route == initialState.destination.route }
    val to = FishTab.entries.indexOfFirst { it.route == targetState.destination.route }
    return slideInHorizontally(tween(260)) { width -> if (to >= from) width else -width }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabExitTransition(): ExitTransition {
    val from = FishTab.entries.indexOfFirst { it.route == initialState.destination.route }
    val to = FishTab.entries.indexOfFirst { it.route == targetState.destination.route }
    return slideOutHorizontally(tween(260)) { width -> if (to >= from) -width else width }
}

@Composable
private fun ReleaseApp(
    vm: ReleaseViewModel,
    requestCapture: ((() -> Unit)?, Boolean) -> Unit,
    requestOverlay: () -> Unit,
    requestNotification: () -> Unit,
) {
    val onboarded by vm.onboarded.collectAsState()
    val toast by vm.toast.collectAsState()
    val captureRunning by vm.captureRunning.collectAsState()
    val glassUi by vm.glass.collectAsState()
    val glassActive = glassUi.active && glassUi.supported
    val glassBackdrop = rememberLayerBackdrop()
    // Backdrop untuk navbar mengambang: ambient + konten layar di belakangnya.
    val navBackdrop = rememberLayerBackdrop()
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val selectedRoute = backStack?.destination?.hierarchy
        ?.firstOrNull { dest -> FishTab.entries.any { it.route == dest.route } }
        ?.route
    val showNav = route != null && route != "onboarding"
    val tabIndex = FishTab.entries.indexOfFirst { it.route == selectedRoute }

    val navigateTab: (FishTab) -> Unit = { tab ->
        if (selectedRoute != tab.route) {
            nav.navigate(tab.route) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    CompositionLocalProvider(
        LocalGlass provides GlassHost(
            backdrop = glassBackdrop,
            active = glassActive,
            navBackdrop = navBackdrop,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FishColors.Bg),
        ) {
            // Konten mengisi layar sampai bawah dan direkam ke navBackdrop,
            // supaya navbar kaca mengambang di atas konten (bukan kotak terpisah).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (glassActive) Modifier.layerBackdrop(navBackdrop) else Modifier),
            ) {
                if (glassActive) {
                    AmbientBackdrop(
                        modifier = Modifier
                            .matchParentSize()
                            .layerBackdrop(glassBackdrop),
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                ) {
                    val start = when (onboarded) {
                        null -> null
                        true -> "home"
                        false -> "onboarding"
                    }
                    if (start == null) {
                        Box(Modifier.fillMaxSize())
                    } else {
                        androidx.compose.runtime.key(start) {
                            NavHost(
                                navController = nav,
                                startDestination = start,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(tabIndex, showNav) {
                                        if (!showNav || tabIndex < 0) return@pointerInput
                                        var dragDistance = 0f
                                        detectHorizontalDragGestures(
                                            onHorizontalDrag = { change, amount ->
                                                dragDistance += amount
                                                change.consume()
                                            },
                                            onDragEnd = {
                                                val threshold = 72.dp.toPx()
                                                when {
                                                    dragDistance <= -threshold && tabIndex < FishTab.entries.lastIndex ->
                                                        navigateTab(FishTab.entries[tabIndex + 1])
                                                    dragDistance >= threshold && tabIndex > 0 ->
                                                        navigateTab(FishTab.entries[tabIndex - 1])
                                                }
                                                dragDistance = 0f
                                            },
                                            onDragCancel = { dragDistance = 0f },
                                        )
                                    },
                            ) {
                                composable(
                                    route = "onboarding",
                                    enterTransition = { androidx.compose.animation.slideInHorizontally { it } },
                                    exitTransition = { androidx.compose.animation.slideOutHorizontally { -it } },
                                ) {
                                    OnboardingScreen(
                                        vm = vm,
                                        onRequestOverlay = requestOverlay,
                                        onRequestCapture = { requestCapture(null, false) },
                                        onRequestNotification = requestNotification,
                                        onFinished = {
                                            vm.completeOnboarding()
                                            nav.navigate("home") {
                                                popUpTo("onboarding") { inclusive = true }
                                                launchSingleTop = true
                                            }
                                        },
                                    )
                                }
                                composable(
                                    route = FishTab.Home.route,
                                    enterTransition = { tabEnterTransition() },
                                    exitTransition = { tabExitTransition() },
                                ) {
                                    HomeScreen(
                                        vm = vm,
                                        onRequestStart = {
                                            if (captureRunning) {
                                                vm.startOverlayAndGame()
                                            } else {
                                                requestCapture({ vm.startOverlayAndGame() }, true)
                                            }
                                        },
                                    )
                                }
                                composable(
                                    route = FishTab.Statistik.route,
                                    enterTransition = { tabEnterTransition() },
                                    exitTransition = { tabExitTransition() },
                                ) {
                                    StatsScreen(vm)
                                }
                                composable(
                                    route = FishTab.Riwayat.route,
                                    enterTransition = { tabEnterTransition() },
                                    exitTransition = { tabExitTransition() },
                                ) {
                                    LaunchedEffect(Unit) { vm.refreshSessions() }
                                    HistoryScreen(vm)
                                }
                                composable(
                                    route = FishTab.Tentang.route,
                                    enterTransition = { tabEnterTransition() },
                                    exitTransition = { tabExitTransition() },
                                ) {
                                    AboutScreen(vm)
                                }
                            }
                        }
                    }
                }
            }
            if (showNav) {
                BottomNav(
                    currentRoute = selectedRoute.orEmpty(),
                    onSelect = navigateTab,
                    backdrop = LocalGlass.current?.navBackdrop ?: glassBackdrop,
                    liquidEnabled = glassActive,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            ToastHost(
                message = toast,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (showNav) 104.dp else 24.dp),
            )
        }
    }
}
