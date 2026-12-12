package com.fishbot.overlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.PointF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.fishbot.R
import com.fishbot.capture.CaptureBus
import com.fishbot.capture.PreviewData
import com.fishbot.input.BackendManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Floating input test panel. Cream card matching the game UI, collapsible to a
 * round blue button that can be dragged separately. Card/mini positions and the
 * last collapsed state survive restarts (DataStore).
 */
class OverlayTestService : Service() {

    private lateinit var windowManager: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val density by lazy { resources.displayMetrics.density }
    private val fontBold by lazy { ResourcesCompat.getFont(this, R.font.nunito_bold) }
    private val fontExtra by lazy { ResourcesCompat.getFont(this, R.font.nunito_extrabold) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs by lazy { PanelPrefs(this) }

    private var panel: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var mini: View? = null
    private var miniParams: WindowManager.LayoutParams? = null
    private var panelAttached = false
    private var miniAttached = false
    private var panelState = PanelState()

    private var crosshair: View? = null
    private var crosshairParams: WindowManager.LayoutParams? = null
    private var placement: View? = null
    private var target: PointF? = null
    private var statusText: TextView? = null
    private var targetText: TextView? = null
    private var detectionText: TextView? = null
    private var autoText: TextView? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        scope.launch {
            panelState = prefs.load()
            showPanel()
        }
        scope.launch {
            CaptureBus.preview.collect { updateDetection(it) }
        }
        scope.launch {
            CaptureBus.auto.collect { autoText?.text = it }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        handler.removeCallbacksAndMessages(null)
        removeView(placement)
        removeView(crosshair)
        removeView(panel)
        removeView(mini)
        placement = null
        crosshair = null
        panel = null
        mini = null
        super.onDestroy()
    }

    private fun showPanel() {
        if (panel != null) return

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(CREAM)
                setStroke(dp(4), RING)
            }
            elevation = dp(4).toFloat()
        }

        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "FishBot · tes input"
            setTextColor(INK)
            textSize = 17f
            typeface = fontExtra
            setPadding(0, 0, dp(12), 0)
            gravity = Gravity.CENTER_VERTICAL
        }
        val minimize = circleButton(SAND, INK, "–", 30) { minimize() }
        val close = circleButton(0xFFEE6A55.toInt(), Color.WHITE, "×", 30) { stopSelf() }
        titleRow.addView(
            title,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        titleRow.addView(minimize)
        titleRow.addView(
            close,
            LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginStart = dp(4) },
        )

        statusText = chip(BackendManager.current()?.name ?: "-", ok = BackendManager.current() != null)
        targetText = chip("target: belum diatur")

        detectionText = TextView(this).apply {
            text = "deteksi: -"
            setTextColor(0xFF6B4E33.toInt())
            textSize = 11f
            setPadding(0, dp(2), 0, 0)
        }
        autoText = TextView(this).apply {
            text = "auto: -"
            setTextColor(0xFF6B4E33.toInt())
            textSize = 11f
        }

        val chips = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(6))
        }
        chips.addView(statusText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { marginEnd = dp(6) })
        chips.addView(targetText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ))

        root.addView(titleRow)
        root.addView(chips)
        root.addView(detectionText)
        root.addView(autoText)

        root.addView(row(
            button("Atur target", Kind.SAND) { beginPlacement() },
            button("Tengah", Kind.SAND) { setTarget(centerX(), centerY()) },
        ))
        root.addView(row(
            button("Tap", Kind.BLUE) { tapTarget() },
            button("Tahan 600ms", Kind.BLUE) { holdTarget(600) },
        ))
        root.addView(row(
            button("Down", Kind.GREEN) { downTarget() },
            button("Up", Kind.GRAY) { upTarget() },
        ))

        attachDrag(titleRow)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (panelState.cardX >= 0) panelState.cardX else dp(12)
            y = if (panelState.cardY >= 0) panelState.cardY else dp(90)
        }

        val miniView = MiniButton(this)
        attachMiniTouch(miniView)
        val miniLp = WindowManager.LayoutParams(
            dp(56),
            dp(56),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (panelState.miniX >= 0) panelState.miniX else params.x
            y = if (panelState.miniY >= 0) panelState.miniY else params.y
        }

        panel = root
        panelParams = params
        mini = miniView
        miniParams = miniLp
        applyMinimized(panelState.minimized)
    }

    private fun applyMinimized(minimized: Boolean) {
        val card = panel ?: return
        val miniView = mini ?: return
        if (minimized) {
            if (panelAttached) {
                windowManager.removeView(card)
                panelAttached = false
            }
            if (!miniAttached) {
                windowManager.addView(miniView, miniParams)
                miniAttached = true
            }
        } else {
            if (miniAttached) {
                windowManager.removeView(miniView)
                miniAttached = false
            }
            if (!panelAttached) {
                windowManager.addView(card, panelParams)
                panelAttached = true
            }
        }
    }

    private fun minimize() {
        if (panelState.minimized) return
        panelState = panelState.copy(minimized = true)
        panelParams?.let { p ->
            miniParams?.x = p.x
            miniParams?.y = p.y
            panelState = panelState.copy(miniX = p.x, miniY = p.y)
        }
        applyMinimized(true)
        saveState()
    }

    private fun maximize() {
        if (!panelState.minimized) return
        panelState = panelState.copy(minimized = false)
        applyMinimized(false)
        saveState()
    }

    private fun saveState() {
        val snapshot = panelState
        scope.launch { runCatching { prefs.save(snapshot) } }
    }

    private fun row(vararg children: View): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, 0)
            children.forEach {
                addView(
                    it,
                    LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f,
                    ).apply { marginEnd = dp(6) },
                )
            }
        }

    private enum class Kind { SAND, BLUE, GREEN, GRAY }

    private fun button(label: String, kind: Kind, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 12f
            typeface = fontBold
            gravity = Gravity.CENTER
            minHeight = dp(40)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(30).toFloat()
                setStroke(dp(3), RING)
                when (kind) {
                    Kind.SAND -> setColor(SAND)
                    Kind.BLUE -> {
                        colors = intArrayOf(0xFF3A92F0.toInt(), 0xFF0E4FB5.toInt())
                        orientation = GradientDrawable.Orientation.LEFT_RIGHT
                    }
                    Kind.GREEN -> {
                        colors = intArrayOf(0xFF47A851.toInt(), 0xFF236F2D.toInt())
                        orientation = GradientDrawable.Orientation.LEFT_RIGHT
                    }
                    Kind.GRAY -> {
                        colors = intArrayOf(0xFF93A1AE.toInt(), 0xFF5B6B7A.toInt())
                        orientation = GradientDrawable.Orientation.LEFT_RIGHT
                    }
                }
            }
            if (kind == Kind.SAND) {
                setTextColor(INK)
            } else {
                setTextColor(Color.WHITE)
                setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), 0x99000000.toInt())
            }
            elevation = dp(2).toFloat()
            setOnClickListener { onClick() }
        }

    private fun chip(label: String, ok: Boolean = false): TextView =
        TextView(this).apply {
            text = label
            textSize = 12f
            typeface = fontBold
            setTextColor(INK)
            setPadding(dp(10), dp(3), dp(10), dp(3))
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(if (ok) CHIP_OK else CHIP)
            }
        }

    private fun circleButton(color: Int, glyphColor: Int, glyph: String, sizeDp: Int, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = glyph
            textSize = 16f
            typeface = fontBold
            gravity = Gravity.CENTER
            setTextColor(glyphColor)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
                setStroke(dp(3), RING)
            }
            elevation = dp(2).toFloat()
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDrag(view: View) {
        var startX = 0
        var startY = 0
        var downRawX = 0f
        var downRawY = 0f
        view.setOnTouchListener { _, event ->
            val params = panelParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - downRawX).toInt()
                    params.y = startY + (event.rawY - downRawY).toInt()
                    panel?.let { windowManager.updateViewLayout(it, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    panelState = panelState.copy(cardX = params.x, cardY = params.y)
                    saveState()
                    true
                }
                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachMiniTouch(view: View) {
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var startX = 0
        var startY = 0
        var downRawX = 0f
        var downRawY = 0f
        var dragging = false
        val dragStart = Runnable { dragging = true }
        view.setOnTouchListener { _, event ->
            val params = miniParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    dragging = false
                    handler.postDelayed(dragStart, 250)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!dragging &&
                        (abs(event.rawX - downRawX) > slop || abs(event.rawY - downRawY) > slop)
                    ) {
                        dragging = true
                    }
                    if (dragging) {
                        params.x = startX + (event.rawX - downRawX).toInt()
                        params.y = startY + (event.rawY - downRawY).toInt()
                        mini?.let { windowManager.updateViewLayout(it, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(dragStart)
                    if (dragging) {
                        panelState = panelState.copy(miniX = params.x, miniY = params.y)
                        saveState()
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        maximize()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun beginPlacement() {
        removeView(placement)
        val view = object : View(this) {
            private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = dp(16).toFloat()
                textAlign = Paint.Align.CENTER
            }
            private val tint = Paint().apply { color = 0x4400A8FF }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), tint)
                canvas.drawText(
                    "Ketuk posisi target (tap ini tidak masuk ke game)",
                    width / 2f,
                    height / 2f,
                    hint,
                )
            }

            @SuppressLint("ClickableViewAccessibility")
            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    setTarget(event.rawX, event.rawY)
                    removeView(placement)
                    placement = null
                }
                return true
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        windowManager.addView(view, params)
        placement = view
    }

    private fun setTarget(x: Float, y: Float) {
        val point = clampToScreen(x, y)
        target = point
        targetText?.text = "target: ${point.x.toInt()}, ${point.y.toInt()}"
        statusText?.text = "backend: ${BackendManager.current()?.name ?: "-"}"
        updateCrosshair()
        Log.i(TAG, "overlay target ${point.x.toInt()},${point.y.toInt()}")
    }

    private fun updateDetection(preview: PreviewData?) {
        detectionText?.text = if (preview == null) {
            "deteksi: -"
        } else {
            val bar = preview.bar?.let {
                "box ${it.boxTop}-${it.boxBottom} ikan ${it.fishY ?: "-"}"
            } ?: "-"
            "deteksi: ${preview.state?.name ?: "-"}${if (preview.bite) " BITE" else ""} | $bar"
        }
    }

    private fun updateCrosshair() {
        val point = target ?: return
        val size = dp(72)
        val params = crosshairParams ?: WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        params.x = point.x.toInt() - size / 2
        params.y = point.y.toInt() - size / 2

        val existing = crosshair
        if (existing == null) {
            val view = CrosshairView(this)
            windowManager.addView(view, params)
            crosshair = view
            crosshairParams = params
        } else {
            windowManager.updateViewLayout(existing, params)
        }
    }

    private fun tapTarget() {
        val point = target ?: return missingTarget()
        val backend = BackendManager.current() ?: return missingBackend()
        backend.tap(point.x, point.y)
        statusText?.text = "tap ${point.x.toInt()},${point.y.toInt()} via ${backend.name}"
    }

    private fun holdTarget(durationMs: Long) {
        val point = target ?: return missingTarget()
        val backend = BackendManager.current() ?: return missingBackend()
        backend.down(point.x, point.y)
        handler.postDelayed({ backend.up() }, durationMs)
        statusText?.text = "tahan ${durationMs}ms di ${point.x.toInt()},${point.y.toInt()}"
    }

    private fun downTarget() {
        val point = target ?: return missingTarget()
        val backend = BackendManager.current() ?: return missingBackend()
        backend.down(point.x, point.y)
        statusText?.text = "DOWN ${point.x.toInt()},${point.y.toInt()}"
    }

    private fun upTarget() {
        val backend = BackendManager.current() ?: return missingBackend()
        backend.up()
        statusText?.text = "UP"
    }

    private fun missingTarget() {
        statusText?.text = "atur target dulu"
    }

    private fun missingBackend() {
        statusText?.text = "backend belum aktif"
    }

    private fun centerX(): Float = screenSize().first / 2f

    private fun centerY(): Float = screenSize().second / 2f

    private fun clampToScreen(x: Float, y: Float): PointF {
        val (width, height) = screenSize()
        return PointF(
            x.coerceIn(0f, (width - 1).toFloat()),
            y.coerceIn(0f, (height - 1).toFloat()),
        )
    }

    @Suppress("DEPRECATION")
    private fun screenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val size = Point()
            windowManager.defaultDisplay.getRealSize(size)
            size.x to size.y
        }
    }

    private fun removeView(view: View?) {
        if (view == null) return
        if (view === panel) panelAttached = false
        if (view === mini) miniAttached = false
        runCatching { windowManager.removeView(view) }
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Overlay tes input",
            NotificationManager.IMPORTANCE_LOW,
        )
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("FishBot tes input")
            .setContentText("Panel overlay aktif")
            .setOngoing(true)
            .build()

    private fun dp(value: Int): Int = (value * density).toInt()

    /** 56dp blue circle with the expand arrows from the style reference. */
    private inner class MiniButton(context: Context) : View(context) {
        private val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            colors = intArrayOf(0xFF3A92F0.toInt(), 0xFF0E4FB5.toInt())
            orientation = GradientDrawable.Orientation.LEFT_RIGHT
            setStroke((5 * density).toInt(), RING)
        }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3 * density
            strokeCap = Paint.Cap.ROUND
        }

        init {
            background = bg
            elevation = dp(4).toFloat()
            contentDescription = "Maximize"
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val inset = width * 0.30f
            val arm = width * 0.14f
            val gap = width * 0.08f
            // top-left
            canvas.drawLine(width / 2f - gap, height / 2f - gap, inset, inset, stroke)
            canvas.drawLine(inset, inset, inset + arm, inset, stroke)
            canvas.drawLine(inset, inset, inset, inset + arm, stroke)
            // bottom-right
            canvas.drawLine(width / 2f + gap, height / 2f + gap, width - inset, height - inset, stroke)
            canvas.drawLine(width - inset, height - inset, width - inset - arm, height - inset, stroke)
            canvas.drawLine(width - inset, height - inset, width - inset, height - inset - arm, stroke)
        }
    }

    private class CrosshairView(context: Context) : View(context) {
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 80, 80)
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 80, 80)
            style = Paint.Style.FILL
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = minOf(width, height) * 0.32f
            canvas.drawCircle(cx, cy, radius, stroke)
            canvas.drawLine(cx - radius * 1.4f, cy, cx + radius * 1.4f, cy, stroke)
            canvas.drawLine(cx, cy - radius * 1.4f, cx, cy + radius * 1.4f, stroke)
            canvas.drawCircle(cx, cy, 5f, fill)
        }
    }

    companion object {
        private const val TAG = "FishBot"
        private const val CHANNEL_ID = "fishbot_overlay"
        private const val NOTIFICATION_ID = 1

        private val CREAM = 0xFFFFF4DF.toInt()
        private val RING = 0xFFFBF1DC.toInt()
        private val INK = 0xFF4A3524.toInt()
        private val SAND = 0xFFF3E2BD.toInt()
        private val CHIP = 0xFFFFE9A8.toInt()
        private val CHIP_OK = 0xFFCDEFC8.toInt()
    }
}
