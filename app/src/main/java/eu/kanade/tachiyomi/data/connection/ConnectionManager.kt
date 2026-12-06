// AM (CONNECTION) -->
package eu.kanade.tachiyomi.data.connection

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.data.connection.discord.Discord

@Inject
@SingleIn(AppScope::class)
class ConnectionManager(
    val discord: Discord,
) {

    val services: List<BaseConnection> = listOf(discord)
}
// <-- AM (CONNECTION)
