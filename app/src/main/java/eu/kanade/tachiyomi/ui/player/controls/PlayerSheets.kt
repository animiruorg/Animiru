/*
 * Copyright 2024 Abdallah Mehiz
 * https://github.com/abdallahmehiz/mpvKt
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.ui.player.controls

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import animiru.domain.player.model.ArtType
import animiru.domain.player.model.AudioChannels
import animiru.domain.player.model.Decoder
import dev.vivvvek.seeker.Segment
import eu.kanade.tachiyomi.ui.player.Panels
import eu.kanade.tachiyomi.ui.player.Sheets
import eu.kanade.tachiyomi.ui.player.components.ChaptersSheet
import eu.kanade.tachiyomi.ui.player.components.HosterState
import eu.kanade.tachiyomi.ui.player.components.QualitySheet
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.AudioTracksSheet
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.MoreSheet
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlaybackSpeedSheet
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.ScreenshotSheet
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.SubtitlesSheet
import eu.kanade.tachiyomi.ui.player.mpv.MpvVideoTrack
import eu.kanade.tachiyomi.util.system.launchOrToast
import tachiyomi.domain.custombutton.model.CustomButton
import java.io.InputStream

@Composable
fun PlayerSheets(
    sheetShown: Sheets,

    // subtitles sheet
    subtitles: List<MpvVideoTrack>,
    onAddSubtitle: (Uri) -> Unit,
    onSelectSubtitle: (MpvVideoTrack) -> Unit,

    // audio sheet
    audioTracks: List<MpvVideoTrack>,
    onAddAudio: (Uri) -> Unit,
    onSelectAudio: (MpvVideoTrack) -> Unit,

    // video sheet
    isLoadingHosters: Boolean,
    hosterState: List<HosterState>,
    expandedState: List<Boolean>,
    selectedVideoIndex: Pair<Int, Int>,
    onClickHoster: (Int) -> Unit,
    onClickVideo: (Int, Int) -> Unit,
    displayHosters: Pair<Boolean, Boolean>,

    // chapters sheet
    chapter: Segment?,
    chapters: List<Segment>,
    onSeekToChapter: (Int) -> Unit,

    // Decoders sheet
    decoder: Decoder,
    onUpdateDecoder: (Decoder) -> Unit,

    // Speed sheet
    pitchCorrection: Boolean,
    onPitchCorrectionChange: (Boolean) -> Unit,
    speed: Float,
    speedPresets: List<Float>,
    onSpeedChange: (Float) -> Unit,
    onAddSpeedPreset: (Float) -> Unit,
    onRemoveSpeedPreset: (Float) -> Unit,
    onResetSpeedPresets: () -> Unit,
    onMakeDefaultSpeed: (Float) -> Unit,
    onResetDefaultSpeed: () -> Unit,

    // More sheet
    statisticsPage: Int,
    audioChannels: AudioChannels,
    sleepTimerTimeRemaining: Int,
    onStartSleepTimer: (Int) -> Unit,
    onStatisticsPageChange: (Int) -> Unit,
    onAudioChannelsChange: (AudioChannels) -> Unit,
    onCustomButtonClick: (CustomButton) -> Unit,
    onCustomButtonLongClick: (CustomButton) -> Unit,
    buttons: List<CustomButton>,

    // Screenshot sheet
    isLocalSource: Boolean,
    showSubtitles: Boolean,
    onToggleShowSubtitles: (Boolean) -> Unit,
    onSetAsArt: (ArtType, (() -> InputStream)) -> Unit,
    onShare: (() -> InputStream) -> Unit,
    onSave: (() -> InputStream) -> Unit,
    takeScreenshot: (Boolean) -> InputStream?,
    frameCount: Int,
    currentFrame: Int,
    paused: Boolean,
    onPlayPause: () -> Unit,
    onPreviousFrame: () -> Unit,
    onNextFrame: () -> Unit,
    onDismissScreenshot: () -> Unit,

    onOpenPanel: (Panels) -> Unit,
    onDismissRequest: () -> Unit,
    dismissSheet: Boolean,
) {
    val context = LocalContext.current
    when (sheetShown) {
        Sheets.None -> {}
        Sheets.SubtitleTracks -> {
            val subtitlesPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument(),
            ) {
                if (it == null) return@rememberLauncherForActivityResult
                onAddSubtitle(it)
            }
            SubtitlesSheet(
                tracks = subtitles,
                onSelect = onSelectSubtitle,
                onAddSubtitle = { subtitlesPicker.launchOrToast(context, arrayOf("*/*")) },
                onOpenSubtitleSettings = { onOpenPanel(Panels.SubtitleSettings) },
                onOpenSubtitleDelay = { onOpenPanel(Panels.SubtitleDelay) },
                onDismissRequest = onDismissRequest,
            )
        }

        Sheets.AudioTracks -> {
            val audioPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument(),
            ) {
                if (it == null) return@rememberLauncherForActivityResult
                onAddAudio(it)
            }
            AudioTracksSheet(
                tracks = audioTracks,
                onSelect = onSelectAudio,
                onAddAudioTrack = { audioPicker.launchOrToast(context, arrayOf("*/*")) },
                onOpenDelayPanel = { onOpenPanel(Panels.AudioDelay) },
                onDismissRequest = onDismissRequest,
            )
        }

        Sheets.QualityTracks -> {
            QualitySheet(
                isLoadingHosters = isLoadingHosters,
                hosterState = hosterState,
                expandedState = expandedState,
                selectedVideoIndex = selectedVideoIndex,
                onClickHoster = onClickHoster,
                onClickVideo = onClickVideo,
                displayHosters = displayHosters,
                onDismissRequest = onDismissRequest,
                dismissSheet = dismissSheet,
            )
        }

        Sheets.Chapters -> {
            if (chapter == null) return
            ChaptersSheet(
                chapters = chapters,
                currentChapter = chapter,
                onClick = { onSeekToChapter(chapters.indexOf(it)) },
                onDismissRequest = onDismissRequest,
                dismissSheet = dismissSheet,
            )
        }

        Sheets.More -> {
            MoreSheet(
                statisticsPage = statisticsPage,
                audioChannels = audioChannels,
                selectedDecoder = decoder,
                onSelectDecoder = onUpdateDecoder,
                remainingTime = sleepTimerTimeRemaining,
                onStartTimer = onStartSleepTimer,
                onStatisticsPageChange = onStatisticsPageChange,
                onCustomButtonClick = onCustomButtonClick,
                onCustomButtonLongClick = onCustomButtonLongClick,
                onAudioChannelsChange = onAudioChannelsChange,
                onDismissRequest = onDismissRequest,
                onEnterFiltersPanel = { onOpenPanel(Panels.VideoFilters) },
                customButtons = buttons,
            )
        }

        Sheets.PlaybackSpeed -> {
            PlaybackSpeedSheet(
                pitchCorrection = pitchCorrection,
                onPitchCorrectionChange = onPitchCorrectionChange,
                speed = speed,
                onSpeedChange = onSpeedChange,
                speedPresets = speedPresets,
                onAddSpeedPreset = onAddSpeedPreset,
                onRemoveSpeedPreset = onRemoveSpeedPreset,
                onResetPresets = onResetSpeedPresets,
                onMakeDefault = onMakeDefaultSpeed,
                onResetDefault = onResetDefaultSpeed,
                onDismissRequest = onDismissRequest,
            )
        }

        Sheets.Screenshot -> {
            ScreenshotSheet(
                isLocalSource = isLocalSource,
                hasSubTracks = subtitles.isNotEmpty(),
                showSubtitles = showSubtitles,
                onToggleShowSubtitles = onToggleShowSubtitles,
                onSetAsArt = onSetAsArt,
                onShare = onShare,
                onSave = onSave,
                takeScreenshot = takeScreenshot,
                frameCount = frameCount,
                currentFrame = currentFrame,
                paused = paused,
                onPlayPause = onPlayPause,
                onPreviousFrame = onPreviousFrame,
                onNextFrame = onNextFrame,
                onDismissRequest = onDismissScreenshot,
            )
        }
    }
}
