package com.gamebot

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val GROUP_ATTACK = "attack"
const val GROUP_TRAIN = "train"
const val GROUP_COLLECT = "collect"
const val GROUP_UPGRADE = "upgrade"

val ALL_GROUPS: List<String> = listOf(GROUP_ATTACK, GROUP_TRAIN, GROUP_COLLECT, GROUP_UPGRADE)

/** خطوة واحدة: نقرة أو سحبة بإحداثيات نسبية [0..1] من أبعاد الشاشة. */
data class BotStep(
    var name: String = "",
    var type: String = "tap",      // "tap" أو "swipe"
    var x1: Float = 0.5f,
    var y1: Float = 0.5f,
    var x2: Float = 0.5f,
    var y2: Float = 0.5f,
    var delayMs: Int = 900         // الانتظار بعد تنفيذ الخطوة
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("type", type)
        put("x1", x1.toDouble())
        put("y1", y1.toDouble())
        put("x2", x2.toDouble())
        put("y2", y2.toDouble())
        put("delayMs", delayMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): BotStep = BotStep(
            name = obj.optString("name", ""),
            type = if (obj.optString("type", "tap") == "swipe") "swipe" else "tap",
            x1 = optRatio(obj, "x1", 0.5f),
            y1 = optRatio(obj, "y1", 0.5f),
            x2 = optRatio(obj, "x2", 0.5f),
            y2 = optRatio(obj, "y2", 0.5f),
            delayMs = obj.optInt("delayMs", 900).coerceAtLeast(0)
        )

        private fun optRatio(obj: JSONObject, key: String, def: Float): Float =
            if (obj.has(key) && !obj.isNull(key)) {
                obj.getDouble(key).toFloat().coerceIn(0f, 1f)
            } else {
                def
            }
    }
}

/** مجموعة خطوات (هجوم / تدريب / جمع / ترقيات). */
data class BotGroup(
    var key: String = GROUP_ATTACK,
    var enabled: Boolean = true,
    var repeat: Int = 1,
    var steps: MutableList<BotStep> = mutableListOf()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("key", key)
        put("enabled", enabled)
        put("repeat", repeat)
        put("steps", JSONArray().apply { steps.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(key: String, obj: JSONObject): BotGroup {
            val steps = mutableListOf<BotStep>()
            val arr = obj.optJSONArray("steps")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    steps.add(BotStep.fromJson(item))
                }
            }
            return BotGroup(
                key = key,
                enabled = obj.optBoolean("enabled", true),
                repeat = obj.optInt("repeat", 1).coerceAtLeast(1),
                steps = steps
            )
        }
    }
}

/** الإعدادات الكاملة المحفوظة في filesDir/bot_config.json. */
data class BotConfig(
    var version: Int = 1,
    var gamePackage: String = "",
    var packageGuard: Boolean = false,
    var jitterPx: Int = 6,
    var tapDurationMs: Int = 70,
    var swipeDurationMs: Int = 350,
    var cycleDelayMs: Int = 12000,
    var pauseBetweenGroupsMs: Int = 1500,
    var maxRuns: Int = 0,                 // 0 = لا نهائي
    var taskOrder: MutableList<String> = ALL_GROUPS.toMutableList(),
    var groups: MutableMap<String, BotGroup> = defaultGroups()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("version", version)
        put("gamePackage", gamePackage)
        put("packageGuard", packageGuard)
        put("jitterPx", jitterPx)
        put("tapDurationMs", tapDurationMs)
        put("swipeDurationMs", swipeDurationMs)
        put("cycleDelayMs", cycleDelayMs)
        put("pauseBetweenGroupsMs", pauseBetweenGroupsMs)
        put("maxRuns", maxRuns)
        put("taskOrder", JSONArray().apply { taskOrder.forEach { put(it) } })
        put("groups", JSONObject().apply {
            for (key in ALL_GROUPS) {
                put(key, (groups[key] ?: BotGroup(key = key)).toJson())
            }
        })
    }

    fun save(context: Context) {
        synchronized(FILE_LOCK) {
            configFile(context).writeText(toJson().toString(2), Charsets.UTF_8)
        }
    }

    companion object {
        const val CONFIG_FILE = "bot_config.json"
        const val LOG_FILE = "bot_log.txt"
        private const val MAX_LOG_LINES = 80
        private val FILE_LOCK = Any()

        fun configFile(context: Context): File = File(context.filesDir, CONFIG_FILE)
        fun logFile(context: Context): File = File(context.filesDir, LOG_FILE)

        fun defaultGroups(): MutableMap<String, BotGroup> = linkedMapOf(
            GROUP_ATTACK to BotGroup(key = GROUP_ATTACK, repeat = 3),
            GROUP_TRAIN to BotGroup(key = GROUP_TRAIN, repeat = 1),
            GROUP_COLLECT to BotGroup(key = GROUP_COLLECT, repeat = 1),
            GROUP_UPGRADE to BotGroup(key = GROUP_UPGRADE, repeat = 1)
        )

        fun groupTitle(key: String): String = when (key) {
            GROUP_ATTACK -> "الهجوم على قواعد الأصدقاء"
            GROUP_TRAIN -> "تدريب الجنود"
            GROUP_COLLECT -> "جمع الموارد (ثانوي)"
            GROUP_UPGRADE -> "الترقيات"
            else -> key
        }

        fun load(context: Context): BotConfig {
            val file = configFile(context)
            if (!file.exists()) return BotConfig().also { it.save(context) }
            return try {
                val root = JSONObject(file.readText(Charsets.UTF_8))
                val cfg = BotConfig(
                    version = root.optInt("version", 1),
                    gamePackage = root.optString("gamePackage", ""),
                    packageGuard = root.optBoolean("packageGuard", false),
                    jitterPx = root.optInt("jitterPx", 6).coerceAtLeast(0),
                    tapDurationMs = root.optInt("tapDurationMs", 70).coerceAtLeast(1),
                    swipeDurationMs = root.optInt("swipeDurationMs", 350).coerceAtLeast(1),
                    cycleDelayMs = root.optInt("cycleDelayMs", 12000).coerceAtLeast(0),
                    pauseBetweenGroupsMs = root.optInt("pauseBetweenGroupsMs", 1500).coerceAtLeast(0),
                    maxRuns = root.optInt("maxRuns", 0).coerceAtLeast(0)
                )
                val order = mutableListOf<String>()
                root.optJSONArray("taskOrder")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val key = arr.optString(i)
                        if (key in ALL_GROUPS && key !in order) order.add(key)
                    }
                }
                for (key in ALL_GROUPS) if (key !in order) order.add(key)
                cfg.taskOrder = order

                val groupsObj = root.optJSONObject("groups")
                val groups = defaultGroups()
                if (groupsObj != null) {
                    for (key in ALL_GROUPS) {
                        groupsObj.optJSONObject(key)?.let { groups[key] = BotGroup.fromJson(key, it) }
                    }
                }
                cfg.groups = groups
                cfg
            } catch (e: Exception) {
                appendLog(context, "تعذّرت قراءة bot_config.json، استُخدمت الإعدادات الافتراضية: ${e.message}")
                BotConfig().also { it.save(context) }
            }
        }

        fun appendLog(context: Context, message: String) {
            synchronized(FILE_LOCK) {
                val file = logFile(context)
                val previous = if (file.exists()) {
                    file.readText(Charsets.UTF_8).lineSequence().toList()
                } else {
                    emptyList()
                }
                val stamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                val lines = (previous + "$stamp  $message").takeLast(MAX_LOG_LINES)
                file.writeText(lines.joinToString("\n") + "\n", Charsets.UTF_8)
            }
        }

        fun getLog(context: Context): String = synchronized(FILE_LOCK) {
            val file = logFile(context)
            if (file.exists()) file.readText(Charsets.UTF_8) else ""
        }

        /** يسجّل أي انهيار غير متوقع في bot_log.txt لتسهيل التشخيص على الهاتف. */
        fun installCrashLogger(context: Context) {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try {
                    appendLog(context, "انهيار (${thread.name}): ${throwable.javaClass.simpleName}: ${throwable.message}")
                } catch (_: Exception) {
                    // لا نعطّل معالج النظام الأصلي
                }
                previous?.uncaughtException(thread, throwable)
            }
        }
    }
}
