package purpl.feign.overlay

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import purpl.feign.R
import purpl.feign.core.engine.MockEngine
import purpl.feign.data.settings.PaletteMode
import purpl.feign.data.settings.SettingsRepository
import purpl.feign.data.settings.ThemeMode
import kotlin.math.roundToInt
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Compact floating joystick overlay ("display over other apps"): a d-pad cross with
 * hold-to-repeat nudges, a close button in the middle and a step-size control,
 * wrapped in an Expressive rounded card (M3 container colors, 28dp radius, soft
 * elevation). Shown ONLY while mocking is active AND the joystick master switch is
 * on AND the user granted SYSTEM_ALERT_WINDOW. Hosted by the mock foreground
 * service; nudges call the same engine as everywhere.
 *
 * Colors: the overlay is plain Views (no Compose), but the Material 3 dynamic-color
 * functions are ordinary Kotlin — `dynamicLight/DarkColorScheme(context)` — so it
 * resolves the *same* scheme as the app theme. When the user picks the curated Feign
 * palette (a Compose-only concept), the matching roles are mirrored here from the
 * same hex values as `ui/theme/Theme.kt`.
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

    @Volatile private var stepM = 55 // metres moved per nudge (min 1)
    @Volatile private var themeMode = ThemeMode.SYSTEM
    @Volatile private var palette = PaletteMode.DYNAMIC
    private var view: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var repeatRunnable: Runnable? = null
    private var stepLabelView: TextView? = null

    /** Per-view restyle lambdas, registered by [buildView]; replayed on palette change. */
    private val styleAppliers = mutableListOf<(OverlayColors) -> Unit>()

    private data class OverlayColors(
        val container: Int,
        val border: Int,
        val button: Int,
        val buttonIcon: Int,
        val center: Int,
        val onCenter: Int,
        val label: Int,
        val ripple: Int,
    )

    fun hasPermission(): Boolean = Settings.canDrawOverlays(context)

    init {
        scope.launch {
            settings.settings.collect { prefs ->
                val m = prefs.joystickStepDegrees * 111_000.0
                stepM = m.roundToInt().coerceIn(1, 10000)
                themeMode = prefs.themeMode
                palette = prefs.palette
                // Palette/theme changed while the overlay is up → restyle in place.
                view?.let { restyle() }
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
        styleAppliers.clear()
        stepLabelView = null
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

    // ---- construction ----

    @SuppressLint("ClickableViewAccessibility")
    private fun buildView(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(12.dp(), 12.dp(), 12.dp(), 12.dp())
            elevation = 8.dp().toFloat() // soft shadow under the card
        }
        val rootBg = GradientDrawable().apply { cornerRadius = 28f }
        root.background = rootBg
        styleAppliers += { c ->
            rootBg.setColor(c.container)
            rootBg.setStroke(1.dp(), c.border)
        }

        val gap = dirSize() // spacer = direction-button size so columns align

        // D-pad cross.
        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(spacer(gap))
            addView(dirButton(arrowRotation = 90f) { nudgeUp() })
            addView(spacer(gap))
        })
        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(dirButton(arrowRotation = 0f) { nudgeLeft() })
            addView(centerButton { hide() })
            addView(dirButton(arrowRotation = 180f) { nudgeRight() })
        })
        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(spacer(gap))
            addView(dirButton(arrowRotation = 270f) { nudgeDown() })
            addView(spacer(gap))
        })

        // Step-size control: [−]  metres  [+]
        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = 10.dp() }
            addView(stepButton("−") { changeStep(-1) })
            addView(stepLabel(), LinearLayout.LayoutParams(0, stepSize(), 1f))
            addView(stepButton("+") { changeStep(+1) })
        })

        restyle()
        return root
    }

    private fun restyle() {
        val colors = resolveColors()
        styleAppliers.forEach { it(colors) }
    }

    /** Direction button: circular tonal surface + rotated arrow icon, hold to repeat. */
    private fun dirButton(arrowRotation: Float, onMove: () -> Unit): View {
        val size = dirSize()
        val bg = GradientDrawable().apply { shape = GradientDrawable.OVAL }
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.ms_arrow_back)
            rotation = arrowRotation
            layoutParams = FrameLayout.LayoutParams(24.dp(), 24.dp(), Gravity.CENTER)
        }
        val frame = FrameLayout(context).apply {
            background = bg
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(size, size)
            addView(icon)
            setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { beginRepeat(onMove); true }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { stopRepeat(); true }
                    else -> true
                }
            }
        }
        styleAppliers += { c ->
            bg.setColor(c.button)
            icon.setColorFilter(c.buttonIcon)
            frame.foreground = circularRipple(c.ripple)
        }
        return frame
    }

    /** Center button: FAB-like primaryContainer circle with the close icon. */
    private fun centerButton(onClick: () -> Unit): View {
        val size = centerSize()
        val bg = GradientDrawable().apply { shape = GradientDrawable.OVAL }
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.ms_close)
            layoutParams = FrameLayout.LayoutParams(22.dp(), 22.dp(), Gravity.CENTER)
        }
        val frame = FrameLayout(context).apply {
            background = bg
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(size, size)
            addView(icon)
            setOnClickListener { onClick() }
        }
        styleAppliers += { c ->
            bg.setColor(c.center)
            icon.setColorFilter(c.onCenter)
            frame.foreground = circularRipple(c.ripple)
        }
        return frame
    }

    /** Step-size pill button ([−] / [+]). */
    private fun stepButton(text: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = 20f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(stepSize(), stepSize())
            setOnClickListener { onClick() }
            val bg = GradientDrawable().apply { shape = GradientDrawable.OVAL }
            background = bg
            styleAppliers += { c ->
                bg.setColor(c.button)
                setTextColor(c.buttonIcon)
                foreground = circularRipple(c.ripple)
            }
        }

    // SDK 37 stub: RippleDrawable(color, content, mask).
    private fun circularRipple(color: Int): RippleDrawable = RippleDrawable(
        ColorStateList.valueOf(color),
        null,
        GradientDrawable().apply { shape = GradientDrawable.OVAL },
    )

    private fun spacer(size: Int): View = View(context).apply { layoutParams = LinearLayout.LayoutParams(size, size) }

    private fun stepLabel(): TextView = TextView(context).apply {
        gravity = Gravity.CENTER
        textSize = 13f
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        isClickable = true
        stepLabelView = this
        text = stepText()
        setOnClickListener { showStepInput() } // tap to type a custom step
        styleAppliers += { c -> setTextColor(c.label) }
    }

    // ---- colors ----

    private fun isDark(): Boolean = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM ->
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
    }

    /** Feign-palette mirror of the roles used here (kept in sync with `ui/theme/Theme.kt`). */
    private data class FeignRoles(
        val container: Int, val border: Int, val button: Int, val buttonIcon: Int,
        val center: Int, val onCenter: Int, val label: Int, val primary: Int,
    )

    private companion object {
        const val RIPPLE_ALPHA = 0x3D000000 // ~24% alpha, black base
        val FEIGN_LIGHT = FeignRoles(
            container = 0xFFEDECF3.toInt(), border = 0xFFC7C5D0.toInt(),
            button = 0xFFE7E7EE.toInt(), buttonIcon = 0xFF1B1B1F.toInt(),
            center = 0xFFE2DFFF.toInt(), onCenter = 0xFF170065.toInt(),
            label = 0xFF46464F.toInt(), primary = 0xFF4F44E0.toInt(),
        )
        val FEIGN_DARK = FeignRoles(
            container = 0xFF2D2D31.toInt(), border = 0xFF46464F.toInt(),
            button = 0xFF38383C.toInt(), buttonIcon = 0xFFE4E2E6.toInt(),
            center = 0xFF393BC0.toInt(), onCenter = 0xFFE0DFFF.toInt(),
            label = 0xFFC7C5D0.toInt(), primary = 0xFFBFC2FF.toInt(),
        )
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        (color and 0x00FFFFFF) or ((alpha * 255).roundToInt() shl 24)

    private fun resolveColors(): OverlayColors {
        if (palette == PaletteMode.FEIGN) {
            val f = if (isDark()) FEIGN_DARK else FEIGN_LIGHT
            return OverlayColors(
                container = f.container, border = f.border,
                button = f.button, buttonIcon = f.buttonIcon,
                center = f.center, onCenter = f.onCenter,
            label = f.label, ripple = (f.primary and 0x00FFFFFF) or RIPPLE_ALPHA,
        )
        }
        val scheme: ColorScheme = if (isDark()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        return OverlayColors(
            container = scheme.surfaceContainerHigh.toArgb(),
            border = scheme.outlineVariant.toArgb(),
            button = scheme.surfaceContainerHighest.toArgb(),
            buttonIcon = scheme.onSurface.toArgb(),
            center = scheme.primaryContainer.toArgb(),
            onCenter = scheme.onPrimaryContainer.toArgb(),
            label = scheme.onSurfaceVariant.toArgb(),
            ripple = withAlpha(scheme.primary.toArgb(), 0.24f),
        )
    }


    // ---- step size ----

    private fun stepText(): String {
        val m = stepM
        return if (m >= 1000) {
            if (m % 1000 == 0) "${m / 1000}km" else "%.1fkm".format(m / 1000.0)
        } else "${m}m"
    }

    private fun updateStepLabel() {
        stepLabelView?.text = stepText()
    }

    private fun stepDelta(): Int = when {
        stepM >= 5000 -> 1000
        stepM >= 1000 -> 500
        stepM >= 100 -> 100
        stepM >= 20 -> 10
        else -> 1
    }

    private fun changeStep(sign: Int) {
        stepM = (stepM + sign * stepDelta()).coerceIn(1, 10000)
        updateStepLabel()
        persistStep()
    }

    private fun persistStep() {
        val degrees = stepM / 111_000.0
        scope.launch { settings.setJoystickStep(degrees) }
    }

    private fun showStepInput() {
        val input = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(stepM.toString())
            setSelection(text.length)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        AlertDialog.Builder(context)
            .setTitle("Step size (metres)")
            .setView(input)
            .setPositiveButton("OK") { _, _ ->
                input.text.toString().toIntOrNull()?.coerceIn(1, 10000)?.let { new ->
                    stepM = new
                    updateStepLabel()
                    persistStep()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---- nudges ----

    private fun nudgeUp() = engine.nudge(stepM / 111_000.0, 0.0)
    private fun nudgeDown() = engine.nudge(-stepM / 111_000.0, 0.0)
    private fun nudgeLeft() = engine.nudge(0.0, -stepM / 111_000.0)
    private fun nudgeRight() = engine.nudge(0.0, stepM / 111_000.0)

    private fun dirSize(): Int = 48.dp()
    private fun centerSize(): Int = 56.dp()
    private fun stepSize(): Int = 44.dp()
    private fun Float.dp(): Int = (this * context.resources.displayMetrics.density).toInt()
    private fun Int.dp(): Int = (this * context.resources.displayMetrics.density).toInt()
}