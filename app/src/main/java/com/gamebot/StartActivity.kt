package com.gamebot

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * شاشة «بدء» بأسلوب ثيم twinkle: كحلي داكن، لمسات بيج دافئة، ونجوم صغيرة.
 * الزر الرئيسي يفتح لوحة التحكم حيث زر بدء الإجراء (▶ بدء).
 */
class StartActivity : Activity() {

    private lateinit var statusBadge: TextView
    private lateinit var permissionButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BotConfig.installCrashLogger(applicationContext)
        buildUi()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun buildUi() {
        val d = resources.displayMetrics.density
        val pad = (d * 28).toInt()
        val small = (d * 10).toInt()

        val root = FrameLayout(this).apply {
            setBackgroundColor(getColor(R.color.bg))
        }

        // نجوم صغيرة مبعثرة كالمرجع
        val stars = listOf(
            0.12f to 0.14f, 0.82f to 0.10f, 0.72f to 0.28f,
            0.18f to 0.44f, 0.88f to 0.56f, 0.10f to 0.72f,
            0.78f to 0.84f, 0.30f to 0.91f
        )
        for ((sx, sy) in stars) {
            root.addView(TextView(this).apply {
                text = "✦"
                textSize = 12f + (sx * 8f)
                setTextColor(getColor(R.color.sand))
                alpha = 0.45f + (sy * 0.35f)
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = (resources.displayMetrics.widthPixels * sx).toInt()
                topMargin = (resources.displayMetrics.heightPixels * sy).toInt()
            })
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
        }

        content.addView(TextView(this).apply {
            text = "✦  GAMEBOT"
            textSize = 13f
            letterSpacing = 0.18f
            setTextColor(getColor(R.color.sand))
            gravity = Gravity.CENTER
        })

        content.addView(TextView(this).apply {
            text = "بوت اللعبة"
            textSize = 36f
            setTextColor(getColor(R.color.sand_light))
            gravity = Gravity.CENTER
            setPadding(0, (d * 14).toInt(), 0, small)
        })

        content.addView(TextView(this).apply {
            text = "سجّل لمساتك مرة واحدة على شاشات اللعبة،\nوسيكررها تلقائياً بدءاً بالهجوم على قواعد الأصدقاء."
            textSize = 14f
            setTextColor(getColor(R.color.text_muted))
            gravity = Gravity.CENTER
            setLineSpacing(d * 5, 1f)
        })

        statusBadge = TextView(this).apply {
            textSize = 12f
            setTextColor(getColor(R.color.text_main))
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_pill_slate)
            setPadding((d * 18).toInt(), (d * 10).toInt(), (d * 18).toInt(), (d * 10).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (d * 30).toInt() }
        }
        content.addView(statusBadge)

        val startButton = Button(this).apply {
            text = "▶  بدء"
            isAllCaps = false
            textSize = 17f
            setTextColor(getColor(R.color.bg_deep))
            setBackgroundResource(R.drawable.bg_pill_sand)
            setPadding((d * 24).toInt(), (d * 14).toInt(), (d * 24).toInt(), (d * 14).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (d * 34).toInt() }
            setOnClickListener { startActivity(Intent(this@StartActivity, MainActivity::class.java)) }
        }
        content.addView(startButton)

        permissionButton = Button(this).apply {
            text = "تفعيل إذن الوصول"
            isAllCaps = false
            textSize = 14f
            setTextColor(getColor(R.color.text_main))
            setBackgroundResource(R.drawable.bg_pill_slate)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (d * 12).toInt() }
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        content.addView(permissionButton)

        content.addView(TextView(this).apply {
            text = "كل شيء على الهاتف فقط  •  لا إنترنت  •  لا تعديل اللعبة"
            textSize = 11f
            setTextColor(getColor(R.color.text_muted))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (d * 36).toInt() }
        })

        root.addView(content, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))
        setContentView(root)
    }

    private fun isAccessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val full = "$packageName/com.gamebot.BotService"
        val short = "$packageName/.BotService"
        return enabled.split(':').any {
            it.equals(full, ignoreCase = true) || it.equals(short, ignoreCase = true)
        }
    }

    private fun refreshStatus() {
        val on = isAccessibilityEnabled()
        statusBadge.text = if (on) "✦  إذن الوصول مُفعّل وجاهز" else "✦  إذن الوصول غير مُفعّل بعد"
        permissionButton.text = if (on) "إعدادات إمكانية الوصول" else "تفعيل إذن الوصول"
    }
}
