package com.example.overlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ExecutionStatus
import com.example.data.RuntimeSnapshot
import com.example.runtime.X140NRuntimeController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

class OverlayControlService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var controller: X140NRuntimeController
    private lateinit var windowManager: WindowManager

    private var rootContainer: FrameLayout? = null
    private var bubbleView: FrameLayout? = null
    private var bubbleRingDrawable: GradientDrawable? = null
    private var bubbleStatusDot: View? = null
    private var panelView: LinearLayout? = null
    private var statusBadge: TextView? = null
    private var statusDot: View? = null
    private var masterSwitch: Switch? = null
    private var targetText: TextView? = null
    private var scriptText: TextView? = null
    private var messageText: TextView? = null
    private var startBtn: Button? = null
    private var stopBtn: Button? = null
    private var suppressSwitchCallback = false

    private var isPanelExpanded = false
    private lateinit var layoutParams: WindowManager.LayoutParams

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        controller = X140NRuntimeController.getInstance(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                controller.stopActiveScript("Overlay closed")
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_SCRIPT -> {
                controller.stopActiveScript("Stopped from notification")
                return START_STICKY
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            controller.setOverlayRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification(controller.runtime.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (rootContainer == null) {
            attachOverlay()
            controller.setOverlayRunning(true)
            serviceScope.launch {
                val prefs = controller.preferences.prefs.first()
                layoutParams.x = prefs.overlayX.coerceAtLeast(8)
                layoutParams.y = prefs.overlayY.coerceAtLeast(80)
                rootContainer?.let { runCatching { windowManager.updateViewLayout(it, layoutParams) } }
            }
            serviceScope.launch {
                controller.runtime.collectLatest { snapshot ->
                    renderSnapshot(snapshot)
                    updateNotification(snapshot)
                }
            }
        }
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility", "UseSwitchCompatOrMaterialCode")
    private fun attachOverlay() {
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(160)
        }

        val root = FrameLayout(this)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }

        // Movable Floating Control Button
        val bubble = FrameLayout(this).apply {
            contentDescription = getString(R.string.cd_floating_icon)
            val ring = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(COLOR_VOID)
                setStroke(dp(2), COLOR_NEON_GREEN)
            }
            bubbleRingDrawable = ring
            background = ring
            elevation = dp(8).toFloat()

            val icon = ImageView(this@OverlayControlService).apply {
                setImageResource(R.drawable.ic_x140n_fg_1797997190766)
                scaleType = ImageView.ScaleType.CENTER_CROP
                setPadding(dp(7), dp(7), dp(7), dp(7))
            }
            addView(icon, FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER))

            val dot = View(this@OverlayControlService).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(COLOR_MUTED)
                    setStroke(dp(1), COLOR_VOID)
                }
            }
            bubbleStatusDot = dot
            addView(
                dot,
                FrameLayout.LayoutParams(dp(12), dp(12), Gravity.TOP or Gravity.END).apply {
                    topMargin = dp(4)
                    marginEnd = dp(4)
                }
            )
        }
        bubbleView = bubble
        attachDragAndClick(bubble)

        // Compact Control Panel (separate from script editor; NO verbose script output)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(12), dp(10), dp(12), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(COLOR_PANEL)
                setStroke(dp(1), COLOR_BORDER)
            }
            elevation = dp(12).toFloat()
        }

        // Header Row
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "X140N"
            setTextColor(COLOR_NEON_GREEN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(COLOR_MUTED)
            }
        }
        statusDot = dot
        val badge = TextView(this).apply {
            text = "STOPPED"
            setTextColor(COLOR_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(6), 0, 0, 0)
        }
        statusBadge = badge

        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)))
        header.addView(badge)
        panel.addView(header)

        // ON/OFF Toggle Row
        val toggleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(6))
        }
        val toggleLabel = TextView(this).apply {
            text = "ENGINE"
            setTextColor(COLOR_TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val sw = Switch(this).apply {
            minHeight = dp(48)
            isChecked = controller.runtime.value.masterEnabled
            setOnCheckedChangeListener { _, checked ->
                if (!suppressSwitchCallback) {
                    controller.setMasterEnabled(checked)
                }
            }
        }
        masterSwitch = sw
        toggleRow.addView(toggleLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        toggleRow.addView(sw)
        panel.addView(toggleRow)

        // Target label chip
        val target = TextView(this).apply {
            setTextColor(COLOR_TEAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, 0, 0, dp(4))
        }
        targetText = target
        panel.addView(target)

        // Script selector row (tap to cycle loaded scripts)
        val scriptRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            minimumHeight = dp(44)
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(COLOR_ELEVATED)
                setStroke(dp(1), COLOR_BORDER)
            }
            setOnClickListener { controller.cycleLoadedScript() }
        }
        val scriptLabel = TextView(this).apply {
            text = "No script"
            setTextColor(COLOR_TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        scriptText = scriptLabel
        val cycleHint = TextView(this).apply {
            text = "NEXT ›"
            setTextColor(COLOR_NEON_GREEN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(6), 0, 0, 0)
        }
        scriptRow.addView(scriptLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        scriptRow.addView(cycleHint)
        panel.addView(scriptRow)

        // Compact single-line status/error bar (NO verbose script logs)
        val msg = TextView(this).apply {
            text = "Sandbox idle"
            setTextColor(COLOR_TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, dp(8))
        }
        messageText = msg
        panel.addView(msg)

        // START / STOP Row
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val start = Button(this).apply {
            text = "START"
            isAllCaps = true
            setTextColor(COLOR_VOID)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            minimumHeight = dp(40)
            setPadding(dp(8), 0, dp(8), 0)
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(COLOR_NEON_GREEN)
            }
            setOnClickListener { controller.startActiveScript() }
        }
        startBtn = start

        val stop = Button(this).apply {
            text = "STOP"
            isAllCaps = true
            setTextColor(COLOR_CRIMSON)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            minimumHeight = dp(40)
            setPadding(dp(8), 0, dp(8), 0)
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(COLOR_CRIMSON_BG)
                setStroke(dp(1), COLOR_CRIMSON)
            }
            setOnClickListener { controller.stopActiveScript("Stopped via overlay") }
        }
        stopBtn = stop

        actionRow.addView(start, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(6) })
        actionRow.addView(stop, LinearLayout.LayoutParams(0, dp(40), 1f))
        panel.addView(actionRow)

        // Utility Row (Open Console / Close Overlay)
        val utilRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        val openBtn = TextView(this).apply {
            text = "OPEN APP"
            gravity = Gravity.CENTER
            minimumHeight = dp(36)
            setTextColor(COLOR_TEAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setOnClickListener {
                startActivity(
                    Intent(this@OverlayControlService, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                )
                togglePanel(false)
            }
        }
        val hideBtn = TextView(this).apply {
            text = "CLOSE"
            gravity = Gravity.CENTER
            minimumHeight = dp(36)
            setTextColor(COLOR_TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setOnClickListener { stopSelf() }
        }
        utilRow.addView(openBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        utilRow.addView(hideBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(utilRow)

        panelView = panel

        row.addView(bubble, LinearLayout.LayoutParams(dp(54), dp(54)))
        row.addView(panel, LinearLayout.LayoutParams(dp(224), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(8)
        })
        root.addView(row)
        rootContainer = root

        runCatching { windowManager.addView(root, layoutParams) }
            .onFailure {
                controller.setOverlayRunning(false)
                stopSelf()
            }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragAndClick(view: View) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        moved = true
                        layoutParams.x = (initialX + dx).coerceAtLeast(0)
                        layoutParams.y = (initialY + dy).coerceAtLeast(0)
                        rootContainer?.let { runCatching { windowManager.updateViewLayout(it, layoutParams) } }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        togglePanel(!isPanelExpanded)
                    } else {
                        val savedX = layoutParams.x
                        val savedY = layoutParams.y
                        serviceScope.launch { controller.preferences.setOverlayPosition(savedX, savedY) }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun togglePanel(expand: Boolean) {
        isPanelExpanded = expand
        panelView?.visibility = if (expand) View.VISIBLE else View.GONE
        rootContainer?.let { runCatching { windowManager.updateViewLayout(it, layoutParams) } }
    }

    private fun renderSnapshot(s: RuntimeSnapshot) {
        val isRunning = s.status == ExecutionStatus.RUNNING
        val statusColor = when (s.status) {
            ExecutionStatus.RUNNING -> COLOR_NEON_GREEN
            ExecutionStatus.COMPLETED -> COLOR_TEAL
            ExecutionStatus.ERROR -> COLOR_CRIMSON
            ExecutionStatus.STOPPED -> if (s.masterEnabled) COLOR_MUTED else COLOR_AMBER
        }

        statusBadge?.text = s.status.label
        statusBadge?.setTextColor(statusColor)
        (statusDot?.background as? GradientDrawable)?.setColor(statusColor)
        (bubbleStatusDot?.background as? GradientDrawable)?.setColor(statusColor)
        bubbleRingDrawable?.setStroke(dp(2), if (isRunning) COLOR_NEON_GREEN else if (s.lastError != null) COLOR_CRIMSON else COLOR_BORDER_GLOW_DIM)

        suppressSwitchCallback = true
        masterSwitch?.isChecked = s.masterEnabled
        suppressSwitchCallback = false

        targetText?.text = "TARGET: ${s.selectedPackage}"
        scriptText?.text = s.activeScriptName ?: "No script loaded"

        if (s.lastError != null) {
            messageText?.text = "ERR: ${s.lastError}"
            messageText?.setTextColor(COLOR_CRIMSON)
        } else {
            messageText?.text = s.statusMessage
            messageText?.setTextColor(if (isRunning) COLOR_NEON_GREEN else COLOR_TEXT_SECONDARY)
        }

        startBtn?.alpha = if (s.masterEnabled && !isRunning) 1f else 0.45f
        stopBtn?.alpha = if (isRunning) 1f else 0.6f
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.overlay_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.overlay_channel_description)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(snapshot: RuntimeSnapshot): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, OverlayControlService::class.java).apply { action = ACTION_STOP_SERVICE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val contentText = if (snapshot.status == ExecutionStatus.RUNNING) {
            getString(R.string.overlay_notification_running)
        } else {
            getString(R.string.overlay_notification_stopped)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.overlay_action_open), openIntent)
            .addAction(0, getString(R.string.overlay_action_stop), stopIntent)
            .build()
    }

    private fun updateNotification(snapshot: RuntimeSnapshot) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(snapshot))
    }

    override fun onDestroy() {
        controller.setOverlayRunning(false)
        rootContainer?.let { runCatching { windowManager.removeView(it) } }
        rootContainer = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    companion object {
        const val CHANNEL_ID = "x140n_overlay_channel"
        const val NOTIFICATION_ID = 1401
        const val ACTION_START_SERVICE = "com.x140n.injector.ACTION_START_OVERLAY"
        const val ACTION_STOP_SERVICE = "com.x140n.injector.ACTION_STOP_OVERLAY"
        const val ACTION_STOP_SCRIPT = "com.x140n.injector.ACTION_STOP_SCRIPT"

        private val COLOR_VOID = Color.parseColor("#070A08")
        private val COLOR_PANEL = Color.parseColor("#F2101613")
        private val COLOR_ELEVATED = Color.parseColor("#161E19")
        private val COLOR_BORDER = Color.parseColor("#2A4234")
        private val COLOR_BORDER_GLOW_DIM = Color.parseColor("#00AA55")
        private val COLOR_NEON_GREEN = Color.parseColor("#00FF7F")
        private val COLOR_TEAL = Color.parseColor("#00E5B0")
        private val COLOR_AMBER = Color.parseColor("#FFB300")
        private val COLOR_CRIMSON = Color.parseColor("#FF3B5C")
        private val COLOR_CRIMSON_BG = Color.parseColor("#380C15")
        private val COLOR_TEXT_PRIMARY = Color.parseColor("#E8F7EE")
        private val COLOR_TEXT_SECONDARY = Color.parseColor("#8CA696")
        private val COLOR_MUTED = Color.parseColor("#5C7566")

        fun start(context: Context) {
            val intent = Intent(context, OverlayControlService::class.java).apply {
                action = ACTION_START_SERVICE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayControlService::class.java))
        }
    }
}
