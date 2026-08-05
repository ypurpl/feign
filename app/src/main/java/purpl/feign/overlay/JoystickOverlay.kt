package purpl.feign.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import purpl.feign.core.engine.MockEngine
import purpl.feign.data.settings.SettingsRepository
import kotlin.math.roundToInt
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Compact floating joystick overlay ("display over other apps") in a d-pad cross shape,
 * with hold-to-repeat nudges and a step-size control. Shown ONLY while mocking is active
 * AND the joystick master switch is on AND the user granted SYSTEM_ALERT_WINDOW.
 * Hosted by the mock foreground service; nudges call the same engine as everywhere.
 */
@Singleton
class JoystickOverlay @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engine: MockEngine,
    private val settings: SettingsRepository,
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var units = 1 // 1 unit = 50 m; +/- steps adjust this
    private var view: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var repeatRunnable: Runnable? = null
    private var stepLabelView: TextView? = null

    private val stepMetres: Double get() = units * 50.0

    fun hasPermission(): Boolean = Settings.canDrawOverlays(context)

    init {
        scope.launch {
            settings.settings.collect { prefs ->
                val m = prefs.joystickStepDegrees * 111_000.0
                units = (m / 50.0).roundToInt().coerceAtLeast(1)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (view != null) return
        val root = buildView()

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 16.dp()
            y = 160.dp()
        }

        windowManager.addView(root, lp)
        view = root
        params = lp
        attachDrag(root, lp)
    }

    fun hide() {
        stopRepeat()
        view?.let { runCatching { windowManager.removeView(it) } }
        view = null
        params = null
    }

    private fun attachDrag(container: View, lp: WindowManager.LayoutParams) {
        var startX = 0; var startY = 0
        var touchX = 0f; var touchY = 0f
        var dragging = false
        container.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x; startY = lp.y
                    touchX = event.rawX; touchY = event.rawY
                    dragging = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (event.pointerCount == 1) {
                        val dx = (event.rawX - touchX).toInt()
                        val dy = (event.rawY - touchY).toInt()
                        if (dragging || kotlin.math.abs(dx) > 12 || kotlin.math.abs(dy) > 12) {
                            dragging = true
                            lp.x = startX + dx
                            lp.y = startY + dy
                            runCatching { windowManager.updateViewLayout(view, lp) }
                        }
                    }
                    true
                }
                else -> dragging = false
            }
            false
        }
    }

    // ---- hold-to-repeat ----
    private fun beginRepeat(move: () -> Unit) {
        stopRepeat()
        move()
        val r = object : Runnable {
            override fun run() {
                move()
                handler.postDelayed(this, 180L)
            }
        }
        repeatRunnable = r
        handler.postDelayed(r, 180L)
    }

    private fun stopRepeat() {
        repeatRunnable?.let { handler.removeCallbacks(it) }
        repeatRunnable = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun dirButton(text: String, onMove: () -> Unit): Button =
        Button(context).apply {
            this.text = text
            setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { beginRepeat(onMove); true }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { stopRepeat(); true }
                    else -> true
                }
            }
            layoutParams = LinearLayout.LayoutParams(btn(), btn())
            setPadding(0, 0, 0, 0)
        }

    private fun actButton(text: String, onClick: () -> Unit): Button =
        Button(context).apply {
            this.text = text
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(btn(), btn())
            setPadding(0, 0, 0, 0)
        }

    private fun stepButton(text: String, onClick: () -> Unit): Button =
        Button(context).apply {
            this.text = text
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(stepBtn(), stepBtn())
            setPadding(0, 0, 0, 0)
        }

    private fun buildView(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(10.dp(), 10.dp(), 10.dp(), 10.dp())
            background = rounded(0xE01D1D1D.toInt(), 24f)
        }

        val gap = btn() // spacer = button width so columns align

        // D-pad cross
        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(spacer(gap))
            addView(dirButton("▲") { nudgeUp() })
            addView(spacer(gap))
        })
        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(dirButton("◀") { nudgeLeft() })
            addView(actButton("✕") { hide() })
            addView(dirButton("▶") { nudgeRight() })
        })
        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(spacer(gap))
            addView(dirButton("▼") { nudgeDown() })
            addView(spacer(gap))
        })

        // Step-size control: [−]  metres  [+]
        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(stepButton("−") { changeStep(-1) })
            addView(stepLabel(), LinearLayout.LayoutParams(stepBtn(), stepBtn()))
            addView(stepButton("+") { changeStep(+1) })
        })
        return root
    }

    private fun spacer(size: Int): View = View(context).apply { layoutParams = LinearLayout.LayoutParams(size, size) }

    private fun stepLabel(): TextView = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextColor(0xFFDDDDDD.toInt())
        layoutParams = LinearLayout.LayoutParams(stepBtn(), stepBtn())
        stepLabelView = this
        text = stepText()
    }

    private fun stepText(): String {
        val m = (units * 50.0).roundToInt()
        return if (m >= 1000) {
            val km = m / 1000.0
            if (km == km.toInt().toDouble()) "${km.toInt()}km" else "%.1fkm".format(km)
        } else "${m}m"
    }

    private fun updateStepLabel() {
        stepLabelView?.text = stepText()
    }

    private fun changeStep(delta: Int) {
        units = (units + delta).coerceIn(1, 200)
        updateStepLabel()
        scope.launch { settings.setJoystickStep(units * 50.0 / 111_000.0) }
    }

    private fun nudgeUp() = engine.nudge(stepMetres / 111_000.0, 0.0)
    private fun nudgeDown() = engine.nudge(-stepMetres / 111_000.0, 0.0)
    private fun nudgeLeft() = engine.nudge(0.0, -stepMetres / 111_000.0)
    private fun nudgeRight() = engine.nudge(0.0, stepMetres / 111_000.0)

    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

    private fun btn(): Int = 48.dp()
    private fun stepBtn(): Int = 40.dp()
    private fun Float.dp(): Int = (this * context.resources.displayMetrics.density).toInt()
    private fun Int.dp(): Int = (this * context.resources.displayMetrics.density).toInt()
}
