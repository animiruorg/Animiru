// AM (DISCORD_RPC) -->
package eu.kanade.tachiyomi.data.connection.discord

import android.graphics.Color
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.data.connection.BaseConnection
import eu.kanade.tachiyomi.data.connection.ConnectionDependencies
import mihon.icons.simpleicons.R as SimpleIconsR

@Inject
@SingleIn(AppScope::class)
class Discord(
    dependencies: ConnectionDependencies,
) : BaseConnection(201L, "Discord", dependencies) {
    override fun getLogo() = SimpleIconsR.drawable.valkyrie_resources_discord

    override fun getLogoColor() = Color.rgb(88, 101, 242)

    override val isLoggedIn: Boolean
        get() = getUsername().isNotEmpty() &&
            getPassword().isNotEmpty()
}
// <-- AM (DISCORD_RPC)
