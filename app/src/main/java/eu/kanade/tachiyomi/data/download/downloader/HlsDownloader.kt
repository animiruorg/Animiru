package eu.kanade.tachiyomi.data.download.downloader

import android.content.Context
import androidx.core.net.toUri
import com.hippo.unifile.UniFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.get
import okhttp3.Headers
import okhttp3.OkHttpClient
import okio.Throttler

@Inject
@SingleIn(AppScope::class)
class HlsDownloader(
    private val context: Context,
    private val downloader: HttpDownloader,
) {
    private class Variant(
        val url: String,
        val bandwidth: Long?,
        val resolution: Long?,
        val audioGroup: String?,
        val subtitleGroup: String?,
    )

    private class Media(
        val type: String,
        val group: String,
        val name: String?,
        val lang: String?,
        val url: String?,
    )

    suspend fun parsePlaylist(
        url: String,
        headers: Headers,
        client: OkHttpClient,
        name: String,
    ): PlaylistResult {
        val playlistContent = when {
            url.startsWith("http") -> client.get(url, headers).body.string()
            url.startsWith("file") -> {
                context.contentResolver.openInputStream(url.toUri())?.bufferedReader()?.use {
                    it.readText()
                } ?: throw Exception("Failed to read from file $url")
            }
            else -> throw IllegalArgumentException("Unexpected input: $url")
        }

        return if (playlistContent.contains("#EXT-X-STREAM-INF")) {
            val variants = mutableListOf<Variant>()
            val media = mutableListOf<Media>()
            var pending: Map<String, String>? = null

            playlistContent.lineSequence().map { it.trim() }.forEach { line ->
                if (line.isBlank()) return@forEach

                when {
                    line.startsWith("#EXT-X-STREAM-INF:") -> {
                        pending = parseAttrs(line.substringAfter(':'))
                    }
                    line.startsWith("#EXT-X-MEDIA:") -> {
                        val a = parseAttrs(line.substringAfter(':'))
                        media += Media(
                            type = a["TYPE"].orEmpty(),
                            group = a["GROUP-ID"].orEmpty(),
                            name = a["NAME"],
                            lang = a["LANGUAGE"],
                            url = a["URI"]?.let { resolveUrl(url, it) },
                        )
                    }
                    line.startsWith("#") -> {
                        // Ignore
                    }
                    else -> pending?.let { a ->
                        variants += Variant(
                            url = resolveUrl(url, line),
                            bandwidth = a["BANDWIDTH"]?.toLongOrNull(),
                            resolution = a["RESOLUTION"]?.substringAfter('x')?.toLongOrNull(),
                            audioGroup = a["AUDIO"],
                            subtitleGroup = a["SUBTITLES"],
                        )
                        pending = null
                    }
                }
            }

            if (variants.isEmpty()) throw IllegalStateException("Master playlist does not contain any video streams")
            val variant = variants.maxByOrNull { it.bandwidth ?: it.resolution ?: 0L } ?: variants.last()

            fun tracks(type: String, group: String?) = media
                .filter { it.type == type && it.group == group && it.url != null }
                .map {
                    val trackName = buildString {
                        it.name?.let { s ->
                            append(s)
                            append(" ")
                        }
                        it.lang?.let { s -> append("($s)") }
                    }
                    TrackResult.Url(
                        url = it.url!!,
                        ffmpegStreamArgs = emptyList(),
                        name = trackName,
                        isMaster = type == "AUDIO",
                    )
                }

            var audioIndex = 0
            var isUsedVariant = false
            var isUnusedVariant = false
            val masterContent = buildString {
                playlistContent.lineSequence().forEach { line ->
                    when {
                        line.isBlank() -> {
                            appendLine(line)
                        }
                        isUsedVariant -> {
                            isUsedVariant = false
                            appendLine("vid-index")
                        }
                        isUnusedVariant -> {
                            isUnusedVariant = false
                        }
                        line.startsWith("#EXT-X-STREAM-INF") -> {
                            val a = parseAttrs(line.substringAfter(':'))
                            val bandwidth = a["BANDWIDTH"]?.toLongOrNull()
                            val resolution = a["RESOLUTION"]?.substringAfter('x')?.toLongOrNull()

                            if (bandwidth == variant.bandwidth && resolution == variant.resolution) {
                                isUsedVariant = true
                                appendLine(line)
                            } else {
                                isUnusedVariant = false
                            }
                        }
                        line.startsWith("#EXT-X-MEDIA:") -> {
                            val a = parseAttrs(line.substringAfter(':'))
                            when (a["TYPE"].orEmpty().uppercase()) {
                                "AUDIO" -> {
                                    if (a["GROUP-ID"] != variant.audioGroup) return@forEach

                                    val rewritten = uriRegex.replace(line) {
                                        """URI="aud$audioIndex-index""""
                                    }
                                    appendLine(rewritten)
                                    audioIndex++
                                }
                            }
                        }
                        line.startsWith("#") -> {
                            appendLine(line)
                        }
                    }
                }
            }

            PlaylistResult.Master(
                masterContent = masterContent,
                variantUrl = variant.url,
                subtitleTracks = tracks("SUBTITLES", variant.subtitleGroup),
                audioTracks = tracks("AUDIO", variant.audioGroup),
            )
        } else {
            val (playlist, fragments) = getSegments(url, playlistContent, name)
            PlaylistResult.Content(
                type = DownloadType.Hls,
                content = playlist,
                fragments = fragments,
                subtitleTracks = emptyList(),
                audioTracks = emptyList(),
            )
        }
    }

    suspend fun downloadMaster(
        masterContents: String,
        variantUrl: String,
        headers: Headers,
        client: OkHttpClient,
        progress: ItemProgress,
        throttler: Throttler?,
        threadCount: Int,
        destDir: UniFile,
        name: String,
    ): String {
        val (playlist, fragments) = getSegments(variantUrl, headers, client, name)
        return download(
            headers = headers,
            client = client,
            playlist = playlist,
            fragments = fragments,
            progress = progress,
            throttler = throttler,
            threadCount = threadCount,
            destDir = destDir,
            name = name,
            masterContents = masterContents,
        )
    }

    suspend fun download(
        url: String,
        headers: Headers,
        client: OkHttpClient,
        progress: ItemProgress,
        throttler: Throttler?,
        threadCount: Int,
        destDir: UniFile,
        name: String,
    ): String {
        val (playlist, fragments) = getSegments(url, headers, client, name)
        return download(headers, client, playlist, fragments, progress, throttler, threadCount, destDir, name)
    }

    suspend fun download(
        headers: Headers,
        client: OkHttpClient,
        playlist: String,
        fragments: List<DownloadFragment>,
        progress: ItemProgress,
        throttler: Throttler?,
        threadCount: Int,
        destDir: UniFile,
        name: String,
        masterContents: String? = null,
    ): String {
        return downloader.downloadPlaylist(
            headers = headers,
            client = client,
            playlist = playlist,
            fragments = fragments,
            progress = progress,
            throttler = throttler,
            threadCount = threadCount,
            destDir = destDir,
            name = name,
            ffmpegName = "index",
            ffmpegType = "hls",
            masterPlaylist = masterContents,
        )
    }

    private suspend fun getSegments(
        playlistUrl: String,
        headers: Headers,
        client: OkHttpClient,
        name: String,
    ): Pair<String, List<DownloadFragment>> {
        val playlistContent = client.get(playlistUrl, headers).body.string()
        return getSegments(playlistUrl, playlistContent, name)
    }

    private fun getSegments(
        playlistUrl: String,
        playlistContent: String,
        name: String,
    ): Pair<String, List<DownloadFragment>> {
        val fragments = mutableListOf<DownloadFragment>()
        val rewrittenPlaylist = StringBuilder()

        val keyMap = mutableMapOf<String, String>()

        var urlIndex = 0
        var keyIndex = 0
        var initIndex = 0

        var byteLen: Long? = null
        var byteOffset: Long? = null
        var hasByteOffset = false

        fun parseRange(range: String): Pair<Long, Long> {
            val len = range.substringBefore('@').toLong()
            val offset = range.substringAfter('@', "")
                .takeIf { it.isNotEmpty() }
                ?.toLong()

            byteOffset = offset ?: (byteOffset!! + byteLen!!)
            byteLen = len
            return byteOffset to len
        }

        playlistContent.lineSequence().map { it.trim() }.forEach { line ->
            if (line.isBlank()) {
                rewrittenPlaylist.appendLine()
                return@forEach
            }

            if (line.startsWith('#')) {
                when {
                    line.startsWith("#EXT-X-BYTERANGE:") -> {
                        parseRange(line.substringAfter(':'))
                        hasByteOffset = true
                    }

                    line.startsWith("#EXT-X-KEY:") -> {
                        val rewritten = uriRegex.replace(line) { m ->
                            val uri = m.groupValues[1]
                            val newUri = if (uri.startsWith("data:", true)) {
                                uri
                            } else {
                                val fullUrl = resolveUrl(playlistUrl, uri)
                                if (keyMap.containsKey(fullUrl)) {
                                    keyMap[fullUrl]
                                } else {
                                    fragments.add(
                                        DownloadFragment(
                                            url = fullUrl,
                                            name = "$name-key$keyIndex",
                                        ),
                                    )
                                    keyMap[fullUrl] = "$name-key$keyIndex"
                                    "$name-key${keyIndex++}"
                                }
                            }
                            """URI="$newUri""""
                        }
                        rewrittenPlaylist.appendLine(rewritten)
                    }

                    line.startsWith("#EXT-X-MAP:") -> {
                        val rewritten = uriRegex.replace(line) { m ->
                            val uri = m.groupValues[1]
                            val newUri = if (uri.startsWith("data:", true)) {
                                uri
                            } else {
                                val fullUrl = resolveUrl(playlistUrl, uri)
                                val range = byteRangeRegex.find(line)?.groupValues?.get(1)
                                val (start, end) = range?.let(::parseRange) ?: Pair(null, null)

                                fragments.add(
                                    DownloadFragment(
                                        url = fullUrl,
                                        name = "$name-init$initIndex",
                                        start = start,
                                        end = end?.minus(1),
                                    ),
                                )
                                "$name-init${initIndex++}"
                            }
                            """URI="$newUri""""
                        }
                        rewrittenPlaylist.appendLine(
                            rewritten.replace(byteRangeRegex, "")
                                .trimEnd(',')
                                .replace(",,", ","),
                        )
                    }

                    line.startsWith("#EXT-X-PART:") ||
                        line.startsWith("#EXT-X-PRELOAD-HINT:") ||
                        line.startsWith("#EXT-X-RENDITION-REPORT:") -> {
                        // Ignore
                    }

                    else -> rewrittenPlaylist.appendLine(line)
                }

                return@forEach
            }

            val fullUrl = resolveUrl(playlistUrl, line)
            if (hasByteOffset) {
                fragments.add(
                    DownloadFragment(
                        url = fullUrl,
                        name = "$name-seg$urlIndex.ts",
                        start = byteOffset!!,
                        end = byteOffset + byteLen!! - 1,
                    ),
                )
            } else {
                fragments.add(
                    DownloadFragment(
                        url = fullUrl,
                        name = "$name-seg$urlIndex.ts",
                        start = null,
                        end = null,
                    ),
                )
            }
            rewrittenPlaylist.appendLine("$name-seg${urlIndex++}.ts")
            hasByteOffset = false
        }

        return Pair(rewrittenPlaylist.toString(), fragments)
    }

    private fun parseAttrs(s: String): Map<String, String> =
        attrRegex.findAll(s).associate { it.groupValues[1] to it.groupValues[2].removeSurrounding("\"") }

    companion object {
        private val uriRegex = Regex("""URI="([^"]+)"""")
        private val byteRangeRegex = Regex("""BYTERANGE="([^"]+)"""")
        private val attrRegex = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,]*)""")
    }
}
