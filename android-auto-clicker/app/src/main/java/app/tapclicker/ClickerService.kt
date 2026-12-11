package app.tapclicker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

/**
 * Accessibility service that draws the floating panel and target markers over
 * other apps and sends the taps. Accessibility overlays need no separate
 * "draw over other apps" permission.
 */
class ClickerService : AccessibilityService(), Tapper, Scheduler {

    companion object {
        var instance: ClickerService? = null
            private set
        private const val PREFS = "tapclicker"
        private const val KEY_CONFIG = "config"
        private const val KEY_PANEL_X = "panel_x"
        private const val KEY_PANEL_Y = "panel_y"
    }

    private val handler = Handler(Looper.getMainLooper())
    private val scheduleToken = Any()
    private lateinit var wm: WindowManager
    private lateinit var config: Config

    private var panel: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private lateinit var playButton: TextView
    private lateinit var countLabel: TextView
    private val markers = mutableListOf<Pair<TextView, WindowManager.LayoutParams>>()
    private var editor: View? = null
    private var runner: SequenceRunner? = null

    val panelVisible get() = panel != null

    // ---- lifecycle -------------------------------------------------------

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        config = Config.parse(prefs().getString(KEY_CONFIG, null))
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() = stopRun()

    override fun onDestroy() {
        hidePanel()
        instance = null
        super.onDestroy()
    }

    private fun prefs() = getSharedPreferences(PREFS, MODE_PRIVATE)
    private fun save() = prefs().edit().putString(KEY_CONFIG, config.serialize()).apply()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    // ---- Tapper / Scheduler ----------------------------------------------

    override fun tap(x: Float, y: Float, holdMs: Long, onDone: () -> Unit) {
        var called = false
        val done = { if (!called) { called = true; onDone() } }
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, holdMs))
            .build()
        val sent = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) = done()
            override fun onCancelled(g: GestureDescription?) = done()
        }, handler)
        if (!sent) schedule(holdMs, done)
    }

    override fun schedule(delayMs: Long, block: () -> Unit) {
        handler.postAtTime(block, scheduleToken, SystemClock.uptimeMillis() + delayMs)
    }

    override fun cancelAll() = handler.removeCallbacksAndMessages(scheduleToken)

    // ---- running ---------------------------------------------------------

    private fun toggleRun() = if (runner?.running == true) stopRun() else startRun()

    private fun startRun() {
        if (markers.isEmpty()) {
            toast("Magdagdag muna ng target gamit ang ＋")
            return
        }
        closeEditor()
        val steps = markers.mapIndexed { i, (view, _) ->
            val loc = IntArray(2)
            view.getLocationOnScreen(loc)
            val t = config.targets[i]
            TapStep(loc[0] + view.width / 2f, loc[1] + view.height / 2f, t.holdMs, t.delayMs)
        }
        // Let taps pass through the markers to the game underneath.
        setMarkersTouchable(false)
        playButton.text = "■"
        playButton.setTextColor(Color.parseColor("#FF5252"))
        runner = SequenceRunner(
            steps, config.stop, this, this, SystemClock::elapsedRealtime,
            onStep = { _, cycle -> countLabel.text = (cycle + 1).toString() },
            onFinished = { handler.post { onRunEnded() } },
        ).also { it.start() }
    }

    private fun stopRun() {
        runner?.stop()
    }

    private fun onRunEnded() {
        if (panel == null) return
        setMarkersTouchable(true)
        playButton.text = "▶"
        playButton.setTextColor(Color.parseColor("#69F0AE"))
        runner?.let { toast("Tapos: ${it.tapsDone} taps") }
    }

    private fun setMarkersTouchable(touchable: Boolean) {
        for ((view, params) in markers) {
            params.flags = if (touchable) params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            else params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            view.alpha = if (touchable) 1f else 0.45f
            wm.updateViewLayout(view, params)
        }
    }

    private val isRunning get() = runner?.running == true

    // ---- panel -----------------------------------------------------------

    fun showPanel() {
        if (panel != null) return
        val p = overlayParams(prefs().getInt(KEY_PANEL_X, 0), prefs().getInt(KEY_PANEL_Y, dp(160)))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = rounded(Color.parseColor("#E6202124"), dp(14))
        }
        val handle = iconButton("⠿", 18f).apply { setTextColor(Color.LTGRAY) }
        playButton = iconButton("▶").apply { setTextColor(Color.parseColor("#69F0AE")) }
        countLabel = TextView(this).apply {
            setTextColor(Color.LTGRAY); textSize = 10f; gravity = Gravity.CENTER; text = ""
        }
        box.addView(handle)
        box.addView(playButton)
        box.addView(countLabel)
        box.addView(iconButton("＋") { if (!isRunning) addTarget() })
        box.addView(iconButton("－") { if (!isRunning) removeLastTarget() })
        box.addView(iconButton("⚙") { if (!isRunning) openSettings() })
        box.addView(iconButton("✕") { hidePanel() })
        playButton.setOnClickListener { toggleRun() }

        makeDraggable(handle, box, p, onClick = null) {
            prefs().edit().putInt(KEY_PANEL_X, p.x).putInt(KEY_PANEL_Y, p.y).apply()
        }
        wm.addView(box, p)
        panel = box
        panelParams = p
        config.targets.forEachIndexed { i, t -> addMarker(i, t) }
    }

    fun hidePanel() {
        stopRun()
        runner = null
        closeEditor()
        markers.forEach { (v, _) -> wm.removeView(v) }
        markers.clear()
        panel?.let { wm.removeView(it) }
        panel = null
    }

    private fun iconButton(label: String, size: Float = 22f, onClick: (() -> Unit)? = null) =
        TextView(this).apply {
            text = label
            textSize = size
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            onClick?.let { cb -> setOnClickListener { cb() } }
        }

    // ---- targets ---------------------------------------------------------

    private fun addTarget() {
        val dm = resources.displayMetrics
        val n = config.targets.size
        val t = Target(dm.widthPixels / 2 - dp(26) + (n % 5) * dp(30), dm.heightPixels / 2 - dp(26) + (n % 5) * dp(30))
        config.targets += t
        addMarker(n, t)
        save()
    }

    private fun removeLastTarget() {
        if (config.targets.isEmpty()) return
        removeTarget(config.targets.lastIndex)
    }

    private fun removeTarget(index: Int) {
        config.targets.removeAt(index)
        wm.removeView(markers.removeAt(index).first)
        markers.forEachIndexed { i, (v, _) -> v.text = (i + 1).toString() }
        save()
    }

    @SuppressLint("SetTextI18n")
    private fun addMarker(index: Int, t: Target) {
        val p = overlayParams(t.x, t.y)
        val view = TextView(this).apply {
            text = (index + 1).toString()
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#B3E53935"))
                setStroke(dp(2), Color.WHITE)
            }
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
        }
        p.width = dp(52)
        p.height = dp(52)
        makeDraggable(view, view, p, onClick = { openTargetEditor(markers.indexOfFirst { it.first === view }) }) {
            val i = markers.indexOfFirst { it.first === view }
            if (i >= 0) {
                config.targets[i].x = p.x
                config.targets[i].y = p.y
                save()
            }
        }
        wm.addView(view, p)
        markers += view to p
    }

    // ---- editors ---------------------------------------------------------

    private fun openTargetEditor(index: Int) {
        if (index < 0 || isRunning) return
        val t = config.targets[index]
        val delay = numberField(t.delayMs.toString())
        val hold = numberField(t.holdMs.toString())
        showEditor("Target #${index + 1}") { form ->
            form.addView(label("Hintay pagkatapos mag-tap (ms)"))
            form.addView(delay)
            form.addView(label("Tagal ng pindot (ms) — taasan para sa long-press"))
            form.addView(hold)
            form.addView(buttonRow(
                "Burahin" to { removeTarget(index); closeEditor() },
                "Kanselahin" to { closeEditor() },
                "I-save" to {
                    t.delayMs = (delay.text.toString().toLongOrNull() ?: t.delayMs).coerceAtLeast(Target.MIN_DELAY_MS)
                    t.holdMs = (hold.text.toString().toLongOrNull() ?: t.holdMs)
                        .coerceIn(Target.MIN_HOLD_MS, Target.MAX_HOLD_MS)
                    save()
                    closeEditor()
                },
            ))
        }
    }

    private fun openSettings() {
        val s = config.stop
        val group = RadioGroup(this)
        val forever = radio("Tuloy-tuloy hanggang pindutin ang ■")
        val cycles = radio("Ilang ikot (lahat ng target = 1 ikot):")
        val minutes = radio("Ilang minuto:")
        listOf(forever, cycles, minutes).forEach { group.addView(it) }
        group.check(when (s.mode) { StopMode.FOREVER -> forever.id; StopMode.CYCLES -> cycles.id; StopMode.MINUTES -> minutes.id })
        val cyclesField = numberField(s.cycles.toString())
        val minutesField = numberField(s.minutes.toString())
        val allDelay = numberField("").apply { hint = "hal. 300" }

        showEditor("Settings") { form ->
            form.addView(label("Kailan titigil"))
            form.addView(group)
            form.addView(label("Bilang ng ikot"))
            form.addView(cyclesField)
            form.addView(label("Bilang ng minuto"))
            form.addView(minutesField)
            form.addView(label("Itakda ang hintay ng LAHAT ng target (ms) — opsyonal"))
            form.addView(allDelay)
            form.addView(buttonRow(
                "Kanselahin" to { closeEditor() },
                "I-save" to {
                    val mode = when (group.checkedRadioButtonId) {
                        cycles.id -> StopMode.CYCLES
                        minutes.id -> StopMode.MINUTES
                        else -> StopMode.FOREVER
                    }
                    config.stop = StopRule(
                        mode,
                        (cyclesField.text.toString().toIntOrNull() ?: s.cycles).coerceAtLeast(1),
                        (minutesField.text.toString().toIntOrNull() ?: s.minutes).coerceAtLeast(1),
                    )
                    allDelay.text.toString().toLongOrNull()?.let { d ->
                        config.targets.forEach { it.delayMs = d.coerceAtLeast(Target.MIN_DELAY_MS) }
                    }
                    save()
                    closeEditor()
                },
            ))
        }
    }

    private fun showEditor(title: String, build: (LinearLayout) -> Unit) {
        closeEditor()
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(12))
            background = rounded(Color.parseColor("#F2202124"), dp(16))
            addView(TextView(context).apply {
                text = title
                textSize = 18f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
        }
        build(form)
        val p = overlayParams(0, 0, focusable = true).apply {
            gravity = Gravity.CENTER
            width = (resources.displayMetrics.widthPixels * 0.85).toInt().coerceAtMost(dp(420))
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }
        wm.addView(form, p)
        editor = form
    }

    private fun closeEditor() {
        editor?.let { wm.removeView(it) }
        editor = null
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTextColor(Color.LTGRAY)
        setPadding(0, dp(12), 0, dp(2))
    }

    private fun numberField(value: String) = EditText(this).apply {
        setText(value)
        inputType = InputType.TYPE_CLASS_NUMBER
        setTextColor(Color.WHITE)
        setHintTextColor(Color.GRAY)
        setSelectAllOnFocus(true)
    }

    private fun radio(text: String) = RadioButton(this).apply {
        id = View.generateViewId()
        this.text = text
        setTextColor(Color.WHITE)
    }

    private fun buttonRow(vararg buttons: Pair<String, () -> Unit>) = LinearLayout(this).apply {
        gravity = Gravity.END
        setPadding(0, dp(16), 0, 0)
        for ((text, action) in buttons) addView(TextView(context).apply {
            this.text = text
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#82B1FF"))
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setOnClickListener { action() }
        })
    }

    // ---- window helpers --------------------------------------------------

    private fun overlayParams(x: Int, y: Int, focusable: Boolean = false) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            (if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE),
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        this.x = x
        this.y = y
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    /** Drag [handle] to move [window]; a touch that doesn't move counts as a click. */
    @SuppressLint("ClickableViewAccessibility")
    private fun makeDraggable(
        handle: View,
        window: View,
        p: WindowManager.LayoutParams,
        onClick: (() -> Unit)?,
        onMoved: () -> Unit,
    ) {
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var dragging = false
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y; dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        p.x = startX + dx.toInt()
                        p.y = startY + dy.toInt()
                        wm.updateViewLayout(window, p)
                    }
                }
                MotionEvent.ACTION_UP -> if (dragging) onMoved() else onClick?.invoke()
            }
            true
        }
    }
}
