package eu.kanade.tachiyomi.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.ResultEffect
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.browse.ExtensionScreen
import eu.kanade.presentation.browse.PrivateExtensionUninstallDialog
import eu.kanade.presentation.browse.SourceOptionsDialog
import eu.kanade.presentation.browse.SourcesScreen
import eu.kanade.tachiyomi.data.connection.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connection.discord.DiscordScreen
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.ui.browse.extension.ExtensionsViewModel
import eu.kanade.tachiyomi.ui.browse.source.SourcesViewModel
import eu.kanade.tachiyomi.ui.home.TopLevelRoute
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.isPackageInstalled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import mihon.core.navigation.BrowseSourceRoute
import mihon.core.navigation.ExtensionDetailsRoute
import mihon.core.navigation.GlobalSearchRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MigrateSourceRoute
import mihon.core.navigation.WebViewRoute
import tachiyomi.presentation.core.util.collectAsState
import kotlin.math.abs

// AM (BROWSE)  -->
internal var goToExtensions = false
// <-- AM (BROWSE)

@Composable
fun BrowseTab() {
    val context = LocalContext.current

    // AM (BROWSE) -->
    val navigator = LocalNavigator.current
    val sourcesViewModel = metroViewModel<SourcesViewModel>()
    val sourcesState by sourcesViewModel.state.collectAsStateWithLifecycle()
    val updateCount by sourcesViewModel.sourcePreferences.extensionUpdatesCount.collectAsState()
    var privateExtensionToUninstall by remember { mutableStateOf<Extension.Installed?>(null) }

    val extensionViewModel = metroViewModel<ExtensionsViewModel>()
    val extensionsState by extensionViewModel.state.collectAsStateWithLifecycle()

    var inExtensionsScreen by remember { mutableStateOf(goToExtensions) }
    val animationDuration = 300
    val animationEasing = FastOutSlowInEasing

    BackHandler(enabled = inExtensionsScreen) { inExtensionsScreen = false }

    val alpha by animateFloatAsState(
        targetValue = if (!inExtensionsScreen) 1f else -1f,
        animationSpec = tween(durationMillis = animationDuration),
    )

    Box {
        AnimatedVisibility(
            visible = !inExtensionsScreen,
            modifier = Modifier.fillMaxSize(),
            enter = slideInHorizontally(
                initialOffsetX = { -200 },
                animationSpec = tween(durationMillis = animationDuration, easing = animationEasing),
            ),
            exit = slideOutHorizontally(
                targetOffsetX = { -200 },
                animationSpec = tween(durationMillis = animationDuration, easing = animationEasing),
            ),
        ) {
            goToExtensions = false
            SourcesScreen(
                state = sourcesState,
                onClickItem = { source, listing ->
                    navigator.push(BrowseSourceRoute(source.id, listing.query))
                },
                onClickPin = sourcesViewModel::togglePin,
                onLongClickItem = sourcesViewModel::showSourceDialog,
                toExtensionsScreen = { inExtensionsScreen = true },
                updateCount = updateCount,
                modifier = Modifier.alpha(alpha.coerceAtLeast(0f)),
            )
        }

        AnimatedVisibility(
            visible = inExtensionsScreen,
            modifier = Modifier.fillMaxSize(),
            enter = slideInHorizontally(
                initialOffsetX = { 200 },
                animationSpec = tween(durationMillis = animationDuration, easing = animationEasing),
            ),
            exit = slideOutHorizontally(
                targetOffsetX = { 200 },
                animationSpec = tween(durationMillis = animationDuration, easing = animationEasing),
            ),
        ) {
            goToExtensions = true
            ExtensionScreen(
                state = extensionsState,
                searchQuery = extensionsState.searchQuery,
                onLongClickItem = { extension ->
                    when (extension) {
                        is Extension.Available -> extensionViewModel.installExtension(extension)
                        is Extension.Installed -> {
                            if (context.isPackageInstalled(extension.pkgName)) {
                                extensionViewModel.uninstallExtension(extension)
                            } else {
                                privateExtensionToUninstall = extension
                            }
                        }
                    }
                },
                onClickItemCancel = extensionViewModel::cancelInstallUpdateExtension,
                onClickUpdateAll = extensionViewModel::updateAllExtensions,
                onOpenWebView = { extension ->
                    extension.sources.getOrNull(0)?.let {
                        navigator.push(WebViewRoute(url = it.baseUrl, initialTitle = it.name, sourceId = it.id))
                    }
                },
                onInstallExtension = extensionViewModel::installExtension,
                onOpenExtension = { navigator.push(ExtensionDetailsRoute(it.pkgName)) },
                onTrustExtension = extensionViewModel::trustExtension,
                onUninstallExtension = extensionViewModel::uninstallExtension,
                onUpdateExtension = extensionViewModel::updateExtension,
                onRefresh = extensionViewModel::findAvailableExtensions,
                toSourcesScreen = { inExtensionsScreen = false },
                onChangeSearchQuery = extensionViewModel::search,
                modifier = Modifier.alpha(abs(alpha.coerceAtMost(0f))),
            )

            privateExtensionToUninstall?.let { extension ->
                PrivateExtensionUninstallDialog(
                    extension = extension,
                    onConfirm = {
                        extensionViewModel.uninstallExtension(extension)
                    },
                    onDismissRequest = {
                        privateExtensionToUninstall = null
                    },
                )
            }
        }
    }

    sourcesState.dialog?.let { dialog ->
        val source = dialog.source
        SourceOptionsDialog(
            source = source,
            onClickPin = {
                sourcesViewModel.togglePin(source)
                sourcesViewModel.closeDialog()
            },
            onClickDisable = {
                sourcesViewModel.toggleSource(source)
                sourcesViewModel.closeDialog()
            },
            onClickUninstall = {
                val ext = dialog.extension ?: return@SourceOptionsDialog
                sourcesViewModel.uninstallExtension(ext)
                sourcesViewModel.closeDialog()
            },
            onDismiss = sourcesViewModel::closeDialog,
        )
    }

    LaunchedEffect(Unit) {
        // AM (DISCORD_RPC) -->
        with(DiscordRPCService) {
            discordScope.launch(Dispatchers.IO) { setScreen(context.applicationContext, DiscordScreen.BROWSE) }
        }
        // <-- AM (DISCORD_RPC)
        (context as? MainActivity)?.ready = true
    }

    // AM -->
    ResultEffect<BrowseOpenSearchScreen> {
        navigator.push(GlobalSearchRoute())
    }

    ResultEffect<BrowseOpenMigrateScreen> {
        navigator.push(MigrateSourceRoute)
    }
    // <-- AM

    ResultEffect<BrowseShowExtensionsEvent> {
        inExtensionsScreen = true
    }

    ResultEffect<Unit>(resultKey = TopLevelRoute.Browse.reselectEventKey) {
        navigator.push(GlobalSearchRoute())
    }

    // AM -->
    ResultEffect<Unit>(resultKey = TopLevelRoute.Browse.reselectHoldEventKey) {
        navigator.push(MigrateSourceRoute)
    }
    // <-- AM
    // <-- AM (BROWSE)
}

data object BrowseShowExtensionsEvent

// AM -->
data object BrowseOpenSearchScreen

data object BrowseOpenMigrateScreen
// <-- AM
