package com.chessshovel.android.service

import android.app.*
import android.content.*
import android.graphics.*
import android.media.projection.*
import android.os.*
import android.view.*
import android.view.WindowManager.LayoutParams
import android.view.WindowManager.LayoutParams.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.*
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.chessshovel.android.config.AppConfig
import com.chessshovel.android.config.ConfigStore
import com.chessshovel.android.engine.EngineBridge
import com.chessshovel.android.engine.EngineResult
import com.chessshovel.android.overlay.*
import com.chessshovel.android.vision.BoardDetector
import com.chessshovel.android.vision.BoardRegion
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest

class OverlayService : Service() {

    companion object {
        const val ACTION_START = "com.chessshovel.android.START"
        const val ACTION_STOP  = "com.chessshovel.android.STOP"
        const val EXTRA_PROJECTION_DATA = "projection_data"
        const val EXTRA_PROJECTION_CODE = "projection_code"
        const val NOTIF_ID = 1
        const val CHANNEL_ID = "chessshovel_overlay"
    }

    private lateinit var windowManager: WindowManager
    private lateinit var configStore: ConfigStore
    private lateinit var engineBridge: EngineBridge
    private lateinit var boardDetector: BoardDetector

    private var orbView: FloatingOrb? = null
    private var rendererView: OverlayRenderer? = null
    private var composeView: ComposeView? = null

    private var projectionManager: MediaProjectionManager? = null
    private var mediaProjection: MediaProjection? = null
    private var frameCapture: FrameCaptureService? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var currentConfig = AppConfig()
    private var currentResult: EngineResult? = null
    private var currentRegion: BoardRegion? = null
    private var panelVisible = false
    private var analyzing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        configStore = ConfigStore(applicationContext)
        engineBridge = EngineBridge(applicationContext)
        boardDetector = BoardDetector()
        projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        engineBridge.init()
        createNotificationChannel()
        startForeground(NOTIF_ID, buildNotification())
        spawnOverlayViews()
        observeConfig()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val code = intent.getIntExtra(EXTRA_PROJECTION_CODE, -1)
                val data = intent.getParcelableExtra<Intent>(EXTRA_PROJECTION_DATA)
                if (data != null && code != -1) {
                    mediaProjection = projectionManager?.getMediaProjection(code, data)
                    frameCapture = FrameCaptureService(mediaProjection!!, applicationContext)
                }
            }
            ACTION_STOP -> {
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        engineBridge.destroy()
        frameCapture?.stop()
        mediaProjection?.stop()
        removeAllViews()
    }

    // ── Overlay views ─────────────────────────────────────────────

    private fun spawnOverlayViews() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            TYPE_APPLICATION_OVERLAY else TYPE_PHONE

        // Transparent full-screen render layer (arrows etc.)
        rendererView = OverlayRenderer(applicationContext).also { rv ->
            val lp = LayoutParams(
                MATCH_PARENT, MATCH_PARENT, type,
                FLAG_NOT_FOCUSABLE or FLAG_NOT_TOUCHABLE or FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            windowManager.addView(rv, lp)
        }

        // Floating orb
        val savedX = currentConfig.orbX.takeIf { it >= 0 } ?: 60
        val savedY = currentConfig.orbY.takeIf { it >= 0 } ?: 300
        orbView = FloatingOrb(applicationContext).also { orb ->
            orb.onTap = { togglePanel() }
            orb.onDrag = { x, y -> updateOrbPosition(x, y) }

            val orbSize = dpToPx(130)
            val lp = LayoutParams(
                orbSize, orbSize, type,
                FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                this.x = savedX; this.y = savedY
            }
            windowManager.addView(orb, lp)
        }

        // Compose panel (menu)
        spawnComposePanel(type)
    }

    private fun spawnComposePanel(type: Int) {
        val panelSize = dpToPx(340)
        val lp = LayoutParams(
            panelSize, WRAP_CONTENT, type,
            FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            x = 16; y = 100
        }

        composeView = ComposeView(applicationContext).apply {
            // Required lifecycle owners for Compose inside a Service
            val lifecycleOwner = ServiceLifecycleOwner()
            lifecycleOwner.start()
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)

            setContent {
                com.chessshovel.android.ui.theme.ChessShovelTheme {
                    MenuPanel(
                        visible = panelVisible,
                        config = currentConfig,
                        engineResult = currentResult,
                        onConfigChange = { applyConfigChange(it) },
                        onScanBoard = { triggerCapture() },
                        onClose = { setPanelVisible(false) },
                    )
                }
            }
        }
        windowManager.addView(composeView!!, lp)
    }

    // ── Config observation ─────────────────────────────────────────
    private fun observeConfig() {
        scope.launch {
            configStore.configFlow.collectLatest { cfg ->
                currentConfig = cfg
                engineBridge.setElo(cfg.stockfishElo)
                engineBridge.setDepth(cfg.depth)
                engineBridge.setMultiPV(if (cfg.mode == "top3") cfg.arrowCount else 1)
                rendererView?.update(currentRegion, currentResult, cfg)
                composeView?.invalidate()
            }
        }
    }

    // ── Panel toggle ───────────────────────────────────────────────
    private fun togglePanel() {
        setPanelVisible(!panelVisible)
        performHaptic()
    }

    private fun setPanelVisible(v: Boolean) {
        panelVisible = v
        composeView?.invalidate()
    }

    // ── Board capture + analysis pipeline ─────────────────────────
    fun triggerCapture() {
        orbView?.triggerScanPulse()
        rendererView?.triggerScanPulse()

        scope.launch(Dispatchers.IO) {
            val bitmap = frameCapture?.captureFrame() ?: return@launch

            val forcedRegion = if (currentConfig.captureRegionW > 0) {
                BoardRegion(
                    left = currentConfig.captureRegionX,
                    top  = currentConfig.captureRegionY,
                    size = currentConfig.captureRegionW,
                    confidence = 1f,
                )
            } else null

            val detected = boardDetector.analyze(bitmap, currentConfig.boardSkin, forcedRegion)
                ?: return@launch

            var fen = detected.fen
            if (currentConfig.sideToMove != "auto") {
                fen = boardDetector.patchFen(fen, currentConfig.sideToMove)
            }
            if (currentConfig.manualFen.isNotBlank()) {
                fen = currentConfig.manualFen
            }

            currentRegion = detected.region

            if (analyzing) return@launch
            analyzing = true

            try {
                val result = engineBridge.analyze(
                    fen = fen,
                    depth = currentConfig.depth,
                    elo = currentConfig.stockfishElo,
                    multiPV = if (currentConfig.mode == "top3") currentConfig.arrowCount else 1,
                    playingStyle = currentConfig.playingStyle,
                )
                currentResult = result

                withContext(Dispatchers.Main) {
                    rendererView?.update(detected.region, result, currentConfig)
                }
            } finally {
                analyzing = false
            }
        }
    }

    private fun applyConfigChange(newConfig: AppConfig) {
        currentConfig = newConfig
        scope.launch {
            configStore.update { prefs ->
                // Persist all changed fields — DataStore handles serialisation
                with(com.chessshovel.android.config.ConfigKeys) {
                    prefs[ENABLED]        = newConfig.enabled
                    prefs[MODE]           = newConfig.mode
                    prefs[DEPTH]          = newConfig.depth
                    prefs[STOCKFISH_ELO]  = newConfig.stockfishElo
                    prefs[HUMAN_MODE]     = newConfig.humanMode
                    prefs[MAIA_ENABLED]   = newConfig.maiaEnabled
                    prefs[MAIA_RATING]    = newConfig.maiaRating
                    prefs[ARROW_STYLE]    = newConfig.arrowStyle
                    prefs[ARROW_COUNT]    = newConfig.arrowCount
                    prefs[SHOW_EVAL]      = newConfig.showEval
                    prefs[EVAL_BAR]       = newConfig.evalBar
                    prefs[FORK_MODE]      = newConfig.forkMode
                    prefs[BRILLIANT_MODE] = newConfig.brilliantMode
                    prefs[MATE_ALERT]     = newConfig.mateAlertEnabled
                    prefs[PLAYING_STYLE]  = newConfig.playingStyle
                    prefs[SIDE_TO_MOVE]   = newConfig.sideToMove
                    prefs[BOARD_SKIN]     = newConfig.boardSkin
                    prefs[EXPLAIN_ENABLED]= newConfig.explainEnabled
                    prefs[CLASSIFY]       = newConfig.classify
                    prefs[WDL]            = newConfig.wdl
                }
            }
        }
        rendererView?.update(currentRegion, currentResult, newConfig)
    }

    private fun updateOrbPosition(rawX: Int, rawY: Int) {
        val lp = orbView?.layoutParams as? LayoutParams ?: return
        val orbHalf = dpToPx(65)
        lp.x = (rawX - orbHalf).coerceAtLeast(0)
        lp.y = (rawY - orbHalf).coerceAtLeast(0)
        windowManager.updateViewLayout(orbView, lp)
        scope.launch { configStore.setOrbPosition(lp.x, lp.y) }
    }

    // ── Notification ──────────────────────────────────────────────
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "ChessShovel Overlay",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "ChessShovel board overlay service"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        val pi = PendingIntent.getActivity(this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val stopIntent = PendingIntent.getService(this, 1,
            Intent(this, OverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE)

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("ChessShovel Active")
            .setContentText("Tap to open controls")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(pi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .setOngoing(true)
            .build()
    }

    // ── Haptic ────────────────────────────────────────────────────
    private fun performHaptic() {
        val vib = getSystemService(VIBRATOR_SERVICE) as? Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vib?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else {
            @Suppress("DEPRECATION")
            vib?.vibrate(30)
        }
    }

    private fun removeAllViews() {
        rendererView?.let { windowManager.removeViewImmediate(it) }
        orbView?.let { it.destroy(); windowManager.removeViewImmediate(it) }
        composeView?.let { windowManager.removeViewImmediate(it) }
    }

    private fun dpToPx(dp: Int) = (dp * resources.displayMetrics.density).toInt()
}

// Minimal LifecycleOwner for hosting Compose inside a Service
private class ServiceLifecycleOwner : LifecycleOwner, ViewModelStoreOwner,
    androidx.savedstate.SavedStateRegistryOwner {

    private val registry = androidx.lifecycle.LifecycleRegistry(this)
    private val vmStore = ViewModelStore()
    private val savedStateController = androidx.savedstate.SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore: ViewModelStore get() = vmStore
    override val savedStateRegistry get() = savedStateController.savedStateRegistry

    fun start() {
        savedStateController.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun stop() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        vmStore.clear()
    }
}
