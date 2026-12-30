package com.gamebot

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
/** لوحة التحكم: تفعيل الإذن، بدء/إيقاف، تسجيل الخطوات، الإعدادات، التصدير والسجل. */
class MainActivity : Activity() {

    private var botRunning = false

    private lateinit var statusCard: TextView
    private lateinit var startButton: Button
    private lateinit var stopButton: Button
    private lateinit var groupSpinner: Spinner
    private lateinit var stepsCountText: TextView
    private lateinit var packageEdit: EditText
    private lateinit var cycleDelayEdit: EditText
    private lateinit var attackRepeatEdit: EditText
    private lateinit var jitterEdit: EditText
    private lateinit var maxRunsEdit: EditText
    private lateinit var packageGuardCheck: CheckBox
    private lateinit var logText: TextView

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == BotService.ACTION_STATUS) {
                botRunning = intent.getBooleanExtra(BotService.EXTRA_RUNNING, false)
                refreshStatus()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cfg = BotConfig.load(this)
        buildUi(cfg)
        refreshStatus()
        refreshLog()
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(statusReceiver, IntentFilter(BotService.ACTION_STATUS))
        startService(Intent(this, BotService::class.java).setAction(BotService.ACTION_STATUS_REQUEST))
        refreshStatus()
        refreshStepCounts()
        refreshLog()
    }

    override fun onPause() {
        try {
            unregisterReceiver(statusReceiver)
        } catch (_: IllegalArgumentException) {
            // لم يُسجَّل سابقاً
        }
        super.onPause()
    }

    // ------------------------------------------------------------------------
    // بناء الواجهة بالعربية
    // ------------------------------------------------------------------------

    private fun buildUi(cfg: BotConfig) {
        val pad = resources.displayMetrics.density * 16f
        val smallPad = resources.displayMetrics.density * 8f

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F5F6F5"))
            setPadding(pad.toInt(), pad.toInt(), pad.toInt(), pad.toInt())
        }

        fun section(title: String): TextView = TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(Color.parseColor("#1B5E20"))
            setPadding(0, (pad * 1.1f).toInt(), 0, smallPad.toInt())
        }

        fun fullButton(label: String, bg: String): Button = Button(this).apply {
            text = label
            isAllCaps = false
            setBackgroundColor(Color.parseColor(bg))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = smallPad.toInt() }
        }

        root.addView(TextView(this).apply {
            text = "بوت اللعبة"
            textSize = 24f
            setTextColor(Color.parseColor("#1B5E20"))
        })
        root.addView(TextView(this).apply {
            text = "سجّل لمساتك مرة واحدة على كل شاشة، وسيكررها التطبيق تلقائياً بدءاً بالهجوم على قواعد الأصدقاء. كل شيء على الهاتف فقط، بدون إنترنت أو تعديل اللعبة."
            textSize = 13f
            setTextColor(Color.parseColor("#424242"))
            setPadding(0, smallPad.toInt(), 0, smallPad.toInt())
        })

        statusCard = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(pad.toInt(), pad.toInt(), pad.toInt(), pad.toInt())
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = smallPad.toInt() }
        }
        root.addView(statusCard)

        root.addView(fullButton("تفعيل إذن الوصول", "#455A64").apply {
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })

        val controlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, smallPad.toInt(), 0, 0)
        }
        startButton = Button(this).apply {
            text = "▶ بدء"
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#2E7D32"))
            setTextColor(Color.WHITE)
            setOnClickListener { onStartClicked() }
        }
        stopButton = Button(this).apply {
            text = "⏹ إيقاف"
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#C62828"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                startService(Intent(this@MainActivity, BotService::class.java).setAction(BotService.ACTION_STOP))
            }
        }
        controlRow.addView(startButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            rightMargin = smallPad.toInt()
        })
        controlRow.addView(stopButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(controlRow)

        // --- قسم التسجيل ---
        root.addView(section("تسجيل خطوات اللعبة"))
        groupSpinner = Spinner(this).apply {
            val titles = ALL_GROUPS.map { "${BotConfig.groupTitle(it)} (${cfg.groups[it]?.steps?.size ?: 0} خطوة)" }
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_item, titles)
                .also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        }
        root.addView(groupSpinner)
        stepsCountText = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#616161"))
            setPadding(0, smallPad.toInt(), 0, 0)
        }
        root.addView(stepsCountText)
        root.addView(fullButton("تسجيل خطوات المجموعة المختارة", "#1565C0").apply {
            setOnClickListener { openRecorder(selectedGroupKey()) }
        })
        root.addView(fullButton("تسجيل خطوات الهجوم (الأساسي)", "#00695C").apply {
            setOnClickListener { openRecorder(GROUP_ATTACK) }
        })

        // --- قسم الإعدادات ---
        root.addView(section("الإعدادات"))
        packageEdit = labeledEdit(root, "اسم حزمة اللعبة (اختياري، مع خيار الحماية)", cfg.gamePackage)
        cycleDelayEdit = labeledEdit(root, "انتظار بين الدورات (مللي ثانية)", cfg.cycleDelayMs.toString())
        attackRepeatEdit = labeledEdit(root, "تكرار الهجوم داخل الدورة", (cfg.groups[GROUP_ATTACK]?.repeat ?: 3).toString())
        jitterEdit = labeledEdit(root, "العشوائية بالبكسل (±)", cfg.jitterPx.toString())
        maxRunsEdit = labeledEdit(root, "عدد الدورات (0 = لا نهائي)", cfg.maxRuns.toString())
        packageGuardCheck = CheckBox(this).apply {
            text = "لا ينفّذ إلا عندما تكون اللعبة في المقدمة"
            isChecked = cfg.packageGuard
            setTextColor(Color.parseColor("#212121"))
        }
        root.addView(packageGuardCheck)
        root.addView(fullButton("حفظ الإعدادات", "#2E7D32").apply {
            setOnClickListener {
                saveSettings()
                Toast.makeText(this@MainActivity, "تم حفظ الإعدادات", Toast.LENGTH_SHORT).show()
            }
        })

        // --- التصدير ---
        root.addView(section("نسخة احتياطية / تعديل التوقيتات"))
        root.addView(fullButton("تصدير bot_config.json", "#6A1B9A").apply {
            setOnClickListener { exportConfig() }
        })
        root.addView(TextView(this).apply {
            text = "يمكنك فتح الملف المُصدّر بمحرر نصوص لضبط delayMs لكل خطوة بدقة، ثم استيراده إلى filesDir على الهاتف."
            textSize = 11f
            setTextColor(Color.parseColor("#616161"))
            setPadding(0, smallPad.toInt(), 0, 0)
        })

        // --- السجل ---
        root.addView(section("سجل التشغيل"))
        logText = TextView(this).apply {
            textSize = 11f
            setBackgroundColor(Color.parseColor("#263238"))
            setTextColor(Color.parseColor("#ECEFF1"))
            setPadding(pad.toInt(), pad.toInt(), pad.toInt(), pad.toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = smallPad.toInt() }
        }
        root.addView(logText)
        root.addView(fullButton("تحديث السجل", "#455A64").apply {
            setOnClickListener { refreshLog() }
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun labeledEdit(parent: LinearLayout, label: String, value: String): EditText {
        parent.addView(TextView(this).apply {
            text = label
            textSize = 12f
            setTextColor(Color.parseColor("#424242"))
            setPadding(0, (resources.displayMetrics.density * 10).toInt(), 0, 0)
        })
        return EditText(this).apply {
            setText(value)
            textSize = 14f
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            parent.addView(this, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
    }

    // ------------------------------------------------------------------------
    // الأحداث
    // ------------------------------------------------------------------------

    private fun selectedGroupKey(): String =
        ALL_GROUPS[groupSpinner.selectedItemPosition.coerceIn(0, ALL_GROUPS.lastIndex)]

    private fun openRecorder(key: String) {
        val intent = Intent(this, RecordActivity::class.java).putExtra(RecordActivity.EXTRA_GROUP, key)
        startActivity(intent)
    }

    private fun isAccessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val full = "$packageName/com.gamebot.BotService"
        val short = "$packageName/.BotService"
        return enabled.split(':').any { entry ->
            entry.equals(full, ignoreCase = true) || entry.equals(short, ignoreCase = true)
        }
    }

    private fun refreshStatus() {
        val permission = isAccessibilityEnabled()
        when {
            !permission -> {
                statusCard.setBackgroundColor(Color.parseColor("#B71C1C"))
                statusCard.text = "❌ إذن الوصول غير مُفعّل\nاضغط الزر أدناه وفعّل «بوت اللعبة» من إعدادات أندرويد."
            }
            botRunning -> {
                statusCard.setBackgroundColor(Color.parseColor("#1B5E20"))
                statusCard.text = "✅ البوت يعمل الآن — راقب الشريط العائم والسجل"
            }
            else -> {
                statusCard.setBackgroundColor(Color.parseColor("#0D47A1"))
                statusCard.text = "⏸ إذن الوصول مُفعّل وجاهز للعمل"
            }
        }
        startButton.isEnabled = permission && !botRunning
        stopButton.isEnabled = permission && botRunning
    }

    private fun onStartClicked() {
        if (!isAccessibilityEnabled()) {
            Toast.makeText(this, "فعّل إذن الوصول أولاً", Toast.LENGTH_LONG).show()
            return
        }
        saveSettings()
        startService(Intent(this, BotService::class.java).setAction(BotService.ACTION_START))
    }

    private fun saveSettings() {
        val cfg = BotConfig.load(this)
        cfg.gamePackage = packageEdit.text.toString().trim()
        cfg.cycleDelayMs = cycleDelayEdit.text.toString().toIntOrNull()?.coerceAtLeast(0) ?: 12000
        cfg.groups[GROUP_ATTACK]?.repeat =
            attackRepeatEdit.text.toString().toIntOrNull()?.coerceIn(1, 50) ?: 3
        cfg.jitterPx = jitterEdit.text.toString().toIntOrNull()?.coerceAtLeast(0) ?: 6
        cfg.maxRuns = maxRunsEdit.text.toString().toIntOrNull()?.coerceAtLeast(0) ?: 0
        cfg.packageGuard = packageGuardCheck.isChecked
        cfg.save(this)
        BotConfig.appendLog(this, "حفظ الإعدادات من الواجهة")
        refreshStepCounts()
    }

    private fun refreshStepCounts() {
        val cfg = BotConfig.load(this)
        val titles = ALL_GROUPS.map { "${BotConfig.groupTitle(it)} (${cfg.groups[it]?.steps?.size ?: 0} خطوة)" }
        val position = groupSpinner.selectedItemPosition.coerceIn(0, ALL_GROUPS.lastIndex)
        groupSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, titles)
            .also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        groupSpinner.setSelection(position)
        val key = ALL_GROUPS[position]
        stepsCountText.text = "عدد خطوات «${BotConfig.groupTitle(key)}»: ${cfg.groups[key]?.steps?.size ?: 0}"
    }

    private fun refreshLog() {
        val text = BotConfig.getLog(this).takeLast(3000)
        logText.text = if (text.isBlank()) "لا توجد أحداث بعد." else text.trim()
    }

    private fun exportConfig() {
        val file = BotConfig.configFile(this)
        if (!file.exists()) BotConfig.load(this).save(this)
        try {
            val uri = ConfigFileProvider.configUri(this)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(share, "تصدير bot_config.json"))
        } catch (e: Exception) {
            Toast.makeText(this, "تعذّر التصدير: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
