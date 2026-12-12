package com.twv.viewers.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.twv.viewers.StreamTab
import com.twv.viewers.data.SettingsStore
import com.twv.viewers.data.SyncManager
import kotlinx.coroutines.launch

/** Языки трансляций для фильтра главной страницы: код ISO → название. */
private val LANGUAGES = listOf(
    "ru" to "Русский", "en" to "English", "uk" to "Українська", "de" to "Deutsch",
    "es" to "Español", "fr" to "Français", "pt" to "Português", "pl" to "Polski",
    "tr" to "Türkçe", "it" to "Italiano", "ja" to "日本語", "ko" to "한국어", "zh" to "中文"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(settings: SettingsStore, sync: SyncManager, onBack: () -> Unit) {
    val chat by settings.chatEnabled.collectAsState(initial = true)
    val notify by settings.notifyFavorites.collectAsState(initial = false)
    val favorites by settings.favorites.collectAsState(initial = emptySet())
    val favChannels by settings.favoriteChannels.collectAsState(initial = emptySet())
    val languages by settings.streamLanguages.collectAsState(initial = emptySet())
    val showOwner by settings.showOwner.collectAsState(initial = false)
    val fadeMisses by settings.fadeAfterMisses.collectAsState(initial = com.twv.viewers.DEFAULT_FADE_AFTER_MISSES)
    val tabs by settings.streamTabs.collectAsState(initial = emptyList())
    val syncOn by settings.syncEnabled.collectAsState(initial = true)
    val account by settings.syncAccount.collectAsState(initial = null)
    val syncStatus by sync.status.collectAsState()
    // null — диалог закрыт; StreamTab с пустым id — новая вкладка; иначе правка существующей.
    var editing by remember { mutableStateOf<StreamTab?>(null) }
    val scope = rememberCoroutineScope()

    val signIn = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        scope.launch { sync.onSignInResult(res.data) }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch { settings.setNotifyFavorites(granted) }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
            }
            Text(
                "Настройки", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        SettingRow(
            title = "Читать чат",
            hint = "Добавляет в список авторов сообщений, которых нет в списке Twitch",
            checked = chat,
            onChange = { scope.launch { settings.setChatEnabled(it) } }
        )
        SettingRow(
            title = "Показывать владельца канала",
            hint = "Если стример сам смотрит свой стрим (есть в списке зрителей или пишет в чат), он будет в списке",
            checked = showOwner,
            onChange = { scope.launch { settings.setShowOwner(it) } }
        )
        StepperRow(
            title = "Отсутствий до затухания",
            hint = "Сколько проходов подряд зритель не должен находиться в списке, чтобы затемниться (потом ещё один — и удаление). Больше — меньше ложных «выходов»",
            value = fadeMisses, min = 1, max = com.twv.viewers.MAX_FADE_AFTER_MISSES,
            onChange = { scope.launch { settings.setFadeAfterMisses(it) } }
        )
        SettingRow(
            title = "Уведомлять об избранных",
            hint = "Когда избранный зритель заходит в канал. Работает, пока приложение открыто на канале",
            checked = notify,
            onChange = { on ->
                if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    scope.launch { settings.setNotifyFavorites(on) }
                }
            }
        )
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Язык списка стримов", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "Язык трансляции (ничего не выбрано — любой)", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LANGUAGES.forEach { (code, name) ->
                    FilterChip(
                        selected = code in languages,
                        onClick = { scope.launch { settings.setStreamLanguages(if (code in languages) languages - code else languages + code) } },
                        label = { Text(name) }
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Вкладки на главной", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "Кроме «Избранное» и «Онлайн» можно добавить свои: название, теги и пределы онлайна и фолловеров. " +
                    "Язык трансляции выше действует на «Онлайн» и на свои вкладки",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            tabs.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            filterSummary(t.toFilter(emptySet())).ifEmpty { "без ограничений" },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { editing = t }) { Text("Изменить") }
                    TextButton(onClick = { scope.launch { settings.deleteStreamTab(t.id) } }) { Text("Удалить") }
                }
            }
            TextButton(onClick = { editing = StreamTab(id = "", name = "") }) { Text("+ Добавить вкладку") }
        }
        SettingRow(
            title = "Синхронизация с Google",
            hint = "Настройки, избранные зрители и каналы хранятся в скрытой папке приложения на вашем Google Drive и совпадают на всех устройствах",
            checked = syncOn,
            onChange = { scope.launch { settings.setSyncEnabled(it) } }
        )
        if (syncOn) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (account == null) {
                    Text(
                        "Чтобы синхронизировать, войдите в аккаунт Google",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = {
                        scope.launch {
                            sync.beginSignIn()?.let { signIn.launch(IntentSenderRequest.Builder(it.intentSender).build()) }
                        }
                    }) { Text("Войти в Google") }
                } else {
                    Text("Аккаунт: $account", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    Row {
                        TextButton(onClick = { sync.syncNow() }) { Text("Синхронизировать сейчас") }
                        TextButton(onClick = { scope.launch { sync.signOut() } }) { Text("Выйти") }
                    }
                }
                if (syncStatus.isNotEmpty()) {
                    Text(syncStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Избранных зрителей: ${favorites.size}", Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (favorites.isNotEmpty()) {
                TextButton(onClick = { scope.launch { settings.clearFavorites() } }) { Text("Очистить") }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Избранных каналов: ${favChannels.size}", Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (favChannels.isNotEmpty()) {
                TextButton(onClick = { scope.launch { settings.clearFavoriteChannels() } }) { Text("Очистить") }
            }
        }
    }

    editing?.let { tab ->
        TabDialog(
            initial = tab,
            onDismiss = { editing = null },
            onSave = { saved ->
                editing = null
                scope.launch { settings.saveStreamTab(saved) }
            }
        )
    }
}

/** Создание и правка своей вкладки главной. Пустое число = без ограничения. */
@Composable
private fun TabDialog(initial: StreamTab, onDismiss: () -> Unit, onSave: (StreamTab) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var tagsText by remember { mutableStateOf(initial.tags.joinToString(", ")) }
    var minV by remember { mutableStateOf(initial.minViewers?.toString().orEmpty()) }
    var maxV by remember { mutableStateOf(initial.maxViewers?.toString().orEmpty()) }
    var minF by remember { mutableStateOf(initial.minFollowers?.toString().orEmpty()) }
    var maxF by remember { mutableStateOf(initial.maxFollowers?.toString().orEmpty()) }

    // Пусто = null; не число = ошибка (Result.failure).
    fun parse(t: String): Result<Int?> {
        val v = t.trim()
        if (v.isEmpty()) return Result.success(null)
        val n = v.toIntOrNull()
        return if (n != null && n >= 0) Result.success(n) else Result.failure(IllegalArgumentException(v))
    }
    val pMinV = parse(minV); val pMaxV = parse(maxV); val pMinF = parse(minF); val pMaxF = parse(maxF)
    val numbersOk = listOf(pMinV, pMaxV, pMinF, pMaxF).all { it.isSuccess }
    val rangeOk = numbersOk &&
        (pMinV.getOrNull() == null || pMaxV.getOrNull() == null || pMinV.getOrNull()!! <= pMaxV.getOrNull()!!) &&
        (pMinF.getOrNull() == null || pMaxF.getOrNull() == null || pMinF.getOrNull()!! <= pMaxF.getOrNull()!!)
    val canSave = name.isNotBlank() && rangeOk

    val numberKeys = KeyboardOptions(keyboardType = KeyboardType.Number)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isEmpty()) "Новая вкладка" else "Вкладка") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text("Название вкладки") }, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tagsText, onValueChange = { tagsText = it },
                    label = { Text("Теги через запятую") }, modifier = Modifier.fillMaxWidth()
                )
                Text("Онлайн (зрители на стриме)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minV, onValueChange = { minV = it }, singleLine = true, label = { Text("от") },
                        isError = pMinV.isFailure, keyboardOptions = numberKeys, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxV, onValueChange = { maxV = it }, singleLine = true, label = { Text("до") },
                        isError = pMaxV.isFailure, keyboardOptions = numberKeys, modifier = Modifier.weight(1f)
                    )
                }
                Text("Фолловеры канала", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minF, onValueChange = { minF = it }, singleLine = true, label = { Text("от") },
                        isError = pMinF.isFailure, keyboardOptions = numberKeys, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxF, onValueChange = { maxF = it }, singleLine = true, label = { Text("до") },
                        isError = pMaxF.isFailure, keyboardOptions = numberKeys, modifier = Modifier.weight(1f)
                    )
                }
                if (numbersOk && !rangeOk) {
                    Text("«от» не может быть больше «до»", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        StreamTab(
                            id = initial.id.ifEmpty { "tab-" + System.currentTimeMillis() },
                            name = name.trim(),
                            tags = tagsText.split(',', '\n').map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }.distinct(),
                            minViewers = pMinV.getOrNull(), maxViewers = pMaxV.getOrNull(),
                            minFollowers = pMinF.getOrNull(), maxFollowers = pMaxF.getOrNull()
                        )
                    )
                }
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun StepperRow(title: String, hint: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = { onChange(value - 1) }, enabled = value > min) { Text("−") }
        Text(value.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        TextButton(onClick = { onChange(value + 1) }, enabled = value < max) { Text("+") }
    }
}

@Composable
private fun SettingRow(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
