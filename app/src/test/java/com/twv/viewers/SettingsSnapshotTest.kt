package com.twv.viewers

import com.twv.viewers.StreamTab
import com.twv.viewers.data.SettingsSnapshot
import com.twv.viewers.data.StreamTabs
import com.twv.viewers.data.SyncAction
import com.twv.viewers.data.decideSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsSnapshotTest {
    private val a = SettingsSnapshot(
        favorites = setOf("bob", "alice"), favoriteChannels = setOf("streamer"),
        chatEnabled = false, notifyFavorites = true,
        streamLanguages = setOf("ru", "en"), streamTags = listOf("Just Chatting", "IRL"),
        showOwner = true,
        streamTabs = listOf(
            StreamTab("t1", "Малые", listOf("IRL"), minViewers = 10, maxViewers = 200, minFollowers = null, maxFollowers = 5000),
            StreamTab("t2", "Все теги")
        ),
        updatedAt = 1000L
    )

    @Test fun jsonRoundTrip() {
        assertEquals(a, SettingsSnapshot.fromJson(a.toJson()))
    }

    @Test fun brokenJsonGivesNull() {
        assertNull(SettingsSnapshot.fromJson("not json"))
    }

    @Test fun missingFieldsUseDefaults() {
        assertEquals(SettingsSnapshot(), SettingsSnapshot.fromJson("{}"))
    }

    @Test fun newerWins() {
        val old = a.copy(updatedAt = 500L)
        assertEquals(SyncAction.PULL, decideSync(old, a))
        assertEquals(SyncAction.PUSH, decideSync(a, old))
        assertEquals(SyncAction.NONE, decideSync(a, a.copy()))
    }

    @Test fun noRemotePushes() {
        assertEquals(SyncAction.PUSH, decideSync(a, null))
    }

    @Test fun legacyTagsBecomeTab() {
        val (tabs, tags) = StreamTabs.migrateLegacyTags(emptyList(), listOf("IRL", "Chess"))
        assertEquals(listOf(StreamTab(StreamTabs.LEGACY_TAGS_ID, "Теги", listOf("IRL", "Chess"))), tabs)
        assertEquals(emptyList<String>(), tags)
        // повторный вызов ничего не дублирует
        val again = StreamTabs.migrateLegacyTags(tabs, listOf("IRL"))
        assertEquals(tabs, again.first)
        // без тегов ничего не меняется
        assertEquals(emptyList<StreamTab>() to emptyList<String>(), StreamTabs.migrateLegacyTags(emptyList(), emptyList()))
    }

    @Test fun brokenTabsAreSkipped() {
        assertEquals(emptyList<StreamTab>(), StreamTabs.decode("not json"))
        val tabs = StreamTabs.decode("""[{"id":"","name":"x"},{"id":"a","name":" "},{"id":"b","name":"Ok","minViewers":5}]""")
        assertEquals(listOf(StreamTab("b", "Ok", minViewers = 5)), tabs)
    }
}
