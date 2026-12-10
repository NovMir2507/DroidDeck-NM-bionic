package com.droiddeck.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.droiddeck.launcher.files.AllFilesAccess
import java.io.File
import java.util.ArrayDeque
import java.util.Locale

object HomeRomLibrary {
    private const val MAX_RESULTS = 4000
    private val extensions = setOf("chd", "iso", "cue", "cso", "nsp", "xci")
    private val folders = linkedMapOf("ps1" to "PS1", "ps2" to "PS2", "psp" to "PSP", "switch" to "Switch")

    data class Rom(val file: File, val title: String, val platform: String) {
        val key: String get() = "rom:${file.absolutePath}"
    }

    data class Emulator(val platform: String, val name: String, val packageNames: List<String>, val storeId: String?) {
        fun installedPackage(context: Context): String? = packageNames.firstOrNull { pkg ->
            runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
        }
    }

    val emulators = listOf(
        Emulator("ps1", "DuckStation", listOf("com.github.stenzek.duckstation", "com.stenzek.duckstation"), "com.github.stenzek.duckstation"),
        Emulator("ps2", "AetherSX2", listOf("xyz.aethersx2.android", "com.aethersx2.android"), "xyz.aethersx2.android"),
        Emulator("psp", "PPSSPP", listOf("org.ppsspp.ppsspp", "org.ppsspp.ppssppgold"), "org.ppsspp.ppsspp"),
        Emulator("switch", "Nintendo Switch emulator", listOf("org.yuzu.yuzu_emu", "org.ryujinx.android"), null),
    )

    fun scan(root: File = File("/storage/emulated/0/Roms")): List<Rom> {
        if (!root.isDirectory) return emptyList()
        val result = ArrayList<Rom>()
        for ((folder, label) in folders) {
            val dir = File(root, folder)
            if (!dir.isDirectory) continue
            val pending = ArrayDeque<Pair<File, Int>>()
            pending.add(dir to 0)
            while (pending.isNotEmpty() && result.size < MAX_RESULTS) {
                val (current, depth) = pending.removeFirst()
                val children = runCatching { current.listFiles().orEmpty().sortedBy { it.name.lowercase(Locale.ROOT) } }.getOrDefault(emptyList())
                for (file in children) {
                    if (result.size >= MAX_RESULTS) break
                    if (file.isDirectory && depth < 5) pending.add(file to depth + 1)
                    else if (file.isFile && file.extension.lowercase(Locale.ROOT) in extensions) {
                        val title = file.nameWithoutExtension.replace('_', ' ').trim().ifBlank { file.name }
                        result += Rom(file, title, folder)
                    }
                }
            }
        }
        return result.distinctBy { runCatching { it.file.canonicalPath }.getOrDefault(it.file.absolutePath) }
            .sortedWith(compareBy<Rom> { platforms.keys.indexOf(it.platform) }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    }

    fun hasStorageAccess(context: Context): Boolean = !AllFilesAccess.missing() || File("/storage/emulated/0/Roms").canRead()

    fun requestStorageAccess(context: Context) {
        if (AllFilesAccess.missing()) AllFilesAccess.open(context)
        else runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun launch(context: Context, rom: Rom): LaunchResult {
        val emulator = emulators.firstOrNull { it.platform == rom.platform } ?: return LaunchResult.Unsupported
        val pkg = emulator.installedPackage(context) ?: return LaunchResult.Missing(emulator)
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.logs", rom.file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/octet-stream").setPackage(pkg)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            LaunchResult.Started
        } catch (_: Exception) {
            LaunchResult.Failed(emulator)
        }
    }

    fun installIntent(context: Context, emulator: Emulator): Intent = if (emulator.storeId != null) {
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${Uri.encode(emulator.storeId)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } else {
        Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=${Uri.encode("${emulator.name} Android emulator")}&c=apps")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    sealed interface LaunchResult {
        data object Started : LaunchResult
        data class Missing(val emulator: Emulator) : LaunchResult
        data class Failed(val emulator: Emulator) : LaunchResult
        data object Unsupported : LaunchResult
    }
}
