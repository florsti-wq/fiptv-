package com.arflix.tv.fiptv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.arflix.tv.data.model.MediaItem
import com.arflix.tv.data.model.MediaType
import com.arflix.tv.data.repository.MediaRepository
import com.arflix.tv.ui.components.TrailerPlayer
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * fIPTV (wie mtivi): Trailer-Mix. Stimmung oder Genre wählen, dann laufen Trailer nacheinander;
 * „Details“ öffnet den Film, „Weiter“ springt zum nächsten Trailer.
 */
object FiptvTrailerMixBus {
    var open by mutableStateOf(false)
}

data class TrailerMood(val label: String, val genres: String?, val sort: String = "popularity.desc", val upcoming: Boolean = false)

val TRAILER_MOODS = listOf(
    TrailerMood("Beliebt", null),
    TrailerMood("Demnächst im Kino", null, upcoming = true),
    TrailerMood("Action", "28"),
    TrailerMood("Spannung", "53|80"),
    TrailerMood("Gruselig", "27"),
    TrailerMood("Zum Lachen", "35"),
    TrailerMood("Gefühl", "10749|18"),
    TrailerMood("Science-Fiction", "878"),
    TrailerMood("Fantasy & Abenteuer", "14|12"),
    TrailerMood("Familie & Animation", "10751|16"),
    TrailerMood("Dokumentarfilm", "99"),
)

data class TrailerMixState(
    val mood: Int = -1,
    val items: List<Pair<MediaItem, String>> = emptyList(),
    val index: Int = 0,
    val loading: Boolean = false,
)

@HiltViewModel
class FiptvTrailerMixViewModel @Inject constructor(private val media: MediaRepository) : ViewModel() {
    private val _state = MutableStateFlow(TrailerMixState())
    val state = _state.asStateFlow()
    private var job: Job? = null

    fun pick(i: Int) {
        val mood = TRAILER_MOODS[i]
        job?.cancel()
        _state.value = TrailerMixState(mood = i, loading = true)
        job = viewModelScope.launch {
            val today = java.time.LocalDate.now()
            val list = runCatching {
                (1..2).flatMap { page ->
                    if (mood.upcoming) media.discoverMovies(page = page, primaryReleaseDateGte = today.toString(),
                        primaryReleaseDateLte = today.plusMonths(4).toString(), sortBy = "popularity.desc")
                    else media.discoverMovies(genres = mood.genres, sortBy = mood.sort, minVoteCount = 200, page = page,
                        primaryReleaseDateGte = today.minusYears(3).toString())
                }
            }.getOrDefault(emptyList()).distinctBy { it.id }.shuffled().take(30)
            for (item in list) {
                val key = runCatching { media.getTrailerKey(MediaType.MOVIE, item.id) }.getOrNull() ?: continue
                _state.update { it.copy(items = it.items + (item to key), loading = false) }
            }
            _state.update { it.copy(loading = false) }
        }
    }

    fun next() = _state.update { if (it.items.isEmpty()) it else it.copy(index = (it.index + 1) % it.items.size) }
    fun previous() = _state.update { if (it.items.isEmpty()) it else it.copy(index = (it.index - 1 + it.items.size) % it.items.size) }
    fun back() { job?.cancel(); _state.value = TrailerMixState() }
}

@Composable
fun FiptvTrailerMixHost(onOpenDetails: (MediaType, Int) -> Unit) {
    if (!FiptvTrailerMixBus.open) return
    val vm: FiptvTrailerMixViewModel = hiltViewModel()
    val state by vm.state.collectAsState()
    Dialog(onDismissRequest = { FiptvTrailerMixBus.open = false; vm.back() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (state.mood < 0) MoodPicker { vm.pick(it) }
            else TrailerStage(state, onNext = vm::next, onPrevious = vm::previous, onBack = vm::back,
                onDetails = { id -> FiptvTrailerMixBus.open = false; vm.back(); onOpenDetails(MediaType.MOVIE, id) })
        }
    }
}

@OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun MoodPicker(onPick: (Int) -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { first.requestFocus() } }
    BackHandler { FiptvTrailerMixBus.open = false }
    Column(Modifier.fillMaxSize().padding(48.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        androidx.tv.material3.Text("Trailer-Mix", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        androidx.tv.material3.Text("Worauf hast du Lust? Danach laufen passende Trailer nacheinander.", color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TRAILER_MOODS.forEachIndexed { i, m ->
                androidx.tv.material3.Button(onClick = { onPick(i) },
                    modifier = (if (i == 0) Modifier.focusRequester(first) else Modifier).fiptvTap { onPick(i) }) {
                    androidx.tv.material3.Text(m.label, fontSize = 16.sp)
                }
            }
        }
    }
}

@OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)
@Composable
private fun TrailerStage(state: TrailerMixState, onNext: () -> Unit, onPrevious: () -> Unit, onBack: () -> Unit, onDetails: (Int) -> Unit) {
    BackHandler { onBack() }
    val current = state.items.getOrNull(state.index)
    val nextFocus = remember { FocusRequester() }
    LaunchedEffect(current != null) { delay(200); runCatching { nextFocus.requestFocus() } }
    // Trailer laufen etwa 2–3 Minuten; danach automatisch weiter
    LaunchedEffect(state.index, current?.second) { if (current != null) { delay(150_000); onNext() } }
    Box(Modifier.fillMaxSize()) {
        if (current == null) {
            androidx.tv.material3.Text(if (state.loading) "Trailer werden gesucht …" else "Keine Trailer gefunden.",
                color = Color.White, fontSize = 18.sp, modifier = Modifier.align(Alignment.Center))
            return@Box
        }
        val (item, key) = current
        item.backdrop?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        TrailerPlayer(youtubeKey = key, modifier = Modifier.fillMaxSize(), volume = 1f)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
        Column(Modifier.align(Alignment.BottomStart).padding(40.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.tv.material3.Text(TRAILER_MOODS.getOrNull(state.mood)?.label.orEmpty().uppercase() + " · ${state.index + 1}/${state.items.size}",
                color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            androidx.tv.material3.Text(item.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            androidx.tv.material3.Text(listOf(item.year, item.tmdbRating.takeIf { it.isNotBlank() }?.let { "★ $it" }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
                color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
            androidx.tv.material3.Text(item.overview, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 900.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.tv.material3.Button(onClick = onNext, modifier = Modifier.focusRequester(nextFocus).fiptvTap(onNext)) { androidx.tv.material3.Text("Weiter ▶") }
                androidx.tv.material3.OutlinedButton(onClick = { onDetails(item.id) }, modifier = Modifier.fiptvTap { onDetails(item.id) }) { androidx.tv.material3.Text("Details") }
                androidx.tv.material3.OutlinedButton(onClick = onPrevious, modifier = Modifier.fiptvTap(onPrevious)) { androidx.tv.material3.Text("◀ Zurück") }
                androidx.tv.material3.OutlinedButton(onClick = onBack, modifier = Modifier.fiptvTap(onBack)) { androidx.tv.material3.Text("Andere Stimmung") }
            }
        }
    }
}
