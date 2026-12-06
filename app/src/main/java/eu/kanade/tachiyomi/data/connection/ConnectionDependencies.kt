// AM -->
package eu.kanade.tachiyomi.data.connection

import dev.zacsweers.metro.Inject
import eu.kanade.domain.connection.service.ConnectionPreferences
import eu.kanade.tachiyomi.network.NetworkHelper

@Inject
class ConnectionDependencies(
    val connectionPreferences: ConnectionPreferences,
    val networkService: NetworkHelper,
)
// <-- AM
