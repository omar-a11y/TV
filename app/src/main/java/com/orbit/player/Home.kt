package com.orbit.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay

private fun label(k: Kind) = when (k) {
    Kind.LIVE -> "Live TV"
    Kind.MOVIE -> "Movies"
    Kind.SERIES -> "Series"
}

@Composable
fun HomeScreen(
    api: XtreamApi,
    info: AccountInfo,
    onPlay: (PlayRequest) -> Unit,
    onOpenSeries: (Item) -> Unit,
    onLogout: () -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(Kind.LIVE) }
    var cats by remember { mutableStateOf(listOf<Category>()) }
    var cat by remember { mutableStateOf<Category?>(null) }
    var entries by remember { mutableStateOf(listOf<Item>()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var step by remember { mutableStateOf("") }
    var secs by remember { mutableIntStateOf(0) }

    // Count seconds while something is loading, so a slow server is visible.
    LaunchedEffect(loading, step) {
        secs = 0
        while (loading) {
            delay(1000)
            secs++
        }
    }

    // Load the categories whenever the tab changes.
    LaunchedEffect(kind, reload) {
        loading = true; error = null; cats = emptyList(); cat = null; entries = emptyList(); query = ""
        step = "Loading ${label(kind)} categories"
        try {
            val c = api.categories(kind)
            cats = c
            cat = c.firstOrNull()
            if (c.isEmpty()) {
                loading = false
                error = "Nothing in ${label(kind)} on your server."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loading = false
            error = friendlyError(e)
        }
    }

    // Load the channels / movies / series of the chosen category.
    LaunchedEffect(cat) {
        val c = cat ?: return@LaunchedEffect
        loading = true; error = null
        step = "Loading \"${c.name}\""
        try {
            entries = api.items(c.kind, c.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            entries = emptyList()
            error = friendlyError(e)
        }
        loading = false
    }

    val shown = remember(entries, query) {
        val q = query.trim()
        if (q.isEmpty()) entries else entries.filter { it.name.contains(q, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize().background(C.Bg).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Orbit", color = C.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(8.dp).clip(CircleShape)
                    .background(if (info.status.equals("Active", ignoreCase = true)) C.Good else C.Bad)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                info.status + (info.expires?.let { " · until $it" } ?: ""),
                color = C.Muted, fontSize = 13.sp, maxLines = 1,
            )
            IconButton(onClick = onLogout) {
                Icon(Icons.Filled.ExitToApp, contentDescription = "Log out", tint = C.Muted)
            }
        }

        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Kind.values().forEach { k -> Pill(label(k), k == kind, big = true) { kind = k } }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("Search in this category") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(cats) { c -> Pill(c.name, c == cat) { cat = c; query = "" } }
        }

        Box(Modifier.fillMaxSize()) {
            val err = error
            when {
                loading -> Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = C.Accent)
                    Spacer(Modifier.height(16.dp))
                    Text("$step… ${secs}s", color = C.Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
                    if (secs >= 20) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "The server is slow to answer.",
                            color = C.Muted, fontSize = 13.sp, textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { reload++ }) { Text("Try again") }
                    }
                }
                err != null -> Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(err, color = C.Muted, fontSize = 16.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { reload++ }) { Text("Try again") }
                }
                shown.isEmpty() -> Text(
                    if (query.isBlank()) "This category is empty." else "No matches.",
                    color = C.Muted, modifier = Modifier.align(Alignment.Center),
                )
                kind == Kind.LIVE -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(300.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(shown) { i, ch ->
                        ChannelCard(ch) {
                            onPlay(PlayRequest(shown.map { it.name to api.liveUrl(it) }, i))
                        }
                    }
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(110.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    itemsIndexed(shown) { _, it ->
                        PosterCard(it) {
                            if (it.kind == Kind.SERIES) onOpenSeries(it)
                            else onPlay(PlayRequest(listOf(it.name to api.movieUrl(it)), 0))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelCard(ch: Item, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Card)
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(C.Tile),
            contentAlignment = Alignment.Center,
        ) {
            Text(ch.name.take(2).uppercase(), color = C.Muted, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (ch.image.isNotBlank()) {
                AsyncImage(
                    model = ch.image, contentDescription = null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().background(C.Tile).padding(6.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            ch.name, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PosterCard(item: Item, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(C.Card),
            contentAlignment = Alignment.Center,
        ) {
            Text(item.name.take(1).uppercase(), color = C.Muted, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            if (item.image.isNotBlank()) {
                AsyncImage(
                    model = item.image, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(item.name, color = C.Text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
