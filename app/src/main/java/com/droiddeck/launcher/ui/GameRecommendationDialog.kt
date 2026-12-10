package com.droiddeck.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.droiddeck.launcher.GameRecommendation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun GameRecommendationDialog(game: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember(game) { mutableStateOf<GameRecommendation.Report?>(null) }
    var loading by remember(game) { mutableStateOf(true) }
    androidx.compose.runtime.LaunchedEffect(game) {
        val value = withContext(Dispatchers.IO) { GameRecommendation.recommend(context, game) }
        report = value
        loading = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Разбор: $game") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (loading) Text("Сканируем доступные настройки…")
                else report?.let { r ->
                    Text("Консоль: ${r.device.modelLabel}")
                    Text("ОЗУ: ${r.device.totalMemoryGb} GB · доступно для игр: ${r.device.safeGameMemoryGb} GB")
                    Text("Пресет: ${r.preset.title}")
                    Text("Прогноз: до ${r.targetFps} FPS", style = MaterialTheme.typography.titleMedium)
                    Text("Разрешение: ${r.resolution}")
                    Text("FSR: ${if (r.fsrNeeded) "рекомендуется" else "не обязателен"}")
                    Text(r.note)
                    Text("Источники настроек: ${r.settings.take(12).joinToString { it.name }}${if (r.settings.size > 12) "…" else ""}", style = MaterialTheme.typography.bodySmall)
                    Text("Источники настройки не изменяются.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}
