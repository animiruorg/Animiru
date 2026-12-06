package eu.kanade.tachiyomi.source

import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.extension.ExtensionManager
import mihon.domain.extension.model.ContentWarning
import tachiyomi.domain.source.model.StubSource
import tachiyomi.source.local.isLocal

fun AnimeSource.getNameForAnimeInfo(preferences: SourcePreferences): String {
    val enabledLanguages = preferences.enabledLanguages.get()
        .filterNot { it in listOf("all", "other") }
    val hasOneActiveLanguages = enabledLanguages.size == 1
    val isInEnabledLanguages = lang in enabledLanguages
    return when {
        // For edge cases where user disables a source they got anime of in their library.
        hasOneActiveLanguages && !isInEnabledLanguages -> toString()
        // Hide the language tag when only one language is used.
        hasOneActiveLanguages && isInEnabledLanguages -> name
        else -> toString()
    }
}

fun AnimeSource.isLocalOrStub(): Boolean = isLocal() || this is StubSource

// AM (DISCORD_RPC) -->
suspend fun AnimeSource?.isNsfw(extensionManager: ExtensionManager): Boolean {
    if (this == null || this.isLocalOrStub()) return false
    val sourceUsed = extensionManager.getLoadedExtensions()
        .find { ext -> ext.sources.any { it.id == this.id } }!!
    return sourceUsed.contentWarning != ContentWarning.SAFE
}
// <-- AM (DISCORD_RPC)

// AY -->
suspend fun AnimeSource?.isSourceForTorrents(extensionManager: ExtensionManager): Boolean {
    if (this == null || this.isLocalOrStub()) return false
    val sourceUsed = extensionManager.getLoadedExtensions()
        .find { ext -> ext.sources.any { it.id == this.id } }!!
    return sourceUsed.isTorrent
}
// <-- AY
