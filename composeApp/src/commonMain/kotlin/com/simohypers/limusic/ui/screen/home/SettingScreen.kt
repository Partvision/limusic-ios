package com.simohypers.limusic.ui.screen.home

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.simohypers.limusic.ui.component.SettingSheet
import com.simohypers.limusic.ui.component.SurfaceDarkColors
import com.simohypers.limusic.ui.icon.Check
import com.simohypers.limusic.ui.theme.rounded
import limusic.composeapp.generated.resources.devices_not_linked
import limusic.composeapp.generated.resources.devices
import com.simohypers.limusic.ui.icon.Computer
import com.simohypers.limusic.ui.navigation.destination.home.DevicesSettingsDestination
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.crossfade
import com.eygraber.uri.toKmpUri
import com.simohypers.limusic.common.LIMIT_CACHE_SIZE
import com.simohypers.limusic.common.QUALITY
import com.simohypers.limusic.common.STREAM_QUALITY
import com.simohypers.limusic.common.SUPPORTED_LANGUAGE
import com.simohypers.limusic.common.SUPPORTED_LOCATION
import com.simohypers.limusic.common.VIDEO_QUALITY
import com.simohypers.limusic.domain.data.model.lyrics.RomanizationDictionaryState
import com.simohypers.limusic.domain.data.model.lyrics.RomanizationLanguage
import com.simohypers.limusic.domain.extension.now
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.manager.DataStoreManager.Values.TRUE
import com.simohypers.limusic.domain.repository.ImportProgress
import com.simohypers.limusic.Platform
import com.simohypers.limusic.expect.PlatformCapabilities
import com.simohypers.limusic.expect.ui.filePickerResult
import com.simohypers.limusic.expect.ui.fileSaverResult
import com.simohypers.limusic.expect.ui.folderPickerResult
import com.simohypers.limusic.expect.ui.openEqResult
import com.simohypers.limusic.extension.barBlurStyle
import com.simohypers.limusic.expect.timestampWithSeconds
import com.simohypers.limusic.extension.bytesToMB
import com.simohypers.limusic.extension.isTwoLetterCode
import com.simohypers.limusic.extension.isValidProxyHost
import com.simohypers.limusic.getPlatform
import com.simohypers.limusic.ui.component.AmbientThemeGlow
import com.simohypers.limusic.ui.component.EndOfPage
import com.simohypers.limusic.ui.component.LoadingDialog
import com.simohypers.limusic.ui.component.RippleIconButton
import com.simohypers.limusic.ui.component.SettingGroup
import com.simohypers.limusic.ui.component.SettingItem
import com.simohypers.limusic.ui.icon.ArrowBackIosNew
import com.simohypers.limusic.ui.icon.DownloadForOffline
import com.simohypers.limusic.ui.icon.Error
import com.simohypers.limusic.ui.icon.Info
import com.simohypers.limusic.ui.icon.Lyrics
import com.simohypers.limusic.ui.icon.PeopleAlt
import com.simohypers.limusic.ui.icon.PlayCircle
import com.simohypers.limusic.ui.icon.Settings
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.Smartphone
import com.simohypers.limusic.ui.icon.Sync
import com.simohypers.limusic.ui.navigation.destination.home.AppLogDestination
import com.simohypers.limusic.ui.navigation.destination.home.CreditDestination
import com.simohypers.limusic.ui.navigation.destination.home.WhatsNewDestination
import com.simohypers.limusic.ui.navigation.destination.home.DiscordSettingsDestination
import com.simohypers.limusic.ui.navigation.destination.home.LyricsSourcesDestination
import com.simohypers.limusic.ui.navigation.destination.home.LastfmSettingsDestination
import limusic.composeapp.generated.resources.lastfm_not_connected
import limusic.composeapp.generated.resources.lastfm_paused
import com.simohypers.limusic.ui.navigation.destination.home.SettingsSectionDestination
import com.simohypers.limusic.ui.icon.Discord
import com.simohypers.limusic.ui.icon.Lastfm
import limusic.composeapp.generated.resources.lastfm_approve_in_browser
import limusic.composeapp.generated.resources.lastfm_scrobbling_as
import limusic.composeapp.generated.resources.discord_not_signed_in
import limusic.composeapp.generated.resources.discord_off
import limusic.composeapp.generated.resources.discord_showing
import limusic.composeapp.generated.resources.discord_showing_as
import com.simohypers.limusic.ui.navigation.destination.login.LoginDestination
import com.simohypers.limusic.ui.theme.md_theme_dark_primary
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.expect.ui.rememberNotificationPermission
import com.simohypers.limusic.updater.Updater
import com.simohypers.limusic.utils.VersionManager
import com.simohypers.limusic.viewModel.ImportViewModel
import com.simohypers.limusic.viewModel.SettingAlertState
import com.simohypers.limusic.viewModel.SettingBasicAlertState
import com.simohypers.limusic.viewModel.SettingsViewModel
import com.simohypers.limusic.viewModel.audioFilesFolderName
import com.simohypers.limusic.viewModel.SharedViewModel
import com.simohypers.limusic.viewModel.YouTubeAccounts
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.format
import kotlinx.datetime.format.FormatStringsInDatetimeFormats
import kotlinx.datetime.format.byUnicodePattern
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import com.simohypers.limusic.expect.copyToClipboard
import com.simohypers.limusic.expect.selfUpdatesSupported
import com.simohypers.limusic.ui.screen.other.FEATURE_FORM_URL
import com.simohypers.limusic.ui.screen.other.bugFormUrl
import com.simohypers.limusic.ui.screen.other.bugReportText
import multiplatform.network.cmptoast.ToastGravity
import multiplatform.network.cmptoast.showToast
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import com.simohypers.limusic.domain.mediaservice.queue.PREVENT_DUPLICATES_KEY
import com.simohypers.limusic.domain.mediaservice.queue.SHUFFLE_WHOLE_QUEUE_KEY
import com.simohypers.limusic.domain.mediaservice.queue.STICKY_SHUFFLE_KEY
import org.koin.compose.viewmodel.koinViewModel
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.about
import limusic.composeapp.generated.resources.animated_artwork_info
import limusic.composeapp.generated.resources.app_log
import limusic.composeapp.generated.resources.app_log_description
import limusic.composeapp.generated.resources.app_name
import limusic.composeapp.generated.resources.appearance_player
import limusic.composeapp.generated.resources.audio
import limusic.composeapp.generated.resources.author
import limusic.composeapp.generated.resources.auto_backup
import limusic.composeapp.generated.resources.auto_backup_description
import limusic.composeapp.generated.resources.download_liked
import limusic.composeapp.generated.resources.beta_versions
import limusic.composeapp.generated.resources.beta_versions_description
import limusic.composeapp.generated.resources.check_for_updates
import limusic.composeapp.generated.resources.checking_for_updates
import limusic.composeapp.generated.resources.up_to_date
import limusic.composeapp.generated.resources.update_available
import limusic.composeapp.generated.resources.update_check_failed
import limusic.composeapp.generated.resources.update_banner
import limusic.composeapp.generated.resources.update_banner_description
import limusic.composeapp.generated.resources.update_notification
import limusic.composeapp.generated.resources.update_notification_description
import limusic.composeapp.generated.resources.updates
import limusic.composeapp.generated.resources.whats_new
import limusic.composeapp.generated.resources.download_liked_description
import limusic.composeapp.generated.resources.download_wifi_only
import limusic.composeapp.generated.resources.download_location
import limusic.composeapp.generated.resources.download_location_moving
import limusic.composeapp.generated.resources.download_location_app
import limusic.composeapp.generated.resources.download_location_folder
import limusic.composeapp.generated.resources.download_location_message
import limusic.composeapp.generated.resources.download_wifi_only_description
import limusic.composeapp.generated.resources.backup
import limusic.composeapp.generated.resources.backup_downloaded
import limusic.composeapp.generated.resources.backup_downloaded_description
import limusic.composeapp.generated.resources.backup_frequency
import limusic.composeapp.generated.resources.balance_media_loudness
import limusic.composeapp.generated.resources.cancel
import limusic.composeapp.generated.resources.change
import limusic.composeapp.generated.resources.clear
import limusic.composeapp.generated.resources.clear_canvas_cache
import limusic.composeapp.generated.resources.clear_downloaded_cache
import limusic.composeapp.generated.resources.clear_listening_history
import limusic.composeapp.generated.resources.clear_listening_history_confirm
import limusic.composeapp.generated.resources.clear_listening_history_description
import limusic.composeapp.generated.resources.clear_player_cache
import limusic.composeapp.generated.resources.clear_thumbnail_cache
import limusic.composeapp.generated.resources.content
import limusic.composeapp.generated.resources.content_country
import limusic.composeapp.generated.resources.cover_lyric_romanized
import limusic.composeapp.generated.resources.cover_lyric_romanized_info
import limusic.composeapp.generated.resources.crossfade
import limusic.composeapp.generated.resources.crossfade_description
import limusic.composeapp.generated.resources.crossfade_duration
import limusic.composeapp.generated.resources.crossfade_skip_album
import limusic.composeapp.generated.resources.crossfade_skip_album_description
import limusic.composeapp.generated.resources.daily
import limusic.composeapp.generated.resources.database
import limusic.composeapp.generated.resources.log_export_failed
import limusic.composeapp.generated.resources.report_bug
import limusic.composeapp.generated.resources.report_bug_copied
import limusic.composeapp.generated.resources.report_bug_description
import limusic.composeapp.generated.resources.report_problem
import limusic.composeapp.generated.resources.request_feature
import limusic.composeapp.generated.resources.request_feature_description
import limusic.composeapp.generated.resources.download_quality
import limusic.composeapp.generated.resources.downloaded_cache
import limusic.composeapp.generated.resources.enable_animated_artwork
import limusic.composeapp.generated.resources.flat_progress_bar
import limusic.composeapp.generated.resources.flat_progress_bar_info
import limusic.composeapp.generated.resources.open_player_on_play
import limusic.composeapp.generated.resources.open_player_on_play_info
import limusic.composeapp.generated.resources.equalizer
import limusic.composeapp.generated.resources.equalizer_description
import limusic.composeapp.generated.resources.equalizer_type
import limusic.composeapp.generated.resources.equalizer_type_built_in
import limusic.composeapp.generated.resources.equalizer_type_system
import limusic.composeapp.generated.resources.free_space
import limusic.composeapp.generated.resources.http
import limusic.composeapp.generated.resources.import_data
import limusic.composeapp.generated.resources.import_data_intro
import limusic.composeapp.generated.resources.import_failed
import limusic.composeapp.generated.resources.import_playlists_from_other_apps
import limusic.composeapp.generated.resources.import_progress_songs
import limusic.composeapp.generated.resources.import_reading_file
import limusic.composeapp.generated.resources.import_result
import limusic.composeapp.generated.resources.import_result_skipped
import limusic.composeapp.generated.resources.invalid_host
import limusic.composeapp.generated.resources.invalid_language_code
import limusic.composeapp.generated.resources.invalid_port
import limusic.composeapp.generated.resources.keep_backups
import limusic.composeapp.generated.resources.keep_your_youtube_playlist_offline
import limusic.composeapp.generated.resources.keep_your_youtube_playlist_offline_description
import limusic.composeapp.generated.resources.kill_service_on_exit
import limusic.composeapp.generated.resources.kill_service_on_exit_description
import limusic.composeapp.generated.resources.language
import limusic.composeapp.generated.resources.last_backup
import limusic.composeapp.generated.resources.limit_player_cache
import limusic.composeapp.generated.resources.listening_history
import limusic.composeapp.generated.resources.lyrics
import limusic.composeapp.generated.resources.lyrics_offset
import limusic.composeapp.generated.resources.lyrics_offset_invalid
import limusic.composeapp.generated.resources.lyrics_offset_message
import limusic.composeapp.generated.resources.lyrics_offset_value
import limusic.composeapp.generated.resources.lyrics_romanization
import limusic.composeapp.generated.resources.lyrics_romanization_description
import limusic.composeapp.generated.resources.lyrics_sources
import limusic.composeapp.generated.resources.lyrics_sources_none
import limusic.composeapp.generated.resources.sign_in
import limusic.composeapp.generated.resources.sign_in_hint
import limusic.composeapp.generated.resources.developer_name
import limusic.composeapp.generated.resources.monthly
import limusic.composeapp.generated.resources.never
import limusic.composeapp.generated.resources.normalize_volume
import limusic.composeapp.generated.resources.not_available_while_casting
import limusic.composeapp.generated.resources.ok
import limusic.composeapp.generated.resources.open_system_equalizer
import limusic.composeapp.generated.resources.original_audio
import limusic.composeapp.generated.resources.other_app
import limusic.composeapp.generated.resources.play_explicit_content
import limusic.composeapp.generated.resources.play_explicit_content_description
import limusic.composeapp.generated.resources.play_video_for_video_track_instead_of_audio_only
import limusic.composeapp.generated.resources.playback
import limusic.composeapp.generated.resources.player_cache
import limusic.composeapp.generated.resources.preferred_audio_language
import limusic.composeapp.generated.resources.preferred_audio_language_message
import limusic.composeapp.generated.resources.proxy
import limusic.composeapp.generated.resources.proxy_description
import limusic.composeapp.generated.resources.proxy_host
import limusic.composeapp.generated.resources.proxy_host_message
import limusic.composeapp.generated.resources.proxy_password
import limusic.composeapp.generated.resources.proxy_password_message
import limusic.composeapp.generated.resources.proxy_port
import limusic.composeapp.generated.resources.proxy_port_message
import limusic.composeapp.generated.resources.proxy_type
import limusic.composeapp.generated.resources.proxy_username
import limusic.composeapp.generated.resources.proxy_username_message
import limusic.composeapp.generated.resources.quality
import limusic.composeapp.generated.resources.radio_audio_only
import limusic.composeapp.generated.resources.radio_audio_only_description
import limusic.composeapp.generated.resources.restore_your_data
import limusic.composeapp.generated.resources.restore_your_saved_data
import limusic.composeapp.generated.resources.romanization_belarusian
import limusic.composeapp.generated.resources.romanization_bulgarian
import limusic.composeapp.generated.resources.romanization_chinese
import limusic.composeapp.generated.resources.romanization_hindi
import limusic.composeapp.generated.resources.romanization_japanese
import limusic.composeapp.generated.resources.romanization_japanese_dict_downloading
import limusic.composeapp.generated.resources.romanization_japanese_dict_failed
import limusic.composeapp.generated.resources.romanization_korean
import limusic.composeapp.generated.resources.romanization_kyrgyz
import limusic.composeapp.generated.resources.romanization_macedonian
import limusic.composeapp.generated.resources.romanization_punjabi
import limusic.composeapp.generated.resources.romanization_russian
import limusic.composeapp.generated.resources.romanization_serbian
import limusic.composeapp.generated.resources.romanization_ukrainian
import limusic.composeapp.generated.resources.save
import limusic.composeapp.generated.resources.save_all_your_playlist_data
import limusic.composeapp.generated.resources.save_playback_state
import limusic.composeapp.generated.resources.save_shuffle_and_repeat_mode
import limusic.composeapp.generated.resources.send_back_listening_data_to_google
import limusic.composeapp.generated.resources.settings
import limusic.composeapp.generated.resources.settings_about_hint
import limusic.composeapp.generated.resources.settings_appearance
import limusic.composeapp.generated.resources.settings_appearance_hint
import limusic.composeapp.generated.resources.settings_data
import limusic.composeapp.generated.resources.settings_data_hint
import limusic.composeapp.generated.resources.settings_downloads
import limusic.composeapp.generated.resources.settings_general
import limusic.composeapp.generated.resources.settings_general_hint
import limusic.composeapp.generated.resources.settings_integrations
import limusic.composeapp.generated.resources.settings_integrations_hint
import limusic.composeapp.generated.resources.settings_lyrics_hint
import limusic.composeapp.generated.resources.settings_playback_hint
import limusic.composeapp.generated.resources.skip_no_music_part
import limusic.composeapp.generated.resources.pause_at_zero_volume
import limusic.composeapp.generated.resources.pause_at_zero_volume_hint
import limusic.composeapp.generated.resources.skip_silent
import limusic.composeapp.generated.resources.socks
import limusic.composeapp.generated.resources.spotify_canvas_cache
import limusic.composeapp.generated.resources.storage
import limusic.composeapp.generated.resources.such_as_music_video_lyrics_video_podcasts_and_more
import limusic.composeapp.generated.resources.thumbnail_cache
import limusic.composeapp.generated.resources.upload_your_listening_history_to_youtube_music_server_it_will_make_yt_music_recommendation_system_better_working_only_if_logged_in
import limusic.composeapp.generated.resources.use_your_system_equalizer
import limusic.composeapp.generated.resources.version
import limusic.composeapp.generated.resources.version_format
import limusic.composeapp.generated.resources.video_download_quality
import limusic.composeapp.generated.resources.video_quality
import limusic.composeapp.generated.resources.videos
import limusic.composeapp.generated.resources.queue
import limusic.composeapp.generated.resources.autoplay_similar_songs
import limusic.composeapp.generated.resources.autoplay_similar_songs_hint
import limusic.composeapp.generated.resources.prevent_duplicates
import limusic.composeapp.generated.resources.prevent_duplicates_hint
import limusic.composeapp.generated.resources.sticky_shuffle
import limusic.composeapp.generated.resources.sticky_shuffle_hint
import limusic.composeapp.generated.resources.shuffle_whole_queue
import limusic.composeapp.generated.resources.shuffle_whole_queue_hint
import limusic.composeapp.generated.resources.weekly
import limusic.composeapp.generated.resources.youtube_account

/** The pages Settings opens into, grouped the way Limusic desktop groups its settings. */
enum class SettingsSection(
    val title: StringResource,
    val hint: StringResource,
    val icon: ImageVector,
) {
    GENERAL(Res.string.settings_general, Res.string.settings_general_hint, LimusicIcons.Settings),
    APPEARANCE(Res.string.settings_appearance, Res.string.settings_appearance_hint, LimusicIcons.Smartphone),
    PLAYBACK(Res.string.playback, Res.string.settings_playback_hint, LimusicIcons.PlayCircle),
    LYRICS(Res.string.lyrics, Res.string.settings_lyrics_hint, LimusicIcons.Lyrics),
    INTEGRATIONS(Res.string.settings_integrations, Res.string.settings_integrations_hint, LimusicIcons.Sync),
    DEVICES(Res.string.devices, Res.string.devices_not_linked, LimusicIcons.Computer),
    DATA(Res.string.settings_data, Res.string.settings_data_hint, LimusicIcons.DownloadForOffline),
    ABOUT(Res.string.about, Res.string.settings_about_hint, LimusicIcons.Info),
}

/**
 * The one-line summary under a section's name. Playback and Data list what the page really holds
 * on this build, from [PlatformCapabilities]: the stored hints name the equalizer, crossfade,
 * downloads and backup, which the iOS port hides, and a description that advertises rows the page
 * does not have is worse than a shorter one. Each word comes from the strings table, so the
 * summary follows the language and the capability flags together.
 */
@Composable
private fun SettingsSection.hintText(): String =
    when (this) {
        SettingsSection.PLAYBACK ->
            buildList {
                add(stringResource(Res.string.quality))
                if (PlatformCapabilities.equalizer) add(stringResource(Res.string.equalizer))
                if (PlatformCapabilities.crossfade) add(stringResource(Res.string.crossfade))
                add(stringResource(Res.string.queue))
            }.joinToString(", ")

        SettingsSection.DATA ->
            buildList {
                if (PlatformCapabilities.downloads) add(stringResource(Res.string.settings_downloads))
                if (PlatformCapabilities.storageStats) add(stringResource(Res.string.storage))
                add(stringResource(Res.string.listening_history))
                add(
                    stringResource(
                        if (PlatformCapabilities.backupRestore) Res.string.backup else Res.string.import_data,
                    ),
                )
            }.joinToString(", ")

        else -> stringResource(hint)
    }

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalCoilApi::class,
    FormatStringsInDatetimeFormats::class,
)
@Composable
fun SettingScreen(
    innerPadding: PaddingValues,
    navController: NavController,
    // Null is the list of sections; a section shows only its own settings.
    section: SettingsSection? = null,
    viewModel: SettingsViewModel = koinViewModel(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val platformContext = LocalPlatformContext.current
    val localDensity = LocalDensity.current
    val uriHandler = LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()

    var width by rememberSaveable { mutableIntStateOf(0) }

    // Backup and restore
    val formatter =
        LocalDateTime.Format {
            byUnicodePattern("yyyyMMddHHmmss")
        }
    val appName = stringResource(Res.string.app_name)

    val backupLauncher =
        fileSaverResult(
            "${appName}_${
                now().format(
                    formatter,
                )
            }.backup",
            "application/octet-stream",
        ) { uri ->
            uri?.let {
                viewModel.backup(it.toKmpUri())
            }
        }

    val restoreLauncher =
        filePickerResult { uri ->
            uri?.let {
                viewModel.restore(it.toKmpUri())
            }
        }

    // Import playlists converted on the web. filePickerResult offers every file type, because a
    // converted .json arrives with whatever MIME its source assigned it, and an application/json
    // filter would hide it on some hosts.
    val importViewModel: ImportViewModel = koinViewModel()
    val importState by importViewModel.importState.collectAsStateWithLifecycle()
    val importLauncher =
        filePickerResult { uri ->
            uri?.let {
                importViewModel.import(it.toKmpUri())
            }
        }

    // Open equalizer
    val resultLauncher = openEqResult(viewModel.getAudioSessionId())

    val language by viewModel.language.collectAsStateWithLifecycle()
    val location by viewModel.location.collectAsStateWithLifecycle()
    val quality by viewModel.quality.collectAsStateWithLifecycle()
    val downloadQuality by viewModel.downloadQuality.collectAsStateWithLifecycle()
    val downloadWifiOnly by viewModel.downloadWifiOnly.collectAsStateWithLifecycle()
    val audioFilesFolder by viewModel.audioFilesFolder.collectAsStateWithLifecycle()
    val audioFilesRemaining by viewModel.audioFilesRemaining.collectAsStateWithLifecycle()
    val audioFilesPicker = folderPickerResult { uri -> uri?.let(viewModel::setAudioFilesFolder) }
    val downloadLiked by viewModel.downloadLiked.collectAsStateWithLifecycle()
    val updateBanner by viewModel.updateBanner.collectAsStateWithLifecycle()
    val betaUpdates by viewModel.betaUpdates.collectAsStateWithLifecycle()
    val updateNotification by viewModel.updateNotification.collectAsStateWithLifecycle()
    // Without notification permission the switch reads off; turning it on asks for it.
    val notificationPermission = rememberNotificationPermission { granted -> if (granted) viewModel.setUpdateNotification(true) }
    // Check for updates answers in its own row, as desktop's dialog does inline.
    var updateCheck by remember { mutableStateOf("") }
    var checkingUpdates by remember { mutableStateOf(false) }
    val videoDownloadQuality by viewModel.videoDownloadQuality.collectAsStateWithLifecycle()
    val keepYoutubePlaylistOffline by viewModel.keepYouTubePlaylistOffline.collectAsStateWithLifecycle()
    val combineLocalAndYouTubeLiked by viewModel.combineLocalAndYouTubeLiked.collectAsStateWithLifecycle()
    val playVideo by remember { viewModel.playVideoInsteadOfAudio.map { it == TRUE } }.collectAsStateWithLifecycle(initialValue = false)
    val radioAudioOnly by remember { viewModel.radioAudioOnly.map { it == TRUE } }.collectAsStateWithLifecycle(initialValue = false)
    val videoQuality by viewModel.videoQuality.collectAsStateWithLifecycle()
    val sendData by remember { viewModel.sendBackToGoogle.map { it == TRUE } }.collectAsStateWithLifecycle(initialValue = false)
    val normalizeVolume by remember { viewModel.normalizeVolume.map { it == TRUE } }.collectAsStateWithLifecycle(initialValue = false)
    val skipSilent by remember { viewModel.skipSilent.map { it == TRUE } }.collectAsStateWithLifecycle(initialValue = false)
    val savePlaybackState by remember { viewModel.savedPlaybackState.map { it == TRUE } }.collectAsStateWithLifecycle(initialValue = false)
    val killServiceOnExit by remember { viewModel.killServiceOnExit.map { it == TRUE } }.collectAsStateWithLifecycle(initialValue = true)
    val autoplay by viewModel.autoplay.collectAsStateWithLifecycle(initialValue = true)
    val preventDuplicates by remember { viewModel.queueSetting(PREVENT_DUPLICATES_KEY) }.collectAsStateWithLifecycle(initialValue = false)
    val stickyShuffle by remember { viewModel.queueSetting(STICKY_SHUFFLE_KEY) }.collectAsStateWithLifecycle(initialValue = false)
    val shuffleWholeQueue by remember { viewModel.queueSetting(SHUFFLE_WHOLE_QUEUE_KEY) }.collectAsStateWithLifecycle(initialValue = false)
    val lyricsOffsetMs by viewModel.lyricsOffsetMs.collectAsStateWithLifecycle()
    val preferredAudioLanguage by viewModel.preferredAudioLanguage.collectAsStateWithLifecycle()
    val amAnimatedArtwork by viewModel.amAnimatedArtwork.collectAsStateWithLifecycle()
    val openPlayerOnPlay by sharedViewModel.getOpenPlayerOnPlay().collectAsStateWithLifecycle(false)
    val pauseAtZeroVolume by sharedViewModel.getPauseAtZeroVolume().collectAsStateWithLifecycle(true)
    val coverLyricRomanized by sharedViewModel.getCoverLyricRomanized().collectAsStateWithLifecycle(false)
    val flatProgressBar by sharedViewModel.flatProgressBar.collectAsStateWithLifecycle()
    val playerCache by viewModel.cacheSize.collectAsStateWithLifecycle()
    val downloadedCache by viewModel.downloadedCacheSize.collectAsStateWithLifecycle()
    val thumbnailCache by viewModel.thumbCacheSize.collectAsStateWithLifecycle()
    val canvasCache by viewModel.canvasCacheSize.collectAsStateWithLifecycle()
    val limitPlayerCache by viewModel.playerCacheLimit.collectAsStateWithLifecycle()
    val fraction by viewModel.fraction.collectAsStateWithLifecycle()
    val explicitContentEnabled by viewModel.explicitContentEnabled.collectAsStateWithLifecycle()
    val usingProxy by viewModel.usingProxy.collectAsStateWithLifecycle()
    val proxyType by viewModel.proxyType.collectAsStateWithLifecycle()
    val proxyHost by viewModel.proxyHost.collectAsStateWithLifecycle()
    val proxyPort by viewModel.proxyPort.collectAsStateWithLifecycle()
    val proxyUsername by viewModel.proxyUsername.collectAsStateWithLifecycle()
    val proxyPassword by viewModel.proxyPassword.collectAsStateWithLifecycle()
    val backupDownloaded by viewModel.backupDownloaded.collectAsStateWithLifecycle()
    val autoBackupEnabled by viewModel.autoBackupEnabled.collectAsStateWithLifecycle()
    val autoBackupFrequency by viewModel.autoBackupFrequency.collectAsStateWithLifecycle()
    val autoBackupMaxFiles by viewModel.autoBackupMaxFiles.collectAsStateWithLifecycle()
    val autoBackupLastTime by viewModel.autoBackupLastTime.collectAsStateWithLifecycle()
    val nowPlayingStyle by sharedViewModel.getNowPlayingStyle().collectAsStateWithLifecycle(DataStoreManager.NOW_PLAYING_STYLE_SPOTIFY)
    val romanizationStored by sharedViewModel.getRomanizationLanguages().collectAsStateWithLifecycle("")
    val japaneseDictionaryState by viewModel.japaneseDictionaryState.collectAsStateWithLifecycle()
    val discordLoggedIn by viewModel.discordLoggedIn.collectAsStateWithLifecycle()
    val loggedIn by viewModel.loggedIn.collectAsStateWithLifecycle()
    val equalizerEnabled by viewModel.equalizerEnabled.collectAsStateWithLifecycle()
    val equalizerType by viewModel.equalizerType.collectAsStateWithLifecycle()
    val lastfmLoggedIn by viewModel.lastfmLoggedIn.collectAsStateWithLifecycle()
    val lastfmUsername by viewModel.lastfmUsername.collectAsStateWithLifecycle()
    val richPresenceEnabled by viewModel.richPresenceEnabled.collectAsStateWithLifecycle()

    val crossfadeEnabled by viewModel.crossfadeEnabled.collectAsStateWithLifecycle()
    val crossfadeDuration by viewModel.crossfadeDuration.collectAsStateWithLifecycle()
    val crossfadeSkipAlbum by viewModel.crossfadeSkipAlbum.collectAsStateWithLifecycle()
    val castState by viewModel.castState.collectAsStateWithLifecycle()

    val hazeState =
        rememberHazeState()

    var showYouTubeAccountDialog by rememberSaveable {
        mutableStateOf(false)
    }

    val pageTitle = section?.let { stringResource(it.title) } ?: stringResource(Res.string.settings)

    LaunchedEffect(true) {
        viewModel.getData()
        viewModel.getThumbCacheSize(platformContext)
    }

    val settingListState = rememberLazyListState()
    // The toolbar is part of the list and scrolls away with it; a pinned, frosted copy takes over
    // as soon as the list scrolls.
    val showPinnedBar by remember {
        derivedStateOf {
            settingListState.firstVisibleItemIndex > 0 ||
                settingListState.firstVisibleItemScrollOffset > 0
        }
    }
    // The list's side margin, which the in-list toolbar stretches back across.
    val listSidePadding = 16.dp
    // Home-family ambient ground, and like Home's it SCROLLS AWAY with the content instead of
    // hanging off the ceiling. Still a sibling (so it sits behind the floating bar), but its draw
    // rides the list: exact tracking while item 0 is on screen, parked off-screen after. Item 0 is
    // taller than the glow, so the glow has fully left before the branch ever switches — no jump.
    // graphicsLayer reads the state in the DRAW phase, so scrolling redraws without recomposing.
    // Tinted with the app's own primary rather than the song playing: this page is about the app.
    AmbientThemeGlow(
        tint = MaterialTheme.colorScheme.primary,
        modifier =
            Modifier.graphicsLayer {
                translationY =
                    if (settingListState.firstVisibleItemIndex == 0) {
                        -settingListState.firstVisibleItemScrollOffset.toFloat()
                    } else {
                        -size.height
                    }
            },
    )
    LazyColumn(
        state = settingListState,
        contentPadding = innerPadding,
        modifier =
            Modifier
                .padding(horizontal = listSidePadding)
                .hazeSource(hazeState),
    ) {
        item(key = "page") {
            Column {
                // The whole page is one item, so item 0 is taller than the glow whenever the page
                // scrolls at all: the glow tracks item 0's offset and parks once it scrolls past.
                // The toolbar's in-list copy, stretched across the list's side margin so it sits exactly
                // where the pinned copy appears; the list's top padding already clears the status bar.
                SettingTopBar(
                    title = pageTitle,
                    onBack = { navController.navigateUp() },
                    windowInsets = WindowInsets(0),
                    modifier =
                        Modifier.layout { measurable, constraints ->
                            val bleed = listSidePadding.roundToPx()
                            val width = constraints.maxWidth + 2 * bleed
                            val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                            layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
                        },
                )
                when (section) {
                    null -> {
                        val account by koinInject<YouTubeAccounts>().active.collectAsStateWithLifecycle()
                        SettingGroup(title = null) {
                            // Signed out, the way in: Home's header has no avatar to tap then.
                            SettingItem(
                                title = account?.name ?: stringResource(Res.string.sign_in),
                                subtitle =
                                    account?.email?.takeIf { it.startsWith("@") }
                                        ?: stringResource(if (account == null) Res.string.sign_in_hint else Res.string.youtube_account),
                                smallSubtitle = true,
                                leading = {
                                    AsyncImage(
                                        model = account?.thumbnailUrl,
                                        placeholder = rememberVectorPainter(LimusicIcons.PeopleAlt),
                                        error = rememberVectorPainter(LimusicIcons.PeopleAlt),
                                        fallback = rememberVectorPainter(LimusicIcons.PeopleAlt),
                                        contentDescription = null,
                                        modifier = Modifier.size(40.dp).clip(CircleShape),
                                    )
                                },
                                navigates = true,
                                onClick = { showYouTubeAccountDialog = true },
                            )
                        }
                        SettingGroup(title = null) {
                            SettingsSection.entries.forEach { page ->
                                SettingItem(
                                    title = stringResource(page.title),
                                    subtitle = page.hintText(),
                                    smallSubtitle = true,
                                    leading = { Icon(page.icon, contentDescription = null) },
                                    navigates = true,
                                    onClick = {
                                        // Devices has its own page already, so its row opens that page directly.
                                        if (page == SettingsSection.DEVICES) {
                                            navController.navigate(DevicesSettingsDestination)
                                        } else {
                                            navController.navigate(SettingsSectionDestination(page.name))
                                        }
                                    },
                                )
                            }
                        }
                    }
                    SettingsSection.GENERAL -> {
                        SettingGroup(title = stringResource(Res.string.content)) {
                            // Hidden while English is the only language; registering a second one brings it back.
                            if (SUPPORTED_LANGUAGE.codes.size > 1) SettingItem(
                                title = stringResource(Res.string.language),
                                navigates = true,
                                value = SUPPORTED_LANGUAGE.getLanguageFromCode(language ?: "en-US"),
                                onClick = {
                                    viewModel.setAlertData(
                                        SettingAlertState(
                                            title = runBlocking { getString(Res.string.language) },
                                            selectOne =
                                                SettingAlertState.SelectData(
                                                    listSelect =
                                                        SUPPORTED_LANGUAGE.items.map {
                                                            (it.toString() == SUPPORTED_LANGUAGE.getLanguageFromCode(language ?: "en-US")) to it.toString()
                                                        },
                                                ),
                                            confirm =
                                                runBlocking { getString(Res.string.change) } to { state ->
                                                    val code = SUPPORTED_LANGUAGE.getCodeFromLanguage(state.selectOne?.getSelected() ?: "English")
                                                    sharedViewModel.activityRecreate()
                                                    viewModel.changeLanguage(code)
                                                },
                                            dismiss = runBlocking { getString(Res.string.cancel) },
                                        ),
                                    )
                                },
                            )
                            SettingItem(
                                title = stringResource(Res.string.content_country),
                                navigates = true,
                                value = location ?: "",
                                onClick = {
                                    viewModel.setAlertData(
                                        SettingAlertState(
                                            title = runBlocking { getString(Res.string.content_country) },
                                            selectOne =
                                                SettingAlertState.SelectData(
                                                    listSelect =
                                                        SUPPORTED_LOCATION.items.map { item ->
                                                            (item.toString() == location) to item.toString()
                                                        },
                                                ),
                                            confirm =
                                                runBlocking { getString(Res.string.change) } to { state ->
                                                    viewModel.changeLocation(
                                                        state.selectOne?.getSelected() ?: "US",
                                                    )
                                                },
                                            dismiss = runBlocking { getString(Res.string.cancel) },
                                        ),
                                    )
                                },
                            )
                            SettingItem(
                                title = stringResource(Res.string.preferred_audio_language),
                                navigates = true,
                                value = preferredAudioLanguage.ifEmpty { stringResource(Res.string.original_audio) },
                                onClick = {
                                    viewModel.setAlertData(
                                        SettingAlertState(
                                            title = runBlocking { getString(Res.string.preferred_audio_language) },
                                            textField =
                                                SettingAlertState.TextFieldData(
                                                    label = runBlocking { getString(Res.string.preferred_audio_language) },
                                                    value = preferredAudioLanguage,
                                                    // Empty is valid here: it means "original audio".
                                                    verifyCodeBlock = {
                                                        (it.isEmpty() || it.isTwoLetterCode()) to
                                                            runBlocking { getString(Res.string.invalid_language_code) }
                                                    },
                                                ),
                                            message = runBlocking { getString(Res.string.preferred_audio_language_message) },
                                            confirm =
                                                runBlocking { getString(Res.string.change) } to { state ->
                                                    viewModel.setPreferredAudioLanguage(state.textField?.value ?: "")
                                                },
                                            dismiss = runBlocking { getString(Res.string.cancel) },
                                        ),
                                    )
                                },
                            )
                            SettingItem(
                                title = stringResource(Res.string.send_back_listening_data_to_google),
                                subtitle =
                                    stringResource(
                                        Res.string
                                            .upload_your_listening_history_to_youtube_music_server_it_will_make_yt_music_recommendation_system_better_working_only_if_logged_in,
                                    ),
                                smallSubtitle = true,
                                switch = (sendData to { viewModel.setSendBackToGoogle(it) }),
                            )
                            SettingItem(
                                title = stringResource(Res.string.play_explicit_content),
                                subtitle = stringResource(Res.string.play_explicit_content_description),
                                switch = (explicitContentEnabled to { viewModel.setExplicitContentEnabled(it) }),
                            )
                            SettingItem(
                                title = stringResource(Res.string.keep_your_youtube_playlist_offline),
                                subtitle = stringResource(Res.string.keep_your_youtube_playlist_offline_description),
                                switch = (keepYoutubePlaylistOffline to { viewModel.setKeepYouTubePlaylistOffline(it) }),
                            )
                            /*
                            SettingItem(
                                title = stringResource(Res.string.combine_local_and_youtube_liked_songs),
                                subtitle = stringResource(Res.string.combine_local_and_youtube_liked_songs_description),
                                switch = (combineLocalAndYouTubeLiked to { viewModel.setCombineLocalAndYouTubeLiked(it) })
                            )
                             */
                        }
                        SettingGroup(title = null) {
                            SettingItem(
                                title = stringResource(Res.string.proxy),
                                subtitle = stringResource(Res.string.proxy_description),
                                switch = (usingProxy to { viewModel.setUsingProxy(it) }),
                            )
                            Crossfade(usingProxy) { it ->
                                if (it) {
                                    Column {
                                        SettingItem(
                                            title = stringResource(Res.string.proxy_type),
                                            navigates = true,
                                            value =
                                                when (proxyType) {
                                                    DataStoreManager.ProxyType.PROXY_TYPE_HTTP -> stringResource(Res.string.http)
                                                    DataStoreManager.ProxyType.PROXY_TYPE_SOCKS -> stringResource(Res.string.socks)
                                                },
                                            onClick = {
                                                viewModel.setAlertData(
                                                    SettingAlertState(
                                                        title = runBlocking { getString(Res.string.proxy_type) },
                                                        selectOne =
                                                            SettingAlertState.SelectData(
                                                                listSelect =
                                                                    listOf(
                                                                        (proxyType == DataStoreManager.ProxyType.PROXY_TYPE_HTTP) to
                                                                            runBlocking {
                                                                                getString(
                                                                                    Res.string.http,
                                                                                )
                                                                            },
                                                                        (proxyType == DataStoreManager.ProxyType.PROXY_TYPE_SOCKS) to
                                                                            runBlocking { getString(Res.string.socks) },
                                                                    ),
                                                            ),
                                                        confirm =
                                                            runBlocking { getString(Res.string.change) } to { state ->
                                                                viewModel.setProxy(
                                                                    if (state.selectOne?.getSelected() == runBlocking { getString(Res.string.socks) }) {
                                                                        DataStoreManager.ProxyType.PROXY_TYPE_SOCKS
                                                                    } else {
                                                                        DataStoreManager.ProxyType.PROXY_TYPE_HTTP
                                                                    },
                                                                    proxyHost,
                                                                    proxyPort,
                                                                )
                                                            },
                                                        dismiss = runBlocking { getString(Res.string.cancel) },
                                                    ),
                                                )
                                            },
                                        )
                                        SettingItem(
                                            title = stringResource(Res.string.proxy_host),
                                            navigates = true,
                                            value = proxyHost,
                                            onClick = {
                                                viewModel.setAlertData(
                                                    SettingAlertState(
                                                        title = runBlocking { getString(Res.string.proxy_host) },
                                                        message = runBlocking { getString(Res.string.proxy_host_message) },
                                                        textField =
                                                            SettingAlertState.TextFieldData(
                                                                label = runBlocking { getString(Res.string.proxy_host) },
                                                                value = proxyHost,
                                                                verifyCodeBlock = {
                                                                    isValidProxyHost(it) to runBlocking { getString(Res.string.invalid_host) }
                                                                },
                                                            ),
                                                        confirm =
                                                            runBlocking { getString(Res.string.change) } to { state ->
                                                                viewModel.setProxy(
                                                                    proxyType,
                                                                    state.textField?.value ?: "",
                                                                    proxyPort,
                                                                )
                                                            },
                                                        dismiss = runBlocking { getString(Res.string.cancel) },
                                                    ),
                                                )
                                            },
                                        )
                                        SettingItem(
                                            title = stringResource(Res.string.proxy_port),
                                            navigates = true,
                                            value = proxyPort.toString(),
                                            onClick = {
                                                viewModel.setAlertData(
                                                    SettingAlertState(
                                                        title = runBlocking { getString(Res.string.proxy_port) },
                                                        message = runBlocking { getString(Res.string.proxy_port_message) },
                                                        textField =
                                                            SettingAlertState.TextFieldData(
                                                                label = runBlocking { getString(Res.string.proxy_port) },
                                                                value = proxyPort.toString(),
                                                                verifyCodeBlock = {
                                                                    (it.toIntOrNull() != null) to runBlocking { getString(Res.string.invalid_port) }
                                                                },
                                                            ),
                                                        confirm =
                                                            runBlocking { getString(Res.string.change) } to { state ->
                                                                viewModel.setProxy(
                                                                    proxyType,
                                                                    proxyHost,
                                                                    state.textField?.value?.toIntOrNull() ?: 0,
                                                                )
                                                            },
                                                        dismiss = runBlocking { getString(Res.string.cancel) },
                                                    ),
                                                )
                                            },
                                        )
                                        SettingItem(
                                            title = stringResource(Res.string.proxy_username),
                                            navigates = true,
                                            value = proxyUsername,
                                            onClick = {
                                                viewModel.setAlertData(
                                                    SettingAlertState(
                                                        title = runBlocking { getString(Res.string.proxy_username) },
                                                        message = runBlocking { getString(Res.string.proxy_username_message) },
                                                        textField =
                                                            SettingAlertState.TextFieldData(
                                                                label = runBlocking { getString(Res.string.proxy_username) },
                                                                value = proxyUsername,
                                                            ),
                                                        confirm =
                                                            runBlocking { getString(Res.string.change) } to { state ->
                                                                viewModel.setProxyCredentials(
                                                                    state.textField?.value ?: "",
                                                                    proxyPassword,
                                                                )
                                                            },
                                                        dismiss = runBlocking { getString(Res.string.cancel) },
                                                    ),
                                                )
                                            },
                                        )
                                        SettingItem(
                                            title = stringResource(Res.string.proxy_password),
                                            navigates = true,
                                            value =
                                                if (proxyPassword.isEmpty()) {
                                                    ""
                                                } else {
                                                    "\u2022".repeat(proxyPassword.length)
                                                },
                                            onClick = {
                                                viewModel.setAlertData(
                                                    SettingAlertState(
                                                        title = runBlocking { getString(Res.string.proxy_password) },
                                                        message = runBlocking { getString(Res.string.proxy_password_message) },
                                                        textField =
                                                            SettingAlertState.TextFieldData(
                                                                label = runBlocking { getString(Res.string.proxy_password) },
                                                                value = proxyPassword,
                                                            ),
                                                        confirm =
                                                            runBlocking { getString(Res.string.change) } to { state ->
                                                                viewModel.setProxyCredentials(
                                                                    proxyUsername,
                                                                    state.textField?.value ?: "",
                                                                )
                                                            },
                                                        dismiss = runBlocking { getString(Res.string.cancel) },
                                                    ),
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    SettingsSection.APPEARANCE -> {
                        AppearanceSettings(sharedViewModel, navController)
                        SettingGroup(title = stringResource(Res.string.appearance_player)) {
                            PlayerStylePicker(nowPlayingStyle, onStyle = sharedViewModel::setNowPlayingStyle)
                            SettingItem(
                                title = stringResource(Res.string.flat_progress_bar),
                                subtitle = stringResource(Res.string.flat_progress_bar_info),
                                switch = (flatProgressBar to { sharedViewModel.setFlatProgressBar(it) }),
                            )
                            SettingItem(
                                title = stringResource(Res.string.cover_lyric_romanized),
                                subtitle = stringResource(Res.string.cover_lyric_romanized_info),
                                switch = (coverLyricRomanized to { sharedViewModel.setCoverLyricRomanized(it) }),
                            )
                            SettingItem(
                                title = stringResource(Res.string.open_player_on_play),
                                subtitle = stringResource(Res.string.open_player_on_play_info),
                                switch = (openPlayerOnPlay to { sharedViewModel.setOpenPlayerOnPlay(it) }),
                            )
                            // Shown in the Immersive and Material 3 Expressive styles, and on artist pages.
                            SettingItem(
                                title = stringResource(Res.string.enable_animated_artwork),
                                subtitle = stringResource(Res.string.animated_artwork_info),
                                switch = (amAnimatedArtwork to { viewModel.setAMAnimatedArtwork(it) }),
                            )
                        }
                    }
                    SettingsSection.PLAYBACK -> {
                        SettingGroup(title = stringResource(Res.string.quality)) {
                            SettingItem(
                                title = stringResource(Res.string.quality),
                                navigates = true,
                                value = (quality ?: "").substringBefore(" - "),
                                smallSubtitle = true,
                                onClick = {
                                    viewModel.setAlertData(
                                        SettingAlertState(
                                            title = runBlocking { getString(Res.string.quality) },
                                            selectOne =
                                                SettingAlertState.SelectData(
                                                    listSelect =
                                                        STREAM_QUALITY.items.map { item ->
                                                            (item.toString() == quality) to item.toString()
                                                        },
                                                ),
                                            confirm =
                                                runBlocking { getString(Res.string.change) } to { state ->
                                                    viewModel.changeQuality(state.selectOne?.getSelected())
                                                },
                                            dismiss = runBlocking { getString(Res.string.cancel) },
                                        ),
                                    )
                                },
                            )
                            SettingItem(
                                title = stringResource(Res.string.download_quality),
                                navigates = true,
                                value = (downloadQuality ?: "").substringBefore(" - "),
                                smallSubtitle = true,
                                onClick = {
                                    viewModel.setAlertData(
                                        SettingAlertState(
                                            title = runBlocking { getString(Res.string.download_quality) },
                                            selectOne =
                                                SettingAlertState.SelectData(
                                                    listSelect =
                                                        QUALITY.items.map { item ->
                                                            (item.toString() == downloadQuality) to item.toString()
                                                        },
                                                ),
                                            confirm =
                                                runBlocking { getString(Res.string.change) } to { state ->
                                                    state.selectOne?.getSelected()?.let { viewModel.setDownloadQuality(it) }
                                                },
                                            dismiss = runBlocking { getString(Res.string.cancel) },
                                        ),
                                    )
                                },
                            )
                            SettingItem(
                                title = stringResource(Res.string.video_quality),
                                navigates = true,
                                value = videoQuality ?: "",
                                onClick = {
                                    viewModel.setAlertData(
                                        SettingAlertState(
                                            title = runBlocking { getString(Res.string.video_quality) },
                                            selectOne =
                                                SettingAlertState.SelectData(
                                                    listSelect =
                                                        VIDEO_QUALITY.items.map { item ->
                                                            (item.toString() == videoQuality) to item.toString()
                                                        },
                                                ),
                                            confirm =
                                                runBlocking { getString(Res.string.change) } to { state ->
                                                    viewModel.changeVideoQuality(state.selectOne?.getSelected() ?: "")
                                                },
                                            dismiss = runBlocking { getString(Res.string.cancel) },
                                        ),
                                    )
                                },
                            )
                            SettingItem(
                                title = stringResource(Res.string.video_download_quality),
                                navigates = true,
                                value = videoDownloadQuality ?: "",
                                onClick = {
                                    viewModel.setAlertData(
                                        SettingAlertState(
                                            title = runBlocking { getString(Res.string.video_download_quality) },
                                            selectOne =
                                                SettingAlertState.SelectData(
                                                    listSelect =
                                                        VIDEO_QUALITY.items.map { item ->
                                                            (item.toString() == videoDownloadQuality) to item.toString()
                                                        },
                                                ),
                                            confirm =
                                                runBlocking { getString(Res.string.change) } to { state ->
                                                    viewModel.setVideoDownloadQuality(state.selectOne?.getSelected() ?: "")
                                                },
                                            dismiss = runBlocking { getString(Res.string.cancel) },
                                        ),
                                    )
                                },
                            )
                        }
                        // Desktop's queue settings, worded as desktop words them.
                        SettingGroup(title = stringResource(Res.string.queue)) {
                            SettingItem(
                                title = stringResource(Res.string.autoplay_similar_songs),
                                subtitle = stringResource(Res.string.autoplay_similar_songs_hint),
                                smallSubtitle = true,
                                switch = (autoplay to { viewModel.setAutoplay(it) }),
                            )
                            SettingItem(
                                title = stringResource(Res.string.prevent_duplicates),
                                subtitle = stringResource(Res.string.prevent_duplicates_hint),
                                smallSubtitle = true,
                                switch = (preventDuplicates to { viewModel.setQueueSetting(PREVENT_DUPLICATES_KEY, it) }),
                            )
                            SettingItem(
                                title = stringResource(Res.string.sticky_shuffle),
                                subtitle = stringResource(Res.string.sticky_shuffle_hint),
                                smallSubtitle = true,
                                switch = (stickyShuffle to { viewModel.setQueueSetting(STICKY_SHUFFLE_KEY, it) }),
                            )
                            SettingItem(
                                title = stringResource(Res.string.shuffle_whole_queue),
                                subtitle = stringResource(Res.string.shuffle_whole_queue_hint),
                                smallSubtitle = true,
                                switch = (shuffleWholeQueue to { viewModel.setQueueSetting(SHUFFLE_WHOLE_QUEUE_KEY, it) }),
                            )
                        }
                        SettingGroup(title = stringResource(Res.string.videos)) {
                            SettingItem(
                                title = stringResource(Res.string.play_video_for_video_track_instead_of_audio_only),
                                subtitle = stringResource(Res.string.such_as_music_video_lyrics_video_podcasts_and_more),
                                smallSubtitle = true,
                                switch = (playVideo to { viewModel.setPlayVideoInsteadOfAudio(it) }),
                            )
                            SettingItem(
                                title = stringResource(Res.string.radio_audio_only),
                                subtitle = stringResource(Res.string.radio_audio_only_description),
                                smallSubtitle = true,
                                switch = (radioAudioOnly to { viewModel.setRadioAudioOnly(it) }),
                            )
                        }
                        if (getPlatform() == Platform.Android) {
                            SettingGroup(title = stringResource(Res.string.audio)) {
                                SettingItem(
                                    title = stringResource(Res.string.normalize_volume),
                                    subtitle = stringResource(Res.string.balance_media_loudness),
                                    switch = (normalizeVolume to { viewModel.setNormalizeVolume(it) }),
                                )
                                SettingItem(
                                    title = stringResource(Res.string.skip_silent),
                                    subtitle = stringResource(Res.string.skip_no_music_part),
                                    switch = (skipSilent to { viewModel.setSkipSilent(it) }),
                                )
                                SettingItem(
                                    title = stringResource(Res.string.pause_at_zero_volume),
                                    subtitle = stringResource(Res.string.pause_at_zero_volume_hint),
                                    smallSubtitle = true,
                                    switch = (pauseAtZeroVolume to { sharedViewModel.setPauseAtZeroVolume(it) }),
                                )
                                val equalizerTypeLabels =
                                    listOf(
                                        DataStoreManager.EQUALIZER_TYPE_BUILT_IN to stringResource(Res.string.equalizer_type_built_in),
                                        DataStoreManager.EQUALIZER_TYPE_SYSTEM to stringResource(Res.string.equalizer_type_system),
                                    )
                                SettingItem(
                                    title = stringResource(Res.string.equalizer_type),
                                    navigates = true,
                                    value = equalizerTypeLabels.firstOrNull { it.first == equalizerType }?.second ?: "",
                                    onClick = {
                                        viewModel.setAlertData(
                                            SettingAlertState(
                                                title = runBlocking { getString(Res.string.equalizer_type) },
                                                selectOne =
                                                    SettingAlertState.SelectData(
                                                        listSelect = equalizerTypeLabels.map { (it.first == equalizerType) to it.second },
                                                    ),
                                                confirm =
                                                    runBlocking { getString(Res.string.change) } to { state ->
                                                        val selected = state.selectOne?.getSelected()
                                                        equalizerTypeLabels.firstOrNull { it.second == selected }?.first?.let {
                                                            viewModel.setEqualizerType(it)
                                                        }
                                                    },
                                                dismiss = runBlocking { getString(Res.string.cancel) },
                                            ),
                                        )
                                    },
                                )
                                AnimatedVisibility(visible = equalizerType == DataStoreManager.EQUALIZER_TYPE_SYSTEM) {
                                    SettingItem(
                                        title = stringResource(Res.string.open_system_equalizer),
                                        subtitle =
                                            if (castState.isRemote) {
                                                stringResource(Res.string.not_available_while_casting)
                                            } else {
                                                stringResource(Res.string.use_your_system_equalizer)
                                            },
                                        isEnable = !castState.isRemote,
                                        onClick = {
                                            coroutineScope.launch {
                                                resultLauncher.launch()
                                            }
                                        },
                                    )
                                }
                            }
                        }
                        SettingGroup(title = null) {
                            // Under Playback rather than Audio because that whole group sits inside an
                            // Android-only branch — "Open system equalizer" is an Android feature — and this
                            // one is on the platforms whose player has an audio graph: mpv's `af` chain on
                            // Desktop, an AudioProcessor in the Media3 sink on Android, an
                            // MTAudioProcessingTap on each AVPlayer item on iOS, all driven from the same
                            // stored curve.
                            AnimatedVisibility(
                                visible =
                                    PlatformCapabilities.equalizer &&
                                        (getPlatform() != Platform.Android || equalizerType != DataStoreManager.EQUALIZER_TYPE_SYSTEM),
                            ) {
                                Column {
                                    SettingItem(
                                        title = stringResource(Res.string.equalizer),
                                        subtitle = stringResource(Res.string.equalizer_description),
                                        smallSubtitle = true,
                                        switch = (equalizerEnabled to { viewModel.setEqualizerEnabled(it) }),
                                    )
                                    // Only while on. A curve that visibly does nothing is worse than no curve —
                                    // and the stored bands survive the switch, so turning it back on returns to
                                    // the shape the user built rather than to flat.
                                    AnimatedVisibility(visible = equalizerEnabled) {
                                        EqualizerSection()
                                    }
                                }
                            }
                            SettingItem(
                                title = stringResource(Res.string.save_playback_state),
                                subtitle = stringResource(Res.string.save_shuffle_and_repeat_mode),
                                switch = (savePlaybackState to { viewModel.setSavedPlaybackState(it) }),
                            )
                            if (getPlatform() == Platform.Android) {
                                SettingItem(
                                    title = stringResource(Res.string.kill_service_on_exit),
                                    subtitle = stringResource(Res.string.kill_service_on_exit_description),
                                    switch = (killServiceOnExit to { viewModel.setKillServiceOnExit(it) }),
                                )
                            }
                            if (PlatformCapabilities.crossfade) {
                                // Crossfade (all platforms)
                                SettingItem(
                                    title = stringResource(Res.string.crossfade),
                                    subtitle =
                                        if (castState.isRemote) {
                                            stringResource(Res.string.not_available_while_casting)
                                        } else {
                                            stringResource(Res.string.crossfade_description)
                                        },
                                    smallSubtitle = true,
                                    switch = (crossfadeEnabled to { viewModel.setCrossfadeEnabled(it) }),
                                    isEnable = !castState.isRemote,
                                )
                                AnimatedVisibility(visible = crossfadeEnabled) {
                                    Column {
                                        SettingItem(
                                            title = stringResource(Res.string.crossfade_duration),
                                            subtitle = if (castState.isRemote) stringResource(Res.string.not_available_while_casting) else "",
                                            navigates = true,
                                            value = "${crossfadeDuration / 1000}s",
                                            isEnable = !castState.isRemote,
                                            onClick = {
                                                viewModel.setAlertData(
                                                    SettingAlertState(
                                                        title = runBlocking { getString(Res.string.crossfade_duration) },
                                                        selectOne =
                                                            SettingAlertState.SelectData(
                                                                // 1-10 s, as on desktop.
                                                                listSelect = (1..10).map { (crossfadeDuration == it * 1000) to "${it}s" },
                                                            ),
                                                        confirm =
                                                            runBlocking { getString(Res.string.change) } to { state ->
                                                                val seconds = state.selectOne?.getSelected()?.removeSuffix("s")?.toIntOrNull() ?: 5
                                                                viewModel.setCrossfadeDuration(seconds * 1000)
                                                            },
                                                        dismiss = runBlocking { getString(Res.string.cancel) },
                                                    ),
                                                )
                                            },
                                        )
                                        SettingItem(
                                            title = stringResource(Res.string.crossfade_skip_album),
                                            subtitle =
                                                if (castState.isRemote) {
                                                    stringResource(Res.string.not_available_while_casting)
                                                } else {
                                                    stringResource(Res.string.crossfade_skip_album_description)
                                                },
                                            smallSubtitle = true,
                                            switch = ((crossfadeSkipAlbum) to { viewModel.setCrossfadeSkipAlbum(it) }),
                                            isEnable = !castState.isRemote,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    SettingsSection.LYRICS -> {
                        val lyricsProviders by viewModel.lyricsProviders.collectAsStateWithLifecycle()
                        SettingGroup(title = null) {
                            val onSources = lyricsProviders.filter { it.second }.map { it.first.displayName }
                            SettingItem(
                                title = stringResource(Res.string.lyrics_sources),
                                subtitle =
                                    if (onSources.isEmpty()) {
                                        stringResource(Res.string.lyrics_sources_none)
                                    } else {
                                        onSources.take(3).joinToString(", ") + if (onSources.size > 3) " +${onSources.size - 3}" else ""
                                    },
                                smallSubtitle = true,
                                navigates = true,
                                onClick = { navController.navigate(LyricsSourcesDestination) },
                            )
                            val romanizationLabels =
                                listOf(
                                    RomanizationLanguage.JAPANESE to stringResource(Res.string.romanization_japanese),
                                    RomanizationLanguage.KOREAN to stringResource(Res.string.romanization_korean),
                                    RomanizationLanguage.CHINESE to stringResource(Res.string.romanization_chinese),
                                    RomanizationLanguage.HINDI to stringResource(Res.string.romanization_hindi),
                                    RomanizationLanguage.PUNJABI to stringResource(Res.string.romanization_punjabi),
                                    RomanizationLanguage.RUSSIAN to stringResource(Res.string.romanization_russian),
                                    RomanizationLanguage.UKRAINIAN to stringResource(Res.string.romanization_ukrainian),
                                    RomanizationLanguage.SERBIAN to stringResource(Res.string.romanization_serbian),
                                    RomanizationLanguage.BULGARIAN to stringResource(Res.string.romanization_bulgarian),
                                    RomanizationLanguage.BELARUSIAN to stringResource(Res.string.romanization_belarusian),
                                    RomanizationLanguage.KYRGYZ to stringResource(Res.string.romanization_kyrgyz),
                                    RomanizationLanguage.MACEDONIAN to stringResource(Res.string.romanization_macedonian),
                                )
                            val romanizationSelected = RomanizationLanguage.parse(romanizationStored)
                            SettingItem(
                                title = stringResource(Res.string.lyrics_romanization),
                                // Two different jobs for one line. Off, the row has to explain what the
                                // feature IS — nobody guesses "romanization" from the title alone. On, the only
                                // question worth answering at a glance is which of the twelve are picked, and
                                // the explanation has served its purpose.
                                subtitle =
                                    if (romanizationSelected.isEmpty()) {
                                        stringResource(Res.string.lyrics_romanization_description)
                                    } else {
                                        val selectedNames =
                                            romanizationLabels.filter { it.first in romanizationSelected }.joinToString(", ") { it.second }
                                        // Japanese is the one language with a dictionary pack to fetch; while
                                        // that is in flight — or has failed — the row says so, instead of
                                        // listing Japanese as if it were already live.
                                        when {
                                            RomanizationLanguage.JAPANESE !in romanizationSelected -> selectedNames
                                            japaneseDictionaryState == RomanizationDictionaryState.DOWNLOADING ->
                                                "$selectedNames — ${stringResource(Res.string.romanization_japanese_dict_downloading)}"
                                            japaneseDictionaryState == RomanizationDictionaryState.FAILED ->
                                                "$selectedNames — ${stringResource(Res.string.romanization_japanese_dict_failed)}"
                                            else -> selectedNames
                                        }
                                    },
                                onClick = {
                                    viewModel.setAlertData(
                                        SettingAlertState(
                                            title = runBlocking { getString(Res.string.lyrics_romanization) },
                                            // NO `message` here, deliberately. The dialog picks its body with
                                            // an if/else-if chain that tests `message` FIRST, and that branch
                                            // renders only the text and an optional textField — a multipleSelect
                                            // passed alongside it is never reached, so the dialog came up with
                                            // the description and no languages at all.
                                            multipleSelect =
                                                SettingAlertState.SelectData(
                                                    listSelect =
                                                        romanizationLabels.map { (language, label) ->
                                                            (language in romanizationSelected) to label
                                                        },
                                                ),
                                            confirm =
                                                runBlocking { getString(Res.string.save) } to { state ->
                                                    val chosen = state.multipleSelect?.getListSelected().orEmpty()
                                                    val languages =
                                                        romanizationLabels.filter { it.second in chosen }.map { it.first }.toSet()
                                                    sharedViewModel.setRomanizationLanguages(languages)
                                                    // Japanese needs its dictionary pack on disk. A no-op when
                                                    // it is already there (or bundled, as on Desktop) — and the
                                                    // retry after a FAILED attempt is simply confirming again.
                                                    if (RomanizationLanguage.JAPANESE in languages) {
                                                        viewModel.downloadJapaneseDictionaryIfNeeded()
                                                    }
                                                },
                                            dismiss = runBlocking { getString(Res.string.cancel) },
                                        ),
                                    )
                                },
                            )
                            SettingItem(
                                title = stringResource(Res.string.lyrics_offset),
                                navigates = true,
                                value =
                                    stringResource(
                                        Res.string.lyrics_offset_value,
                                        if (lyricsOffsetMs > 0) "+$lyricsOffsetMs" else lyricsOffsetMs.toString(),
                                    ),
                                onClick = {
                                    viewModel.setAlertData(
                                        SettingAlertState(
                                            title = runBlocking { getString(Res.string.lyrics_offset) },
                                            message = runBlocking { getString(Res.string.lyrics_offset_message) },
                                            textField =
                                                SettingAlertState.TextFieldData(
                                                    label = runBlocking { getString(Res.string.lyrics_offset) },
                                                    value = lyricsOffsetMs.toString(),
                                                    // Only that it is a whole number — no range. How far a
                                                    // listener's own audio path lags is theirs to say.
                                                    verifyCodeBlock = {
                                                        (it.trim().toIntOrNull() != null) to
                                                            runBlocking { getString(Res.string.lyrics_offset_invalid) }
                                                    },
                                                ),
                                            confirm =
                                                runBlocking { getString(Res.string.change) } to { state ->
                                                    state.textField
                                                        ?.value
                                                        ?.trim()
                                                        ?.toIntOrNull()
                                                        ?.let { viewModel.setLyricsOffsetMs(it) }
                                                },
                                            dismiss = runBlocking { getString(Res.string.cancel) },
                                        ),
                                    )
                                },
                            )
                        }
                    }
                    SettingsSection.INTEGRATIONS -> {
                        val discordPage by viewModel.discordPage.collectAsStateWithLifecycle()
                        val discordUser by viewModel.discordUser.collectAsStateWithLifecycle()
                        SettingGroup(title = null) {
                            SettingItem(
                                title = "Discord",
                                subtitle =
                                    when {
                                        !discordPage.signedIn -> stringResource(Res.string.discord_not_signed_in)
                                        !discordPage.enabled -> stringResource(Res.string.discord_off)
                                        discordUser != null -> stringResource(Res.string.discord_showing_as, discordUser!!.name)
                                        else -> stringResource(Res.string.discord_showing)
                                    },
                                smallSubtitle = true,
                                leading = {
                                    Box(
                                        Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF5865F2)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(LimusicIcons.Discord, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                                    }
                                },
                                navigates = true,
                                onClick = { navController.navigate(DiscordSettingsDestination) },
                            )
                        }
                        // Hidden when the build has no Last.fm key in local.properties.
                        if (viewModel.lastfmAvailable) {
                            val lastfmConnecting by sharedViewModel.lastfmConnecting.collectAsStateWithLifecycle()
                            val lastfmConfig by viewModel.lastfmConfig.collectAsStateWithLifecycle()
                            val lastfmProfile by viewModel.lastfmProfile.collectAsStateWithLifecycle()
                            SettingGroup(title = null) {
                                SettingItem(
                                    title = "Last.fm",
                                    subtitle =
                                        when {
                                            lastfmLoggedIn && !lastfmConfig.enabled -> stringResource(Res.string.lastfm_paused)
                                            lastfmLoggedIn -> stringResource(Res.string.lastfm_scrobbling_as, lastfmUsername)
                                            lastfmConnecting -> stringResource(Res.string.lastfm_approve_in_browser)
                                            else -> stringResource(Res.string.lastfm_not_connected)
                                        },
                                    smallSubtitle = true,
                                    leading = {
                                        if (lastfmLoggedIn && lastfmProfile?.image != null) {
                                            AsyncImage(
                                                model = lastfmProfile?.image,
                                                contentDescription = null,
                                                modifier = Modifier.size(40.dp).clip(CircleShape),
                                            )
                                        } else {
                                            Box(
                                                Modifier.size(40.dp).clip(CircleShape).background(LastfmRed),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(LimusicIcons.Lastfm, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                                            }
                                        }
                                    },
                                    navigates = true,
                                    onClick = { navController.navigate(LastfmSettingsDestination) },
                                )
                            }
                        }
                    }
                    SettingsSection.DEVICES -> Unit
                    SettingsSection.DATA -> {
                        if (PlatformCapabilities.downloads) {

                            SettingGroup(title = stringResource(Res.string.settings_downloads)) {
                                // iOS keeps downloads in the app's Documents folder: there is no
                                // folder to pick, and no Wi-Fi-only gate in the download engine yet.
                                if (getPlatform() == Platform.Android) {
                                    val appStorage = stringResource(Res.string.download_location_app)
                                    SettingItem(
                                        title = stringResource(Res.string.download_location),
                                        navigates = true,
                                        value =
                                            if (audioFilesRemaining > 0) {
                                                stringResource(Res.string.download_location_moving, audioFilesRemaining)
                                            } else {
                                                audioFilesFolder?.let { audioFilesFolderName(it) } ?: appStorage
                                            },
                                        onClick = {
                                            viewModel.setAlertData(
                                                SettingAlertState(
                                                    title = runBlocking { getString(Res.string.download_location) },
                                                    message = runBlocking { getString(Res.string.download_location_message) },
                                                    selectOne =
                                                        SettingAlertState.SelectData(
                                                            listSelect =
                                                                listOf(
                                                                    (audioFilesFolder == null) to appStorage,
                                                                    (audioFilesFolder != null) to runBlocking { getString(Res.string.download_location_folder) },
                                                                ),
                                                        ),
                                                    // The folder choice always opens the picker, so it also changes the folder.
                                                    confirm =
                                                        runBlocking { getString(Res.string.change) } to { state ->
                                                            if (state.selectOne?.getSelected() != appStorage) {
                                                                audioFilesPicker.launch()
                                                            } else if (audioFilesFolder != null) {
                                                                viewModel.setAudioFilesFolder(null)
                                                            }
                                                        },
                                                    dismiss = runBlocking { getString(Res.string.cancel) },
                                                ),
                                            )
                                        },
                                    )
                                    SettingItem(
                                        title = stringResource(Res.string.download_wifi_only),
                                        subtitle = stringResource(Res.string.download_wifi_only_description),
                                        smallSubtitle = true,
                                        switch = (downloadWifiOnly to { viewModel.setDownloadWifiOnly(it) }),
                                    )
                                }
                                SettingItem(
                                    title = stringResource(Res.string.download_liked),
                                    subtitle = stringResource(Res.string.download_liked_description),
                                    smallSubtitle = true,
                                    switch = (downloadLiked to { viewModel.setDownloadLiked(it) }),
                                )
                            }
                        }

                        if (PlatformCapabilities.storageStats) {
                            SettingGroup(title = stringResource(Res.string.storage)) {
                                SettingItem(
                                    title = stringResource(Res.string.player_cache),
                                    value = "${playerCache.bytesToMB()} MB",
                                    onClick = {
                                        viewModel.setBasicAlertData(
                                            SettingBasicAlertState(
                                                title = runBlocking { getString(Res.string.clear_player_cache) },
                                                message = null,
                                                confirm =
                                                    runBlocking { getString(Res.string.clear) } to {
                                                        viewModel.clearPlayerCache()
                                                    },
                                                dismiss = runBlocking { getString(Res.string.cancel) },
                                            ),
                                        )
                                    },
                                )
                                SettingItem(
                                    title = stringResource(Res.string.downloaded_cache),
                                    value = "${downloadedCache.bytesToMB()} MB",
                                    onClick = {
                                        viewModel.setBasicAlertData(
                                            SettingBasicAlertState(
                                                title = runBlocking { getString(Res.string.clear_downloaded_cache) },
                                                message = null,
                                                confirm =
                                                    runBlocking { getString(Res.string.clear) } to {
                                                        viewModel.clearDownloadedCache()
                                                    },
                                                dismiss = runBlocking { getString(Res.string.cancel) },
                                            ),
                                        )
                                    },
                                )
                                SettingItem(
                                    title = stringResource(Res.string.thumbnail_cache),
                                    value = "${thumbnailCache.bytesToMB()} MB",
                                    onClick = {
                                        viewModel.setBasicAlertData(
                                            SettingBasicAlertState(
                                                title = runBlocking { getString(Res.string.clear_thumbnail_cache) },
                                                message = null,
                                                confirm =
                                                    runBlocking { getString(Res.string.clear) } to {
                                                        viewModel.clearThumbnailCache(platformContext)
                                                    },
                                                dismiss = runBlocking { getString(Res.string.cancel) },
                                            ),
                                        )
                                    },
                                )
                                SettingItem(
                                    title = stringResource(Res.string.spotify_canvas_cache),
                                    value = "${canvasCache.bytesToMB()} MB",
                                    onClick = {
                                        viewModel.setBasicAlertData(
                                            SettingBasicAlertState(
                                                title = runBlocking { getString(Res.string.clear_canvas_cache) },
                                                message = null,
                                                confirm =
                                                    runBlocking { getString(Res.string.clear) } to {
                                                        viewModel.clearCanvasCache()
                                                    },
                                                dismiss = runBlocking { getString(Res.string.cancel) },
                                            ),
                                        )
                                    },
                                )
                                SettingItem(
                                    title = stringResource(Res.string.limit_player_cache),
                                    navigates = true,
                                    value = LIMIT_CACHE_SIZE.getItemFromData(limitPlayerCache).toString(),
                                    onClick = {
                                        viewModel.setAlertData(
                                            SettingAlertState(
                                                title = runBlocking { getString(Res.string.limit_player_cache) },
                                                selectOne =
                                                    SettingAlertState.SelectData(
                                                        listSelect =
                                                            LIMIT_CACHE_SIZE.items.map { item ->
                                                                (item == LIMIT_CACHE_SIZE.getItemFromData(limitPlayerCache)) to item.toString()
                                                            },
                                                    ),
                                                confirm =
                                                    runBlocking { getString(Res.string.change) } to { state ->
                                                        viewModel.setPlayerCacheLimit(
                                                            LIMIT_CACHE_SIZE.getDataFromItem(state.selectOne?.getSelected()),
                                                        )
                                                    },
                                                dismiss = runBlocking { getString(Res.string.cancel) },
                                            ),
                                        )
                                    },
                                )
                                Box(
                                    Modifier.padding(
                                        horizontal = 16.dp,
                                        vertical = 16.dp,
                                    ),
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                                .clip(rounded(8.dp))
                                                .onGloballyPositioned { layoutCoordinates ->
                                                    with(localDensity) {
                                                        width =
                                                            layoutCoordinates.size.width
                                                                .toDp()
                                                                .value
                                                                .toInt()
                                                    }
                                                },
                                    ) {
                                        item {
                                            Box(
                                                modifier =
                                                    Modifier
                                                        .width(
                                                            (fraction.otherApp * width).dp,
                                                        ).background(
                                                            md_theme_dark_primary,
                                                        ).fillMaxHeight(),
                                            )
                                        }
                                        item {
                                            Box(
                                                modifier =
                                                    Modifier
                                                        .width(
                                                            (fraction.downloadCache * width).dp,
                                                        ).background(
                                                            Color(0xD540FF17),
                                                        ).fillMaxHeight(),
                                            )
                                        }
                                        item {
                                            Box(
                                                modifier =
                                                    Modifier
                                                        .width(
                                                            (fraction.playerCache * width).dp,
                                                        ).background(
                                                            Color(0xD5FFFF00),
                                                        ).fillMaxHeight(),
                                            )
                                        }
                                        item {
                                            Box(
                                                modifier =
                                                    Modifier
                                                        .width(
                                                            (fraction.canvasCache * width).dp,
                                                        ).background(
                                                            Color.Cyan,
                                                        ).fillMaxHeight(),
                                            )
                                        }
                                        item {
                                            Box(
                                                modifier =
                                                    Modifier
                                                        .width(
                                                            (fraction.thumbCache * width).dp,
                                                        ).background(
                                                            Color.Magenta,
                                                        ).fillMaxHeight(),
                                            )
                                        }
                                        item {
                                            Box(
                                                modifier =
                                                    Modifier
                                                        .width(
                                                            (fraction.appDatabase * width).dp,
                                                        ).background(
                                                            Color.White,
                                                        ),
                                            )
                                        }
                                        item {
                                            Box(
                                                modifier =
                                                    Modifier
                                                        .width(
                                                            (fraction.freeSpace * width).dp,
                                                        ).background(
                                                            Color.DarkGray,
                                                        ).fillMaxHeight(),
                                            )
                                        }
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(
                                                md_theme_dark_primary,
                                            ),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(text = stringResource(Res.string.other_app), style = typo().bodySmall)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Color.Green,
                                            ),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(text = stringResource(Res.string.downloaded_cache), style = typo().bodySmall)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Color.Yellow,
                                            ),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(text = stringResource(Res.string.player_cache), style = typo().bodySmall)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Color.Cyan,
                                            ),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(text = stringResource(Res.string.spotify_canvas_cache), style = typo().bodySmall)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Color.Magenta,
                                            ),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(text = stringResource(Res.string.thumbnail_cache), style = typo().bodySmall)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Color.White,
                                            ),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(text = stringResource(Res.string.database), style = typo().bodySmall)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Color.LightGray,
                                            ),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(text = stringResource(Res.string.free_space), style = typo().bodySmall)
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                        SettingGroup(title = stringResource(Res.string.listening_history)) {
                            SettingItem(
                                title = stringResource(Res.string.clear_listening_history),
                                subtitle = stringResource(Res.string.clear_listening_history_description),
                                onClick = {
                                    viewModel.setBasicAlertData(
                                        SettingBasicAlertState(
                                            title = runBlocking { getString(Res.string.clear_listening_history) },
                                            message = runBlocking { getString(Res.string.clear_listening_history_confirm) },
                                            confirm =
                                                runBlocking { getString(Res.string.clear) } to {
                                                    viewModel.clearListeningHistory()
                                                },
                                            dismiss = runBlocking { getString(Res.string.cancel) },
                                        ),
                                    )
                                },
                            )
                        }
                        SettingGroup(
                            // Only the import item is left on iOS: backup and restore are archives
                            // of Android's files and database, so they are hidden there.
                            title = stringResource(if (PlatformCapabilities.backupRestore) Res.string.backup else Res.string.import_data),
                            footer = {
                                Text(stringResource(Res.string.import_data_intro), style = typo().bodySmall)
                            },
                        ) {
                            if (PlatformCapabilities.downloads && PlatformCapabilities.backupRestore) {
                                SettingItem(
                                    title = stringResource(Res.string.backup_downloaded),
                                    subtitle = stringResource(Res.string.backup_downloaded_description),
                                    switch = (backupDownloaded to { viewModel.setBackupDownloaded(it) }),
                                )
                            }
                            // Auto Backup (Android only)
                            if (getPlatform() == Platform.Android) {
                                SettingItem(
                                    title = stringResource(Res.string.auto_backup),
                                    subtitle = stringResource(Res.string.auto_backup_description),
                                    switch = (autoBackupEnabled to { viewModel.setAutoBackupEnabled(it) }),
                                )
                                AnimatedVisibility(visible = autoBackupEnabled) {
                                    Column {
                                        SettingItem(
                                            title = stringResource(Res.string.backup_frequency),
                                            navigates = true,
                                            value =
                                                when (autoBackupFrequency) {
                                                    DataStoreManager.AUTO_BACKUP_FREQUENCY_DAILY -> stringResource(Res.string.daily)
                                                    DataStoreManager.AUTO_BACKUP_FREQUENCY_WEEKLY -> stringResource(Res.string.weekly)
                                                    DataStoreManager.AUTO_BACKUP_FREQUENCY_MONTHLY -> stringResource(Res.string.monthly)
                                                    else -> stringResource(Res.string.daily)
                                                },
                                            onClick = {
                                                viewModel.setAlertData(
                                                    SettingAlertState(
                                                        title = runBlocking { getString(Res.string.backup_frequency) },
                                                        selectOne =
                                                            SettingAlertState.SelectData(
                                                                listSelect =
                                                                    listOf(
                                                                        (autoBackupFrequency == DataStoreManager.AUTO_BACKUP_FREQUENCY_DAILY) to
                                                                            runBlocking { getString(Res.string.daily) },
                                                                        (autoBackupFrequency == DataStoreManager.AUTO_BACKUP_FREQUENCY_WEEKLY) to
                                                                            runBlocking { getString(Res.string.weekly) },
                                                                        (autoBackupFrequency == DataStoreManager.AUTO_BACKUP_FREQUENCY_MONTHLY) to
                                                                            runBlocking { getString(Res.string.monthly) },
                                                                    ),
                                                            ),
                                                        confirm =
                                                            runBlocking { getString(Res.string.change) } to { state ->
                                                                val frequency =
                                                                    when (state.selectOne?.getSelected()) {
                                                                        runBlocking {
                                                                            getString(
                                                                                Res.string.daily,
                                                                            )
                                                                        },
                                                                        -> DataStoreManager.AUTO_BACKUP_FREQUENCY_DAILY
                                                                        runBlocking {
                                                                            getString(
                                                                                Res.string.weekly,
                                                                            )
                                                                        },
                                                                        -> DataStoreManager.AUTO_BACKUP_FREQUENCY_WEEKLY
                                                                        runBlocking {
                                                                            getString(
                                                                                Res.string.monthly,
                                                                            )
                                                                        },
                                                                        -> DataStoreManager.AUTO_BACKUP_FREQUENCY_MONTHLY
                                                                        else -> DataStoreManager.AUTO_BACKUP_FREQUENCY_DAILY
                                                                    }
                                                                viewModel.setAutoBackupFrequency(frequency)
                                                            },
                                                        dismiss = runBlocking { getString(Res.string.cancel) },
                                                    ),
                                                )
                                            },
                                        )
                                        SettingItem(
                                            title = stringResource(Res.string.keep_backups),
                                            navigates = true,
                                            value = "$autoBackupMaxFiles",
                                            onClick = {
                                                viewModel.setAlertData(
                                                    SettingAlertState(
                                                        title = runBlocking { getString(Res.string.keep_backups) },
                                                        selectOne =
                                                            SettingAlertState.SelectData(
                                                                listSelect =
                                                                    listOf(
                                                                        (autoBackupMaxFiles == 1) to "1",
                                                                        (autoBackupMaxFiles == 3) to "3",
                                                                        (autoBackupMaxFiles == 5) to "5",
                                                                        (autoBackupMaxFiles == 10) to "10",
                                                                        (autoBackupMaxFiles == 15) to "15",
                                                                    ),
                                                            ),
                                                        confirm =
                                                            runBlocking { getString(Res.string.change) } to { state ->
                                                                val maxFiles = state.selectOne?.getSelected()?.toIntOrNull() ?: 1
                                                                viewModel.setAutoBackupMaxFiles(maxFiles)
                                                            },
                                                        dismiss = runBlocking { getString(Res.string.cancel) },
                                                    ),
                                                )
                                            },
                                        )
                                        SettingItem(
                                            title = stringResource(Res.string.last_backup),
                                            value =
                                                if (autoBackupLastTime == 0L) {
                                                    stringResource(Res.string.never)
                                                } else {
                                                    timestampWithSeconds(autoBackupLastTime)
                                                },
                                        )
                                    }
                                }
                            }
                            if (PlatformCapabilities.backupRestore) {
                                SettingItem(
                                    title = stringResource(Res.string.backup),
                                    subtitle = stringResource(Res.string.save_all_your_playlist_data),
                                    onClick = {
                                        coroutineScope.launch {
                                            backupLauncher.launch()
                                        }
                                    },
                                )
                                SettingItem(
                                    title = stringResource(Res.string.restore_your_data),
                                    subtitle = stringResource(Res.string.restore_your_saved_data),
                                    onClick = {
                                        coroutineScope.launch {
                                            restoreLauncher.launch()
                                        }
                                    },
                                )
                            }
                            SettingItem(
                                title = stringResource(Res.string.import_data),
                                subtitle = stringResource(Res.string.import_playlists_from_other_apps),
                                onClick = {
                                    coroutineScope.launch {
                                        importLauncher.launch()
                                    }
                                },
                            )
                        }
                    }
                    SettingsSection.ABOUT -> {
                        SettingGroup(title = null) {
                            SettingItem(
                                title = stringResource(Res.string.version),
                                navigates = true,
                                value = stringResource(Res.string.version_format, VersionManager.getVersionName()),
                                onClick = {
                                    navController.navigate(CreditDestination)
                                },
                            )
                            SettingItem(
                                title = stringResource(Res.string.author),
                                value = stringResource(Res.string.developer_name),
                                onClick = {
                                    uriHandler.openUri("https://github.com/SimoHypers")
                                },
                            )
                        }
                        SettingGroup(title = stringResource(Res.string.updates)) {
                            // iOS cannot install a download, but it can still notice a new release
                            // and open its page; only the background notification stays Android-only.
                            SettingItem(
                                title = stringResource(Res.string.check_for_updates),
                                subtitle = updateCheck,
                                smallSubtitle = true,
                                onClick = {
                                    if (checkingUpdates) return@SettingItem
                                    checkingUpdates = true
                                    coroutineScope.launch {
                                        updateCheck = getString(Res.string.checking_for_updates)
                                        updateCheck =
                                            runCatching { Updater.checkNow() }.fold(
                                                onSuccess = { found ->
                                                    if (found == null) {
                                                        getString(Res.string.up_to_date)
                                                    } else {
                                                        getString(Res.string.update_available, found.version)
                                                    }
                                                },
                                                onFailure = { getString(Res.string.update_check_failed, it.message ?: it.toString()) },
                                            )
                                        checkingUpdates = false
                                    }
                                },
                            )
                            SettingItem(
                                title = stringResource(Res.string.update_banner),
                                subtitle = stringResource(Res.string.update_banner_description),
                                smallSubtitle = true,
                                switch = (updateBanner to { viewModel.setUpdateBanner(it) }),
                            )
                            if (selfUpdatesSupported()) {
                                SettingItem(
                                    title = stringResource(Res.string.update_notification),
                                    subtitle = stringResource(Res.string.update_notification_description),
                                    smallSubtitle = true,
                                    switch = (
                                        (updateNotification && notificationPermission.granted) to { on ->
                                            if (on && !notificationPermission.granted) {
                                                notificationPermission.request()
                                            } else {
                                                viewModel.setUpdateNotification(on)
                                            }
                                        }
                                    ),
                                )
                            }
                            SettingItem(
                                title = stringResource(Res.string.beta_versions),
                                subtitle = stringResource(Res.string.beta_versions_description),
                                smallSubtitle = true,
                                switch = (betaUpdates to { viewModel.setBetaUpdates(it) }),
                            )
                            SettingItem(
                                title = stringResource(Res.string.whats_new),
                                navigates = true,
                                onClick = { navController.navigate(WhatsNewDestination) },
                            )
                        }
                        SettingGroup(title = stringResource(Res.string.report_problem)) {
                            SettingItem(
                                title = stringResource(Res.string.report_bug),
                                subtitle = stringResource(Res.string.report_bug_description),
                                smallSubtitle = true,
                                onClick = {
                                    coroutineScope.launch {
                                        // The log can't ride in the URL (GitHub turns away one far
                                        // shorter than a useful log), so it goes by the clipboard.
                                        val report = bugReportText()
                                        report?.let { copyToClipboard("Limusic bug report", it) }
                                        showToast(
                                            getString(if (report != null) Res.string.report_bug_copied else Res.string.log_export_failed),
                                            ToastGravity.Bottom,
                                        )
                                        uriHandler.openUri(bugFormUrl())
                                    }
                                },
                            )
                            SettingItem(
                                title = stringResource(Res.string.request_feature),
                                subtitle = stringResource(Res.string.request_feature_description),
                                smallSubtitle = true,
                                onClick = { uriHandler.openUri(FEATURE_FORM_URL) },
                            )
                            SettingItem(
                                title = stringResource(Res.string.app_log),
                                subtitle = stringResource(Res.string.app_log_description),
                                onClick = {
                                    navController.navigate(AppLogDestination)
                                },
                            )
                        }
                    }
                }
            }
        }
        if (section == null) {
            item(key = "end") {
                EndOfPage()
            }
        }
    }
    importState?.let { progress ->
        ImportProgressDialog(
            progress = progress,
            onDismiss = importViewModel::dismiss,
        )
    }
    val showLoadingDialog by viewModel.showLoadingDialog.collectAsStateWithLifecycle()
    if (showLoadingDialog.first) {
        LoadingDialog(
            true,
            showLoadingDialog.second,
        )
    }
    SettingAlertDialog(viewModel)
    if (showYouTubeAccountDialog) {
        YouTubeAccountSheet(
            onSignIn = { add -> navController.navigate(LoginDestination(addAccount = add)) },
            onDismiss = { showYouTubeAccountDialog = false },
        )
    }
    val alertData by viewModel.alertData.collectAsStateWithLifecycle()
    alertData?.let { SettingAlertSheet(it, viewModel) }

    // The pinned copy of the toolbar, frosted: the frost waits for the Devices group to go under it,
    // because an always-on frost dimmed the glow behind the bar into a black band, which is exactly
    // where the glow carries its colour.
    // Captured outside the haze scope — HazeEffectScope is not composable (same move as
    // AlbumScreen's mutedPaletteBg capture).
    val settingBarTint = MaterialTheme.colorScheme.background
    AnimatedVisibility(
        visible = showPinnedBar,
        enter = fadeIn() + slideInVertically(),
        exit = fadeOut() + slideOutVertically(),
    ) {
        SettingTopBar(
            title = pageTitle,
            onBack = { navController.navigateUp() },
            // The house recipe from AlbumScreen's bars, thinned: ultraThin's built-in tint stacked
            // on this page's dark ground read as a solid lid. 0.3 keeps the blur doing the work and
            // the tint only settling legibility.
            modifier = Modifier.hazeBlur(HazeInput.Sources(hazeState), barBlurStyle(settingBarTint, 0.3f)),
        )
    }
}

/**
 * A setting's picker or input, as a sheet. A pick list ticks the current choice and applies on tap;
 * a text field or a multiple choice applies with Save. Yes/no confirmations stay [SettingAlertDialog]s.
 */
@Composable
private fun SettingAlertSheet(
    state: SettingAlertState,
    viewModel: SettingsViewModel,
) {
    val close = { viewModel.setAlertData(null) }
    // The confirm reads the answer off the state it is handed, as the dialog's did.
    val apply = { answered: SettingAlertState ->
        state.confirm.second(answered)
        close()
    }
    SettingSheet(title = state.title, onDismiss = close) { colors ->
        state.message?.let { Text(it, style = typo().bodySmall, color = colors.subtitle) }
        val select = state.selectOne
        val multi = state.multipleSelect
        val field = state.textField
        when {
            select != null -> {
                val list = select.listSelect
                // Opens on the current choice, which matters on Content country's long list.
                val listState = rememberLazyListState(list.indexOfFirst { it.first }.coerceAtLeast(0))
                LazyColumn(Modifier.heightIn(max = 460.dp), state = listState) {
                    items(list) { item ->
                        SettingChoiceRow(item.second, item.first, colors) {
                            apply(state.copy(selectOne = select.copy(listSelect = list.map { (it == item) to it.second })))
                        }
                    }
                }
            }

            multi != null -> {
                var picks by remember { mutableStateOf(multi.listSelect) }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(picks) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(rounded(12.dp))
                                .toggleable(value = item.first, role = Role.Checkbox) { on ->
                                    picks = picks.map { if (it == item) on to it.second else it }
                                }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = item.first, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                            Text(item.second, style = typo().bodyMedium, color = colors.content)
                        }
                    }
                }
                Button(onClick = { apply(state.copy(multipleSelect = multi.copy(listSelect = picks))) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.save))
                }
            }

            field != null -> {
                var text by remember { mutableStateOf(field.value) }
                val verify = field.verifyCodeBlock?.invoke(text) ?: (true to null)
                val focus = remember { FocusRequester() }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(field.label) },
                    singleLine = true,
                    isError = !verify.first,
                    supportingText = verify.second?.takeIf { !verify.first }?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                LaunchedEffect(Unit) { focus.requestFocus() }
                Button(
                    enabled = verify.first,
                    onClick = { apply(state.copy(textField = field.copy(value = text))) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(Res.string.save)) }
            }
        }
    }
}

/**
 * One choice of a pick list. A label written "Name - detail" (the audio qualities) shows the detail
 * muted on the right, with "kps" read as the kbps it means; the stored label itself is untouched.
 */
@Composable
private fun SettingChoiceRow(
    label: String,
    selected: Boolean,
    colors: SurfaceDarkColors,
    onClick: () -> Unit,
) {
    val detail =
        label
            .substringAfter(" - ", "")
            .replace(Regex("(\\d+)kps"), "$1 kbps")
            .replace("(YT Premium)", "Premium")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(rounded(12.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label.substringBefore(" - "), style = typo().bodyMedium, color = colors.content, modifier = Modifier.weight(1f))
        if (detail.isNotEmpty()) {
            Text(detail, style = typo().bodySmall, color = colors.subtitle, modifier = Modifier.padding(start = 12.dp))
        }
        Box(Modifier.padding(start = 12.dp).size(20.dp), contentAlignment = Alignment.Center) {
            if (selected) Icon(LimusicIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/**
 * The page's toolbar. Drawn twice, the way Playlist and Artist draw theirs: once inside the list,
 * where it scrolls away with the content, and once pinned above it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = {
            Text(
                text = title,
                style = typo().titleMedium,
            )
        },
        navigationIcon = {
            Box(Modifier.padding(horizontal = 5.dp)) {
                RippleIconButton(
                    LimusicIcons.ArrowBackIosNew,
                    Modifier.size(32.dp),
                    true,
                    tint = MaterialTheme.colorScheme.onSurface,
                ) {
                    onBack()
                }
            }
        },
        actions = actions,
        windowInsets = windowInsets,
        modifier = modifier,
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
            ),
    )
}

/**
 * Progress and outcome of a playlist import.
 *
 * Only dismissible once the import has finished — cancelling mid-write would leave the database
 * half-populated with no way to tell the user which half.
 */
@Composable
private fun ImportProgressDialog(
    progress: ImportProgress,
    onDismiss: () -> Unit,
) {
    val finished = progress is ImportProgress.Success || progress is ImportProgress.Error
    AlertDialog(
        onDismissRequest = { if (finished) onDismiss() },
        properties =
            DialogProperties(
                dismissOnBackPress = finished,
                dismissOnClickOutside = finished,
            ),
        title = {
            Text(
                text =
                    stringResource(
                        if (progress is ImportProgress.Error) Res.string.import_failed else Res.string.import_data,
                    ),
                style = typo().titleSmall,
            )
        },
        text = {
            Column {
                when (progress) {
                    is ImportProgress.Preparing -> {
                        Text(
                            text = stringResource(Res.string.import_reading_file),
                            style = typo().bodyMedium,
                        )
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    is ImportProgress.Importing -> {
                        Text(
                            text = stringResource(Res.string.import_progress_songs, progress.processed, progress.total),
                            style = typo().bodyMedium,
                        )
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = {
                                if (progress.total > 0) progress.processed.toFloat() / progress.total else 0f
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    is ImportProgress.Success -> {
                        Text(
                            text =
                                stringResource(
                                    Res.string.import_result,
                                    progress.result.playlistsCreated,
                                    progress.result.songsImported,
                                ),
                            style = typo().bodyMedium,
                        )
                        if (progress.result.skippedEntries > 0) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(Res.string.import_result_skipped, progress.result.skippedEntries),
                                style = typo().bodySmall,
                            )
                        }
                    }

                    is ImportProgress.Error -> {
                        Text(
                            text = progress.message,
                            style = typo().bodyMedium,
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (finished) {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(Res.string.ok))
                }
            }
        },
    )
}

/** The confirm dialog SettingsViewModel asks for (sign-outs and the like), on whichever page asked. */
@Composable
internal fun SettingAlertDialog(viewModel: SettingsViewModel) {
    val basisAlertData by viewModel.basicAlertData.collectAsStateWithLifecycle()
    if (basisAlertData != null) {
        val alertBasicState = basisAlertData ?: return
        AlertDialog(
            onDismissRequest = { viewModel.setBasicAlertData(null) },
            title = {
                Text(
                    text = alertBasicState.title,
                    style = typo().titleSmall,
                )
            },
            text = {
                if (alertBasicState.message != null) {
                    Text(text = alertBasicState.message)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        alertBasicState.confirm.second.invoke()
                        viewModel.setBasicAlertData(null)
                    },
                ) {
                    Text(text = alertBasicState.confirm.first)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.setBasicAlertData(null)
                    },
                ) {
                    Text(text = alertBasicState.dismiss)
                }
            },
        )
    }
}
