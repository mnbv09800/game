package com.gamebot

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ThreadLocalRandom
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * قلب التطبيق: خدمة إمكانية وصول تُعيد إرسال اللمسات التي سجّلها المستخدم بنفسه.
 * لا تقرأ الشاشة ولا تفهم اللعبة؛ فقط تحوّل النسب المئوية إلى بكسل وتنفّذ الترتيب.
 */
class BotService : AccessibilityService() {

    companion object {
        const val ACTION_START = "com.gamebot.START"
        const val ACTION_STOP = "com.gamebot.STOP"
        const val ACTION_STATUS = "com.gamebot.STATUS"
        const val ACTION_STATUS_REQUEST = "com.gamebot.STATUS_REQUEST"
        const val EXTRA_RUNNING = "running"
        private const val GESTURE_TIMEOUT_MS = 1200L
        private const val SLEEP_SLICE_MS = 200L
    }

    @Volatile private var isRunning = false
    @Volatile private var serviceAlive = false
    @Volatile private var lastForegroundPackage = ""

    private val mainHandler = Handler(Looper.getMainLooper())
    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var overlayText: TextView? = null
    private var receiverRegistered = false

    /**
     * الخدمة محمية بـ BIND_ACCESSIBILITY_SERVICE، فلا يمكن للواجهة استدعاء startService
     * عليها مباشرة؛ الاتصال يتم عبر Broadcast داخلي مسجَّل أثناء حياة الخدمة.
     */
    private val commandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_START -> startBot()
                ACTION_STOP -> stopBot("إيقاف")
                ACTION_STATUS_REQUEST -> broadcastStatus()
            }
        }
    }

    private fun registerCommandReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_START)
            addAction(ACTION_STOP)
            addAction(ACTION_STATUS_REQUEST)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(commandReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(commandReceiver, filter)
        }
        receiverRegistered = true
    }

    override fun onCreate() {
        super.onCreate()
        BotConfig.installCrashLogger(applicationContext)
        serviceAlive = true
        val thread = HandlerThread("GameBotWorker").also { it.start() }
        workerThread = thread
        workerHandler = Handler(thread.looper)
        registerCommandReceiver()
        installOverlay()
        log("تم تفعيل خدمة البوت")
        broadcastStatus()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // على بعض الأجهزة (مثل MIUI) لا يُسمح بإضافة النافذة في onCreate قبل اكتمال الربط
        if (overlayView == null) installOverlay()
        log("جاهز للعمل")
        updateOverlay("بوت اللعبة • جاهز")
        broadcastStatus()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            event.packageName?.toString()?.let { lastForegroundPackage = it }
        }
    }

    override fun onInterrupt() {
        isRunning = false
        log("تمت مقاطعة الخدمة من النظام")
        updateOverlay("بوت اللعبة • مُقاطَع")
        broadcastStatus()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startBot()
            ACTION_STOP -> stopBot("إيقاف")
            ACTION_STATUS_REQUEST -> broadcastStatus()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        serviceAlive = false
        isRunning = false
        if (receiverRegistered) {
            try {
                unregisterReceiver(commandReceiver)
            } catch (_: Exception) {
                // تجنّب أي استثناء عند التفكيك
            }
            receiverRegistered = false
        }
        removeOverlay()
        workerHandler?.looper?.quitSafely()
        workerThread = null
        workerHandler = null
        log("تم إيقاف الخدمة")
        super.onDestroy()
    }

    // ------------------------------------------------------------------------
    // الشريط العائم (TYPE_ACCESSIBILITY_OVERLAY لا يحتاج إذناً منفصلاً)
    // ------------------------------------------------------------------------

    private fun installOverlay() {
        try {
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            windowManager = wm

            val bar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(Color.parseColor("#F2232734"))
                setPadding(16, 10, 12, 10)
            }

            val label = TextView(this).apply {
                text = "✦ بوت اللعبة • جاهز"
                textSize = 13f
                setTextColor(getColor(R.color.sand_light))
                overlayText = this
            }
            bar.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = 10
            })

            val play = Button(this).apply {
                text = "▶"
                textSize = 16f
                isAllCaps = false
                setTextColor(getColor(R.color.bg_deep))
                setBackgroundResource(R.drawable.bg_pill_sand)
                setOnClickListener { startBot() }
            }
            val stop = Button(this).apply {
                text = "⏹"
                textSize = 16f
                isAllCaps = false
                setTextColor(getColor(R.color.text_main))
                setBackgroundResource(R.drawable.bg_pill_danger)
                setOnClickListener { stopBot("إيقاف من الشريط العائم") }
            }
            bar.addView(play)
            bar.addView(stop)

            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 24
                y = 96
            }
            wm.addView(bar, lp)
            overlayView = bar
        } catch (e: Exception) {
            log("تعذّر تركيب الشريط العائم: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun removeOverlay() {
        try {
            overlayView?.let { windowManager?.removeView(it) }
        } catch (_: Exception) {
            // تجنّب WindowLeaked عند إزالة نافذة سبقت إزالتها
        } finally {
            overlayView = null
            overlayText = null
            windowManager = null
        }
    }

    private fun updateOverlay(text: String) {
        mainHandler.post { overlayText?.text = text }
    }

    // ------------------------------------------------------------------------
    // التشغيل والإيقاف
    // ------------------------------------------------------------------------

    private fun startBot() {
        if (isRunning) return
        val cfg = BotConfig.load(this)
        cfg.save(this)
        isRunning = true
        log("▶ بدء التشغيل")
        updateOverlay("بوت اللعبة • بدء")
        broadcastStatus()
        workerHandler?.post { runLoop() }
    }

    private fun stopBot(reason: String) {
        if (!isRunning) {
            broadcastStatus()
            return
        }
        isRunning = false
        log("⏹ توقف: $reason")
        updateOverlay("بوت اللعبة • متوقف")
        broadcastStatus()
    }

    private fun broadcastStatus() {
        val intent = Intent(ACTION_STATUS)
            .setPackage(packageName)
            .putExtra(EXTRA_RUNNING, isRunning)
        sendBroadcast(intent)
    }

    private fun log(message: String) {
        BotConfig.appendLog(this, message)
    }

    // ------------------------------------------------------------------------
    // حلقة الدورات (تعمل بالكامل على خيط GameBotWorker)
    // ------------------------------------------------------------------------

    private fun runLoop() {
        var cycle = 0
        try {
            val cfg = BotConfig.load(this)
            while (isRunning && serviceAlive) {
                if (cfg.maxRuns > 0 && cycle >= cfg.maxRuns) {
                    log("اكتمل العدد المطلوب (${cfg.maxRuns} دورة)")
                    stopBot("اكتمل العدد")
                    return
                }
                cycle++
                log("بدء الدورة $cycle")

                if (cfg.packageGuard && cfg.gamePackage.isNotBlank() && !isGameInForeground(cfg)) {
                    log("انتظار واجهة اللعبة (${cfg.gamePackage})...")
                    while (isRunning && serviceAlive && !isGameInForeground(cfg)) {
                        sleepInterruptible(800)
                    }
                    if (!isRunning || !serviceAlive) return
                }

                for (key in cfg.taskOrder) {
                    if (!isRunning || !serviceAlive) return
                    val group = cfg.groups[key] ?: continue
                    if (!group.enabled || group.steps.isEmpty()) continue

                    val title = BotConfig.groupTitle(key)
                    updateOverlay("بوت اللعبة • دورة $cycle • $title")
                    log("مجموعة: $title")

                    for (iteration in 1..group.repeat.coerceAtLeast(1)) {
                        for (step in group.steps) {
                            if (!isRunning || !serviceAlive) return
                            try {
                                dispatchStep(step, cfg)
                            } catch (e: Exception) {
                                log("تعذّر إرسال لمسة (${step.name.ifBlank { step.type }}): ${e.message}")
                            }
                            sleepInterruptible(step.delayMs)
                        }
                    }
                    sleepInterruptible(cfg.pauseBetweenGroupsMs)
                }
                sleepInterruptible(cfg.cycleDelayMs)
            }
            stopBot("انتهت الحلقة")
        } catch (e: Exception) {
            log("خطأ: ${e.message}")
            stopBot("خطأ غير متوقع")
        }
    }

    private fun isGameInForeground(cfg: BotConfig): Boolean =
        lastForegroundPackage.equals(cfg.gamePackage, ignoreCase = true)

    /** ينام على دفعات ≤200ms حتى يستجيب زر الإيقاف فوراً أثناء الانتظارات الطويلة. */
    private fun sleepInterruptible(delayMs: Int) {
        var remaining = delayMs.toLong()
        while (remaining > 0 && isRunning && serviceAlive) {
            val slice = minOf(SLEEP_SLICE_MS, remaining)
            try {
                Thread.sleep(slice)
            } catch (_: InterruptedException) {
                return
            }
            remaining -= slice
        }
    }

    /**
     * تحويل خطوة نسبية إلى GestureDescription وإرسالها على الخيط الرئيسي،
     * مع انتظار اكتمالها (أو إلغائها / مهلة 1200ms) حتى لا تتداخل لمستان.
     */
    private fun dispatchStep(step: BotStep, cfg: BotConfig) {
        val dm = resources.displayMetrics
        val width = dm.widthPixels.toFloat()
        val height = dm.heightPixels.toFloat()

        val jitter = if (cfg.jitterPx > 0) {
            ThreadLocalRandom.current().nextInt(-cfg.jitterPx, cfg.jitterPx + 1).toFloat()
        } else 0f

        val x1 = (step.x1 * width + jitter).coerceIn(0f, width)
        val y1 = (step.y1 * height + jitter).coerceIn(0f, height)
        val x2 = (step.x2 * width + jitter).coerceIn(0f, width)
        val y2 = (step.y2 * height + jitter).coerceIn(0f, height)

        val isSwipe = step.type == "swipe"
        val duration = (if (isSwipe) cfg.swipeDurationMs else cfg.tapDurationMs).toLong().coerceAtLeast(1L)

        val path = Path().apply {
            moveTo(x1, y1)
            if (isSwipe) lineTo(x2, y2)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, duration))
            .build()

        val done = CountDownLatch(1)
        val dispatched = AtomicBoolean(false)
        mainHandler.post {
            try {
                val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
                    override fun onCompleted(g: GestureDescription) { done.countDown() }
                    override fun onCancelled(g: GestureDescription) { done.countDown() }
                }, null)
                dispatched.set(accepted)
            } catch (e: Exception) {
                log("رفض النظام إرسال اللمسة: ${e.message}")
            } finally {
                if (!dispatched.get()) done.countDown()
            }
        }

        done.await(GESTURE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        if (!dispatched.get()) {
            throw IllegalStateException("لم يقبل النظام اللمسة")
        }
    }
}
