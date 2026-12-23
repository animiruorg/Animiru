package mihon.core.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import animiru.feature.airing.AiringScreen
import eu.kanade.presentation.anime.EpisodeOptionsDialogScreen
import eu.kanade.presentation.more.settings.screen.SettingsAdvancedScreen
import eu.kanade.presentation.more.settings.screen.SettingsAiringScreen
import eu.kanade.presentation.more.settings.screen.SettingsAppearanceScreen
import eu.kanade.presentation.more.settings.screen.SettingsBrowseScreen
import eu.kanade.presentation.more.settings.screen.SettingsConnectionScreen
import eu.kanade.presentation.more.settings.screen.SettingsDataScreen
import eu.kanade.presentation.more.settings.screen.SettingsDownloadScreen
import eu.kanade.presentation.more.settings.screen.SettingsLibraryScreen
import eu.kanade.presentation.more.settings.screen.SettingsMainScreen
import eu.kanade.presentation.more.settings.screen.SettingsSearchScreen
import eu.kanade.presentation.more.settings.screen.SettingsSecurityScreen
import eu.kanade.presentation.more.settings.screen.SettingsTrackingScreen
import eu.kanade.presentation.more.settings.screen.about.AboutScreen
import eu.kanade.presentation.more.settings.screen.about.OpenSourceLicensesScreen
import eu.kanade.presentation.more.settings.screen.advanced.ClearDatabaseScreen
import eu.kanade.presentation.more.settings.screen.appearance.AppLanguageScreen
import eu.kanade.presentation.more.settings.screen.browse.ExtensionStoresScreen
import eu.kanade.presentation.more.settings.screen.data.CreateBackupScreen
import eu.kanade.presentation.more.settings.screen.data.RestoreBackupScreen
import eu.kanade.presentation.more.settings.screen.debug.BackupSchemaScreen
import eu.kanade.presentation.more.settings.screen.debug.DebugInfoScreen
import eu.kanade.presentation.more.settings.screen.debug.WorkerInfoScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsAdvancedScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsAudioScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsDecoderScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsGesturesScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsMainScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsPlayerScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsSubtitleScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsTorrentScreen
import eu.kanade.presentation.more.settings.screen.player.custombutton.PlayerSettingsCustomButtonScreen
import eu.kanade.presentation.more.settings.screen.player.editor.PlayerSettingsEditorScreen
import eu.kanade.presentation.more.settings.screen.player.editor.codeeditor.CodeEditScreen
import eu.kanade.tachiyomi.ui.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.anime.notes.AnimeNotesScreen
import eu.kanade.tachiyomi.ui.anime.relation.AnimeRelationScreen
import eu.kanade.tachiyomi.ui.anime.track.TrackInfoDialog
import eu.kanade.tachiyomi.ui.browse.extension.ExtensionFilterScreen
import eu.kanade.tachiyomi.ui.browse.extension.details.ExtensionDetailsScreen
import eu.kanade.tachiyomi.ui.browse.extension.details.SourcePreferencesScreen
import eu.kanade.tachiyomi.ui.browse.migration.anime.MigrateAnimeScreen
import eu.kanade.tachiyomi.ui.browse.migration.search.MigrateSearchScreen
import eu.kanade.tachiyomi.ui.browse.migration.search.MigrateSourceSearchScreen
import eu.kanade.tachiyomi.ui.browse.migration.season.MigrateSeasonSelectScreen
import eu.kanade.tachiyomi.ui.browse.migration.sources.MigrateSourceScreen
import eu.kanade.tachiyomi.ui.browse.source.SourcesFilterScreen
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.category.CategoryScreen
import eu.kanade.tachiyomi.ui.deeplink.DeepLinkScreen
import eu.kanade.tachiyomi.ui.download.DownloadQueueScreen
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.more.NewUpdateScreen
import eu.kanade.tachiyomi.ui.more.OnboardingScreen
import eu.kanade.tachiyomi.ui.setting.connection.DiscordLoginScreen
import eu.kanade.tachiyomi.ui.stats.StatsScreen
import eu.kanade.tachiyomi.ui.storage.StorageScreen
import eu.kanade.tachiyomi.ui.webview.WebViewScreen
import mihon.feature.migration.config.MigrationConfigScreen
import mihon.feature.migration.list.MigrationListScreen

fun EntryProviderScope<NavKey>.appEntries() {
    entry<HomeRoute> {
        HomeScreen()
    }
    entry<DeepLinkRoute> { route ->
        DeepLinkScreen(route.query)
    }
    entry<WebViewRoute> { route ->
        val navigator = LocalNavigator.current
        LocalAssistContentManager.current.Provide(route) {
            WebViewScreen(route, onNavigateUp = navigator::pop)
        }
    }

    entry<AnimeNotesRoute> { route ->
        AnimeNotesScreen(route.animeId)
    }
    // AM -->
    entry<AnimeRelationRoute> { route ->
        AnimeRelationScreen(route.animeId)
    }
    // <-- AM
    entry<AnimeRoute> { route ->
        LocalAssistContentManager.current.Provide(route) {
            AnimeScreen(route.animeId, route.fromSource)
        }
    }
    entry<TrackInfoDialogRoute>(metadata = OverlaySheetScene.overlaySheet()) { route ->
        val navigator = LocalNavigator.current
        TrackInfoDialog(
            animeId = route.animeId,
            animeTitle = route.animeTitle,
            // AM -->
            isSeason = route.isSeason,
            // <-- AM
            sourceId = route.sourceId,
            onDismissRequest = { navigator.pop() },
        )
    }
    // AM -->
    entry<EpisodeOptionsDialogRoute>(metadata = OverlaySheetScene.overlaySheet()) { route ->
        val navigator = LocalNavigator.current
        EpisodeOptionsDialogScreen(
            useExternalDownloader = route.useExternalDownloader,
            episodeTitle = route.episodeTitle,
            episodeId = route.episodeId,
            animeId = route.animeId,
            sourceId = route.sourceId,
            onDismissRequest = { navigator.pop() },
        )
    }
    // <-- AM

    entry<GlobalSearchRoute> { route ->
        GlobalSearchScreen(route.searchQuery, route.extensionFilter)
    }

    // AM -->
    entry<AiringRoute> {
        AiringScreen()
    }
    // <-- AM

    entry<BrowseSourceRoute> { route ->
        LocalAssistContentManager.current.Provide(route) {
            BrowseSourceScreen(route.sourceId, route.listingQuery)
        }
    }
    entry<ExtensionDetailsRoute> { route ->
        ExtensionDetailsScreen(route.pkgName)
    }
    entry<ExtensionFilterRoute> {
        ExtensionFilterScreen()
    }
    entry<MigrateAnimeRoute> { route ->
        MigrateAnimeScreen(route.sourceId)
    }
    entry<MigrateSearchRoute> { route ->
        MigrateSearchScreen(route.animeId)
    }
    // AM -->
    entry<MigrateSeasonSelectRoute> { route ->
        MigrateSeasonSelectScreen(route.fromId, route.toId, route.isFromList)
    }
    entry<MigrateSourceRoute> {
        MigrateSourceScreen()
    }
    // <-- AM
    entry<MigrateSourceSearchRoute> { route ->
        MigrateSourceSearchScreen(route.currentAnimeId, route.sourceId, route.query)
    }
    entry<MigrationConfigRoute> { route ->
        MigrationConfigScreen(route.animeIds)
    }
    entry<MigrationListRoute> { route ->
        MigrationListScreen(route.animeIds, route.extraSearchQuery)
    }
    entry<SourcesFilterRoute> {
        SourcesFilterScreen()
    }
    entry<SourcePreferencesRoute> { route ->
        SourcePreferencesScreen(route.sourceId)
    }

    entry<CategoryRoute> {
        CategoryScreen()
    }
    entry<DownloadQueueRoute> {
        DownloadQueueScreen()
    }
    entry<NewUpdateRoute>(metadata = TwoPaneSettingsScene.fullScreen()) { route ->
        NewUpdateScreen(
            versionName = route.versionName,
            changelogInfo = route.changelogInfo,
            releaseLink = route.releaseLink,
            downloadLink = route.downloadLink,
        )
    }
    entry<OnboardingRoute> {
        OnboardingScreen()
    }
    entry<SettingsMainScreen>(metadata = TwoPaneSettingsScene.listPane()) {
        SettingsMainScreen.Content()
    }
    // AM -->
    entry<PlayerSettingsMainScreen>(metadata = TwoPaneSettingsScene.listPane()) {
        PlayerSettingsMainScreen.Content()
    }
    // <-- AM
    entry<StatsRoute> {
        StatsScreen()
    }

    entry<AboutRoute> {
        AboutScreen()
    }
    entry<AppLanguageRoute> {
        AppLanguageScreen()
    }
    entry<BackupSchemaRoute> {
        BackupSchemaScreen()
    }
    entry<ClearDatabaseRoute> {
        ClearDatabaseScreen()
    }
    entry<CreateBackupRoute> {
        CreateBackupScreen()
    }
    entry<DebugInfoRoute> {
        DebugInfoScreen()
    }
    entry<ExtensionStoresRoute> {
        ExtensionStoresScreen()
    }
    entry<OpenSourceLicensesRoute> {
        OpenSourceLicensesScreen()
    }
    entry<RestoreBackupRoute> { route ->
        RestoreBackupScreen(route.uri)
    }
    entry<SettingsSearchRoute> { route ->
        SettingsSearchScreen(route.isPlayer)
    }
    // AM -->
    entry<StorageRoute> {
        StorageScreen()
    }
    // <-- AM
    entry<WorkerInfoRoute> {
        WorkerInfoScreen()
    }

    entry<SettingsAdvancedScreen> {
        SettingsAdvancedScreen.Content()
    }
    entry<SettingsAppearanceScreen> {
        SettingsAppearanceScreen.Content()
    }
    entry<SettingsBrowseScreen> {
        SettingsBrowseScreen.Content()
    }
    // AM -->
    entry<SettingsConnectionScreen> {
        SettingsConnectionScreen.Content()
    }
    // <-- AM
    entry<SettingsDataScreen> {
        SettingsDataScreen.Content()
    }
    entry<SettingsDownloadScreen> {
        SettingsDownloadScreen.Content()
    }
    entry<SettingsLibraryScreen> {
        SettingsLibraryScreen.Content()
    }
    // AM -->
    entry<SettingsAiringScreen> {
        SettingsAiringScreen.Content()
    }
    // <-- AM
    entry<SettingsSecurityScreen> {
        SettingsSecurityScreen.Content()
    }
    entry<SettingsTrackingScreen> {
        SettingsTrackingScreen.Content()
    }

    // AM -->
    entry<DiscordLoginRoute> {
        DiscordLoginScreen()
    }

    entry<PlayerSettingsAdvancedScreen> {
        PlayerSettingsAdvancedScreen.Content()
    }
    entry<PlayerSettingsAudioScreen> {
        PlayerSettingsAudioScreen.Content()
    }
    entry<PlayerSettingsCustomButtonRoute> {
        PlayerSettingsCustomButtonScreen()
    }
    entry<PlayerSettingsDecoderScreen> {
        PlayerSettingsDecoderScreen.Content()
    }
    entry<PlayerSettingsEditorRoute> {
        PlayerSettingsEditorScreen()
    }
    entry<CodeEditRoute> { route ->
        CodeEditScreen(route.filePath)
    }
    entry<PlayerSettingsGesturesScreen> {
        PlayerSettingsGesturesScreen.Content()
    }
    entry<PlayerSettingsPlayerScreen> {
        PlayerSettingsPlayerScreen.Content()
    }
    entry<PlayerSettingsSubtitleScreen> {
        PlayerSettingsSubtitleScreen.Content()
    }
    entry<PlayerSettingsTorrentScreen> {
        PlayerSettingsTorrentScreen.Content()
    }
    // <-- AM
}
