package com.droiddeck.launcher

import android.content.Context
import com.droiddeck.launcher.core.FexPreset
import com.droiddeck.launcher.core.GameEnvironment
import com.droiddeck.launcher.core.GameEnvironmentOptions
import com.droiddeck.launcher.core.GameResolution
import com.droiddeck.launcher.gpu.FrameGen
import com.droiddeck.launcher.session.GameEnvironmentStore
import com.droiddeck.launcher.session.SessionPrefs
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Read-only settings inventory and game recommendation engine. It never writes launcher/game/container settings. */
object GameRecommendation {
    data class Setting(val name: String, val value: String?, val source: String)

    data class Report(
        val device: HomeDeviceProfile.Device,
        val preset: HomeDeviceProfile.Preset,
        val game: String,
        val settings: List<Setting>,
        val targetFps: Int,
        val resolution: String,
        val fsrNeeded: Boolean,
        val confidence: String,
        val note: String,
    )

    private const val CACHE_FILE = "recommendation-cache.json"
    private const val CACHE_TTL_MS = 24L * 60L * 60L * 1000L
    private val memoryCache = ConcurrentHashMap<String, Report>()

    /** Collects only settings that the application/container already exposes. */
    fun scan(context: Context): List<Setting> {
        val out = LinkedHashMap<String, Setting>()
        val env = runCatching { GameEnvironmentStore.read(context) }.getOrNull()
        env?.shared?.forEach { (name, value) ->
            out[name] = Setting(name, value, "container")
        }
        for (option in GameEnvironmentOptions.all) {
            out.putIfAbsent(option.name, Setting(option.name, option.value.takeIf { it.isNotEmpty() }, "container-option"))
        }
        FexPreset.all.forEach { preset ->
            out.putIfAbsent("FEX_PRESET_${preset.id.ifBlank { "DEFAULT" }}", Setting("FEX_PRESET_${preset.id.ifBlank { "DEFAULT" }}", preset.id.ifBlank { "DEFAULT" }, "FEX preset"))
        }
        FrameGen.Mode.OFF.engine.let { out.putIfAbsent("FRAME_GENERATION", Setting("FRAME_GENERATION", it, "launcher")) }
        listOf("30", "45", "60").forEach { fps -> out.putIfAbsent("FPS_$fps", Setting("FPS_$fps", fps, "launcher")) }
        GameResolution.aspects.forEach { aspect ->
            out.putIfAbsent("RESOLUTION_${aspect.label}", Setting("RESOLUTION_${aspect.label}", aspect.sizes.joinToString { "${it.width}x${it.height}" }, "launcher"))
        }
        return out.values.toList().sortedBy { it.name }
    }

    fun settingsSummary(context: Context): String = scan(context).joinToString(", ") { s ->
        s.value?.takeIf { it.isNotBlank() }?.let { "${s.name}=$it" } ?: s.name
    }

    private fun cacheKey(device: HomeDeviceProfile.Device, preset: HomeDeviceProfile.Preset, game: String): String =
        "${device.modelLabel}|${device.totalMemoryGb}|${preset.name}|${game.lowercase(Locale.ROOT)}"

    private fun cacheFile(context: Context): File = File(context.filesDir, CACHE_FILE)

    fun cached(context: Context, device: HomeDeviceProfile.Device, preset: HomeDeviceProfile.Preset, game: String): Report? {
        val key = cacheKey(device, preset, game)
        memoryCache[key]?.let { return it }
        val file = cacheFile(context)
        if (!file.isFile || System.currentTimeMillis() - file.lastModified() > CACHE_TTL_MS) return null
        val all = runCatching { org.json.JSONObject(file.readText()) }.getOrNull() ?: return null
        val obj = all.optJSONObject(key) ?: return null
        val report = Report(
            device = device,
            preset = preset,
            game = obj.optString("game", game),
            settings = obj.optJSONArray("settings")?.let { arr -> (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { Setting(it.optString("name"), it.optString("value", ""), it.optString("source")) } } }.orEmpty(),
            targetFps = obj.optInt("targetFps", preset.maxFps),
            resolution = obj.optString("resolution", "1280x720"),
            fsrNeeded = obj.optBoolean("fsrNeeded"),
            confidence = obj.optString("confidence", "low"),
            note = obj.optString("note", "Использован локальный кэш."),
        )
        memoryCache[key] = report
        return report
    }

    private fun saveCache(context: Context, key: String, report: Report) {
        memoryCache[key] = report
        val file = cacheFile(context)
        val all = runCatching { org.json.JSONObject(file.readText()) }.getOrNull() ?: org.json.JSONObject()
        val settings = org.json.JSONArray().apply {
            report.settings.take(80).forEach { s -> put(org.json.JSONObject().put("name", s.name).put("value", s.value ?: org.json.JSONObject.NULL).put("source", s.source)) }
        }
        all.put(key, org.json.JSONObject()
            .put("game", report.game)
            .put("settings", settings)
            .put("targetFps", report.targetFps)
            .put("resolution", report.resolution)
            .put("fsrNeeded", report.fsrNeeded)
            .put("confidence", report.confidence)
            .put("note", report.note))
        runCatching { file.writeText(all.toString()) }
    }

    /** No changes are applied. The network call is optional and bounded to 1.5 seconds. */
    fun recommend(context: Context, game: String, preset: Preset = HomeDeviceProfile.loadPreset(context)): Report {
        val device = HomeDeviceProfile.detect(context)
        val key = cacheKey(device, preset, game)
        cached(context, device, preset, game)?.let { return it }
        val settings = scan(context)

        val prompt = "какой фпс на \"${device.modelLabel}\" (${device.totalMemoryGb} ОЗУ) на \"${preset.title}\" нужен ли фср в \"$game\""
        val remote = fetchRemote(prompt)
        val targetFps = remote?.optInt("fps", -1)?.takeIf { it in 20..120 } ?: when {
            device.safeGameMemoryGb >= 8 && preset == HomeDeviceProfile.Preset.MAXIMUM -> 60
            preset == HomeDeviceProfile.Preset.BALANCED -> 45
            else -> 30
        }
        val resolution = remote?.optString("resolution")?.takeIf { it.matches(Regex("\\d+x\\d+")) } ?: when (preset) {
            HomeDeviceProfile.Preset.ECO -> "960x540"
            HomeDeviceProfile.Preset.BALANCED -> "1280x720"
            HomeDeviceProfile.Preset.MAXIMUM -> "1920x1080"
        }
        val fsr = remote?.optBoolean("fsr", false) ?: (targetFps > 45 || device.safeGameMemoryGb < 6 || preset == HomeDeviceProfile.Preset.ECO)
        val confidence = if (remote != null) "online" else "local"
        val note = if (remote != null) "Вариант получен по краткому запросу и сохранён локально." else
            "Без сети: локальная оценка для стабильного FPS с запасом ОЗУ и нагрева."
        val report = Report(device, preset, game, settings, targetFps, resolution, fsr, confidence, note)
        saveCache(context, key, report)
        return report
    }

    private fun fetchRemote(prompt: String): org.json.JSONObject? {
        val endpoints = listOf(
            "https://api.groq.com/openai/v1/chat/completions",
            "https://api.openai.com/v1/chat/completions",
        )
        val envKey = System.getenv("DROIDDECK_AI_KEY")?.takeIf { it.isNotBlank() } ?: System.getenv("OPENAI_API_KEY")?.takeIf { it.isNotBlank() }
            ?: return null
        val body = org.json.JSONObject()
            .put("model", "llama-3.1-8b-instant")
            .put("temperature", 0)
            .put("messages", org.json.JSONArray()
                .put(org.json.JSONObject().put("role", "system").put("content", "Answer JSON only: {\"fps\":number,\"resolution\":\"WxH\",\"fsr\":boolean}"))
                .put(org.json.JSONObject().put("role", "user").put("content", prompt)))
        for (endpoint in endpoints) {
            val result = runCatching {
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 1500
                    readTimeout = 1500
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Authorization", "Bearer $envKey")
                    doOutput = true
                }
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                if (connection.responseCode !in 200..299) return@runCatching null
                val answer = connection.inputStream.bufferedReader().use { it.readText() }
                val root = org.json.JSONObject(answer)
                val text = root.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
                val jsonText = text.substringAfter('{', "").let { if (it.isNotEmpty()) "{$it" else "" }.substringBeforeLast('}', "").let { if (it.isNotEmpty()) "$it}" else "" }
                runCatching { org.json.JSONObject(jsonText) }.getOrNull()
            }.getOrNull()
            if (result != null) return result
        }
        return null
    }
}
