package com.gamebot

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.math.hypot

/**
 * شاشة شفافة فوق اللعبة لتسجيل لمسات الإصبع بالترتيب كنسب مئوية.
 * أثناء التسجيل تستهلك اللمسات حتى لا تفعّل زراً في اللعبة بالخطأ.
 */
class RecordActivity : Activity() {

    companion object {
        const val EXTRA_GROUP = "group"
        private const val SWIPE_MIN_DISTANCE_PX = 60f
        private const val DEFAULT_TAP_DELAY_MS = 1000
        private const val DEFAULT_SWIPE_DELAY_MS = 1200
    }

    private var groupKey: String = GROUP_ATTACK
    private val steps = mutableListOf<BotStep>()
    private var swipeMode = false
    private var downX = 0f
    private var downY = 0f
    private var hasDown = false

    private lateinit var root: FrameLayout
    private lateinit var statusText: TextView
    private lateinit var modeButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        groupKey = intent.getStringExtra(EXTRA_GROUP) ?: GROUP_ATTACK
        if (groupKey !in ALL_GROUPS) groupKey = GROUP_ATTACK

        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        root = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnTouchListener { _, event -> handleTouch(event) }
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F2232734"))
            setPadding(18, 14, 18, 14)
            // لمسات الشريط تخص الأزرار فقط، ولا تُسجَّل كخطوات
            setOnTouchListener { _, _ -> true }
        }

        statusText = TextView(this).apply {
            textSize = 14f
            setTextColor(getColor(R.color.sand_light))
        }

        val buttonsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 10, 0, 0)
        }

        modeButton = Button(this).apply {
            text = "الوضع: نقرة"
            textSize = 12f
            isAllCaps = false
            setTextColor(getColor(R.color.text_main))
            setBackgroundResource(R.drawable.bg_pill_slate)
            setOnClickListener {
                swipeMode = !swipeMode
                text = if (swipeMode) "الوضع: سحبة" else "الوضع: نقرة"
            }
        }
        val undoButton = Button(this).apply {
            text = "تراجع"
            textSize = 12f
            isAllCaps = false
            setTextColor(getColor(R.color.text_main))
            setBackgroundResource(R.drawable.bg_pill_slate)
            setOnClickListener {
                if (steps.isNotEmpty()) {
                    steps.removeAt(steps.lastIndex)
                    refreshStatus()
                }
            }
        }
        val saveButton = Button(this).apply {
            text = "حفظ ✓"
            textSize = 12f
            isAllCaps = false
            setTextColor(getColor(R.color.bg_deep))
            setBackgroundResource(R.drawable.bg_pill_sand)
            setOnClickListener { saveAndFinish() }
        }
        val cancelButton = Button(this).apply {
            text = "إلغاء"
            textSize = 12f
            isAllCaps = false
            setTextColor(getColor(R.color.text_main))
            setBackgroundResource(R.drawable.bg_pill_slate)
            setOnClickListener { finish() }
        }

        for (b in listOf(modeButton, undoButton, saveButton, cancelButton)) {
            buttonsRow.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }

        val hint = TextView(this).apply {
            text = "المس أزرار اللعبة بالترتيب؛ الإحداثيات تُحفظ كنسب مئوية. اضغط حفظ عند الانتهاء."
            textSize = 11f
            setTextColor(getColor(R.color.text_muted))
            setPadding(0, 8, 0, 0)
        }

        bar.addView(statusText)
        bar.addView(buttonsRow)
        bar.addView(hint)
        root.addView(bar, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ))

        setContentView(root)
        refreshStatus()
    }

    private fun handleTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                hasDown = true
            }
            MotionEvent.ACTION_UP -> {
                if (!hasDown) return true
                hasDown = false
                val w = root.width
                val h = root.height
                if (w <= 0 || h <= 0) return true

                val distance = hypot(event.x - downX, event.y - downY)
                val isSwipe = swipeMode && distance > SWIPE_MIN_DISTANCE_PX
                val sx1 = (downX / w).coerceIn(0f, 1f)
                val sy1 = (downY / h).coerceIn(0f, 1f)
                val sx2 = (if (isSwipe) event.x else downX) / w
                val sy2 = (if (isSwipe) event.y else downY) / h

                val number = steps.size + 1
                val step = BotStep(
                    name = if (isSwipe) "سحبة $number" else "نقرة $number",
                    type = if (isSwipe) "swipe" else "tap",
                    x1 = sx1,
                    y1 = sy1,
                    x2 = sx2.coerceIn(0f, 1f),
                    y2 = sy2.coerceIn(0f, 1f),
                    delayMs = if (isSwipe) DEFAULT_SWIPE_DELAY_MS else DEFAULT_TAP_DELAY_MS
                )
                steps.add(step)
                refreshStatus()
            }
            MotionEvent.ACTION_CANCEL -> hasDown = false
        }
        return true
    }

    private fun refreshStatus() {
        val last = steps.lastOrNull()
        val lastText = if (last == null) "—" else {
            String.format(
                Locale.US, "%.0f%%, %.0f%%",
                last.x1 * 100f, last.y1 * 100f
            )
        }
        statusText.text = "${BotConfig.groupTitle(groupKey)} • ${steps.size} خطوة • آخر خطوة: $lastText"
    }

    private fun saveAndFinish() {
        val cfg = BotConfig.load(this)
        cfg.groups[groupKey]?.steps = steps.toMutableList()
        cfg.save(this)
        BotConfig.appendLog(this, "حفظ ${steps.size} خطوة في ${BotConfig.groupTitle(groupKey)}")
        finish()
    }
}
