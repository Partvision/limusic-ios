package com.simohypers.limusic.ui.screen.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.utils.Daypart
import com.simohypers.limusic.domain.utils.ListeningStats
import com.simohypers.limusic.domain.utils.StatsRange
import com.simohypers.limusic.domain.utils.busiest
import com.simohypers.limusic.domain.utils.change
import com.simohypers.limusic.domain.utils.dayparts
import com.simohypers.limusic.domain.utils.heat
import com.simohypers.limusic.domain.utils.toSongEntity
import com.simohypers.limusic.ui.component.CenterLoadingBox
import com.simohypers.limusic.ui.component.Chip
import com.simohypers.limusic.ui.component.EndOfPage
import com.simohypers.limusic.ui.component.LibrarySectionHeader
import com.simohypers.limusic.ui.component.NowPlayingBottomSheet
import com.simohypers.limusic.ui.component.RippleIconButton
import com.simohypers.limusic.ui.component.SongFullWidthItems
import com.simohypers.limusic.ui.icon.Album
import com.simohypers.limusic.ui.icon.ArrowBackIosNew
import com.simohypers.limusic.ui.icon.CalendarToday
import com.simohypers.limusic.ui.icon.History
import com.simohypers.limusic.ui.icon.Insights
import com.simohypers.limusic.ui.icon.LibraryMusic
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.Moon
import com.simohypers.limusic.ui.icon.PeopleAlt
import com.simohypers.limusic.ui.icon.PlayCircle
import com.simohypers.limusic.ui.icon.QueueMusic
import com.simohypers.limusic.ui.icon.Sun
import com.simohypers.limusic.ui.icon.Sunrise
import com.simohypers.limusic.ui.icon.Sunset
import com.simohypers.limusic.ui.navigation.destination.list.AlbumDestination
import com.simohypers.limusic.ui.navigation.destination.list.ArtistDestination
import com.simohypers.limusic.ui.screen.home.CoverCard
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.SharedViewModel
import com.simohypers.limusic.viewModel.StatsViewModel
import kotlinx.coroutines.flow.map
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.artists
import limusic.composeapp.generated.resources.songs
import limusic.composeapp.generated.resources.song_info_plays
import limusic.composeapp.generated.resources.stats_activity
import limusic.composeapp.generated.resources.stats_best_streak
import limusic.composeapp.generated.resources.stats_busiest_day
import limusic.composeapp.generated.resources.stats_busiest_hour
import limusic.composeapp.generated.resources.stats_busiest_month
import limusic.composeapp.generated.resources.stats_busiest_weekday
import limusic.composeapp.generated.resources.stats_compared_month
import limusic.composeapp.generated.resources.stats_compared_week
import limusic.composeapp.generated.resources.stats_compared_year
import limusic.composeapp.generated.resources.stats_daily_average
import limusic.composeapp.generated.resources.stats_daypart_afternoon
import limusic.composeapp.generated.resources.stats_daypart_evening
import limusic.composeapp.generated.resources.stats_daypart_morning
import limusic.composeapp.generated.resources.stats_daypart_night
import limusic.composeapp.generated.resources.stats_empty
import limusic.composeapp.generated.resources.stats_empty_title
import limusic.composeapp.generated.resources.stats_hours
import limusic.composeapp.generated.resources.stats_hours_minutes
import limusic.composeapp.generated.resources.stats_less
import limusic.composeapp.generated.resources.stats_listened_all
import limusic.composeapp.generated.resources.stats_listened_month
import limusic.composeapp.generated.resources.stats_listened_week
import limusic.composeapp.generated.resources.stats_listened_year
import limusic.composeapp.generated.resources.stats_minutes
import limusic.composeapp.generated.resources.stats_monthly_average
import limusic.composeapp.generated.resources.stats_more
import limusic.composeapp.generated.resources.stats_new_songs
import limusic.composeapp.generated.resources.stats_nothing_in_range
import limusic.composeapp.generated.resources.stats_on_device
import limusic.composeapp.generated.resources.stats_persona_afternoon
import limusic.composeapp.generated.resources.stats_persona_evening
import limusic.composeapp.generated.resources.stats_persona_hint
import limusic.composeapp.generated.resources.stats_persona_morning
import limusic.composeapp.generated.resources.stats_persona_night
import limusic.composeapp.generated.resources.stats_range_all
import limusic.composeapp.generated.resources.stats_range_month
import limusic.composeapp.generated.resources.stats_range_week
import limusic.composeapp.generated.resources.stats_range_year
import limusic.composeapp.generated.resources.stats_streak
import limusic.composeapp.generated.resources.stats_title
import limusic.composeapp.generated.resources.stats_top_albums
import limusic.composeapp.generated.resources.stats_top_artists
import limusic.composeapp.generated.resources.stats_top_songs
import limusic.composeapp.generated.resources.stats_when
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import com.simohypers.limusic.expect.fullDateName
import com.simohypers.limusic.expect.groupedNumber
import com.simohypers.limusic.expect.localizedHour
import com.simohypers.limusic.expect.longDateName
import com.simohypers.limusic.expect.mediumDateName
import com.simohypers.limusic.expect.monthYearName
import com.simohypers.limusic.expect.weekdayName
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.round

private val RANGES =
    listOf(
        StatsRange.WEEK to Res.string.stats_range_week,
        StatsRange.MONTH to Res.string.stats_range_month,
        StatsRange.YEAR to Res.string.stats_range_year,
        StatsRange.ALL to Res.string.stats_range_all,
    )

private class Part(
    val label: StringResource,
    val persona: StringResource,
    val icon: ImageVector,
)

private val PARTS =
    mapOf(
        Daypart.MORNING to Part(Res.string.stats_daypart_morning, Res.string.stats_persona_morning, LimusicIcons.Sunrise),
        Daypart.AFTERNOON to Part(Res.string.stats_daypart_afternoon, Res.string.stats_persona_afternoon, LimusicIcons.Sun),
        Daypart.EVENING to Part(Res.string.stats_daypart_evening, Res.string.stats_persona_evening, LimusicIcons.Sunset),
        Daypart.NIGHT to Part(Res.string.stats_daypart_night, Res.string.stats_persona_night, LimusicIcons.Moon),
    )

/** The heatmap's rows, Monday first (0 = Sunday), as on desktop. */
private val WEEK = listOf(1, 2, 3, 4, 5, 6, 0)

/**
 * Desktop's stats page (#396): how much, what and when, from the listening log. The Recap is
 * desktop's alone for now.
 */
@Composable
fun StatsScreen(
    innerPadding: PaddingValues,
    navController: NavController,
    viewModel: StatsViewModel = koinViewModel(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val range by viewModel.range.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val nowPlayingVideoId by viewModel.nowPlayingVideoId.collectAsStateWithLifecycle()
    val isPlaying by remember { sharedViewModel.controllerState.map { it.isPlaying } }.collectAsStateWithLifecycle(false)
    var chosen by remember { mutableStateOf<Track?>(null) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).height(64.dp).padding(horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RippleIconButton(LimusicIcons.ArrowBackIosNew, Modifier.size(32.dp), true, MaterialTheme.colorScheme.onSurface) {
                navController.navigateUp()
            }
            Text(
                stringResource(Res.string.stats_title),
                style = typo().titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
        }
        val current = ui
        LazyColumn(Modifier.fillMaxSize()) {
            when {
                current == null ->
                    item(key = "loading") { CenterLoadingBox(Modifier.fillMaxWidth().height(240.dp)) }
                current.stats.firstAt == null ->
                    item(key = "empty") { Empty() }
                else -> {
                    val s = current.stats
                    item(key = "ranges") {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RANGES.forEach { (r, label) ->
                                Chip(isSelected = range == r, text = stringResource(label)) { viewModel.setRange(r) }
                            }
                        }
                    }
                    item(key = "hero") { Hero(current.range, s) }
                    item(key = "tiles") { Tiles(s) }
                    item(key = "activity") { Column { Activity(s) } }
                    if (s.plays > 0) {
                        if (s.topArtists.isNotEmpty()) {
                            item(key = "artists-head") { Heading(LimusicIcons.PeopleAlt, Res.string.stats_top_artists) }
                            item(key = "artists") {
                                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                                    itemsIndexed(s.topArtists, key = { i, a -> "$i:${a.name}" }) { _, a ->
                                        CoverCard(a.thumbnail, a.name, listened(a.secs), Modifier.width(136.dp), round = true, titleMinLines = 2) {
                                            a.id?.let { navController.navigate(ArtistDestination(it)) }
                                        }
                                    }
                                }
                            }
                        }
                        if (current.topTracks.isNotEmpty()) {
                            item(key = "songs-head") { Heading(LimusicIcons.QueueMusic, Res.string.stats_top_songs) }
                            itemsIndexed(current.topTracks, key = { _, t -> "song:${t.videoId}" }) { i, track ->
                                SongFullWidthItems(
                                    track = track,
                                    isPlaying = isPlaying && track.videoId == nowPlayingVideoId,
                                    onMoreClickListener = { chosen = track },
                                    onClickListener = { viewModel.play(current.topTracks, i) },
                                    onAddToQueue = { sharedViewModel.addListToQueue(arrayListOf(track)) },
                                    onPlayNext = { sharedViewModel.playListNext(arrayListOf(track)) },
                                    modifier = Modifier,
                                    padding = PaddingValues(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    leadingView = {
                                        Text(
                                            "${i + 1}",
                                            style = typo().titleSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.width(28.dp),
                                        )
                                    },
                                )
                            }
                        }
                        if (s.topAlbums.isNotEmpty()) {
                            item(key = "albums-head") { Heading(LimusicIcons.Album, Res.string.stats_top_albums) }
                            item(key = "albums") {
                                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                                    itemsIndexed(s.topAlbums, key = { _, al -> al.id }) { _, al ->
                                        CoverCard(al.thumbnail, al.title, al.artist, Modifier.width(150.dp), titleMinLines = 2) {
                                            navController.navigate(AlbumDestination(al.id))
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "when") { Column { WhenYouListen(s) } }
                    }
                    item(key = "note") {
                        Text(
                            stringResource(Res.string.stats_on_device),
                            style = typo().bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        )
                    }
                }
            }
            item(key = "end") { EndOfPage() }
        }
    }
    chosen?.let { track ->
        NowPlayingBottomSheet(onDismiss = { chosen = null }, navController = navController, song = track.toSongEntity())
    }
}

@Composable
private fun Heading(
    icon: ImageVector,
    title: StringResource,
) = LibrarySectionHeader(icon, stringResource(title), Modifier.padding(top = 20.dp, bottom = 4.dp))

/** "4 h 12 min", "35 min": rounded to the minute; past a hundred hours only the hours. */
@Composable
private fun listened(secs: Long): String {
    val mins = (secs + 30) / 60
    val h = (mins / 60).toInt()
    val m = (mins % 60).toInt()
    return when {
        h == 0 -> stringResource(Res.string.stats_minutes, m)
        m == 0 || h >= 100 -> stringResource(Res.string.stats_hours, h)
        else -> stringResource(Res.string.stats_hours_minutes, h, m)
    }
}

private fun num(n: Number) = groupedNumber(n.toLong())

private fun localDate(epochSecs: Long) =
    kotlin.time.Instant.fromEpochSeconds(epochSecs).toLocalDateTime(TimeZone.currentSystemDefault()).date

private fun date(
    d: LocalDate,
    monthly: Boolean,
): String =
    if (monthly) {
        monthYearName(d.month.number, d.year)
    } else {
        mediumDateName(d.year, d.month.number, d.day)
    }

private fun longDate(epochSecs: Long): String {
    val d = localDate(epochSecs)
    return longDateName(d.year, d.month.number, d.day)
}

private fun hour(h: Int) = localizedHour(h)

/** [day] counted from 0 = Sunday. */
private fun weekday(
    day: Int,
    full: Boolean,
) = weekdayName(day, full)

@Composable
private fun Hero(
    range: StatsRange,
    s: ListeningStats,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            listened(s.secs),
            style = typo().displaySmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            when (range) {
                StatsRange.WEEK -> stringResource(Res.string.stats_listened_week)
                StatsRange.MONTH -> stringResource(Res.string.stats_listened_month)
                StatsRange.YEAR -> stringResource(Res.string.stats_listened_year)
                StatsRange.ALL ->
                    stringResource(
                        Res.string.stats_listened_all,
                        longDate(s.firstAt ?: 0),
                    )
            },
            style = typo().bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val delta = change(s.secs, s.prevSecs)
        if (delta != null && range != StatsRange.ALL) {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (if (delta > 0) "+" else "") + "$delta%",
                    style = typo().labelMedium,
                    color = if (delta >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .clip(rounded(8.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = if (delta >= 0) 0.14f else 0.06f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Text(
                    stringResource(
                        when (range) {
                            StatsRange.MONTH -> Res.string.stats_compared_month
                            StatsRange.YEAR -> Res.string.stats_compared_year
                            else -> Res.string.stats_compared_week
                        },
                    ),
                    style = typo().bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun Tiles(s: ListeningStats) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(LimusicIcons.PlayCircle, stringResource(Res.string.song_info_plays), num(s.plays), null, Modifier.weight(1f))
            Tile(
                LimusicIcons.LibraryMusic,
                stringResource(Res.string.songs),
                num(s.songs),
                s.newSongs.takeIf { it > 0 }?.let { stringResource(Res.string.stats_new_songs, num(it)) },
                Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(LimusicIcons.PeopleAlt, stringResource(Res.string.artists), num(s.artists), null, Modifier.weight(1f))
            Tile(
                LimusicIcons.CalendarToday,
                stringResource(Res.string.stats_streak),
                num(s.streak),
                s.bestStreak.takeIf { it > s.streak }?.let { stringResource(Res.string.stats_best_streak, num(it)) },
                Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Tile(
    icon: ImageVector,
    label: String,
    value: String,
    hint: String?,
    modifier: Modifier,
) {
    Column(modifier.clip(rounded(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
            Text(
                label,
                style = typo().bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text(value, style = typo().headlineSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
            if (hint != null) {
                Text(
                    hint,
                    style = typo().bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp, bottom = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun Activity(s: ListeningStats) {
    Heading(LimusicIcons.Insights, Res.string.stats_activity)
    Column(Modifier.padding(horizontal = 16.dp)) {
        val peak = s.bars.maxByOrNull { it.secs }?.takeIf { it.secs > 0 }
        // The bar under a tap or a drag, said where the facts are: above the chart, since the
        // finger and hand cover what's below. Tapping it again goes back to the facts.
        var picked by remember(s.bars) { mutableStateOf<Int?>(null) }
        if (s.plays > 0) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                val b = picked?.let(s.bars::getOrNull)
                if (b != null) {
                    val d = b.date
                    Fact(
                        if (s.monthly) date(d, true) else fullDateName(d.year, d.month.number, d.day),
                        listened(b.secs),
                        null,
                        Modifier.weight(1f),
                    )
                } else {
                    Fact(
                        stringResource(if (s.monthly) Res.string.stats_monthly_average else Res.string.stats_daily_average),
                        listened(s.secs / s.bars.size.coerceAtLeast(1)),
                        null,
                        Modifier.weight(1f),
                    )
                    if (peak != null) {
                        Fact(
                            stringResource(if (s.monthly) Res.string.stats_busiest_month else Res.string.stats_busiest_day),
                            date(peak.date, s.monthly),
                            listened(peak.secs),
                            Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        val bar = MaterialTheme.colorScheme.primary
        val empty = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
        val lit = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
        // The bars as words for a screen reader, empty periods included.
        val spoken = s.bars.map { "${date(it.date, s.monthly)}: ${listened(it.secs)}" }.joinToString(", ")
        val touch =
            if (s.plays > 0 && s.bars.isNotEmpty()) {
                Modifier
                    .pointerInput(s.bars) {
                        detectTapGestures { o ->
                            val i = (o.x / size.width * s.bars.size).toInt().coerceIn(0, s.bars.lastIndex)
                            picked = if (picked == i) null else i
                        }
                    }.pointerInput(s.bars) {
                        val at = { x: Float -> (x / size.width * s.bars.size).toInt().coerceIn(0, s.bars.lastIndex) }
                        detectHorizontalDragGestures(onDragStart = { picked = at(it.x) }) { change, _ -> picked = at(change.position.x) }
                    }
            } else {
                Modifier
            }
        Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = spoken }.then(touch)) {
            val n = s.bars.size.coerceAtLeast(1)
            val slot = size.width / n
            val gap = (slot * 0.25f).coerceAtMost(6.dp.toPx())
            val max = (peak?.secs ?: 1).toFloat()
            val chosen = picked
            s.bars.forEachIndexed { i, b ->
                if (i == chosen) {
                    drawRoundRect(lit, Offset(i * slot, 0f), Size(slot, size.height), CornerRadius(minOf(6.dp.toPx(), slot / 2)))
                }
                // A day with nothing is a stub, so the gaps read as gaps and not as missing bars.
                val h = if (b.secs > 0) (b.secs / max * size.height).coerceAtLeast(3.dp.toPx()) else 2.dp.toPx()
                // Full strength for the picked bar, or the busiest one while nothing is picked.
                val alpha = if (chosen == null) (if (b == peak) 1f else 0.6f) else (if (i == chosen) 1f else 0.35f)
                drawRoundRect(
                    color = if (b.secs > 0) bar.copy(alpha = alpha) else empty,
                    topLeft = Offset(i * slot + gap / 2, size.height - h),
                    size = Size(slot - gap, h),
                    cornerRadius = CornerRadius(minOf(4.dp.toPx(), (slot - gap) / 2)),
                )
            }
        }
        if (s.bars.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(
                    date(s.bars.first().date, s.monthly),
                    style = typo().labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(date(s.bars.last().date, s.monthly), style = typo().labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (s.plays == 0L) {
            Text(
                stringResource(Res.string.stats_nothing_in_range),
                style = typo().bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun Fact(
    label: String,
    value: String,
    detail: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(label, style = typo().bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value + (detail?.let { " · $it" } ?: ""),
            style = typo().bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun WhenYouListen(s: ListeningStats) {
    val parts = remember(s.hours) { dayparts(s.hours) }
    val total = parts.values.sum()
    if (total <= 0) return
    Heading(LimusicIcons.History, Res.string.stats_when)
    Column(Modifier.padding(horizontal = 16.dp)) {
        Dayparts(parts, total)
        Hours(s.hours)
    }
}

/**
 * Desktop's daypart donut: the day in four, the part in focus (the biggest, or the one tapped)
 * named in the middle, and what the biggest makes you underneath.
 */
@Composable
private fun Dayparts(
    parts: Map<Daypart, Long>,
    total: Long,
) {
    val top = parts.maxBy { it.value }.key
    var focus by remember(parts) { mutableStateOf(top) }
    val primary = MaterialTheme.colorScheme.primary
    // Desktop's four shades of the accent: toward the text for morning, the accent itself for the
    // afternoon, then sinking into the page for evening and night.
    val colors =
        mapOf(
            Daypart.MORNING to lerp(MaterialTheme.colorScheme.onSurface, primary, 0.55f),
            Daypart.AFTERNOON to primary,
            Daypart.EVENING to lerp(MaterialTheme.colorScheme.background, primary, 0.7f),
            Daypart.NIGHT to lerp(MaterialTheme.colorScheme.background, primary, 0.45f),
        )
    val share = { p: Daypart -> "${round(parts.getValue(p) * 100.0 / total).toInt()}%" }
    Column(Modifier.fillMaxWidth().clip(rounded(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(144.dp).pointerInput(parts) {
                    detectTapGestures { o ->
                        // Degrees clockwise from 12 o'clock, where the ring starts.
                        val deg = ((atan2(o.y - size.height / 2.0, o.x - size.width / 2.0) * 180.0 / PI) + 450) % 360
                        var end = 0.0
                        Daypart.entries
                            .firstOrNull { p ->
                                end += parts.getValue(p) * 360.0 / total
                                deg < end
                            }?.let { focus = it }
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    // The part in focus stands out past the others' outer edge by `pop`.
                    val pop = 5.dp.toPx()
                    val ring = (size.minDimension / 2 - pop) * 0.38f
                    val drawn = parts.values.count { it > 0 }
                    val gap = if (drawn > 1) (3.dp.toPx() / (size.minDimension / 2.0 - pop - ring / 2) * 180.0 / PI).toFloat() else 0f
                    var start = -90f
                    Daypart.entries.forEach { p ->
                        val sweep = parts.getValue(p) * 360f / total
                        if (sweep > 0f) {
                            val width = if (p == focus) ring + pop else ring
                            val inset = if (p == focus) width / 2 else ring / 2 + pop
                            drawArc(
                                color = colors.getValue(p),
                                startAngle = start + gap / 2,
                                sweepAngle = (sweep - gap).coerceAtLeast(0.5f),
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = Size(size.width - 2 * inset, size.height - 2 * inset),
                                style = Stroke(width),
                            )
                        }
                        start += sweep
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(share(focus), style = typo().headlineSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        stringResource(PARTS.getValue(focus).label),
                        style = typo().bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Text(listened(parts.getValue(focus)), style = typo().labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Daypart.entries.forEach { p ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(rounded(8.dp))
                            .background(if (p == focus) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f) else Color.Transparent)
                            .clickable { focus = p }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).clip(rounded(3.dp)).background(colors.getValue(p)))
                        Text(
                            stringResource(PARTS.getValue(p).label),
                            style = typo().bodySmall,
                            color = if (p == focus) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 8.dp),
                        )
                        Text(share(p), style = typo().bodySmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(PARTS.getValue(top).icon, null, tint = primary, modifier = Modifier.size(18.dp))
            Text(
                stringResource(PARTS.getValue(top).persona),
                style = typo().titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Text(
            stringResource(Res.string.stats_persona_hint, hour(top.from), hour(top.to)),
            style = typo().bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/**
 * Desktop's heatmap: a week of hours, Monday on top, each cell shaded by how much was heard then.
 * A tapped cell's day, hour and time take the busiest facts' place above it until tapped again.
 */
@Composable
private fun Hours(hours: List<Long>) {
    if (hours.size < 7 * 24) return
    var picked by remember(hours) { mutableStateOf<Int?>(null) }
    val max = hours.max()
    Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp)) {
        val p = picked
        if (p != null) {
            Fact("${weekday(p / 24, true)}, ${hour(p % 24)}", listened(hours[p]), null, Modifier.weight(1f))
        } else {
            busiest(hours)?.let { (day, h) ->
                Fact(stringResource(Res.string.stats_busiest_weekday), weekday(day, true), null, Modifier.weight(1f))
                Fact(stringResource(Res.string.stats_busiest_hour), hour(h), null, Modifier.weight(1f))
            }
        }
    }
    val primary = MaterialTheme.colorScheme.primary
    val shades = listOf(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)) + listOf(0.25f, 0.5f, 0.75f, 1f).map { primary.copy(alpha = it) }
    val outline = MaterialTheme.colorScheme.onSurface
    // Each weekday's total for a screen reader; the cells one by one would be 168 stops.
    val spoken = WEEK.map { d -> "${weekday(d, true)}: ${listened(hours.subList(d * 24, d * 24 + 24).sum())}" }.joinToString(", ")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val label = 36.dp
        val gap = 3.dp
        val grid = maxWidth - label
        val cell = (grid - gap * 23) / 24
        Column {
            Row {
                Column(Modifier.width(label), verticalArrangement = Arrangement.spacedBy(gap)) {
                    WEEK.forEach { d ->
                        Box(Modifier.height(cell), contentAlignment = Alignment.CenterStart) {
                            Text(weekday(d, false), style = typo().labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
                Canvas(
                    Modifier
                        .width(grid)
                        .height(cell * 7 + gap * 6)
                        .semantics { contentDescription = spoken }
                        .pointerInput(hours) {
                            detectTapGestures { o ->
                                val step = (cell + gap).toPx()
                                val i = WEEK[(o.y / step).toInt().coerceIn(0, 6)] * 24 + (o.x / step).toInt().coerceIn(0, 23)
                                picked = if (picked == i) null else i
                            }
                        },
                ) {
                    val side = cell.toPx()
                    val step = side + gap.toPx()
                    val corner = CornerRadius(3.dp.toPx())
                    WEEK.forEachIndexed { row, d ->
                        for (h in 0 until 24) {
                            val at = Offset(h * step, row * step)
                            drawRoundRect(shades[heat(hours[d * 24 + h], max)], at, Size(side, side), corner)
                            if (d * 24 + h == picked) drawRoundRect(outline, at, Size(side, side), corner, Stroke(1.5.dp.toPx()))
                        }
                    }
                }
            }
            Row(Modifier.padding(start = label, top = 4.dp)) {
                listOf(0, 6, 12, 18).forEach { h ->
                    Text(hour(h), style = typo().labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f))
                }
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(Res.string.stats_less), style = typo().labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        shades.forEach { Box(Modifier.size(11.dp).clip(rounded(3.dp)).background(it)) }
        Text(stringResource(Res.string.stats_more), style = typo().labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Empty() {
    Column(
        Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(LimusicIcons.Insights, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(4.dp))
        Text(stringResource(Res.string.stats_empty_title), style = typo().titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            stringResource(Res.string.stats_empty),
            style = typo().bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(Res.string.stats_on_device),
            style = typo().bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
