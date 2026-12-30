package com.gamebot

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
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

/** لوحة التحكم بثيم twinkle: تفعيل الإذن، بدء/إيقاف الإجراء، التسجيل، الإعدادات، التصدير والسجل. */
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
        BotConfig.installCrashLogger(applicationContext)
        val cfg = BotConfig.load(this)
        buildUi(cfg)
        refreshStatus()
        refreshLog()
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(BotService.ACTION_STATUS)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(statusReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(statusReceiver, filter)
        }
        sendCommand(BotService.ACTION_STATUS_REQUEST)
        refreshStatus()
        refreshStepCounts()
        refreshLog()
    }

    /** أوامر البوت تُرسل كـ Broadcast لأن الخدمة محمية بـ BIND_ACCESSIBILITY_SERVICE. */
    private fun sendCommand(action: String) {
        sendBroadcast(Intent(action).setPackage(packageName))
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
    // الواجهة: كحلي داكن + بيج دافئ + أزرق رمادي (ثيم twinkle)
    // ------------------------------------------------------------------------

    private fun buildUi(cfg: BotConfig) {
        val d = resources.displayMetrics.density
        val pad = (d * 18).toInt()
        val small = (d * 8).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.bg))
            setPadding(pad, (d * 20).toInt(), pad, (d * 28).toInt())
        }

        fun section(title: String): TextView = TextView(this).apply {
            text = "✦  $title"
            textSize = 15f
            setTextColor(getColor(R.color.sand_light))
            setPadding(0, (d * 20).toInt(), 0, small)
        }

        fun pill(label: String, style: String, darkText: Boolean = false): Button = Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            setTextColor(
                if (darkText) getColor(R.color.bg_deep)
                else getColor(R.color.text_main)
            )
            setBackgroundResource(when (style) {
                "sand" -> R.drawable.bg_pill_sand
                "success" -> R.drawable.bg_pill_success
                "danger" -> R.drawable.bg_pill_danger
                else -> R.drawable.bg_pill_slate
            })
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = small }
        }

        fun card(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = small }
        }

        // --- الترويسة ---
        root.addView(TextView(this).apply {
            text = "✦  GAMEBOT"
            textSize = 12f
            letterSpacing = 0.18f
            setTextColor(getColor(R.color.sand))
        })
        root.addView(TextView(this).apply {
            text = "بوت اللعبة"
            textSize = 28f
            setTextColor(getColor(R.color.sand_light))
            setPadding(0, small, 0, small)
        })
        root.addView(TextView(this).apply {
            text = "سجّل لمساتك مرة واحدة، وسيكررها التطبيق تلقائياً بدءاً بالهجوم على قواعد الأصدقاء. كل شيء على الهاتف فقط."
            textSize = 12f
            setTextColor(getColor(R.color.text_muted))
        })

        // --- بطاقة الحالة + إجراء البدء ---
        val actionCard = card().apply { setPadding(pad, pad, pad, pad) }
        statusCard = TextView(this).apply {
            textSize = 13f
            setTextColor(getColor(R.color.text_main))
            setPadding(pad, pad, pad, pad)
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_pill_slate)
        }
        actionCard.addView(statusCard)
        actionCard.addView(pill("تفعيل إذن الوصول", "slate").apply {
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })

        val controlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, small, 0, 0)
        }
        startButton = Button(this).apply {
            text = "▶  بدء"
            isAllCaps = false
            textSize = 16f
            setTextColor(getColor(R.color.bg_deep))
            setBackgroundResource(R.drawable.bg_pill_sand)
            setOnClickListener { onStartClicked() }
        }
        stopButton = Button(this).apply {
            text = "⏹  إيقاف"
            isAllCaps = false
            textSize = 16f
            setTextColor(getColor(R.color.text_main))
            setBackgroundResource(R.drawable.bg_pill_danger)
            setOnClickListener { sendCommand(BotService.ACTION_STOP) }
        }
        controlRow.addView(startButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            rightMargin = small
        })
        controlRow.addView(stopButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actionCard.addView(controlRow)
        root.addView(actionCard)

        // --- قسم التسجيل ---
        root.addView(section("تسجيل خطوات اللعبة"))
        val recordCard = card()
        groupSpinner = Spinner(this).apply {
            val titles = ALL_GROUPS.map { "${BotConfig.groupTitle(it)} (${cfg.groups[it]?.steps?.size ?: 0} خطوة)" }
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_item, titles)
                .also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        }
        recordCard.addView(groupSpinner)
        stepsCountText = TextView(this).apply {
            textSize = 12f
            setTextColor(getColor(R.color.text_muted))
            setPadding(0, small, 0, small)
        }
        recordCard.addView(stepsCountText)
        recordCard.addView(pill("تسجيل خطوات المجموعة المختارة", "slate").apply {
            setOnClickListener { openRecorder(selectedGroupKey()) }
        })
        recordCard.addView(pill("تسجيل خطوات الهجوم (الأساسي)", "sand", darkText = true).apply {
            setOnClickListener { openRecorder(GROUP_ATTACK) }
        })
        root.addView(recordCard)

        // --- قسم الإعدادات ---
        root.addView(section("الإعدادات"))
        val settingsCard = card()
        packageEdit = labeledEdit(settingsCard, "اسم حزمة اللعبة (اختياري، مع خيار الحماية)", cfg.gamePackage)
        cycleDelayEdit = labeledEdit(settingsCard, "انتظار بين الدورات (مللي ثانية)", cfg.cycleDelayMs.toString())
        attackRepeatEdit = labeledEdit(settingsCard, "تكرار الهجوم داخل الدورة", (cfg.groups[GROUP_ATTACK]?.repeat ?: 3).toString())
        jitterEdit = labeledEdit(settingsCard, "العشوائية بالبكسل (±)", cfg.jitterPx.toString())
        maxRunsEdit = labeledEdit(settingsCard, "عدد الدورات (0 = لا نهائي)", cfg.maxRuns.toString())
        packageGuardCheck = CheckBox(this).apply {
            text = "لا ينفّذ إلا عندما تكون اللعبة في المقدمة"
            isChecked = cfg.packageGuard
            setTextColor(getColor(R.color.text_main))
            setPadding(0, small, 0, small)
        }
        settingsCard.addView(packageGuardCheck)
        settingsCard.addView(pill("حفظ الإعدادات", "sand", darkText = true).apply {
            setOnClickListener {
                saveSettings()
                Toast.makeText(this@MainActivity, "تم حفظ الإعدادات", Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(settingsCard)

        // --- التصدير ---
        root.addView(section("نسخة احتياطية / تعديل التوقيتات"))
        val exportCard = card()
        exportCard.addView(pill("تصدير bot_config.json", "slate").apply {
            setOnClickListener { exportConfig() }
        })
        exportCard.addView(TextView(this).apply {
            text = "يمكنك فتح الملف المُصدّر بمحرر نصوص لضبط delayMs لكل خطوة بدقة."
            textSize = 11f
            setTextColor(getColor(R.color.text_muted))
            setPadding(0, small, 0, 0)
        })
        root.addView(exportCard)

        // --- السجل ---
        root.addView(section("سجل التشغيل"))
        val logCard = card()
        logText = TextView(this).apply {
            textSize = 11f
            setBackgroundResource(R.drawable.bg_log)
            setTextColor(getColor(R.color.sand_light))
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = small }
        }
        logCard.addView(logText)
        logCard.addView(pill("تحديث السجل", "slate").apply {
            setOnClickListener { refreshLog() }
        })
        root.addView(logCard)

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun labeledEdit(parent: LinearLayout, label: String, value: String): EditText {
        parent.addView(TextView(this).apply {
            text = label
            textSize = 12f
            setTextColor(getColor(R.color.text_muted))
            setPadding(0, (resources.displayMetrics.density * 12).toInt(), 0, (resources.displayMetrics.density * 5).toInt())
        })
        return EditText(this).apply {
            setText(value)
            textSize = 14f
            setTextColor(getColor(R.color.text_main))
            setHintTextColor(getColor(R.color.slate_light))
            setBackgroundResource(R.drawable.bg_input)
            setPadding((resources.displayMetrics.density * 12).toInt(),
                (resources.displayMetrics.density * 10).toInt(),
                (resources.displayMetrics.density * 12).toInt(),
                (resources.displayMetrics.density * 10).toInt())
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
                statusCard.setBackgroundResource(R.drawable.bg_pill_danger)
                statusCard.text = "✦  إذن الوصول غير مُفعّل\nفعّل «بوت اللعبة» من إعدادات أندرويد أولاً."
            }
            botRunning -> {
                statusCard.setBackgroundResource(R.drawable.bg_pill_success)
                statusCard.setTextColor(getColor(R.color.bg_deep))
                statusCard.text = "✦  البوت يعمل الآن — راقب الشريط العائم والسجل"
            }
            else -> {
                statusCard.setBackgroundResource(R.drawable.bg_pill_slate)
                statusCard.setTextColor(getColor(R.color.text_main))
                statusCard.text = "✦  إذن الوصول مُفعّل وجاهز لبدء الإجراء"
            }
        }
        if (!permission) statusCard.setTextColor(getColor(R.color.text_main))
        startButton.isEnabled = permission && !botRunning
        stopButton.isEnabled = permission && botRunning
    }

    private fun onStartClicked() {
        if (!isAccessibilityEnabled()) {
            Toast.makeText(this, "فعّل إذن الوصول أولاً", Toast.LENGTH_LONG).show()
            return
        }
        saveSettings()
        sendCommand(BotService.ACTION_START)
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
