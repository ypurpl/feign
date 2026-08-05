package purpl.feign.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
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
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Floating joystick overlay ("display over other apps"), shown ONLY while mocking is active
 * AND the joystick master switch is on AND the user granted SYSTEM_ALERT_WINDOW.
 * Hosted by the mock foreground service; nudges call the same engine as the in-app dock.
 */
@Singleton
class JoystickOverlay @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engine: MockEngine,
    private val settings: SettingsRepository,
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile private var step = 0.0005
    private var view: View? = null
    private var params: WindowManager.LayoutParams? = null

    fun hasPermission(): Boolean = Settings.canDrawOverlays(context)

    init {
        scope.launch {
            settings.settings.collect { prefs -> step = prefs.joystickStepDegrees }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (view != null) return
        val v = buildView()

        val gravityTop = (200.dp()).toInt()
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
            y = gravityTop
        }

        windowManager.addView(v, lp)
        view = v
        params = lp
        attachDrag(v, lp)
    }

    fun hide() {
        view?.let { runCatching { windowManager.removeView(it) } }
        view = null
        params = null
    }

    private fun attachDrag(v: View, lp: WindowManager.LayoutParams) {
        var startX = 0; var startY = 0
        var touchX = 0f; var touchY = 0f
        v.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x; startY = lp.y
                    touchX = event.rawX; touchY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    lp.x = startX + dx
                    lp.y = startY + dy
                    runCatching { windowManager.updateViewLayout(view, lp) }
                    false
                }
                else -> false
            }
        }
    }

    private fun buildView(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8.dp(), 8.dp(), 8.dp(), 8.dp())
            background = rounded(0xE01D1D1D.toInt(), 24f)
        }
        root.addView(label("Joystick"))
        val mid = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        mid.addView(button("\u25C0") { engine.nudge(0.0, -step) }) // left
        mid.addView(button("\u25BC") { engine.nudge(-step, 0.0) }) // down
        mid.addView(button("\u25B2") { engine.nudge(step, 0.0) }) // up
        mid.addView(button("\u25B6") { engine.nudge(0.0, step) }) // right
        root.addView(mid)
        root.addView(button("Hide") { hide() })
        return root
    }

    private fun label(text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(0xFFDDDDDD.toInt())
        gravity = Gravity.CENTER
    }

    private fun button(text: String, onClick: () -> Unit): Button =
        Button(context).apply {
            this.text = text
            setOnClickListener { onClick() }
            setPadding(12.dp(), 4.dp(), 12.dp(), 4.dp())
        }

    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

    private fun Float.dp(): Int = (this * context.resources.displayMetrics.density).toInt()
    private fun Int.dp(): Int = (this * context.resources.displayMetrics.density).toInt()
}
