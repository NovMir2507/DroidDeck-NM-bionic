package com.droiddeck.launcher

import android.app.ActivityManager
import android.content.Context
import android.os.Build

object HomeDeviceProfile {
    enum class Family { AYN, RETROID, OTHER }
    data class Device(val family: Family, val modelLabel: String, val totalMemoryGb: Int, val availableMemoryGb: Int, val safeGameMemoryGb: Int)
    enum class Preset(val title: String, val maxFps: Int, val resolutionLongEdge: Int) {
        ECO("Эконом / Тихий", 30, 960), BALANCED("Баланс", 45, 1280), MAXIMUM("Максимум", 60, 1920)
    }
    data class Recommendation(val preset: Preset, val maxFps: Int, val resolutionLongEdge: Int, val note: String)

    fun detect(context: Context): Device {
        val fingerprint = listOf(Build.MANUFACTURER, Build.MODEL, Build.DEVICE, Build.HARDWARE).joinToString(" ").lowercase()
        val family = when {
            listOf("ayn", "odin", "thor", "loki").any(fingerprint::contains) -> Family.AYN
            listOf("retroid", "rp4", "rp5", "pocket").any(fingerprint::contains) -> Family.RETROID
            else -> Family.OTHER
        }
        val memory = ActivityManager.MemoryInfo()
        runCatching { (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memory) }
        val total = (memory.totalMem / (1024L * 1024L * 1024L)).toInt().coerceAtLeast(1)
        val available = (memory.availMem / (1024L * 1024L * 1024L)).toInt().coerceAtLeast(0)
        val safe = (available - 2).coerceAtLeast(0).coerceAtMost((total - 3).coerceAtLeast(0))
        return Device(family, Build.MODEL.ifBlank { Build.DEVICE }, total, available, safe)
    }

    fun recommendation(device: Device, selected: Preset, batteryPercent: Int, thermalStatus: Int): Recommendation {
        val hot = Build.VERSION.SDK_INT >= 29 && thermalStatus >= android.os.PowerManager.THERMAL_STATUS_MODERATE
        val lowBattery = batteryPercent in 0..20
        val lowMemory = device.safeGameMemoryGb < 2
        val effective = when {
            (hot || lowBattery || lowMemory) && selected == Preset.MAXIMUM -> Preset.BALANCED
            (hot || lowBattery || lowMemory) && selected == Preset.BALANCED -> Preset.ECO
            else -> selected
        }
        val note = when {
            hot -> "Снижено из-за нагрева; дайте устройству остыть."
            lowBattery -> "Снижено для экономии заряда."
            lowMemory -> "Снижено с учётом свободной памяти Android."
            else -> "Рекомендация, не меняет параметры движка или игры."
        }
        return Recommendation(effective, effective.maxFps, effective.resolutionLongEdge, note)
    }

    fun loadPreset(context: Context): Preset = runCatching {
        Preset.valueOf(context.getSharedPreferences("home_launcher", Context.MODE_PRIVATE).getString("performance_preset", Preset.ECO.name)!!)
    }.getOrDefault(Preset.ECO)

    fun savePreset(context: Context, preset: Preset) {
        context.getSharedPreferences("home_launcher", Context.MODE_PRIVATE).edit().putString("performance_preset", preset.name).apply()
    }
}
