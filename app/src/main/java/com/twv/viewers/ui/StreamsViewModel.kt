package com.twv.viewers.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twv.viewers.StreamItem
import com.twv.viewers.StreamFilter
import com.twv.viewers.StreamTab
import com.twv.viewers.StreamsApi
import com.twv.viewers.data.SettingsStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Встроенные вкладки главной. Свои вкладки из настроек имеют id вида StreamTab.id. */
const val TAB_FAVORITES = "fav"
const val TAB_ONLINE = "online"

data class StreamsUi(
    val items: List<StreamItem> = emptyList(),
    val query: String = "",
    val loading: Boolean = false,
    /** Текст ошибки запроса; остальное приложение при этом работает. */
    val error: String? = null,
    val nextCursor: String? = null,
    val empty: Boolean = false,
    /** Логины избранных каналов. */
    val favorites: Set<String> = emptySet(),
    /** Избранные, которые сейчас в эфире (по зрителям, больше — выше). */
    val liveFavorites: List<StreamItem> = emptyList(),
    /** Фильтр выбранной вкладки (язык из настроек + теги и лимиты своей вкладки). */
    val filter: StreamFilter = StreamFilter(),
    /** Выбранная вкладка; по умолчанию «Избранное». */
    val selected: String = TAB_FAVORITES,
    /** Свои вкладки из настроек. */
    val tabs: List<StreamTab> = emptyList(),
    val languages: Set<String> = emptySet(),
    /** Избранные хотя бы раз проверены — чтобы не мигало «никто не в эфире» до первого ответа. */
    val favLoaded: Boolean = false,
    /** Не удалось проверить, кто из избранных в эфире (текст ошибки). */
    val favError: String? = null
) {
    val onFavoritesTab: Boolean get() = selected == TAB_FAVORITES
}

private const val MAX_EMPTY_STREAK = 6

private fun effectiveFilter(s: StreamsUi): StreamFilter = when (s.selected) {
    TAB_FAVORITES, TAB_ONLINE -> StreamFilter(languages = s.languages)
    else -> s.tabs.firstOrNull { it.id == s.selected }?.toFilter(s.languages) ?: StreamFilter(languages = s.languages)
}

class StreamsViewModel(
    private val api: StreamsApi,
    private val settings: SettingsStore,
    private val searchDebounceMs: Long = 400L
) : ViewModel() {
    private val _ui = MutableStateFlow(StreamsUi())
    val ui: StateFlow<StreamsUi> = _ui.asStateFlow()
    private var job: Job? = null
    private var favJob: Job? = null
    private var started = false
    /** Подряд загрузок без единого подходящего стрима (лимиты слишком узкие) — чтобы не листать Twitch бесконечно. */
    private var emptyStreak = 0

    init {
        // Смена языка или своих вкладок в настройках: пересчитываем фильтр и перезагружаем список,
        // только если фильтр выбранной вкладки реально изменился (правка другой вкладки список не трогает).
        viewModelScope.launch {
            combine(settings.streamLanguages, settings.streamTabs) { l, t -> l to t }
                .distinctUntilChanged()
                .collect { (langs, tabs) ->
                    val prev = _ui.value
                    // Выбранную вкладку удалили — возвращаемся на «Избранное».
                    val selected = if (prev.selected == TAB_FAVORITES || prev.selected == TAB_ONLINE ||
                        tabs.any { it.id == prev.selected }) prev.selected else TAB_FAVORITES
                    val next = prev.copy(languages = langs, tabs = tabs, selected = selected)
                    val filter = effectiveFilter(next)
                    val changed = filter != prev.filter || selected != prev.selected
                    _ui.value = next.copy(filter = filter)
                    // Первая загрузка (filter ещё по умолчанию и список пуст) тоже проходит через reload().
                    if (changed || !started) { started = true; reload() }
                }
        }
        viewModelScope.launch {
            settings.favoriteChannels.collect { favs ->
                _ui.update { it.copy(favorites = favs) }
                refreshFavorites()
            }
        }
    }

    fun selectTab(id: String) {
        val cur = _ui.value
        if (cur.selected == id) return
        val next = cur.copy(selected = id)
        // Список прошлой вкладки сразу убираем, чтобы он не висел до ответа Twitch.
        _ui.value = next.copy(filter = effectiveFilter(next), items = emptyList(), nextCursor = null, empty = false, error = null)
        reload()
    }

    fun setQuery(q: String) {
        _ui.update { it.copy(query = q) }
        job?.cancel()
        job = viewModelScope.launch { delay(searchDebounceMs); load(reset = true) }
    }

    fun reload() {
        job?.cancel()
        job = viewModelScope.launch { load(reset = true) }
        refreshFavorites()
    }

    fun loadMore() {
        val s = _ui.value
        if (s.loading || s.nextCursor == null) return
        job = viewModelScope.launch { load(reset = false) }
    }

    fun toggleFavorite(login: String) {
        viewModelScope.launch { settings.toggleFavoriteChannel(login) }
    }

    /** Обновить, кто из избранных в эфире. Ошибка не стирает прошлый результат, но показывается. */
    fun refreshFavorites() {
        favJob?.cancel()
        val favs = _ui.value.favorites
        if (favs.isEmpty()) {
            _ui.update { it.copy(liveFavorites = emptyList(), favLoaded = true, favError = null) }
            return
        }
        // Пока идёт проверка — не утверждаем «никто не в эфире».
        _ui.update { it.copy(favLoaded = false, favError = null) }
        favJob = viewModelScope.launch {
            try {
                val live = api.fetchLiveChannels(favs.toList())
                _ui.update { it.copy(liveFavorites = live.sortedByDescending { s -> s.viewers }, favLoaded = true, favError = null) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(favLoaded = true, favError = e.message ?: "неизвестная ошибка") }
            }
        }
    }

    private suspend fun load(reset: Boolean) {
        val before = _ui.value
        if (reset) emptyStreak = 0
        // На вкладке «Избранное» общий список стримов не нужен (поиск по логину работает везде).
        if (before.onFavoritesTab && before.query.isBlank()) {
            _ui.update { it.copy(items = emptyList(), nextCursor = null, loading = false, empty = false, error = null) }
            return
        }
        _ui.update { it.copy(loading = true, error = null) }
        try {
            val page = api.fetchStreams(if (reset) null else before.nextCursor, before.query, before.filter)
            emptyStreak = if (page.items.isEmpty() && page.nextCursor != null) emptyStreak + 1 else 0
            val cursor = if (emptyStreak >= MAX_EMPTY_STREAK) null else page.nextCursor
            _ui.update {
                val merged = if (reset) page.items else (it.items + page.items).distinctBy { s -> s.login }
                it.copy(items = merged, nextCursor = cursor, loading = false, empty = merged.isEmpty() && cursor == null)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _ui.update {
                it.copy(
                    loading = false,
                    error = "Не удалось загрузить стримы: ${e.message ?: "неизвестная ошибка"}. " +
                        "Можно ввести логин канала вручную."
                )
            }
        }
    }
}
