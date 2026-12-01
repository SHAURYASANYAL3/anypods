package me.anypods.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import me.anypods.app.R
import me.anypods.app.anc.NoiseControlManager
import me.anypods.app.anc.NoiseMode
import me.anypods.app.bluetooth.BluetoothTracker
import me.anypods.app.model.PodModelManager

/**
 * Dynamic Island — iPhone-style morphing pill overlay.
 *
 * Collapsed: compact pill with device dot, model name and battery %.
 * Expanded (tap): springs open into a card with battery rows, live media title,
 * and three ANC mode buttons.
 *
 * Animation is real spring physics via androidx.dynamicanimation (same feel as the
 * Windows Dynamic Island project: snappy overshoot on expand, soft settle on collapse).
 * Drag vertically to reposition; position persists.
 */
object DynamicIslandOverlay {

    private const val PREFS = "anypods_island"
    private const val KEY_Y = "island_y"
    private const val KEY_ENABLED = "island_enabled"

    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var pillView: LinearLayout? = null
    private var expandedContent: LinearLayout? = null
    private var isShowing = false
    private var isExpanded = false
    private var isAnimating = false

    private val handler = Handler(Looper.getMainLooper())
    private var prefs: SharedPreferences? = null

    // Collapsed views
    private var dotView: View? = null
    private var titleView: TextView? = null
    private var batteryView: TextView? = null

    // Expanded views
    private var mediaRow: LinearLayout? = null
    private var mediaTitle: TextView? = null
    private var mediaArtist: TextView? = null
    private var battRow: TextView? = null
    private var ancButtons: List<TextView> = emptyList()

    private var widthAnim: SpringAnimation? = null
    private var heightAnim: SpringAnimation? = null

    private val collapsedWidthDp = 118f
    private val expandedWidthDp = 328f
    private val collapsedHeightDp = 34f
    private val expandedHeightDp = 210f

    fun isEnabled(): Boolean = isShowing

    // The window's own layout params — width/height springs mutate these directly,
    // because overlay windows resize through WindowManager, not view.layoutParams.
    private var windowParams: WindowManager.LayoutParams? = null

    /** Animates window width via the spring engine. */
    private fun viewWidthProperty(view: LinearLayout) = object : FloatPropertyCompat<LinearLayout>("islandWidth") {
        override fun getValue(view: LinearLayout): Float = windowParams?.width?.toFloat() ?: view.measuredWidth.toFloat()
        override fun setValue(view: LinearLayout, value: Float) {
            val p = windowParams ?: return
            p.width = value.toInt().coerceAtLeast(1)
            try { windowManager?.updateViewLayout(view, p) } catch (_: Exception) {}
        }
    }

    /** Animates window height via the spring engine. */
    private fun viewHeightProperty(view: LinearLayout) = object : FloatPropertyCompat<LinearLayout>("islandHeight") {
        override fun getValue(view: LinearLayout): Float = windowParams?.height?.toFloat() ?: view.measuredHeight.toFloat()
        override fun setValue(view: LinearLayout, value: Float) {
            val p = windowParams ?: return
            p.height = value.toInt().coerceAtLeast(1)
            try { windowManager?.updateViewLayout(view, p) } catch (_: Exception) {}
        }
    }

    private fun dp(context: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics).toInt()

    @SuppressLint("ClickableViewAccessibility", "InflateParams")
    fun show(context: Context) {
        handler.post {
            if (isShowing) return@post
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) return@post

            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            windowManager = wm
            prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

            val density = context.resources.displayMetrics.density

            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                // True black island with soft border, like the iPhone notch silhouette
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#0A0A0C"))
                    setStroke(dp(context, 1f), Color.parseColor("#2A2A30"))
                }
                elevation = dp(context, 6f).toFloat()
            }
            rootView = root

            // ---------- Collapsed pill row ----------
            val pill = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(context, 12f), dp(context, 7f), dp(context, 12f), dp(context, 7f))
            }
            pillView = pill

            val dot = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(context, 7f), dp(context, 7f)).apply {
                    marginEnd = dp(context, 6f)
                }
                setBackgroundResource(R.drawable.island_dot_green)
            }
            dotView = dot
            pill.addView(dot)

            val title = TextView(context).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                text = "AnyPods"
            }
            titleView = title
            pill.addView(title)

            val batt = TextView(context).apply {
                setTextColor(Color.parseColor("#30D158"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                text = "100%"
            }
            batteryView = batt
            pill.addView(batt)

            root.addView(pill)

            // ---------- Expanded content ----------
            val expandedBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                setPadding(dp(context, 16f), dp(context, 10f), dp(context, 16f), dp(context, 14f))
            }
            expandedContent = expandedBox

            // Device status line
            val statusLine = TextView(context).apply {
                setTextColor(Color.parseColor("#EBEBF5"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            }
            battRow = statusLine
            expandedBox.addView(statusLine)

            // Media block (visible only when something is playing)
            val mediaBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
            }
            mediaRow = mediaBox
            val mTitle = TextView(context).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                maxLines = 1
            }
            mediaTitle = mTitle
            val mArtist = TextView(context).apply {
                setTextColor(Color.parseColor("#9E9EA8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                maxLines = 1
            }
            mediaArtist = mArtist
            mediaBox.addView(mTitle)
            mediaBox.addView(mArtist)
            expandedBox.addView(mediaBox)

            // ANC buttons row
            val btnRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            val modes = listOf(
                Triple("Noise", NoiseMode.NOISE_CANCELLATION, "#0A84FF"),
                Triple("Off", NoiseMode.OFF, "#48484E"),
                Triple("Transp", NoiseMode.TRANSPARENCY, "#30D158")
            )
            ancButtons = modes.map { (label, mode, colorHex) ->
                val btn = TextView(context).apply {
                    text = label
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor(colorHex))
                    }
                    // tag holds the mode + views for highlight refresh
                    tag = mode
                }
                btn.layoutParams = LinearLayout.LayoutParams(dp(context, 52f), dp(context, 52f)).apply {
                    marginEnd = dp(context, 10f)
                    marginStart = if (label == "Noise") 0 else dp(context, 0f)
                }
                btn.setOnClickListener {
                    NoiseControlManager.setMode(context, mode)
                    refreshAncHighlight()
                }
                btnRow.addView(btn)
                btn
            }
            expandedBox.addView(btnRow)
            root.addView(expandedBox)

            val state = BluetoothTracker.earbudState.value
            val model = PodModelManager.getModelById(state.modelId)

            // Window params: pinned top-center, sized to the collapsed pill so the
            // width/height springs have a concrete starting point.
            val params = WindowManager.LayoutParams(
                dp(context, collapsedWidthDp),
                dp(context, collapsedHeightDp),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = prefs?.getInt(KEY_Y, dp(context, 12f)) ?: dp(context, 12f)
            }
            windowParams = params

            // ---------- Gestures: tap to expand, drag to reposition ----------
            // Touch listener consumes everything so taps never fall through to the app below.
            var touchStartY = 0f
            var touchStartX = 0f
            var initialY = 0
            var isDragging = false

            root.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        touchStartY = event.rawY
                        touchStartX = event.rawX
                        initialY = params.y
                        isDragging = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val deltaY = (event.rawY - touchStartY).toInt()
                        if (kotlin.math.abs(deltaY) > dp(context, 8f)) {
                            isDragging = true
                            params.y = (initialY + deltaY).coerceAtLeast(0)
                            try { wm.updateViewLayout(root, params) } catch (_: Exception) {}
                            true
                        } else true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (isDragging) {
                            prefs?.edit()?.putInt(KEY_Y, params.y)?.apply()
                        } else {
                            toggleExpanded(context, wm, root, params)
                        }
                        true
                    }
                    else -> true
                }
            }

            try {
                wm.addView(root, params)
                isShowing = true
                prefs?.edit()?.putBoolean(KEY_ENABLED, true)?.apply()
                // Pop-in animation: scale from 0 with overshoot
                root.scaleX = 0.2f
                root.scaleY = 0.2f
                root.alpha = 0f
                root.animate().scaleX(1f).scaleY(1f).alpha(1f)
                    .setDuration(320L)
                    .setInterpolator(OvershootInterpolator(1.6f))
                    .start()
                refresh()
                startLiveRefresh()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /** Whether the user last left the island enabled (persists across restarts). */
    fun isWantedOn(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    private fun toggleExpanded(
        context: Context,
        wm: WindowManager,
        root: LinearLayout,
        params: WindowManager.LayoutParams
    ) {
        if (isAnimating) return
        isAnimating = true
        isExpanded = !isExpanded

        val targetW = dp(context, if (isExpanded) expandedWidthDp else collapsedWidthDp)
        val targetH = dp(context, if (isExpanded) expandedHeightDp else collapsedHeightDp)

        if (isExpanded) {
            expandedContent?.visibility = View.VISIBLE
            expandedContent?.alpha = 0f
            expandedContent?.animate()?.alpha(1f)?.setStartDelay(90L)?.setDuration(180L)?.start()
        }

        // Width spring — snappy with slight overshoot (iOS-like)
        widthAnim?.cancel()
        widthAnim = SpringAnimation(root, viewWidthProperty(root), targetW.toFloat()).apply {
            setMinimumVisibleChange(1f)
            spring = SpringForce(targetW.toFloat()).apply {
                stiffness = if (isExpanded) SpringForce.STIFFNESS_LOW else SpringForce.STIFFNESS_MEDIUM
                dampingRatio = if (isExpanded) SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY else SpringForce.DAMPING_RATIO_NO_BOUNCY
            }
            addEndListener { _, canceled, _, _ ->
                if (!canceled) {
                    if (!isExpanded) expandedContent?.visibility = View.GONE
                    isAnimating = false
                }
            }
            start()
        }

        // Height spring — slightly softer
        heightAnim?.cancel()
        heightAnim = SpringAnimation(root, viewHeightProperty(root), targetH.toFloat()).apply {
            setMinimumVisibleChange(1f)
            spring = SpringForce(targetH.toFloat()).apply {
                stiffness = if (isExpanded) SpringForce.STIFFNESS_LOW * 1.4f else SpringForce.STIFFNESS_MEDIUM
                dampingRatio = if (isExpanded) SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY else SpringForce.DAMPING_RATIO_NO_BOUNCY
            }
            start()
        }

        // Keep gravity centered so the pill morphs symmetrically around the camera hole
        params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        try { wm.updateViewLayout(root, params) } catch (_: Exception) {}

        refreshAncHighlight()
    }

    private fun refreshAncHighlight() {
        val current = NoiseControlManager.currentMode.value
        ancButtons.forEach { btn ->
            val selected = btn.tag == current
            (btn.background as? GradientDrawable)?.setStroke(
                if (selected) 3 else 0,
                Color.WHITE
            )
            btn.alpha = if (selected) 1f else 0.55f
        }
    }

    /**
     * Live content refresh driven by state flows. Cheap: only text updates.
     */
    fun refresh() {
        handler.post {
            val root = rootView ?: return@post
            val state = BluetoothTracker.earbudState.value
            val model = PodModelManager.getModelById(state.modelId)
            val connected = state.isConnected

            (dotView?.background as? GradientDrawable)?.let {
                it.setColor(if (connected) Color.parseColor("#30D158") else Color.parseColor("#FF453A"))
            }
            titleView?.text = if (connected) model.name else "AnyPods"

            val anyBatt = listOf(state.leftBattery, state.rightBattery, state.caseBattery).maxOrNull() ?: -1
            val battText = when {
                !connected -> ""
                anyBatt < 0 -> ""
                else -> "$anyBatt%"
            }
            batteryView?.text = battText
            batteryView?.setTextColor(
                when {
                    anyBatt in 1..15 -> Color.parseColor("#FF453A")
                    else -> Color.parseColor("#30D158")
                }
            )

            // Expanded content
            battRow?.text = when {
                connected && state.isLeftCharging -> "⚡ Charging • $anyBatt%"
                connected -> "${model.name}  •  L ${if (state.leftBattery >= 0) "${state.leftBattery}%" else "–"}   R ${if (state.rightBattery >= 0) "${state.rightBattery}%" else "–"}   Case ${if (state.caseBattery >= 0) "${state.caseBattery}%" else "–"}"
                else -> "No earbuds connected"
            }

            val np = MediaIslandBus.nowPlaying.value
            if (np != null && np.first.isNotBlank()) {
                mediaRow?.visibility = View.VISIBLE
                mediaTitle?.text = "♫ ${np.first}"
                mediaArtist?.text = np.second
            } else {
                mediaRow?.visibility = View.GONE
            }

            if (isExpanded) refreshAncHighlight()
        }
    }

    private var refreshRunnable: Runnable? = null

    private fun startLiveRefresh() {
        refreshRunnable?.let { handler.removeCallbacks(it) }
        val r = object : Runnable {
            override fun run() {
                if (!isShowing) return
                refresh()
                handler.postDelayed(this, 1000L)
            }
        }
        refreshRunnable = r
        handler.postDelayed(r, 1000L)
    }

    fun hide() {
        handler.post {
            val root = rootView ?: return@post
            root.animate().alpha(0f).scaleX(0.3f).scaleY(0.3f)
                .setDuration(200L)
                .withEndAction {
                    try { windowManager?.removeView(root) } catch (_: Exception) {}
                    rootView = null
                    pillView = null
                    expandedContent = null
                    isShowing = false
                    isExpanded = false
                    isAnimating = false
                    widthAnim?.cancel()
                    heightAnim?.cancel()
                    prefs?.edit()?.putBoolean(KEY_ENABLED, false)?.apply()
                }
                .start()
        }
    }
}
