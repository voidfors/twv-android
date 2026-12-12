package com.twv.viewers.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twv.viewers.Source
import com.twv.viewers.Viewer
import com.twv.viewers.logic.MonthKey
import com.twv.viewers.logic.SortDir
import com.twv.viewers.logic.SortMode
import java.time.Instant
import com.twv.viewers.LoggedMessage
import androidx.compose.runtime.produceState
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.ui.graphics.vector.ImageVector
import com.twv.viewers.logic.SortMode

/** Сколько зрителей помещается в окне картинки в картинке. */
private const val PIP_ROWS = 10

private val SORT_LABELS = listOf(
    SortMode.FOLLOWERS to "Фолловеры",
    SortMode.ALPHA to "Имя",
    SortMode.DATE to "Регистрация",
    SortMode.DURATION to "В чате",
    SortMode.SOURCE to "Источник",
    SortMode.MSGS to "Сообщения",
    SortMode.LASTMSG to "Последнее"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewersScreen(vm: ViewersViewModel, onBack: () -> Unit, pip: Boolean = false, onPip: (() -> Unit)? = null) {
    val ui by vm.ui.collectAsState()
    val chat by vm.chatEnabled.collectAsState()
    var addDialog by remember { mutableStateOf(false) }
<<<<<<< HEAD
    val fadeAfter by vm.fadeAfter.collectAsState()
=======
>>>>>>> 093d54a6e94396cd0aea154b38286fb254f7a323
    var historyFor by remember { mutableStateOf<Viewer?>(null) }
    var showChart by remember { mutableStateOf(false) }

    if (pip) {
        // Картинка в картинке: только список. Высота строки считается от высоты окна,
        // чтобы на экране помещалось ровно PIP_ROWS зрителей, остальные — прокруткой.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val gap = 2.dp
            val rowH = (maxHeight - 4.dp - gap * (PIP_ROWS - 1)) / PIP_ROWS
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 3.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                items(ui.shown) { v ->
                    PipRow(
                        v = v, favorite = v.login.lowercase() in ui.filter.watched,
<<<<<<< HEAD
                        showChannel = ui.channels.size > 1, height = rowH, mode = ui.filter.mode, fadeAfter = fadeAfter
=======
                        showChannel = ui.channels.size > 1, height = rowH, mode = ui.filter.mode
>>>>>>> 093d54a6e94396cd0aea154b38286fb254f7a323
                    )
                }
            }
        }
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground
                ),
                title = {
                    Column {
                        Text(
                            ui.channels.joinToString(" + ").ifEmpty { "…" },
                            maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Зрителей: ${ui.total} · в списке: ${ui.loadedCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (onPip != null) IconButton(onClick = onPip) {
                        Icon(PipIcon, contentDescription = "Картинка в картинке")
                    }
                    IconButton(onClick = { addDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Добавить канал")
                    }
                }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SearchField(
                value = ui.filter.query, onValueChange = vm::setQuery, placeholder = "Поиск по нику",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )

            // Фильтр по стримеру (G4): только когда в группе больше одного канала.
            if (ui.channels.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = ui.filter.channel == null,
                            onClick = { vm.setChannelFilter(null) },
                            label = { Text("Все") }
                        )
                    }
                    items(ui.channels) { ch ->
                        FilterChip(
                            selected = ui.filter.channel.equals(ch, true),
                            onClick = { vm.setChannelFilter(ch) },
                            label = { Text(ch) }
                        )
                    }
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SORT_LABELS) { (mode, label) ->
                    val active = ui.filter.mode == mode
                    val arrow = if (!active) "" else if (ui.filter.dir == SortDir.DESC) " ↓" else " ↑"
                    FilterChip(selected = active, onClick = { vm.setSort(mode) }, label = { Text(label + arrow) })
                }
            }

            Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = chat, onCheckedChange = vm::setChatEnabled)
                Box(Modifier.width(10.dp))
                Text("Читать чат", color = MaterialTheme.colorScheme.onSurface)
                Box(Modifier.weight(1f))
                TextButton(onClick = { showChart = !showChart }) { Text(if (showChart) "Скрыть график" else "График") }
            }
            ui.filter.month?.let { m ->
                FilterChip(
                    selected = true, onClick = { vm.setMonth(null) },
                    label = { Text("Месяц: ${monthLabel(m)} ✕") },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            if (showChart) RegistrationsChartPanel(
                data = ui.chart, selected = ui.filter.month,
                onSelect = { m -> vm.setMonth(if (m == ui.filter.month) null else m) }
            )

            val favs = ui.filter.watched
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Без key: позиция прокрутки привязана к индексу, а не к элементу,
                // поэтому при смене сортировки / добавлении в избранное список не «следует» за элементом.
                items(ui.shown) { v ->
                    ViewerRow(
                        v = v, favorite = v.login.lowercase() in favs,
<<<<<<< HEAD
                        showChannel = ui.channels.size > 1, mode = ui.filter.mode, fadeAfter = fadeAfter,
=======
                        showChannel = ui.channels.size > 1, mode = ui.filter.mode,
>>>>>>> 093d54a6e94396cd0aea154b38286fb254f7a323
                        onFavorite = { vm.toggleFavorite(v) },
                        onClick = { historyFor = v }
                    )
                }
            }
        }
    }

    historyFor?.let { v ->
        val history by produceState<List<LoggedMessage>?>(null, v.login) { value = vm.history(v.login) }
        HistoryDialog(v, history) { historyFor = null }
    }

    if (addDialog) AddChannelDialog(
        current = ui.channels,
        onAdd = { vm.addChannel(it) },
        onRemove = vm::removeChannel,
        onDismiss = { addDialog = false }
    )
}

/** Компактная строка для картинки в картинке: аватар, ник, иконка + число фолловеров (2K), остальное. */
@Composable
<<<<<<< HEAD
private fun PipRow(v: Viewer, favorite: Boolean, showChannel: Boolean, height: Dp, mode: SortMode, fadeAfter: Int) {
    val dim = if (v.missedPasses >= fadeAfter) 0.6f else 1f
=======
private fun PipRow(v: Viewer, favorite: Boolean, showChannel: Boolean, height: Dp, mode: SortMode) {
    val dim = if (v.missedPasses > 0) 0.6f else 1f
>>>>>>> 093d54a6e94396cd0aea154b38286fb254f7a323
    val name = v.displayName.ifEmpty { v.login }
    val nameSp = (height.value * 0.36f).coerceIn(7f, 13f)
    val infoSp = nameSp * 0.82f
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().height(height).alpha(dim).clip(RoundedCornerShape(6.dp))
            .background(if (favorite) StarGold.copy(alpha = 0.18f).compositeOver(MaterialTheme.colorScheme.surfaceContainer) else MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Avatar(v.avatarUrl, name, (height - 6.dp).coerceAtLeast(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(
                name, fontSize = nameSp.sp, lineHeight = (nameSp * 1.1f).sp,
                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            InfoLine(v, mode, showChannel, infoSp, muted)
        }
        if (favorite) Icon(
            Icons.Default.Star, contentDescription = "Избранный", tint = StarGold,
            modifier = Modifier.size((nameSp + 2f).dp)
        )
    }
}

@Composable
private fun ViewerRow(
<<<<<<< HEAD
    v: Viewer, favorite: Boolean, showChannel: Boolean, onFavorite: (() -> Unit)?, mode: SortMode, fadeAfter: Int, compact: Boolean = false, onClick: (() -> Unit)? = null
=======
    v: Viewer, favorite: Boolean, showChannel: Boolean, onFavorite: (() -> Unit)?, mode: SortMode, compact: Boolean = false, onClick: (() -> Unit)? = null
>>>>>>> 093d54a6e94396cd0aea154b38286fb254f7a323
) {
    // «Ушедшие» (первый пропуск прохода) приглушаются, но остаются читаемыми.
    val dim = if (v.missedPasses >= fadeAfter) 0.6f else 1f
    Row(
        Modifier.fillMaxWidth().alpha(dim).clip(RoundedCornerShape(if (compact) 8.dp else 14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .background(if (favorite) StarGold.copy(alpha = 0.18f).compositeOver(MaterialTheme.colorScheme.surfaceContainer) else MaterialTheme.colorScheme.surfaceContainer)
            .padding(
                start = if (compact) 6.dp else 12.dp, top = if (compact) 3.dp else 8.dp,
                bottom = if (compact) 3.dp else 8.dp,
                end = if (compact) 6.dp else if (onFavorite == null) 12.dp else 2.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp)
    ) {
        val name = v.displayName.ifEmpty { v.login }
        Avatar(v.avatarUrl, name, if (compact) 26.dp else 42.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 2.dp)) {
            Text(
                name, style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            InfoLine(
                v, mode, showChannel,
                sizeSp = if (compact) 11f else 12.5f, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val starTint = if (favorite) StarGold else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        if (onFavorite != null) {
            IconButton(onClick = onFavorite) {
                Icon(
                    Icons.Default.Star,
                    contentDescription = if (favorite) "Убрать из избранного" else "В избранное",
                    tint = starTint
                )
            }
        } else if (favorite) {
            Icon(Icons.Default.Star, contentDescription = "Избранный", tint = StarGold, modifier = Modifier.size(if (compact) 14.dp else 24.dp))
        }
    }
}

private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

@Composable
private fun HistoryDialog(v: Viewer, history: List<LoggedMessage>?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(v.displayName.ifEmpty { v.login }) },
        text = {
            when {
                history == null -> Text("Загрузка…")
                history.isEmpty() -> Text("Сохранённых сообщений нет. Сообщения запоминаются с момента отслеживания, пока включено «Читать чат».")
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(history) { m ->
                        Column {
                            Text(
                                Instant.ofEpochMilli(m.ts).atZone(ZoneId.systemDefault()).format(TIME_FMT) + " · " + m.channel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(m.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
}

private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")

private fun formatDate(iso: String?): String? = iso?.let {
    runCatching { Instant.parse(it).atZone(ZoneId.systemDefault()).toLocalDate().format(DATE_FMT) }.getOrNull()
}

/**
 * Строка инфо: иконки вместо слов. Фолловеры всегда первые, сразу за ними — показатель,
 * по которому выбрана сортировка (для «фолловеры» — дата регистрации), затем остальное.
 */
@Composable
private fun InfoLine(v: Viewer, mode: SortMode, showChannel: Boolean, sizeSp: Float, color: androidx.compose.ui.graphics.Color) {
    class Item(val key: SortMode?, val icon: ImageVector, val text: String, val desc: String)
    val items = buildList {
        formatDate(v.createdAt)?.let { add(Item(SortMode.DATE, Icons.Default.DateRange, it, "Дата регистрации")) }
        if (v.msgCount > 0) add(Item(SortMode.MSGS, Icons.Default.Email, v.msgCount.toString(), "Сообщений"))
        add(
            if (v.source == Source.CHAT) Item(SortMode.SOURCE, Icons.Default.Create, "", "Из чата")
            else Item(SortMode.SOURCE, Icons.Default.List, "", "Из списка")
        )
        if (v.moved) add(Item(null, Icons.Default.ArrowForward, "", "Перешёл"))
        if (showChannel) add(Item(null, Icons.Default.PlayArrow, v.channel, "Канал"))
    }
    // Выбранный показатель — сразу после фолловеров; при сортировке по фолловерам — дата.
    val first = if (mode == SortMode.FOLLOWERS) SortMode.DATE else mode
    val ordered = items.sortedBy { if (it.key == first) 0 else 1 }
    val iconDp = (sizeSp + 2f).dp
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Person, contentDescription = "Фолловеры", tint = color, modifier = Modifier.size(iconDp))
            Text(
                v.followers?.let { formatCount(it) } ?: "…",
                fontSize = sizeSp.sp, lineHeight = (sizeSp * 1.15f).sp, color = color, maxLines = 1
            )
        }
        ordered.forEach { it ->
            val last = it.text.isNotEmpty() && it.icon == Icons.Default.PlayArrow
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (last) Modifier.weight(1f, fill = false) else Modifier
            ) {
                Icon(it.icon, contentDescription = it.desc, tint = color, modifier = Modifier.size(iconDp))
                if (it.text.isNotEmpty()) Text(
                    it.text, fontSize = sizeSp.sp, lineHeight = (sizeSp * 1.15f).sp, color = color,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AddChannelDialog(
    current: List<String>,
    onAdd: (String) -> Boolean,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Группа каналов (коллаб)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it; error = null },
                    label = { Text("Логин канала") }, singleLine = true,
                    isError = error != null, supportingText = { error?.let { Text(it) } }
                )
                current.forEach { ch ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(ch, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                        TextButton(onClick = { onRemove(ch) }) { Text("Убрать") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (text.isBlank()) onDismiss()
                else if (onAdd(text)) { text = ""; onDismiss() }
                else error = "Некорректный логин или канал уже добавлен"
            }) { Text(if (text.isBlank()) "Готово" else "Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
}

internal fun monthLabel(m: MonthKey) = "%02d.%02d".format(m.month, m.year % 100)
